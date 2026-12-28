package io.github.mehdii000.hilarios;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.os.SystemClock;
import android.text.TextPaint;
import android.util.Log;
import android.view.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;

/**
 * Choosing the wallpaper, the way an iPhone does: hold the home screen, Edit, "Edit Wallpaper". The home screen steps
 * back and becomes a card, the other wallpapers lie next to it, each with the real icons and real glass in front. Round
 * buttons below change the look, Blur takes the picture out of focus, a tap on the card shows it as large as the
 * screen. The cross leaves everything as it was, the tick takes it. What there is to choose from: Paper. What happens
 * to it: Wall. Everything here belongs to the main thread; the cards are painted on the worker thread.
 */
final class Gallery {
  private static final int W = Scene.W, H = Scene.H;
  private static final float K = .70f, CW = W * K, CH = H * K, L = (W - CW) / 2, T = 172, STEP = CW + 44,
                             NAME = T + CH + 78, DOTS = NAME + 78, FOOT = DOTS + 78, FH = 100;

  private static final class Card {
    final Paper of;
    final Shader[] dots;
    int look;
    final float[] place = {1, .5f, .5f};
    Bitmap now, was;
    BitmapShader nowS, wasS, back, before;
    /** which picture is there, which one could not be made */
    String key = "", bad = "";
    final Spring fade = new Spring(.40f, 1);

    Card(Paper p) {
      of = p;
      fade.set(1);
      dots = new Shader[p.looks.length];
      for (int i = 0; i < dots.length; i++) {
        int[] l = p.looks[i];
        int a = l.length > 2 ? 1 : 0, b = l.length > 2 ? 2 : l.length - 1;
        dots[i] = new LinearGradient(-.6f, -.8f, .6f, .8f, l[a] | 0xFF000000, l[b] | 0xFF000000, Shader.TileMode.CLAMP);
      }
    }

    void show(String k, Bitmap b, BitmapShader colours) {
      was = now;
      wasS = nowS;
      before = back;
      now = b;
      nowS = tex(b);
      back = colours;
      key = k;
      fade.set(was == null ? 1 : 0);
      fade.to = 1;
    }
  }

  private static BitmapShader tex(Bitmap b) {
    BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    s.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
    return s;
  }

  /**
   * Where the row of cards is; 1 = the card is the screen; the buttons below, the two at the top; the bare photo while
   * a finger moves it.
   */
  private static final Spring at = new Spring(.56f, 1), big = new Spring(.46f, 1), foot = new Spring(.28f, 1),
                              top = new Spring(.28f, 1), bare = new Spring(.22f, 1);
  private static final int OPEN = 0, BACK = 1, TAKEN = 2;
  private static int state;
  private static boolean up, seen, soft, busy, picking;

  /** the tick was pressed before the card was painted: it is taken as soon as it is */
  private static boolean wanted;
  private static List<Card> cards = List.of();
  private static Home.Pad pad;
  private static Context real;
  private static Wall.Choice had;
  private static Bitmap first;
  private static BitmapShader firstS, firstBack;
  private static Card home;
  private static Wall.Ready ready;
  private static int photos, near, visit;

  static boolean up() { return up; }

  static boolean seen() { return seen; }

  // ---- in and out ---------------------------------------------------------------------------------------------------
  static void open(Home.Pad p) {
    if (up) return;
    up = true;
    state = OPEN;
    pad = p;
    real = Gestures.real(p.getContext());
    int v = ++visit;
    Edit.finish();
    ready = null;
    busy = true;
    picking = wanted = false;
    loading = sorry = 0;
    Context c = real;
    work(() -> {
      try {
        new File(c.getFilesDir(), "photo.new").delete();
        List<Card> l = new ArrayList<>();
        for (Paper q : Paper.all(c))
          l.add(new Card(q));
        Wall.Choice k = Wall.now(c);
        Bitmap b = paint(Size.px(W), Size.px(H), to -> {
          to.drawBitmap(Glass.wall, null, new Rect(0, 0, W, H), Size.P);
          Scene.plain(to);
        });
        Glass.Look look = Wall.look(Glass.wall);
        Home.main.post(() -> {
          if (!up || v != visit) return;
          synchronized (Scene.class) {
            cards = l;
            had = k;
            soft = k.soft;
            first = b;
            firstS = tex(b);
            firstBack = look.soft;
            home = l.get(0);
            for (Card q : l)
              if (q.of.id.equals(k.id)) {
                home = q;
                q.look = Math.max(0, Math.min(q.of.looks.length - 1, k.look));
                System.arraycopy(k.place, 0, q.place, 0, 3);
              }
            near = l.indexOf(home);
            at.set(near);
            home.show(key(home), b, look.soft);
            big.set(1);
            big.to = 0;
            foot.set(0);
            foot.to = 1;
            top.set(0);
            top.to = 1;
            bare.set(0);
            seen = true;
          }
          busy = false;
          Log.i("HilariOS", "gallery: " + home.of.id);
          next();
          p.run();
        });
      } catch (IOException | RuntimeException e) {
        Log.e("HilariOS", "gallery", e);
        Home.main.post(() -> {
          if (v == visit) end();
        });
      }
    });
  }

  /** Leaves everything as it was: the card becomes the home screen again that it was at the beginning. */
  static void close() {
    if (!up || state != OPEN) return;
    if (!seen) {
      end();
      return;
    }
    state = BACK;
    Card c = card();
    if (c.now != first) c.show("", first, firstBack);
    leave();
  }

  private static void leave() {
    at.to = near;
    big.tune(.40f, 1);
    big.to = 1;
    foot.to = top.to = bare.to = 0;
    pad.run();
  }

  private static void take() {
    Card c = card();
    Wall.Choice k = choice(c);
    if (c.bad.equals(key(c))) {
      Buzz.play(Buzz.NO);
      return;
    }
    wanted = !c.key.equals(key(c)) || c.now == null;
    if (wanted) {
      next();
      return;
    }
    if (k.toString().equals(had.toString()) && !(c.of.photo && photos > 0)) {
      close();
      return;
    }
    state = TAKEN;
    leave();
    Context x = real;
    int v = visit;
    work(() -> {
      try {
        Wall.Ready r = Wall.ready(x, k);
        Bitmap b = full(r.wall, r.look);
        Home.main.post(() -> {
          ready = r;
          if (up && v == visit) {
            c.show(c.key, b, r.look.soft);
            pad.run();
          } else apply(v);
        });
      } catch (IOException | RuntimeException e) {
        Log.e("HilariOS", "wallpaper", e);
        Home.main.post(() -> {
          if (!up || v != visit) return;
          Buzz.play(Buzz.NO);
          state = OPEN;
          big.to = 0;
          foot.to = top.to = 1;
          pad.run();
        });
      }
    });
  }

  /** The card is the screen now, and nothing moves: the glass and the wallpaper may change. */
  private static void apply(int v) {
    Wall.Ready r = ready;
    ready = null;
    if (r == null) return;
    Context x = real;
    work(() -> {
      try {
        Wall.use(x, r);
        Home.main.post(() -> Buzz.play(Buzz.DONE));
      } catch (IOException | RuntimeException e) {
        Log.e("HilariOS", "wallpaper", e);
        Home.main.post(() -> Buzz.play(Buzz.NO));
      }
      Home.main.post(() -> {
        if (v == visit) end();
      });
    });
  }

  private static void end() {
    if (!up) return;
    synchronized (Scene.class) {
      up = seen = false;
      cards = List.of();
      first = raw = null;
      firstS = firstBack = rawS = null;
      home = null;
      big.tune(.46f, 1);
    }
    vt = null;
    synchronized (Scene.class) {
      Scene.pill.set(0);
      Scene.stamp++;
    }
    pad.editing(false);
    pad.run();
    Log.i("HilariOS", "gallery closed");
  }

  /** Something else covers the home screen. What was taken with the tick is still carried out. */
  static void drop() {
    if (!up || picking) return;
    boolean taken = state == TAKEN;
    int v = visit;
    end();
    if (taken) apply(v);
  }

  // ---- the cards
  // -----------------------------------------------------------------------------------------------------
  private static Card card() { return cards.get(Math.max(0, Math.min(cards.size() - 1, near))); }

  private static String rev(Card c) { return c.of.photo ? " " + photos : ""; }

  private static Wall.Choice choice(Card c) { return new Wall.Choice(c.of.id, c.look, soft, c.place); }

  private static String key(Card c) { return choice(c) + rev(c); }

  private static boolean empty(Card c) { return c.of.photo && !Wall.photo(real).exists(); }

  /** The worker thread is otherwise the last in line. Somebody is waiting for this. */
  private static void work(Runnable r) {
    Library.work.execute(() -> {
      int own = Process.getThreadPriority(Process.myTid());
      Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY);
      try {
        r.run();
      } finally {
        Process.setThreadPriority(own);
      }
    });
  }

  private interface Draw {
    void on(Canvas c);
  }

  private static Bitmap paint(int w, int h, Draw d) throws IOException {
    RenderNode n = new RenderNode("card");
    n.setPosition(0, 0, w, h);
    Canvas c = n.beginRecording();
    try {
      c.scale(w / (float) W, h / (float) H);
      d.on(c);
    } finally {
      n.endRecording();
    }
    Bitmap b = Glass.shoot(n, w, h, null);
    if (b == null) throw new IOException("not painted");
    return b;
  }

  private static Bitmap full(Bitmap wall, Glass.Look l) throws IOException {
    return paint(wall.getWidth(), wall.getHeight(), c -> {
      c.drawBitmap(wall, null, new Rect(0, 0, W, H), new Paint(Paint.FILTER_BITMAP_FLAG));
      Scene.sample(c, l);
    });
  }

  /**
   * Paints the next card that is missing, the nearest first. While the home screen is still stepping back only its
   * neighbours, so that the chip has time for the motion.
   */
  private static void next() {
    if (busy || !up || !seen || state != OPEN) return;
    Card c = null;
    float far = big.x > .02f && big.to == 0 ? 1.5f : 99;
    for (int i = 0; i < cards.size(); i++) {
      Card k = cards.get(i);
      String w = key(k);
      if (k.key.equals(w) || k.bad.equals(w) || empty(k)) continue;
      float d = Math.abs(i - near);
      if (d < far) {
        far = d;
        c = k;
      }
    }
    if (c == null) return;
    busy = true;
    Card k = c;
    Wall.Choice o = choice(c);
    String key = key(c);
    int v = visit;
    Context x = real;
    long t = SystemClock.uptimeMillis();
    work(() -> {
      Bitmap b = null;
      Glass.Look l = null;
      try {
        Bitmap a = Wall.make(x, o, Math.round(CW), Math.round(CH));
        l = Wall.look(a);
        b = full(a, l);
      } catch (IOException | RuntimeException e) {
        Log.w("HilariOS", "card " + k.of.name, e);
      }
      Bitmap r = b;
      BitmapShader s = l == null ? null : l.soft;
      Home.main.post(() -> {
        if (v != visit) return;
        busy = false;
        if (!up) return;
        if (r == null) k.bad = key;
        else synchronized (Scene.class) {
            k.show(key, r, s);
            if (k == card() && key.equals(key(k))) bare.to = 0;
            Log.i("HilariOS",
                "card " + k.of.name + " " + o.look + (o.soft ? " blurred" : "") + " in "
                    + (SystemClock.uptimeMillis() - t) + " ms");
          }
        if (wanted && k == card() && key.equals(key(k))) take();
        next();
        pad.run();
      });
    });
  }

  // ---- a photo
  // -------------------------------------------------------------------------------------------------------
  /** The photo alone, to be moved with the finger. */
  private static Bitmap raw;
  private static BitmapShader rawS;
  private static int rawOf = -1;

  private static void raw() {
    if (raw != null && rawOf == photos) return;
    Context x = real;
    int v = visit, n = photos;
    work(() -> {
      Bitmap b = BitmapFactory.decodeFile(Wall.photo(x).getPath()),
             h = b == null ? null : b.copy(Bitmap.Config.HARDWARE, false);
      Home.main.post(() -> {
        if (h == null || v != visit || !up) return;
        raw = h;
        rawS = tex(h);
        rawOf = n;
      });
    });
  }

  private static void pick() {
    picking = true;
    ((Home) pad.getContext()).pick();
  }

  /** Back from Android's picker. u = the one picture this app may read, or null. */
  static void picked(Uri u) {
    picking = false;
    if (!up || u == null) return;
    Context x = real;
    int v = visit;
    for (int i = 0; i < cards.size(); i++)
      if (cards.get(i).of.photo) at.to = near = i;
    loading = SystemClock.uptimeMillis();
    sorry = 0;
    pad.run();
    work(() -> {
      try {
        Bitmap b = read(x, u);
        try (FileOutputStream o = new FileOutputStream(new File(x.getFilesDir(), "photo.new"))) {
          if (!b.compress(Bitmap.CompressFormat.JPEG, 95, o)) throw new IOException("not kept");
        }
        Home.main.post(() -> {
          if (!up || v != visit) return;
          loading = 0;
          photos++;
          Card c = card();
          if (c.of.photo) {
            c.place[0] = 1;
            c.place[1] = c.place[2] = .5f;
          }
          Buzz.play(Buzz.TAP);
          next();
          whole(true);
        });
      } catch (IOException | RuntimeException | OutOfMemoryError e) {
        Log.w("HilariOS", "photo", e);
        Home.main.post(() -> {
          if (!up || v != visit) return;
          loading = 0;
          sorry = SystemClock.uptimeMillis();
          Buzz.play(Buzz.NO);
          pad.run();
        });
      }
    });
  }

  /** Since when a photo is being read; since when it says that one could not be. */
  private static long loading, sorry;

  /**
   * The whole file first, then the picture. Many photos are not perfect to the last byte (edited, sent, saved by some
   * app), and every other app shows them all the same; ImageDecoder refuses them unless told otherwise. What it cannot
   * read at all, the older way sometimes can. The log says what kind of file it was and how much of it there is, never
   * its name.
   */
  private static Bitmap read(Context x, Uri u) throws IOException {
    byte[] all;
    try (ParcelFileDescriptor d = x.getContentResolver().openFileDescriptor(u, "r");
        InputStream i = new FileInputStream(d.getFileDescriptor())) {
      all = i.readAllBytes();
    } catch (IOException | RuntimeException e) {
      try (InputStream i = x.getContentResolver().openInputStream(u)) {
        if (i == null) throw new IOException("nothing there");
        all = i.readAllBytes();
      }
    }
    String[] what = {"", "whole"};
    Bitmap b = null;
    try {
      b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(all)), (d, i, s) -> {
        what[0] = i.getMimeType() + " " + i.getSize();
        d.setOnPartialImageListener(e -> {
          what[1] = e.getError() == ImageDecoder.DecodeException.SOURCE_INCOMPLETE ? "incomplete" : "damaged";
          return true;
        });
        d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        d.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
        int w = i.getSize().getWidth(), h = i.getSize().getHeight();
        float k = Math.max(W * 1.6f / w, H * 1.6f / h);
        if (k < 1) d.setTargetSize(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)));
      });
    } catch (IOException | RuntimeException e) {
      what[1] = "refused: " + e.getClass().getSimpleName();
      BitmapFactory.Options o = new BitmapFactory.Options();
      o.inJustDecodeBounds = true;
      BitmapFactory.decodeByteArray(all, 0, all.length, o);
      if (o.outWidth > 0) {
        o.inJustDecodeBounds = false;
        o.inSampleSize = Math.max(1, (int) Math.min(o.outWidth / (W * 1.6f), o.outHeight / (H * 1.6f)));
        b = BitmapFactory.decodeByteArray(all, 0, all.length, o);
      }
    }
    Log.i("HilariOS",
        "photo: " + all.length / 1024 + " kB, " + what[0] + ", " + what[1] + (b == null ? ", not readable" : ""));
    if (b == null) throw new IOException("not a picture");
    return b;
  }

  /** Shows the card as large as the screen, or as a card again. */
  private static void whole(boolean on) {
    big.tune(.40f, 1);
    big.to = on ? 1 : 0;
    foot.to = on ? 0 : 1;
    if (on && card().of.photo) raw();
    pad.run();
  }

  // ---- touch
  // ---------------------------------------------------------------------------------------------------------
  private static final int NO = 0, CROSS = 1, TICK = 2, BLUR = 3, PICK = 4, LOOK = 10;
  private static int pressed;
  private static float x0, y0, a0, gap, mx, my;
  private static boolean moved, dragging, edge;
  private static int from;
  private static VelocityTracker vt;

  private static void box(int n, RectF o) {
    boolean two = card().of.photo;
    float m = W / 2f;
    if (n == CROSS) o.set(Scene.X0, 30, Scene.X0 + 100, 130);
    else if (n == TICK) o.set(W - Scene.X0 - 100, 30, W - Scene.X0, 130);
    else if (n == PICK) o.set(m - 330, FOOT, m + 70, FOOT + FH);
    else if (two) o.set(m + 100, FOOT, m + 330, FOOT + FH);
    else o.set(m - 115, FOOT, m + 115, FOOT + FH);
  }

  private static float apart(Card c) { return Math.min(108, 960f / c.dots.length); }

  private static float dot(Card c, int i) { return W / 2f + (i - (c.dots.length - 1) / 2f) * apart(c); }

  private static int hit(float x, float y) {
    RectF r = new RectF();
    box(CROSS, r);
    if (x < r.right + 60 && y < r.bottom + 30) return CROSS;
    box(TICK, r);
    if (x > r.left - 60 && y < r.bottom + 30) return TICK;
    if (foot.to == 0) return NO;
    Card c = card();
    box(BLUR, r);
    r.inset(-14, -20);
    if (r.contains(x, y)) return BLUR;
    if (c.of.photo) {
      box(PICK, r);
      r.inset(-14, -20);
      if (r.contains(x, y)) return PICK;
    }
    if (c.dots.length > 1 && Math.abs(y - DOTS) < 58)
      for (int i = 0; i < c.dots.length; i++)
        if (Math.abs(x - dot(c, i)) < apart(c) / 2) return LOOK + i;
    return NO;
  }

  /**
   * One swipe is one card, however hard it was, as on an iPhone: nothing is ever skipped. It starts as fast as the
   * finger was, but never so fast that it would run past the card and come back. In cards a second:
   */
  private static final float FLICK = .35f;

  static void touch(MotionEvent e) {
    if (!seen || state != OPEN) return;
    float x = e.getX(), y = e.getY();
    boolean free = big.to == 1 && card().of.photo && raw != null && rawOf == photos;
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        wanted = false;
        pressed = hit(x, y);
        moved = dragging = false;
        x0 = mx = x;
        y0 = my = y;
        a0 = at.x;
        from = Math.round(at.to);
        edge = false;
        if (vt != null) vt.recycle();
        vt = VelocityTracker.obtain();
        vt.addMovement(e);
        if (pressed == NO && Math.abs(at.v) > .4f && big.to == 0) {
          dragging = moved = true;
          at.set(at.x);
        }
        break;
      case MotionEvent.ACTION_POINTER_DOWN:
        pressed = NO;
        moved = true;
        if (free && e.getPointerCount() == 2) grip(e, -1);
        break;
      case MotionEvent.ACTION_MOVE:
        if (vt != null) vt.addMovement(e);
        if (!moved && Math.hypot(x - x0, y - y0) > 24) {
          moved = true;
          if (pressed == NO && big.to == 0 && Math.abs(x - x0) > Math.abs(y - y0)) {
            dragging = true;
            x0 = x;
            a0 = at.x;
          }
          if (free) {
            bare.to = 1;
          }
          pressed = NO;
        }
        if (free && moved) {
          float g = gap, u = mx, w = my;
          grip(e, -1);
          if (e.getPointerCount() > 1 && g > 40 && gap > 40) shift(u, w, mx - u, my - w, gap / g);
          else if (e.getPointerCount() == 1) shift(u, w, mx - u, my - w, 1);
          bare.to = 1;
        } else if (dragging) {
          float p = a0 - (x - x0) / STEP, m = cards.size() - 1;
          boolean out = p < 0 || p > m;
          if (out && !edge) Buzz.play(Buzz.TICK);
          edge = out;
          at.x = p < 0 ? -band(-p) : p > m ? m + band(p - m) : p;
          at.to = at.x;
          at.v = 0;
        }
        break;
      case MotionEvent.ACTION_POINTER_UP:
        if (free) grip(e, e.getActionIndex());
        break;
      case MotionEvent.ACTION_CANCEL:
      case MotionEvent.ACTION_UP:
        boolean tap = e.getActionMasked() == MotionEvent.ACTION_UP && !moved;
        if (dragging) {
          vt.addMovement(e);
          vt.computeCurrentVelocity(1000, 9000);
          float v = tap ? 0 : -vt.getXVelocity() / STEP;
          int to = tap              ? from
              : Math.abs(v) > FLICK ? from + (v > 0 ? 1 : -1)
                                    : Math.max(from - 1, Math.min(from + 1, Math.round(at.x)));
          at.to = Math.max(0, Math.min(cards.size() - 1, to));
          float lim = at.w * Math.abs(at.to - at.x) * .9f;
          at.v = Math.max(-lim, Math.min(lim, v));
        } else if (free && moved) next();
        else if (tap) tapped(pressed, x, y);
        pressed = NO;
        dragging = false;
        break;
    }
    pad.run();
  }

  /** Past the end it follows more slowly. */
  private static float band(float d) { return (1 - 1 / (d * .55f + 1)) * .8f; }

  /** Where the fingers are: their middle and how far they are apart. without = one that is just leaving. */
  private static void grip(MotionEvent e, int without) {
    float x = 0, y = 0;
    int n = 0;
    for (int i = 0; i < e.getPointerCount(); i++)
      if (i != without) {
        x += e.getX(i);
        y += e.getY(i);
        n++;
      }
    mx = x / n;
    my = y / n;
    gap = n < 2 ? 0 : (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
  }

  /** Moves the photo along with the fingers; what is between them stays there when it gets bigger. */
  private static void shift(float x, float y, float dx, float dy, float z) {
    float[] p = card().place;
    int w = raw.getWidth(), h = raw.getHeight();
    float k = Math.max(W / (float) w, H / (float) h), was = p[0];
    p[0] = Math.max(1, Math.min(4, was * z));
    float q = p[0] / was;
    boolean end = p[0] != was * z;
    p[1] += ((x - W / 2f) * (q - 1) - dx) / (w * k * p[0]);
    p[2] += ((y - H / 2f) * (q - 1) - dy) / (h * k * p[0]);
    float u = p[1], t = p[2];
    Paper.hold(p, w, h);
    end |= Math.abs(p[1] - u) > .0005f && Math.abs(dx) > Math.abs(dy)
        || Math.abs(p[2] - t) > .0005f && Math.abs(dy) > Math.abs(dx);
    if (end && !edge) Buzz.play(Buzz.TICK);
    edge = end;
  }

  /** A tap the corner of the control centre has caught. */
  static void corner(float x, float y) {
    if (seen && state == OPEN) {
      tapped(hit(x, y), x, y);
      pad.run();
    }
  }

  private static void tapped(int n, float x, float y) {
    Card c = card();
    if (n == CROSS) {
      Buzz.play(Buzz.TAP);
      close();
    } else if (n == TICK) {
      if (empty(c)) {
        Buzz.play(Buzz.NO);
        return;
      }
      Buzz.play(Buzz.TAP);
      take();
    } else if (n == BLUR) {
      Buzz.play(Buzz.TAP);
      soft = !soft;
      next();
    } else if (n == PICK) {
      Buzz.play(Buzz.TAP);
      pick();
    } else if (n >= LOOK) {
      if (c.look != n - LOOK) {
        Buzz.play(Buzz.TICK);
        c.look = n - LOOK;
        next();
      }
    } else if (big.to == 1) whole(false);
    else if (y > T && y < T + CH) {
      if (x < L - 10 || x > L + CW + 10) at.to = Math.max(0, Math.min(cards.size() - 1, near + (x < L ? -1 : 1)));
      else if (empty(c)) {
        Buzz.play(Buzz.TAP);
        pick();
      } else {
        Buzz.play(Buzz.TAP);
        whole(true);
      }
    }
  }

  // ---- motion and drawing
  // --------------------------------------------------------------------------------------------
  static boolean step(float dt) {
    if (!seen) return up;
    boolean busy = loading != 0;
    if (sorry != 0) {
      if (SystemClock.uptimeMillis() - sorry > 3200) sorry = 0;
      busy = true;
    }
    if (!dragging) {
      at.step(dt);
      busy |= !at.rest(.0008f);
    }
    for (Spring s : new Spring[] {big, foot, top, bare}) {
      s.step(dt);
      busy |= !s.rest(.001f);
    }
    for (Card c : cards)
      if (c.fade.x != c.fade.to) {
        c.fade.step(dt);
        if (c.fade.rest(.004f)) {
          c.was = null;
          c.wasS = c.before = null;
        } else busy = true;
      }
    if (state == OPEN) {
      int n = Math.max(0, Math.min(cards.size() - 1, Math.round(at.x)));
      if (n != near) {
        near = n;
        Buzz.play(Buzz.TAP);
        Log.i("HilariOS", "card in view: " + n + " " + cards.get(n).of.name);
      }
      if (!busy) next();
    } else if (!busy || loading != 0 && at.x == at.to && big.x == big.to) {
      if (state == BACK) Home.main.post(Gallery::end);
      else if (ready != null) apply(visit);
    }
    return busy;
  }

  private static final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG),
                             bp = new Paint(Paint.FILTER_BITMAP_FLAG);
  private static final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
  private static final Matrix m = new Matrix();
  private static final RectF r = new RectF();
  private static final int WARM = 0xFFFFF7EC, BLUE = 0xFF0A84FF;
  private static final ColorFilter DIM = new LightingColorFilter(0xFF8A8A8A, 0);

  static void draw(Canvas c) {
    float b = big.x, q = Scene.cl(b);
    bp.setColorFilter(DIM);
    int i0 = Math.max(0, Math.min(cards.size() - 1, (int) Math.floor(at.x)));
    c.drawColor(0xFF0A0B10);
    if (q < .999f) {
      behind(c, cards.get(i0), 1);
      if (i0 + 1 < cards.size()) behind(c, cards.get(i0 + 1), Scene.cl(at.x - i0));
    }
    float s = Scene.mix(1, 1 / K, b), cy = Scene.mix(T + CH / 2, H / 2f, b);
    c.save();
    c.translate(W / 2f, cy);
    c.scale(s, s);
    for (int i = 0; i < cards.size(); i++) {
      float d = i - at.x;
      if (Math.abs(d) < 1.5f) one(c, cards.get(i), d, q);
    }
    c.restore();
    float a = Scene.cl(foot.x) * Scene.cl(1 - q * 5), e = Scene.cl(top.x);
    if (a > .01f)
      for (int i = 0; i < cards.size(); i++) {
        float d = Math.abs(i - at.x), f = a * Scene.cl(1 - 2 * d);
        if (f > .01f) under(c, cards.get(i), f);
      }
    if (a > .01f) {
      box(BLUR, r);
      capsule(c, r, "Blur", soft, pressed == BLUR, a);
      if (card().of.photo) {
        box(PICK, r);
        capsule(c, r, "Choose Photo", false, pressed == PICK, a * Scene.cl(1 - 2 * Math.abs(near - at.x)));
      }
    }
    if (e > .01f) {
      box(CROSS, r);
      round(c, r, false, pressed == CROSS, e);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(6);
      p.setStrokeCap(Paint.Cap.ROUND);
      p.setStrokeJoin(Paint.Join.ROUND);
      p.setColor(WARM);
      p.setAlpha(Math.round(255 * e));
      float x = r.centerX(), y = r.centerY();
      c.drawLine(x - 15, y - 15, x + 15, y + 15, p);
      c.drawLine(x + 15, y - 15, x - 15, y + 15, p);
      float on = empty(card()) ? .4f : 1;
      box(TICK, r);
      round(c, r, true, pressed == TICK, e * on);
      p.setStyle(Paint.Style.STROKE);
      p.setColor(0xFFFFFFFF);
      p.setAlpha(Math.round(255 * e * on));
      x = r.centerX();
      y = r.centerY();
      c.drawLine(x - 19, y + 1, x - 6, y + 14, p);
      c.drawLine(x - 6, y + 14, x + 19, y - 14, p);
      p.setStyle(Paint.Style.FILL);
      if (card().of.photo && !empty(card()))
        say(c, "Move and Scale", W / 2f, 166, 34, Scene.med, e * q * (1 - Scene.cl(bare.x) * .5f));
    }
  }

  private static void behind(Canvas c, Card k, float a) {
    if (a < .004f) return;
    float f = Scene.cl(k.fade.x);
    if (k.before != null && f < 1) {
      bp.setShader(k.before);
      bp.setAlpha(Math.round(255 * a));
      c.drawRect(0, 0, W, H, bp);
      a *= f;
    }
    if (k.back != null) {
      bp.setShader(k.back);
      bp.setAlpha(Math.round(255 * a));
      c.drawRect(0, 0, W, H, bp);
    }
  }

  /** One card, around the middle of the screen. d = how many places away. */
  private static void one(Canvas c, Card k, float d, float q) {
    float x = d * STEP, rad = 88 * (1 - q * q * q), f = Scene.cl(k.fade.x);
    r.set(x - CW / 2, -CH / 2, x + CW / 2, CH / 2);
    p.setStyle(Paint.Style.FILL);
    if (k.now == null) {
      p.setColor(0x1FFFFFFF);
      c.drawRoundRect(r, rad, rad, p);
      if (empty(k) && loading == 0) plus(c, x);
      if (k.of.photo) turning(c, x);
      return;
    }
    if (k.wasS != null && f < 1) {
      face(c, k.wasS, k.was, rad, 1);
      face(c, k.nowS, k.now, rad, f);
    } else face(c, k.nowS, k.now, rad, 1);
    if (k.of.photo && bare.x > .004f && rawS != null && k == card()) {
      Paper.lay(m, raw.getWidth(), raw.getHeight(), k.place);
      m.postTranslate(-W / 2f, -H / 2f);
      m.postScale(K, K);
      m.postTranslate(x, 0);
      rawS.setLocalMatrix(m);
      p.setShader(rawS);
      p.setAlpha(Math.round(255 * Scene.cl(bare.x)));
      c.drawRoundRect(r, rad, rad, p);
      p.setShader(null);
    }
    if (k.of.photo) turning(c, x);
    if (q < .98f) {
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(1.6f);
      p.setColor(0xFFFFFFFF);
      p.setAlpha(Math.round(46 * (1 - q)));
      c.drawRoundRect(r, rad, rad, p);
      p.setStyle(Paint.Style.FILL);
    }
  }

  private static void face(Canvas c, BitmapShader s, Bitmap b, float rad, float a) {
    m.setScale(CW / b.getWidth(), CH / b.getHeight());
    m.postTranslate(r.left, r.top);
    s.setLocalMatrix(m);
    p.setShader(s);
    p.setColor(0xFFFFFFFF);
    p.setAlpha(Math.round(255 * a));
    if (rad < 1) c.drawRect(r, p);
    else c.drawRoundRect(r, rad, rad, p);
    p.setShader(null);
  }

  /** Reading a large photo takes a moment. Shown only if it does. */
  private static void turning(Canvas c, float x) {
    if (loading == 0) return;
    long t = SystemClock.uptimeMillis() - loading;
    float a = Scene.cl((t - 220) / 180f);
    if (a <= 0) return;
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(7);
    p.setStrokeCap(Paint.Cap.ROUND);
    p.setColor(WARM);
    int n = (int) (t / 100 % 8);
    for (int i = 0; i < 8; i++) {
      p.setAlpha(Math.round(255 * a * (1 - ((n - i + 8) % 8) * .105f)));
      double w = i * Math.PI / 4;
      float u = (float) Math.sin(w), v = (float) -Math.cos(w);
      c.drawLine(x + u * 19, v * 19, x + u * 36, v * 36, p);
    }
    p.setStyle(Paint.Style.FILL);
  }

  private static void plus(Canvas c, float x) {
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(9);
    p.setStrokeCap(Paint.Cap.ROUND);
    p.setColor(WARM);
    c.drawLine(x - 42, -30, x + 42, -30, p);
    c.drawLine(x, -72, x, 12, p);
    p.setStyle(Paint.Style.FILL);
    say(c, "Choose a Photo", x, 96, 42, Scene.med, 1);
  }

  private static void under(Canvas c, Card k, float a) {
    if (k.of.photo && sorry != 0) {
      float t = SystemClock.uptimeMillis() - sorry;
      say(c, "This photo can\u2019t be read. Try another one.", W / 2f, DOTS + 12, 38, Scene.med,
          a * Scene.cl(t / 160) * Scene.cl((3200 - t) / 300));
    }
    say(c, k.of.name, W / 2f, NAME, 46, Scene.semi, a);
    if (k.dots.length < 2) return;
    for (int i = 0; i < k.dots.length; i++) {
      float x = dot(k, i), s = Math.min(34, apart(k) * .36f);
      if (i == k.look) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5);
        p.setColor(0xFFFFFFFF);
        p.setAlpha(Math.round(255 * a));
        c.drawCircle(x, DOTS, s + 9, p);
        p.setStyle(Paint.Style.FILL);
      }
      c.save();
      c.translate(x, DOTS);
      c.scale(s, s);
      p.setShader(k.dots[i]);
      p.setColor(0xFFFFFFFF);
      p.setAlpha(Math.round(255 * a));
      c.drawCircle(0, 0, 1, p);
      c.restore();
      p.setShader(null);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(1.6f);
      p.setColor(0xFFFFFFFF);
      p.setAlpha(Math.round(70 * a));
      c.drawCircle(x, DOTS, s, p);
      p.setStyle(Paint.Style.FILL);
    }
  }

  /** Glass, or blue for the one that takes it, as on iOS 26. */
  private static void round(Canvas c, RectF r, boolean blue, boolean down, float a) {
    if (blue) {
      p.setStyle(Paint.Style.FILL);
      p.setColor(BLUE);
      p.setAlpha(Math.round(255 * a));
      c.drawOval(r, p);
    } else Glass.panel(c, r, r.height() / 2, Glass.REGULAR, a, 1);
    if (down) light(c, r, a);
  }

  private static void light(Canvas c, RectF r, float a) {
    p.setStyle(Paint.Style.FILL);
    p.setColor(0xFFFFFFFF);
    p.setAlpha(Math.round(46 * a));
    c.drawRoundRect(r, r.height() / 2, r.height() / 2, p);
  }

  private static void capsule(Canvas c, RectF r, String s, boolean on, boolean down, float a) {
    if (a < .01f) return;
    if (on) {
      p.setStyle(Paint.Style.FILL);
      p.setColor(0xFFF7F5F2);
      p.setAlpha(Math.round(255 * a));
      c.drawRoundRect(r, r.height() / 2, r.height() / 2, p);
    } else Glass.panel(c, r, r.height() / 2, Glass.REGULAR, a, 1);
    if (down) light(c, r, a);
    tp.setShadowLayer(0, 0, 0, 0);
    write(c, s, r.centerX(), r.centerY() + 15, 42, Scene.semi, on ? 0xFF17181C : WARM, a);
  }

  private static void say(Canvas c, String s, float x, float y, float size, Typeface f, float a) {
    if (a < .01f) return;
    tp.setShadowLayer(9, 0, 2, 0x66000000);
    write(c, s, x, y, size, f, WARM, a);
  }

  private static void write(Canvas c, String s, float x, float y, float size, Typeface f, int col, float a) {
    tp.setTypeface(f);
    tp.setTextSize(size);
    tp.setTextAlign(Paint.Align.CENTER);
    tp.setColor(col);
    tp.setAlpha(Math.round(255 * a));
    c.drawText(s, x, y, tp);
  }

  private Gallery() {}
}

package io.github.mehdii000.hilarios;

import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.util.Log;
import android.view.*;
import java.io.*;
import java.util.List;

/**
 * The volume beside the keys, as on an iPhone. The first press brings a large piece of glass out of the edge, right
 * next to the finger that pressed; whoever goes on pressing already knows what it is, so it gets out of the way and is
 * only a thin line; touched, it grows under the finger and follows it. At both ends it gives way and springs back. What
 * plays (loudspeaker, headphones, a car, a call) is its symbol, and when that changes the bar goes over to the new
 * device's own volume in one movement. Sizes: what SpringBoard itself uses, 47 x 148 points, 7 x 134 and 58 x 170,
 * sideways 209 x 32, 238 x 5 and 260 x 37. A point is 2.75 pixels here. It has a window only while it is there. How
 * loud it is, only Sound.java knows. Everything here belongs to the motion thread. It is drawn upright, whichever way
 * the phone is held: x = 0 is the edge of the screen and goes on towards the outside, y = 0 is the middle of the keys.
 * turn takes that to the window; sideways it lies along the top, louder is to the right.
 */
final class Volume implements Choreographer.FrameCallback {
  private static final int LARGE = 0, SLIM = 1, HELD = 2;
  private static final float PT = 2.75f, GAP = 10 * PT;
  private static final float[][] UP = {{47, 148}, {7, 134}, {58, 170}}, SIDE = {{32, 209}, {5, 238}, {37, 260}};

  /** The window: how far it reaches in from the edge, and along it. There has to be room for the stretching. */
  private static final int DEEP = 260, LONG = 760, FLAT = 190, BROAD = 980;
  private static final int WHITE = 0xFFFFFFFF;

  /** the filled part, as on the sliders of the control centre */
  private static final int LIT = 0xF7FFFDFA;

  /**
   * the empty one while there is no picture of what lies behind: it does to black and white what the glass does (34
   * and 160), so nothing flashes when the picture comes
   */
  private static final int DUSK = 0x81434346;

  /** the symbol on the filled part, if there is none */
  private static final int INK = 0xFF6A6A70;

  private static final int STAY = 1500, AFTER = 1400, FIRST = 380, NEXT = 85;
  private final Gestures g;
  private Pane pane;
  private boolean running, wide;
  private long last;
  private int state, sign, old, way, W, H, key, left, top, rot;
  private volatile int run;

  /**
   * in = 0 behind the edge, 1 in its place; deep, along = its size; level; over = how far it is stretched, up or down;
   * swap = from the old symbol to the new one; pic = the picture behind it has come, fresh = and a newer one takes its
   * place; out = pushed away by a finger
   */
  private final Spring in = new Spring(.38f, .76f), deep = new Spring(.32f, .82f), along = new Spring(.32f, .82f),
                       level = new Spring(.22f, 1), over = new Spring(.34f, .46f), swap = new Spring(.20f, 1),
                       pic = new Spring(.18f, 1), out = new Spring(.26f, 1), glow = new Spring(.24f, .8f),
                       fresh = new Spring(.34f, 1);
  private final Spring[] all = {in, deep, along, level, over, swap, pic, out, glow, fresh};
  private final RuntimeShader glass = new RuntimeShader(Control.SRC);
  private final Paint gp = new Paint(), lp = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Matrix turn = new Matrix(), back = new Matrix(), mx = new Matrix();
  private final BitmapShader nothing = new BitmapShader(
      Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
  private int ink = INK, inkOld = INK;
  /** it may come out: its picture is there, or takes too long; and it is far enough out to be touched */
  private boolean ready, seen;
  private final Runnable must = () -> {
    ready = true;
    go();
  };
  private final RadialGradient spot = new RadialGradient(
      0, 0, 1, new int[] {0xFFFFFFFF, 0x80FFFFFF, 0}, new float[] {0, .35f, 1}, Shader.TileMode.CLAMP);
  {
    gp.setShader(glass);
    glass.setInputShader("bg", nothing);
    lp.setShader(spot);
    lp.setBlendMode(BlendMode.PLUS);
  }
  private final RectF r = new RectF(), full = new RectF(), whole = new RectF();
  private final float[] at = new float[2];

  /** the finger, upright */
  private final float[] spots = new float[2];

  private final Runnable heard = this::heard, leave = this::leave, more = this::more;

  Volume(Gestures g) { this.g = g; }

  // ---- the keys
  // --------------------------------------------------------------------------------------------------------
  private int held, hold;
  private long since;
  private boolean slider;
  /** presses Android has not answered yet */
  private int waiting;

  /** A key goes down. Held, it goes on by itself, faster than a finger could press. */
  void down(int dir) {
    held = dir;
    hold++;
    since = SystemClock.uptimeMillis();
    slider = g.control.loud() >= 0;
    g.ui.removeCallbacks(more);
    g.ui.postDelayed(more, FIRST);
    press(dir, false);
  }

  void up(int dir) {
    if (held == dir) {
      held = 0;
      g.ui.removeCallbacks(more);
    }
  }

  /**
   * The end of a press can get lost, so nobody goes on for longer than it takes from one end to the other; nor when
   * the slider it was meant for has gone.
   */
  private void more() {
    if (held == 0 || SystemClock.uptimeMillis() - since > 4000 || g.control.loud() >= 0 != slider) return;
    g.ui.postDelayed(more, NEXT);
    if (waiting == 0) press(held, true);
  }

  private void press(int dir, boolean again) {
    int there = g.control.loud();
    if (there < 0) {
      if (pane != null && turned() != rot) shut();
      if (pane == null) open();
    } // the window needs its time too, so it comes at once and stays empty until somebody knows how loud it is. Without
      // a window it still gets louder
    int id = run, h = hold, visit = g.control.visit();
    waiting++;
    g.sound.press(there, dir, again, new Sound.Pressed() {
      public void first(int k, Sound.State s, float to) {
        if (there >= 0 || pane == null || id != run) return;
        if (state < 0) {
          g.sound.take(s);
          way = g.sound.way;
          level.set(s.level(k));
          say(k);
        }
        if (mode == NONE) {
          state(state < 0 ? LARGE : SLIM);
          level.tune(.22f, 1);
          level.to = to;
          due = -1;
        }
        show(k, to);
        stay(STAY);
        go();
      }
      public void done(int k, boolean moved) {
        waiting--;
        if (!moved && held == dir && h == hold) up(dir);
        if (k < 0) return;
        Sound.State s = g.sound.at;
        boolean end = s.now[k] == s.most[k] || s.now[k] <= s.low[k];
        if (there >= 0) {
          if (visit == g.control.visit() && k == g.control.kind()) g.control.keyed(dir, moved, end);
          return;
        }
        if (moved && end) g.tap(Buzz.TICK);
        if (pane == null || id != run) return;
        if (mode == NONE && due < 0) level.to = s.level(k); /* as it really is, not as it was going to be */
        if (!moved && mode == NONE) over.v = dir * 2.1f;
        go();
      }
    });
  }

  // ---- coming and going
  // ------------------------------------------------------------------------------------------------
  /**
   * How far down the middle between the two keys is, on the upright sheet: the file "keys" (in pixels of the screen),
   * else what was measured on these phones, else where most have them.
   */
  private static int keys(Context c, int h) {
    File f = new File(c.getExternalFilesDir(null), "keys");
    if (f.exists()) try (BufferedReader r = new BufferedReader(new FileReader(f))) {
        return Size.up(Integer.parseInt(r.readLine().trim()));
      } catch (IOException | RuntimeException e) {
      }
    return switch (Build.DEVICE) {
      case "sapphire", "sapphiren" -> 720;
      case "sweet", "sweetin" -> 720;
      default -> Math.round(h * .3f);
    };
  }

  private int turned() {
    Display d = g.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
    return d == null ? 0 : d.getRotation();
  }

  private void open() {
    Rect b = g.getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();
    W = Size.up(b.width());
    H = Size.up(b.height());
    wide = W > H;
    key = keys(g, Math.max(W, H));
    int w = wide ? BROAD : DEEP, h = wide ? FLAT : LONG;
    rot = turned();
    if (wide) {
      int mid = rot == Surface.ROTATION_270 ? W - key : key;
      left = Math.max(0, Math.min(W - w, mid - w / 2));
      top = 0;
      turn.setValues(new float[] {0, -1, w / 2f, -1, 0, 0, 0, 0, 1});
    } else {
      left = W - w;
      top = Math.max(0, Math.min(H - h, key - h / 2));
      turn.setTranslate(w, h / 2f);
    }
    turn.invert(back);
    for (Spring s : all)
      s.set(0);
    swap.set(1);
    fresh.set(1);
    ready = false;
    g.ui.postDelayed(must, 130);
    mode = NONE;
    state = -1;
    run++;
    ink = inkOld = INK;
    sign = old = -1;
    due = -1;
    seen = false;
    part.set(Math.max(0, left - 80), Math.max(0, top - 80), Math.min(W, left + w + 80), Math.min(H, top + h + 80));
    now = before = null;
    float[] z = size(LARGE);
    deep.set(z[0] * .7f);
    along.set(z[1] * .9f);
    behind(); // the picture of what is there has to be asked for before there is anything of ours in it
    Pane p = new Pane();
    WindowManager.LayoutParams l = Gestures.params(w, h, Gravity.TOP | Gravity.LEFT);
    l.x = Size.px(left);
    l.y = Size.px(top);
    l.setTitle("GlassVolume");
    l.preferredRefreshRate = 120;
    try {
      g.getSystemService(WindowManager.class).addView(p, l);
    } catch (RuntimeException e) {
      Log.w("HilariOS", "no volume bar", e);
      run++;
      g.ui.removeCallbacks(must);
      return;
    }
    pane = p;
    g.sound.watch(heard);
    stay(STAY);
    if (now == null) again(AGAIN);
  }

  private float[] size(int s) {
    float[] z = (wide ? SIDE : UP)[s];
    return new float[] {z[0] * PT, z[1] * PT};
  }

  private void state(int s) {
    in.tune(.38f, .76f);
    boolean back = in.to == 0;
    in.to = 1;
    out.to = 0;
    if (back) {
      if (pane != null) pane.reach();
      if (state >= 0) again(AGAIN);
    }
    if (s == state) return;
    boolean first = state < 0;
    state = s;
    float[] z = size(s);
    float t = s == HELD ? .30f : .34f, d = s == SLIM ? .92f : .72f;
    deep.tune(t, first ? .8f : d);
    along.tune(t, first ? .8f : d);
    deep.to = z[0];
    along.to = z[1];
    glow.to = s == HELD ? 1 : 0;
    if (pane != null) pane.reach();
  }

  private void stay(int ms) {
    g.ui.removeCallbacks(leave);
    if (mode == NONE) g.ui.postDelayed(leave, ms);
  }

  /**
   * The Control Centre has a slider of its own: nothing that is still on its way brings the bar back, and a finger
   * that is on it lets go.
   */
  void aside() {
    if (pane == null) return;
    run++;
    leave();
  }

  /** Back into the edge. */
  void leave() {
    if (pane == null) return;
    if (state < 0) {
      shut();
      return;
    }
    g.ui.removeCallbacks(leave);
    g.ui.removeCallbacks(look);
    mode = NONE;
    in.tune(.30f, 1);
    in.to = 0;
    over.to = 0;
    pane.reach();
    go();
  }

  /** The screen goes off: whoever holds a key does not mean us any more. */
  void drop() {
    held = 0;
    g.ui.removeCallbacks(more);
    shut();
  }

  /** At once, without a movement. A key that is held goes on. */
  private void shut() {
    for (Runnable x : new Runnable[] {leave, must, look})
      g.ui.removeCallbacks(x);
    Pane p = pane;
    if (p == null) return;
    if (there()) shown = SystemClock.uptimeMillis();
    pane = null;
    run++;
    now = before = null;
    had = null;
    beside = null;
    blend.setInputShader("a", nothing);
    blend.setInputShader("b", nothing);
    g.sound.deaf(heard);
    glass.setInputShader("bg", nothing);
    Choreographer.getInstance().removeFrameCallback(this);
    running = false;
    try {
      g.getSystemService(WindowManager.class).removeViewImmediate(p);
    } catch (RuntimeException e) {
    }
  }

  /** Something else is loud now, or has another height: another device, a call, another app. */
  private void heard() {
    if (pane == null || state < 0) return;
    Sound s = g.sound;
    boolean other = way != s.way;
    way = s.way;
    if (mode == SLIDE && !other) return;
    int k = s.at.usual;
    float v = s.at.level(k);
    if (!other) {
      level.tune(.22f, 1);
      if (due < 0) level.to = v;
      else due = v;
      if (mode == PRESS) {
        base = v;
        from = along(lx, ly);
      }
    }
    show(k, v);
    if (other) say(k);
    if (other && in.to > 0) {
      if (mode == SLIDE || mode == PRESS) {
        base = v;
        from = along(lx, ly);
        level.tune(.40f, 1);
        level.to = v;
      } else {
        state(LARGE); /* so that one can see what it is now */
        due = v;
        stay(STAY);
      }
    }
    go();
  }

  /** For tests/volume.sh: which kind, which sort of device, which step. */
  private void say(int k) {
    Sound.State s = g.sound.at;
    Log.i("HilariOS", "volume bar " + k + " on " + s.type + ": " + s.now[k] + " of " + s.most[k]);
  }

  /**
   * The level of the new device, which waits until its symbol can be seen. Otherwise it would look as if somebody had
   * turned it down.
   */
  private float due = -1;

  private void show(int k, float v) {
    int n = g.sound.sign(k, v);
    if (n == sign) return;
    old = sign;
    sign = n;
    if (old < 0 || deep.x < size(LARGE)[0] * .6f) {
      old = -1;
      swap.set(1);
      return;
    }
    swap.set(0);
    swap.to = 1;
  }

  private void go() {
    if (pane == null) return;
    pane.invalidate();
    if (!running) {
      running = true;
      last = 0;
      Choreographer.getInstance().postFrameCallback(this);
    }
  }

  @Override
  public void doFrame(long ns) {
    if (pane == null) {
      running = false;
      return;
    }
    float dt = last == 0 ? .008f : Math.min(.034f, (ns - last) / 1e9f);
    last = ns;
    boolean go = false;
    for (Spring s : all) {
      if (s == in && !ready) continue;
      s.step(dt);
      go |= !s.rest(s == deep || s == along || s == out ? .05f : .0008f);
    }
    boolean can = in.x > .85f;
    if (can != seen) {
      seen = can;
      pane.reach();
    }
    if (due >= 0 && (deep.x > size(LARGE)[0] * .8f && swap.x > .8f || in.to == 0)) {
      level.tune(.40f, 1);
      level.to = due;
      due = -1;
      go = true;
    }
    if (in.to == 0 && in.x < .01f && state >= 0) {
      shut();
      return;
    }
    pane.invalidate();
    if (go) Choreographer.getInstance().postFrameCallback(this);
    else running = false;
  }

  // ---- what lies behind
  // ------------------------------------------------------------------------------------------------
  /**
   * One picture of what is there before the bar comes out, and while something moves behind it another one every now
   * and then: glass that shows what was there a moment ago looks like paint. Over the home screen the blurred pages
   * that are there anyway will do.
   */
  private static final int AGAIN = 420;
  private final Rect part = new Rect();
  private final RuntimeShader blend =
      new RuntimeShader("uniform shader a; uniform shader b; uniform float t; half4 main(float2 p) { return "
          + "mix(a.eval(p), b.eval(p), half(t)); }");
  private BitmapShader before, now;
  /** the pages it was made from, if it was over the home screen */
  private Soft had;
  /** what lay next to the bar the last time, and how often it was the same since */
  private int[] beside;
  private int same;
  private final Runnable look = this::behind;

  private void again(int ms) {
    g.ui.removeCallbacks(look);
    if (pane != null && (in.to > 0 || state < 0)) g.ui.postDelayed(look, ms);
  }

  private void behind() {
    int id = run;
    Soft home = null;
    if (Home.front && !g.shut && !wide) synchronized (Scene.class) {
        Soft s = Soft.now;
        if (s != null && (s.fits() || !g.stage.idle())) home = s;
      }
    if (home != null) {
      if (now == null || home != had) glass(id, null, null, home);
      else again(AGAIN);
      return;
    }
    g.behind((b, hole) -> {
      if (id != run) return;
      if (b != null) {
        glass(id, b, hole, null);
        return;
      }
      if (now == null) {
        g.ui.removeCallbacks(must);
        must.run();
      }
      again(AGAIN);
    }); // a locked app, the lock screen, or asked too soon
  }

  private void glass(int id, Bitmap shot, Rect hole, Soft home) {
    Rect of = new Rect(part);
    boolean first = now == null, side = wide;
    int[] last = beside;
    Library.work.execute(() -> {
      if (id != run) return;
      Bitmap b = null;
      int c = INK;
      int[] next = null;
      boolean calm = false;
      try {
        next = shot == null ? null : beside(shot, of, side);
        calm = !first && alike(last, next);
        if (!calm) {
          b = Soft.pane(shot, home, of, hole);
          if (b != null) c = tint(b);
        }
      } catch (RuntimeException e) {
        Log.w("HilariOS", "nothing behind the volume bar", e);
      }
      Bitmap got = b;
      int col = c;
      int[] mark = next;
      boolean quiet = calm;
      g.ui.post(() -> {
        if (id != run || pane == null) return;
        if (got == null) {
          again(AGAIN + (quiet ? 200 * ++same : 0));
          return;
        }
        beside = mark;
        BitmapShader x = new BitmapShader(got, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        x.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
        mx.setScale(of.width() / (float) got.getWidth(), of.height() / (float) got.getHeight());
        mx.postTranslate(of.left - left, of.top - top);
        mx.postConcat(back);
        x.setLocalMatrix(mx);
        inkOld = now == null ? col : Control.mix(inkOld, ink, fresh.x);
        ink = col;
        before = now == null ? x : now;
        now = x;
        fresh.set(before == now ? 1 : 0);
        fresh.to = 1;
        pic.to = 1;
        if (!ready || in.x < .02f) pic.set(1);
        ready = true;
        same = 0;
        had = home;
        g.ui.removeCallbacks(must);
        again(AGAIN);
        go();
      });
    });
  }

  /**
   * Under the bar a later picture only has what is mirrored there. So whether anything moves is seen next to it, and
   * as long as nothing does, the first and real picture stays and nothing is drawn.
   */
  private static int[] beside(Bitmap shot, Rect of, boolean wide) {
    Rect from =
        wide ? new Rect(of.left, 150, of.right, of.bottom) : new Rect(of.left, of.top, of.left + 110, of.bottom);
    int w = wide ? 28 : 6, h = wide ? 6 : 28;
    RenderNode n = new RenderNode("beside");
    n.setPosition(0, 0, w, h);
    n.beginRecording().drawBitmap(shot, Size.px(from), new Rect(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG));
    n.endRecording();
    Bitmap b = Glass.shoot(n, w, h, null);
    if (b == null) return null;
    int[] p = new int[w * h];
    b = b.copy(Bitmap.Config.ARGB_8888, false);
    if (b == null) return null;
    b.getPixels(p, 0, w, 0, 0, w, h);
    return p;
  }

  private static boolean alike(int[] a, int[] b) {
    if (a == null || b == null || a.length != b.length) return false;
    for (int i = 0; i < a.length; i++)
      if (Math.abs(Color.red(a[i]) - Color.red(b[i])) + Math.abs(Color.green(a[i]) - Color.green(b[i]))
              + Math.abs(Color.blue(a[i]) - Color.blue(b[i]))
          > 18)
        return false;
    return true;
  }

  /** The symbol on the white part has the colour of what is behind the glass, dark enough to be read. */
  private static int tint(Bitmap b) {
    Bitmap k = Bitmap.createScaledBitmap(b.copy(Bitmap.Config.ARGB_8888, false), 4, 4, true);
    float r = 0, g = 0, l = 0;
    for (int i = 0; i < 16; i++) {
      int c = k.getPixel(i % 4, i / 4);
      r += Color.red(c);
      g += Color.green(c);
      l += Color.blue(c);
    }
    float[] v = new float[3];
    Color.RGBToHSV(Math.round(r / 16), Math.round(g / 16), Math.round(l / 16), v);
    v[1] = Math.min(.55f, v[1]);
    v[2] = .44f;
    return Color.HSVToColor(v);
  }

  /**
   * Where the bar is, or could be, in a picture of the screen taken now; null if it is not there and has not been for
   * a while. It may grow or go while Android is still busy with the picture, so this is the largest it can be. Motion
   * thread.
   */
  private long shown;

  private boolean there() { return pane != null && state >= 0 && in.x > .01f; }

  Rect hole() {
    if (!there() && SystemClock.uptimeMillis() - shown > 120) return null;
    float[] z = size(HELD);
    float d = GAP + z[0] + 16, l = z[1] * .62f + 12;
    whole.set(-d, -l, 0, l);
    turn.mapRect(whole);
    whole.offset(left, top);
    Rect r = new Rect();
    whole.roundOut(r);
    return r.intersect(0, 0, W, H) ? Size.px(r) : null;
  }

  /** What is next to it, mirrored, in its place. */
  static void cover(Canvas c, Bitmap b, Rect hole) {
    Rect of;
    c.save();
    if (hole.top == 0) {
      of = new Rect(hole.left, hole.bottom, hole.right, 2 * hole.bottom);
      c.scale(1, -1, 0, hole.bottom);
    } else {
      of = new Rect(2 * hole.left - hole.right, hole.top, hole.left, hole.bottom);
      c.scale(-1, 1, hole.left, 0);
    }
    c.drawBitmap(b, of, of, null);
    c.restore();
  }

  /** The whole picture without the bar. None at all if that does not work out. */
  static Bitmap without(Bitmap b, Rect hole) {
    if (b == null || hole == null || hole.right > b.getWidth() + 1 || hole.bottom > b.getHeight() + 1) return b;
    RenderNode n = new RenderNode("without");
    n.setPosition(0, 0, b.getWidth(), b.getHeight());
    Canvas c = n.beginRecording();
    c.drawBitmap(b, 0, 0, null);
    cover(c, b, hole);
    n.endRecording();
    Bitmap o = Glass.shoot(n, b.getWidth(), b.getHeight(), b.getColorSpace());
    return o;
  }

  // ---- drawing
  // ---------------------------------------------------------------------------------------------------------
  private void draw(Canvas c) {
    if (state < 0) return;
    float o = over.x, d = deep.x * (1 - .40f * Math.min(1, Math.abs(o) * 2.4f)), l = along.x,
          x = -GAP + (1 - in.x) * (deep.x + GAP + 24) + out.x, v = Scene.cl(level.x);
    r.set(x - d, -l / 2, x, l / 2);
    r.offset((d - deep.x) / 2, 0);
    if (o > 0) r.top -= l * o;
    else r.bottom -= l * o;
    float edge = r.bottom - v * r.height(), a = Scene.cl(in.x * 3), see = pic.x, rad = r.width() / 2;
    full.set(r);
    full.inset(-2.1f, -2.1f); // the shader leaves two pixels all round for its dark line
    c.save();
    c.concat(turn);
    float thick = Scene.cl((r.width() - 20) / 90);
    Glass.shape(glass, full, rad + 2.1f, Glass.REGULAR, a, .07f + .09f * thick, a);
    if (wide) glass.setFloatUniform("sun", 1, 0, 0);
    glass.setFloatUniform("hair", .16f + .14f * thick); /* on a bright page the dark line would be a frame */
    glass.setFloatUniform("level", v <= 0 ? 1e6f : edge);
    if (now != null) {
      if (fresh.x > .995f || before == now) glass.setInputShader("bg", now);
      else {
        blend.setInputShader("a", before);
        blend.setInputShader("b", now);
        blend.setFloatUniform("t", Scene.cl(fresh.x));
        glass.setInputShader("bg", blend);
      }
    }
    glass.setFloatUniform("see", see);
    glass.setFloatUniform("at", 1, 0, 0);
    colour("fill", Control.mix(DUSK, Control.GLASS, see));
    colour("full", Control.mix(0xFFFFFDFA, LIT, see));
    c.drawRect(full.left - 14, full.top - 14, full.right + 14, full.bottom + 14, gp);
    float w = Scene.cl(glow.x);
    if (w > .01f) {
      mx.setScale(220, 220);
      mx.postTranslate(r.centerX(), Math.max(r.top, Math.min(r.bottom, spots[1])));
      spot.setLocalMatrix(mx);
      lp.setAlpha(Math.round(56 * w * a));
      if (v > 0) c.clipRect(r.left, r.top, r.right, edge);
      c.drawRoundRect(r.left + 3, r.top + 3, r.right - 3, r.bottom - 3, rad - 3, rad - 3, lp);
    }
    c.restore();
    float z = size(LARGE)[0], m = Scene.cl((r.width() - .64f * z) / (.28f * z)) * a;
    if (m < .01f) return;
    at[0] = r.centerX();
    at[1] = r.bottom - (wide ? r.width() * .72f : r.width() * .52f + 6);
    turn.mapPoints(at);
    full.set(r.left - 20, edge, r.right + 20, r.bottom + 20);
    turn.mapRect(full);
    float s = Math.max(.9f * z, Math.min(deep.x, r.width() * 1.2f)) * (wide ? .74f : .60f), q = Scene.cl(swap.x);
    if (q < 1 && old >= 0) mark(c, old, s * (1 - .25f * q), m * Scene.cl(1 - 2 * q));
    mark(c, sign, s * (.75f + .25f * q), m * (old < 0 ? 1 : Scene.cl(2 * q - 1 + (waves() ? 1 : 0))));
  }

  /** Only one wave more or less: that must not blink. */
  private boolean waves() {
    return old >= Signs.SOUND && old <= Signs.SOUND + 3 && sign >= Signs.SOUND && sign <= Signs.SOUND + 3;
  }

  private void mark(Canvas c, int n, float s, float a) {
    if (n < 0 || a < .01f) return;
    c.save();
    c.clipRect(full);
    if (n == Signs.OUT) s *= .86f; /* more lines than the others have */
    Signs.draw(c, n, at[0], at[1], s, Control.mix(INK, Control.mix(inkOld, ink, fresh.x), pic.x), a);
    c.restore();
    c.save();
    c.clipOutRect(full);
    Signs.draw(c, n, at[0], at[1], s, WHITE, a);
    c.restore();
  }

  private void colour(String to, int c) {
    float a = Color.alpha(c) / 255f;
    glass.setFloatUniform(to, Color.red(c) / 255f * a, Color.green(c) / 255f * a, Color.blue(c) / 255f * a, a);
  }

  // ---- the finger
  // ------------------------------------------------------------------------------------------------------
  private static final int NONE = 0, PRESS = 1, SLIDE = 2, PUSH = 3;
  private int mode = NONE, finger;
  private float x0, y0, lx, ly, from, base;
  private final Control.Pace pace = new Control.Pace();

  /** Along the bar, louder is more; and across it, towards the edge is more. In pixels of the screen. */
  private float along(float x, float y) { return wide ? x : -y; }

  private float across(float x, float y) { return wide ? -y : x; }

  private void touch(MotionEvent e) {
    float x = Size.x(e), y = Size.y(e), l = along(x, y), d = across(x, y);
    long t = e.getEventTime();
    lx = x;
    ly = y;
    spots[0] = x - left;
    spots[1] = y - top;
    back.mapPoints(spots);
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        x0 = x;
        y0 = y;
        if (due >= 0) {
          level.to = due;
          due = -1;
        }
        from = l;
        base = level.to;
        mode = PRESS;
        pace.start(d, t);
        g.ui.removeCallbacks(leave);
        state(HELD);
        go();
        break;
      case MotionEvent.ACTION_MOVE:
        pace.mark(d, t);
        float a = l - from, b = d - across(x0, y0);
        if (mode == PRESS) {
          if (b > 26 && b > Math.abs(a) * 1.4f) mode = PUSH;
          else if (Math.abs(a) > 8) {
            mode = SLIDE;
            from += Math.signum(a) * 8;
            a = l - from;
          }
        }
        if (mode == SLIDE) slide(base + a / size(HELD)[1]);
        else if (mode == PUSH) {
          out.tune(.05f, 1);
          out.to = Math.max(0, b - 26);
          go();
        }
        break;
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL:
        int was = mode;
        mode = NONE;
        if (was == NONE) break;
        if (was == PUSH && e.getActionMasked() == MotionEvent.ACTION_UP && (out.to > 44 || pace.at(d, t) > 500)) {
          leave();
          break;
        }
        if (was == SLIDE) {
          level.tune(.18f, 1);
          level.to = g.sound.step(g.sound.at.usual, level.to);
        }
        over.tune(.34f, .46f);
        over.to = 0;
        out.tune(.26f, 1);
        state(LARGE);
        stay(AFTER);
        go();
    }
  }

  private void slide(float v) {
    float to = Scene.cl(v), past = v - to;
    over.tune(.06f, 1);
    over.to = Math.signum(past) * .16f * Math.abs(past) / (Math.abs(past) + .5f);
    if (to != level.to && (to == 0 || to == 1)) g.tap(Buzz.TICK);
    level.tune(.05f, 1);
    level.to = to;
    due = -1;
    int k = g.sound.at.usual;
    g.sound.set(k, to);
    show(k, to);
    go();
  }

  private final class Pane extends View {
    Pane() { super(g); }

    @Override
    protected void onAttachedToWindow() {
      super.onAttachedToWindow();
      reach();
    }

    /**
     * The glass and a little around it, up to the edge. The thin line would be too narrow for a finger, so there it is
     * more. Nothing else on the screen is ever covered. On plain Android the same strip belongs to the gesture "back",
     * and its arrow would come out under the finger: this place is taken from it for as long as the bar is there.
     */
    void reach() {
      AttachedSurfaceControl s = getRootSurfaceControl();
      if (s == null) return;
      if (pane != this && pane != null || state < 0 || in.to == 0 || !seen) {
        s.setTouchableRegion(new Region());
        setSystemGestureExclusionRects(List.of());
        return;
      }
      float[] z = size(state);
      whole.set(-GAP - z[0] - (state == SLIM ? 34 : 18), -z[1] / 2 - 20, 2, z[1] / 2 + 20);
      turn.mapRect(whole);
      Rect b = Size.px(whole.left, whole.top, whole.right, whole.bottom);
      s.setTouchableRegion(new Region(b));
      setSystemGestureExclusionRects(List.of(b));
    }

    @Override
    protected void onConfigurationChanged(Configuration c) {
      super.onConfigurationChanged(c);
      Rect b = g.getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();
      if ((Size.up(b.width()) != W || turned() != rot) && pane == this)
        g.ui.post(() -> {
          if (pane == this) shut();
        });
    }

    @Override
    protected void onDraw(Canvas c) {
      if (pane != this) return;
      Size.on(c);
      Volume.this.draw(c);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
      if (e.getActionMasked() == MotionEvent.ACTION_DOWN) finger = e.getPointerId(0);
      MotionEvent k = Gestures.lone(e, finger);
      if (k == null || pane != this) return true;
      touch(k);
      if (k != e) k.recycle();
      return true;
    }
  }
}

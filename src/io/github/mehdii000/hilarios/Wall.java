package io.github.mehdii000.hilarios;

import android.app.WallpaperManager;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.*;
import android.os.Build;
import android.util.Log;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

/**
 * The wallpaper in use: what was chosen (the file "paper", next to "control"), the finished picture of it (ours alone),
 * and what Android gets to see. The glass bends our own copy, the display shows Android's. Both have to be the same
 * picture, so they only ever change together, here. As long as Android does not show ours (it takes a moment, or
 * HyperOS has put another one there), the home screen paints it itself: slower by a hair, but never wrong. Without the
 * file it is assets/wall.jpg, painted by the home screen itself: the wallpaper of the phone is not touched before
 * somebody chooses one in the gallery.
 */
final class Wall {
  private static final int W = Scene.W, H = Scene.H;

  static final class Choice {
    final String id;
    final int look;
    final boolean soft;
    final float[] place;

    Choice(String id, int look, boolean soft, float[] place) {
      this.id = id;
      this.look = look;
      this.soft = soft;
      this.place = place.clone();
    }

    /** The same line for the same picture. */
    @Override
    public String toString() {
      return String.format(
          Locale.ROOT, "%s %d %s %.4f %.4f %.4f", id, look, soft ? "soft" : "sharp", place[0], place[1], place[2]);
    }
  }

  /** Android does not show it, so the home screen has to. */
  static volatile boolean ours;

  private static File said(Context c) { return new File(c.getExternalFilesDir(null), "paper"); }

  private static File made(Context c) { return new File(c.getFilesDir(), "wall.jpg"); }

  /** The owner's picture: the one just picked, or the one in use. */
  static File photo(Context c) {
    File n = new File(c.getFilesDir(), "photo.new");
    return n.exists() ? n : new File(c.getFilesDir(), "photo.jpg");
  }

  private static String[] line(Context c) {
    if (!made(c).exists()) return null;
    try {
      String[] s = new String(Files.readAllBytes(said(c).toPath()), StandardCharsets.UTF_8).trim().split(" ");
      return s.length == 7 ? s : null;
    } catch (IOException e) {
      return null;
    }
  }

  static Choice now(Context c) {
    String[] s = line(c);
    if (s != null) try {
        return new Choice(s[0], Integer.parseInt(s[1]), s[2].equals("soft"),
            new float[] {Float.parseFloat(s[3]), Float.parseFloat(s[4]), Float.parseFloat(s[5])});
      } catch (NumberFormatException e) {
      }
    return new Choice(Paper.OWN, 0, false, new float[] {1, .5f, .5f});
  }

  /** For the start: the finished picture, whatever it was made of. */
  static Bitmap picture(Context c) throws IOException {
    if (line(c) != null) {
      Bitmap b = BitmapFactory.decodeFile(made(c).getPath());
      if (b != null) return b;
    }
    try (InputStream i = c.getAssets().open("wall.jpg")) {
      return BitmapFactory.decodeStream(i);
    }
  }

  // ---- making one -------------------------------------------------------------------------------------------------
  /** The wallpaper alone, in this size. Only on the worker thread, like everything that blurs. */
  static Bitmap make(Context c, Choice k, int w, int h) throws IOException {
    Paper p = Paper.of(c, k.id);
    if (p == null) throw new IOException("no such wallpaper");
    Bitmap b = shoot(w, h, w / (float) W, to -> p.art.paint(c, to, k.look, k.place));
    if (!k.soft) return b;
    Bitmap far = Soft.haze(b);
    if (far == null) throw new IOException("not blurred");
    return shoot(w, h, 1, to -> to.drawBitmap(far, null, new Rect(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG)));
  }

  private interface Draw {
    void on(Canvas c) throws IOException;
  }

  private static Bitmap shoot(int w, int h, float k, Draw d) throws IOException {
    RenderNode n = new RenderNode("paper");
    n.setPosition(0, 0, w, h);
    Canvas c = n.beginRecording();
    try {
      c.scale(k, k);
      d.on(c);
    } finally {
      n.endRecording();
    }
    Bitmap b = Glass.shoot(n, w, h, null);
    if (b == null) throw new IOException("not painted");
    return b;
  }

  /** What the glass has to know about this picture. */
  static Glass.Look look(Bitmap b) throws IOException {
    return new Glass.Look(shoot(W / Glass.S, H / Glass.S, 1,
        c -> c.drawBitmap(b, null, new Rect(0, 0, W / Glass.S, H / Glass.S), new Paint(Paint.FILTER_BITMAP_FLAG)))
            .copy(Bitmap.Config.ARGB_8888, false));
  }

  /** Everything is prepared, nothing has changed yet. */
  static final class Ready {
    Choice choice;
    Bitmap wall;
    Glass.Look look;
    private byte[] android;
  }

  static Ready ready(Context c, Choice k) throws IOException {
    Ready r = new Ready();
    r.choice = k;
    r.wall = make(c, k, Size.px(W), Size.px(H));
    r.look = look(r.wall);
    byte[] own = jpeg(r.wall);
    try (FileOutputStream o = new FileOutputStream(new File(c.getFilesDir(), "wall.new"))) {
      o.write(own);
      o.getFD().sync();
    }
    float z = enlarged();
    int w = Size.px(W), h = Size.px(H);
    r.android = z <= 1.001f ? own : jpeg(shoot(w, h, 1, to -> {
      BitmapShader s = new BitmapShader(r.wall, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR);
      s.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
      Matrix m = new Matrix();
      m.setScale(1 / z, 1 / z, w / 2f, h / 2f);
      s.setLocalMatrix(m);
      Paint p = new Paint();
      p.setShader(s);
      to.drawRect(0, 0, w, h, p);
    }));
    return r;
  }

  private static byte[] jpeg(Bitmap b) throws IOException {
    ByteArrayOutputStream o = new ByteArrayOutputStream(1 << 20);
    if (!b.copy(Bitmap.Config.ARGB_8888, false).compress(Bitmap.CompressFormat.JPEG, 97, o))
      throw new IOException("not packed");
    return o.toByteArray();
  }

  /**
   * Android shows wallpapers enlarged unless the home screen asks for less, and only system apps may ask. So it gets a
   * picture that is smaller by as much, with its edges mirrored outwards. HyperOS stopped doing that with Android 14.
   */
  private static float enlarged() {
    if (Build.VERSION.SDK_INT >= 34 && Setup.xiaomi()) return 1;
    Resources r = Resources.getSystem();
    int id = r.getIdentifier("config_wallpaperMaxScale", "dimen", "android");
    try {
      return id == 0 ? 1 : Math.max(1, Math.min(2, r.getFloat(id)));
    } catch (RuntimeException e) {
      return 1;
    }
  }

  // ---- changing it --------------------------------------------------------------------------------------------------
  private static volatile int turn;

  /** From now on this one. First what we show ourselves, all of it at once, then Android. Worker thread. */
  static void use(Context c, Ready r) throws IOException {
    int n = ++turn;
    File dir = c.getFilesDir(), fresh = new File(dir, "photo.new");
    if (!new File(dir, "wall.new").renameTo(made(c))) throw new IOException("not kept");
    if (r.choice.id.equals(Paper.PHOTO) && fresh.exists() && !fresh.renameTo(new File(dir, "photo.jpg")))
      throw new IOException("photo not kept");
    note(c, r.choice, 0);
    synchronized (Scene.class) {
      ours = true;
      Glass.use(r.look, r.wall);
      Scene.repainted();
    }
    Gestures g = Gestures.self;
    if (g != null) g.ui.post(g.stage::repainted);
    Home.redraw(null);
    Log.i("HilariOS",
        "wallpaper: " + (r.choice.id.equals(Paper.PHOTO) ? "a photo" : r.choice.id + " " + r.choice.look)
            + (r.choice.soft ? ", blurred" : ""));
    tell(c, r.choice, r.android, n);
  }

  private static void tell(Context c, Choice k, byte[] b, int n) {
    new Thread(() -> {
      try {
        WallpaperManager m = c.getSystemService(WallpaperManager.class);
        int id = m.setStream(new ByteArrayInputStream(b), null, true, WallpaperManager.FLAG_SYSTEM);
        if (n != turn) return;
        if (id == 0) throw new IOException("refused");
        note(c, k, id);
        Log.i("HilariOS", "Android has the wallpaper, number " + id);
        Home.main.postDelayed(() -> {
          if (n != turn) return;
          ours = false;
          Home.redraw(null);
        }, 1600); // by then it is on the screen; nobody sees the change, both are the same
      } catch (IOException | RuntimeException e) {
        Log.w("HilariOS", "Android did not take the wallpaper, the home screen paints it", e);
      }
    }, "wallpaper").start();
  }

  private static void note(Context c, Choice k, int id) {
    File f = said(c), t = new File(f.getPath() + ".new");
    try (FileWriter w = new FileWriter(t)) {
      w.write(k + " " + id + "\n");
    } catch (IOException e) {
      Log.w("HilariOS", "wallpaper not noted", e);
      return;
    }
    if (!t.renameTo(f)) Log.w("HilariOS", "wallpaper not noted");
  }

  /** After a start: does Android still show ours? If it never got it, once more. Worker thread. */
  static void check(Context c) {
    new File(c.getFilesDir(), "photo.new").delete();
    String[] s = line(c);
    if (s == null) {
      ours = true;
      Home.redraw(null);
      return;
    } /* nobody has chosen one yet: Android keeps its own, and ours is painted here */
    int id;
    try {
      id = Integer.parseInt(s[6]);
    } catch (NumberFormatException e) {
      return;
    }
    if (id == 0) {
      ours = true;
      Home.redraw(null);
      try {
        Choice k = now(c);
        Ready r = ready(c, k);
        new File(c.getFilesDir(), "wall.new").delete();
        tell(c, k, r.android, ++turn);
      } catch (IOException | RuntimeException e) {
        Log.w("HilariOS", "wallpaper", e);
      }
    } else if (c.getSystemService(WallpaperManager.class).getWallpaperId(WallpaperManager.FLAG_SYSTEM) != id) {
      ours = true;
      Home.redraw(null);
      Log.i("HilariOS", "Android shows another wallpaper, the home screen paints ours");
    }
  }

  private Wall() {}
}

package io.github.mehdii000.hilarios;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.SystemClock;
import android.util.Log;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * What the icons wear, as on an iPhone: Default, Dark, Clear or Tinted; the last three light, dark, or like the phone.
 * The choice is one line in the file "style", next to "paper". There are three editions of every icon (Parts), and only
 * the one in use is in memory. For Clear and Tinted that is the figure alone, in white. Under it lies a plate: the
 * blurred wallpaper at that very place, toned once into a tiny picture, seen through the shape of an icon. So another
 * colour, light or dark costs one tiny picture and no icon is painted again, and what lies behind goes along while
 * pages move. Whoever shows an icon calls icon(), nobody paints one by himself.
 */
final class Style {
  static final int DEFAULT = 0, DARK = 1, CLEAR = 2, TINTED = 3;

  /** tones: like a bright day, like the night, like the phone */
  static final int LIGHT = 0, NIGHT = 1, AUTO = 2;
  static final String[] NAMES = {"default", "dark", "clear", "tinted"}, TONES = {"light", "dark", "auto"};
  static volatile int kind;
  /** for each kind */
  static final int[] tone = {LIGHT, NIGHT, AUTO, AUTO};
  /** 0..1 */
  static volatile float hue = .60f, force = .62f;
  /** which of the wallpaper's own colours it is, -1 = one chosen by hand */
  static volatile int from = 0;
  private static volatile boolean night;
  private static File said;

  // ---- what was chosen
  // ---------------------------------------------------------------------------------------------------
  /** Before the first icon is read. */
  static void read(Context c) {
    File said = new File(c.getExternalFilesDir(null), "style");
    night = dark(c.getResources().getConfiguration());
    try {
      String[] s = new String(Files.readAllBytes(said.toPath()), StandardCharsets.UTF_8).trim().split(" ");
      int k = Arrays.asList(NAMES).indexOf(s[0]);
      if (s.length != 7 || k < 0) throw new IOException("nonsense");
      int[] t = new int[4];
      for (int i = 1; i < 4; i++)
        if ((t[i] = Arrays.asList(TONES).indexOf(s[i])) < 0) throw new IOException("nonsense");
      float h = Float.parseFloat(s[4]), f = Float.parseFloat(s[5]);
      int w = Integer.parseInt(s[6]);
      if (!(h >= 0 && h <= 1 && f >= 0 && f <= 1) || w < -1 || w > 3) throw new IOException("nonsense");
      kind = k;
      System.arraycopy(t, 1, tone, 1, 3);
      if (k == DARK && t[1] == LIGHT) tone[DARK] = NIGHT;
      hue = h;
      force = f;
      from = w;
    } catch (NoSuchFileException | FileNotFoundException e) {
    } catch (IOException | RuntimeException e) {
      Log.w("HilariOS", "the style makes no sense, so it is the default one");
    }
    deep.set(deep(kind) ? 1 : 0);
    tint.set(kind == TINTED ? 1 : 0);
    mono.set(edition() == Parts.BARE ? 1 : 0);
    dress = made();
    Style.said = said;
  }

  /** How many lines are still on their way into the file. */
  private static final AtomicInteger writing = new AtomicInteger();

  /** The file says something else than what is worn: somebody put another one there (tests do). */
  static void again(Context c) {
    if (writing.get() > 0) return;
    String s;
    try {
      s = new String(Files.readAllBytes(said.toPath()), StandardCharsets.UTF_8).trim();
    } catch (IOException | RuntimeException e) {
      return;
    }
    if (s.equals(line())) return;
    synchronized (Scene.class) {
      float d = deep.x, t = tint.x, m = mono.x;
      read(c);
      deep.set(d);
      tint.set(t);
      mono.set(m);
    }
    wear(c);
  }

  private static String line() {
    return String.format(Locale.ROOT, "%s %s %s %s %.4f %.4f %d", NAMES[kind], TONES[tone[1]], TONES[tone[2]],
        TONES[tone[3]], hue, force, from);
  }

  private static void keep() {
    String s = line();
    File f = said;
    if (f == null) return;
    writing.incrementAndGet();
    Library.work.execute(() -> {
      try {
        File t = new File(f.getPath() + ".new");
        try (FileWriter w = new FileWriter(t)) {
          w.write(s + "\n");
        } catch (IOException e) {
          Log.w("HilariOS", "style not kept", e);
          return;
        }
        if (!t.renameTo(f)) Log.w("HilariOS", "style not kept");
      } finally {
        writing.decrementAndGet();
      }
    });
    Log.i("HilariOS", "style: " + s);
  }

  static boolean deep(int k) { return tone[k] == NIGHT || tone[k] == AUTO && night; }

  private static boolean dark(Configuration c) {
    return (c.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
  }

  /** Which edition of the icons that is. */
  static int edition() {
    return kind == DEFAULT || kind == DARK && !deep(DARK) ? Parts.FULL : kind == DARK ? Parts.NIGHT : Parts.BARE;
  }

  // ---- changing it (main thread)
  // -----------------------------------------------------------------------------------------
  static void choose(Context c, int k, int t) {
    synchronized (Scene.class) {
      kind = k;
      tone[k] = t;
      follow();
    }
    keep();
    wear(c);
  }

  /** The slider is under a finger: seen at once, written down when it lets go. */
  static void colour(float h, float f, int w, boolean glide) {
    synchronized (Scene.class) {
      if (glide) {
        start = now();
        turn.set(0);
        turn.to = 1;
      }
      hue = h;
      force = f;
      from = w;
      dress = made();
      Scene.stamp++;
    }
  }

  /** A colour that is not next to the old one is faded to. */
  private static int start;
  static final Spring turn = new Spring(.26f, 1);
  static { turn.set(1); }

  /** The colour that is worn at this very moment. */
  static int now() {
    int c = tone(hue, force);
    return turn.x >= 1 ? c : mix(start, c, Scene.cl(turn.x));
  }

  static void done() { keep(); }

  /** The phone has turned dark or light. */
  static void phone(Context c, Configuration to) {
    boolean n = dark(to);
    if (n == night) return;
    night = n;
    if (Scene.ready) wear(c);
  }

  /** Once everything is there: it may have turned while we were still reading. */
  static void check(Context c) {
    boolean n = dark(c.getResources().getConfiguration()), other;
    synchronized (Scene.class) {
      other = n != night;
      night = n;
      other |= edition() != Store.use;
    }
    if (other) wear(c);
  }

  /** Another wallpaper: a colour taken from it changes along. Needs Scene's lock. */
  static void repainted() {
    follow();
    Arrays.fill(shown, null);
    dress = made();
    Looks.repainted();
  }

  private static void follow() {
    if (from < 0) return;
    float[] h = hues();
    if (h.length > 0) hue = h[Math.min(from, h.length - 1)];
  }

  /**
   * From light to dark; from clear to tinted; the new edition over the old one; that one over the one before it, if
   * somebody chooses faster than they fade; how far the widgets have given up their own colours.
   */
  private static final Spring deep = new Spring(.42f, 1), tint = new Spring(.42f, 1), fade = new Spring(.42f, 1),
                              past = new Spring(.42f, 1), mono = new Spring(.42f, 1);
  private static final Spring[] ALL = {deep, tint, turn, mono, fade, past};
  static {
    fade.set(1);
    past.set(1);
  }

  /** New picture -> the one it replaces, while one fades into the other. */
  private static volatile Map<Bitmap, Bitmap> was = Map.of(), before = Map.of();
  /** Goes up with every choice, under Scene's lock: whoever comes back with an older one is too late. */
  private static volatile int visit;

  private static void wear(Context x) {
    Context c = Gestures.real(x);
    int e, v;
    synchronized (Scene.class) {
      e = edition();
      v = ++visit;
      if (e == Store.use) {
        aim(true);
        e = -1;
      }
    }
    if (e < 0) {
      Home.move();
      return;
    }
    int k = e;
    new Thread(() -> {
      try {
        long t = SystemClock.uptimeMillis();
        boolean lack;
        synchronized (Store.MAKING) {
          if (v != visit) return;
          Store.ready(c, k);
          synchronized (Scene.class) {
            if (v != visit) return;
            lack = put(k);
          }
        } // nobody may tidy up the store in between
        Gestures g = Gestures.self;
        if (g != null) g.ui.post(g.stage.deck::dressed);
        Log.i("HilariOS", "icons changed to " + k + " after " + (SystemClock.uptimeMillis() - t) + " ms");
        Home.move();
        if (lack) Library.work.execute(() -> Scene.changed(c, null));
      } finally {
        Store.trim(); /* also what somebody made who came too late */
      }
    }, "icons").start();
  }

  /**
   * Everybody gets this edition. True if an icon is missing, because an app has just been installed. Needs Scene's
   * lock.
   */
  private static boolean put(int k) {
    boolean seen = Home.front && !Scene.pages.isEmpty(), plain = Store.use != Parts.BARE;
    Map<Bitmap, Bitmap> m = new IdentityHashMap<>();
    boolean[] lack = {false};
    Store.use = k;
    Scene.each(i -> lack[0] |= !right(i, m));
    Source.dressed(m);
    aim(seen && !plain && k == Parts.BARE);
    mono.to = k == Parts.BARE ? 1 : 0;
    if (seen) {
      before = fade.x < 1 ? was : Map.of();
      past.x = fade.x;
      past.v = fade.v;
      past.to = 1;
      was = m;
      fade.set(0);
      fade.to = 1;
    } else settle();
    dress = made();
    Scene.stamp++;
    return lack[0];
  }

  /** Nobody is looking, or nothing moves any more: straight to the end. */
  static void settle() {
    boolean some = !was.isEmpty();
    for (Spring s : ALL) {
      some |= s.x != s.to;
      s.set(s.to);
    }
    was = before = Map.of();
    dress = made();
    if (some) Scene.stamp++;
  }

  /**
   * Where light, dark and colour are heading. The figures alone can glide there; coming from another edition they
   * begin where they belong.
   */
  private static void aim(boolean glide) {
    if (edition() != Parts.BARE) return;
    deep.to = deep(kind) ? 1 : 0;
    tint.to = kind == TINTED ? 1 : 0;
    if (!glide || !Home.front) {
      deep.set(deep.to);
      tint.set(tint.to);
      dress = made();
      Scene.stamp++;
    }
  }

  /** Gives this icon the edition in use, if it is there. m = remembers what it had. */
  static boolean right(Scene.Item i, Map<Bitmap, Bitmap> m) {
    if (i.type != Scene.APP) return true;
    Bitmap o = i.icon, n = Scene.isLamp(i) ? Scene.torch() : i.cn == null ? o : Scene.kept(i.cn);
    if (n == null) return false;
    if (n == o) return true;
    i.icon = n;
    i.tintOf = null;
    if (m != null && o != null) m.put(n, o);
    return true;
  }

  /** Needs Scene's lock. */
  static boolean step(float dt) {
    boolean busy = false, new_ = false;
    for (Spring s : ALL)
      if (s.x != s.to || s.v != 0) {
        s.step(dt);
        busy |= !s.rest(.003f);
        new_ |= s == deep || s == tint || s == turn;
        if (fade.x == fade.to) was = Map.of();
        if (past.x == past.to) before = Map.of();
        Scene.stamp++;
      }
    if (new_) dress = made();
    return busy;
  }

  /** The colour is on its way, or under a finger. */
  static boolean moving() { return Looks.sliding() || deep.x != deep.to || tint.x != tint.to || turn.x != turn.to; }

  // ---- the plate
  // -------------------------------------------------------------------------------------------------------------
  /** Marks the pictures by edition: a number Android only looks at for sizes, which we always give ourselves. */
  private static final int MARK = 160;

  static Bitmap mark(Bitmap b, int edition) {
    b.setDensity(MARK + edition);
    return b;
  }

  static boolean bare(Bitmap b) { return b != null && b.getDensity() == MARK + Parts.BARE; }

  /** Is it of the edition in use? */
  static boolean worn(Bitmap b) { return b != null && b.getDensity() == MARK + Store.use; }

  /** One finished look of Clear or Tinted. Never changes, so every thread may use it. */
  static final class Dress {
    private final float deep, tint;
    private final int own, bright;
    /** the colour of the figure */
    final int figure;
    private final ColorFilter[] press = new ColorFilter[17];
    private Glass.Look of;
    private BitmapShader plate;

    Dress(float deep, float tint, int own) {
      this.deep = Scene.cl(deep);
      this.tint = Scene.cl(tint);
      this.own = own;
      float l = light(own), k = Math.min(1, .52f / l);
      bright =
          Color.rgb(Math.round(Color.red(own) * k), Math.round(Color.green(own) * k), Math.round(Color.blue(own) * k));
      figure = mix(0xFFFFFFFF, mix(mix(0xFFFFFFFF, own, .06f), lit(own), this.deep), this.tint);
    }

    synchronized ColorFilter figure(float p) {
      int n = p > .02f ? Math.min(16, Math.round(p * 16)) : 0;
      if (n == 0 && figure == 0xFFFFFFFF) return null;
      ColorFilter f = press[n];
      if (f == null) {
        float k = 1 - .28f * n / 16;
        press[n] = f =
            new LightingColorFilter(Color.rgb(Math.round(Color.red(figure) * k), Math.round(Color.green(figure) * k),
                                        Math.round(Color.blue(figure) * k)),
                0);
      }
      return f;
    }

    /**
     * Clear: frosted when it is light, nearly black when it is dark, and never so bright that white on it cannot be
     * read. Tinted: the colour fills the glass, or only the figure has it and the glass keeps a dark shade of it.
     * Always with what lies behind it.
     */
    synchronized BitmapShader plate(Glass.Look l) {
      if (of == l) return plate;
      int[] in = l.low, o = new int[in.length];
      float most = (shine(figure) + .05f) / 3.4f - .05f;
      float[] rgb = new float[3],
              lo = {Color.red(bright) / 255f, Color.green(bright) / 255f, Color.blue(bright) / 255f},
              me = {Color.red(own) / 255f, Color.green(own) / 255f, Color.blue(own) / 255f};
      for (int i = 0; i < in.length; i++) {
        int c = in[i], v = 0xFF;
        float y = light(c), clear = Scene.mix(.28f + .44f * y - .14f * y * y, .085f + .21f * y, deep),
              rich = Scene.mix(1.15f, .66f, deep);
        for (int ch = 0; ch < 3; ch++) {
          float x = (c >> 16 - 8 * ch & 255) / 255f, a = clear + (x - y) * rich,
                b = Scene.mix(
                    lo[ch] * (.76f + .30f * y) + .08f * x, me[ch] * (.14f + .08f * y) + .034f + .03f * x, deep);
          rgb[ch] = Scene.cl(Scene.mix(a, b, tint));
        }
        float s = .2126f * rgb[0] * rgb[0] + .7152f * rgb[1] * rgb[1] + .0722f * rgb[2] * rgb[2],
              down = s > most
            ? (float) Math.sqrt(most / s)
            : 1; /* green shines much more than its number says: what stands on it must stay readable */
        for (int ch = 0; ch < 3; ch++)
          v = v << 8 | Math.round(255 * down * rgb[ch]);
        o[i] = v;
      }
      BitmapShader s =
          new BitmapShader(Bitmap.createBitmap(o, Glass.LOW, o.length / Glass.LOW, Bitmap.Config.ARGB_8888),
              Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
      s.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
      Matrix m = new Matrix();
      m.setScale(Scene.W / (float) Glass.LOW, Scene.W / (float) Glass.LOW);
      s.setLocalMatrix(m);
      of = l;
      return plate = s;
    }
  }

  private static volatile Dress dress = new Dress(0, 0, 0xFF3366CC);

  private static Dress made() { return new Dress(deep.x, tint.x, now()); }

  /** For the small pictures in the sheet: how this kind would look now. */
  static Dress dress(int k) {
    boolean worn = k == kind && Store.use == Parts.BARE;
    if (worn && tint.x == tint.to) return dress;
    Dress d = shown[k];
    float t = worn ? deep.x : deep(k) ? 1 : 0;
    int c = k == TINTED ? now() : 0xFF808080;
    return d != null && d.deep == t && d.own == c ? d : (shown[k] = new Dress(t, k == TINTED ? 1 : 0, c));
  }

  private static final Dress[] shown = new Dress[4];

  /** How brightly it really shines, for contrast. */
  private static float shine(int c) {
    float r = Color.red(c) / 255f, g = Color.green(c) / 255f, b = Color.blue(c) / 255f;
    return .2126f * r * r + .7152f * g * g + .0722f * b * b;
  }

  static float light(int c) { return (.3f * Color.red(c) + .59f * Color.green(c) + .11f * Color.blue(c)) / 255; }

  static int mix(int a, int b, float t) {
    return Color.rgb(Math.round(Scene.mix(Color.red(a), Color.red(b), t)),
        Math.round(Scene.mix(Color.green(a), Color.green(b), t)),
        Math.round(Scene.mix(Color.blue(a), Color.blue(b), t)));
  }

  /** The colour of these two sliders. */
  static int tone(float hue, float force) {
    return Color.HSVToColor(new float[] {Scene.cl(hue) * 360 % 360, .08f + .80f * force, 1 - .10f * force});
  }

  /** The same as a light on something dark. */
  private static int lit(int c) {
    float l = light(c);
    return l >= .60f ? c : mix(c, 0xFFFFFFFF, (.60f - l) / (1 - l));
  }

  // ---- drawing
  // --------------------------------------------------------------------------------------------------------------
  /** The shape of an icon, through which one sees the plate. */
  private static Bitmap shape;

  private static synchronized Bitmap shape() {
    if (shape == null) {
      Bitmap b = Bitmap.createBitmap(Parts.S, Parts.S, Bitmap.Config.ALPHA_8);
      new Canvas(b).drawPath(Scene.squircle(Parts.S), new Paint(Paint.ANTI_ALIAS_FLAG));
      b.setHasMipMap(true);
      shape = b;
    }
    return shape;
  }

  /**
   * An icon at this place of the screen. p = says how solid, and belongs to the caller's thread; press = 0..1, a
   * pressed one gets darker.
   */
  static void icon(Canvas c, Bitmap b, RectF o, Paint p, float press) {
    float f = fade.x;
    Bitmap old = f < 1 ? was.get(b) : null;
    if (old == null) {
      icon(c, b, o, p, press, dress);
      return;
    }
    int a = p.getAlpha();
    Bitmap first = past.x < 1 ? before.get(old) : null;
    if (first != null) {
      icon(c, first, o, p, press, dress);
      p.setAlpha(Math.round(a * Scene.cl(past.x)));
    }
    icon(c, old, o, p, press, dress);
    p.setAlpha(Math.round(a * Scene.cl(f)));
    icon(c, b, o, p, press, dress);
    p.setAlpha(a);
  }

  static void icon(Canvas c, Bitmap b, RectF o, Paint p, float press, Dress d) {
    p.setFilterBitmap(true);
    p.setColorFilter(Scene.shade(press));
    if (bare(b)) {
      p.setShader(d.plate(Glass.used()));
      c.drawBitmap(shape(), null, o, p);
      p.setShader(null);
      p.setColorFilter(d.figure(press));
    }
    c.drawBitmap(b, null, o, p);
    p.setColorFilter(null);
  }

  /** In one piece, for whoever cannot paint it that way. */
  static Bitmap whole(Bitmap b) {
    if (!bare(b)) return b;
    int s = Parts.S;
    Bitmap o = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
    Canvas k = new Canvas(o);
    float x = (Scene.W - s) / 2f, y = 40; /* the island */
    k.translate(-x, -y);
    icon(k, b, new RectF(x, y, x + s, y + s), new Paint(Paint.ANTI_ALIAS_FLAG), 0, dress);
    return o;
  }

  /** A colour in a widget. In Clear and Tinted they go along with the icons. */
  static int accent(int c) {
    float m = Scene.cl(mono.x);
    return m <= 0 ? c : mix(c, mix(0xFFFFFFFF, lit(dress.own), dress.tint), m);
  }

  /** What such an icon throws on the dock. */
  static int ember() {
    Dress d = dress;
    return mix(0xFF9AA0AA, d.own, d.tint);
  }

  static int rev() { return System.identityHashCode(dress); }

  /** The strongest colours of the wallpaper, at most four, each clearly another one. Empty if it is grey. */
  static float[] hues() {
    float[] w = new float[36], hsv = new float[3];
    for (int c : Glass.own().low) {
      Color.colorToHSV(c, hsv);
      w[(int) (hsv[0] / 10) % 36] += Math.max(0, hsv[1] - .12f) * hsv[2];
    }
    float all = 0;
    for (float x : w)
      all += x;
    float[] o = new float[4];
    int n = 0;
    if (all < 8) return new float[0];
    while (n < 4) {
      int at = 0;
      for (int i = 1; i < 36; i++)
        if (w[i] + .5f * (w[(i + 35) % 36] + w[(i + 1) % 36]) > w[at] + .5f * (w[(at + 35) % 36] + w[(at + 1) % 36]))
          at = i;
      if (w[at] < .02f * all) break;
      float l = w[(at + 35) % 36], r = w[(at + 1) % 36];
      o[n++] = ((at + .5f + (r - l) / Math.max(1e-3f, l + w[at] + r) + 36) % 36) / 36;
      for (int d = -3; d <= 3; d++)
        w[(at + d + 36) % 36] = 0;
    }
    return Arrays.copyOf(o, n);
  }

  private Style() {}
}

package io.github.mehdii000.hilarios;

import android.content.Context;
import android.graphics.*;
import android.hardware.*;
import android.util.Log;
import java.io.*;
import java.util.concurrent.FutureTask;

/**
 * Liquid glass, drawn live by the graphics chip. There is one recipe (CORE) for all of it: dock, tiles, search, menus,
 * opened folders, control centre. Whoever uses it only says what lies behind (look) and what the glass does to that
 * (body). The numbers are not our taste. Someone measured the glass of iOS 27.1 with test pictures
 * (github.com/renocrypt/ios27-duo-kit, docs/liquid-glass.md); 1 point = 2.75 pixels here:
 *  - the edge mirrors: right at the rim you see what lies far inside, and that fades out softly over a band as wide as
 * half the corner (exp, not a circle);
 *  - two blurs at once: a small one keeps the shapes, a very wide one adds the colour of the surroundings;
 *  - a tone curve: black is lifted, white is held back, the colour stays;
 *  - a bright line at the top and bottom only, a dark one outside at the left and right only, hardly any shadow, no
 * rainbow. All blur is computed once, so moving glass costs no blur work.
 */
final class Glass {
  static final int W = Size.W, H = Size.H, S = 2, M = 4, B = 10;

  /** as large as the screen: Size.px */
  static Bitmap wall;
  private static RuntimeShader sh, shOver;
  private static final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), pOver = new Paint(Paint.ANTI_ALIAS_FLAG),
                             softP = new Paint(Paint.FILTER_BITMAP_FLAG);

  /**
   * Needs look(p, o) = the colour behind the glass at p, bent by o; body(v, p) = the glass over that colour; plain(p)
   * = how much of it is a solid plate, which does not shine. r = place, cor and pw = its corners (a superellipse, like
   * the icons), lens = width of the band, how fast the bend fades, how far it reaches, what is left of it at the end of
   * the band.
   */
  static final String CORE = "uniform float4 r; uniform float cor; uniform float pw; uniform float al; uniform float "
      + "shade; uniform float4 lens; uniform float2 rim; uniform float hair; uniform float3 sun;"
      + "half4 main(float2 p) { float2 hs = r.zw * .5, c = p - r.xy - hs, a = abs(c), q = a - (hs - cor); float2 n; "
      + "float d;"
      + " if (q.x > 0 && q.y > 0) { if (pw < 2.01) { float l = length(q); d = cor - l; n = q / l; } else { float2 u = "
      + "pow(q / cor, float2(pw - 1)); float l = pow(dot(u, q / cor), 1 / pw), g = length(u); d = cor * (1 - l) * "
      + "pow(l, pw - 1) / g; n = u / g; } }"
      + " else if (q.x > q.y) { d = cor - q.x; n = float2(1, 0); } else { d = cor - q.y; n = float2(0, 1); }"
      + " d -= 2.1; float s = max(0, 1 + (d + 2.1) / 14); half dark = half(max(hair * n.x * n.x * clamp((d + 2.6) / "
      + "1.2, 0, 1), shade * s * s));"
      + // the piece is 2 pixels smaller than its place, so the dark line still fits into a finished picture of it
      " if (d <= -.5) return half4(0, 0, 0, dark * half(al));"
      + " if (d >= lens.x) return body(look(p, float2(0)), p) * half(al);"
      + // the flat middle needs none of the work at the edge
      " float u = max(d, 0); float2 g = max(a - hs + min(cor * 1.4, min(hs.x, hs.y)), float2(0)); float m = length(g); "
      + "g = m > 0 ? g / m : n; if (c.x < 0) g.x = -g.x; if (c.y < 0) g.y = -g.y;"
      + // the direction of the bend turns more gently than the corner itself
      " half4 f = body(look(p, g * lens.z * max(0, exp(-u / lens.y) - lens.w)), p); float2 t = float2(c.x < 0 ? -n.x : "
      + "n.x, c.y < 0 ? -n.y : n.y); float to = dot(t, sun.xy), e = to * to, z = c.x / hs.x - sun.x * c.y / hs.y; half "
      + "w = half(rim.x * (rim.y + (1 - rim.y) * e * e) * exp(-u / 1.8) + sun.z * e * e * e * (to < 0 ? 1 : .6) * 1.25 "
      + "/ ((1 + 3 * z * z) * (1 + u * .13) * (1 + u * .13))) * (1 - .55 * dot(f.rgb, half3(.3, .59, .11))) * (1 - "
      + "plain(p));"
      + " f = half4(min(f.rgb + w, half3(1)), max(f.a, w)); half k = half(clamp(d + .5, 0, 1)); return half4(f.rgb * "
      + "k, f.a * k + dark * (1 - k)) * half(al); }";

  /**
   * What kinds of glass there are, and everything between them. CLEAR: dock, tiles, search. REGULAR: control centre,
   * widgets, anything with writing on it. TINTED: menus and opened folders, which have a lot of writing over a lot of
   * colour.
   */
  static final float CLEAR = 0, REGULAR = 1, TINTED = 2;

  /**
   * black becomes, slope, how much white is held back, colour, share of the wide blur, band (of the corner), fading
   * (of the band), reach (of the band), bright line, dark line, how much of the bright line there is at the sides:
   * Apple's tiles on the home screen and in the App Library have it all round, buttons and menus only at the top and
   * bottom
   */
  private static final float[][] KIND = {{.155f, 1.02f, .06f, 1.26f, 0, .633f, .347f, 1.656f, .62f, .40f, .34f},
      {.1255f, 1.001f, .401f, 1.18f, .626f, .4513f, .28f, 1.70f, .40f, .62f, .06f},
      {.110f, .741f, .294f, 1.18f, .70f, .4513f, .28f, 1.70f, .40f, .62f, .06f}};

  private static float of(float kind, int n) {
    int i = Math.min(1, (int) kind);
    return Scene.mix(KIND[i][n], KIND[i + 1][n], kind - i);
  }

  /**
   * Which way the light goes: (0, 1) = straight down, as in the measured pictures. It turns with the phone
   * (Light.java), and then the glass of the home screen is painted live, with a soft gleam that runs along the edge.
   * sway = how far what lies behind seems to shift, in pixels.
   */
  static volatile float sunX, swayX, swayY;
  /** While pages move, the light runs along the edge as well, and is back when they stand. */
  static float swing;

  static boolean flat() { return !foreign && sunX == 0 && swayX == 0 && swayY == 0; }

  static boolean level() { return flat() && swing == 0; }

  static void light(float x, float dx, float dy) {
    sunX = x;
    swayX = dx;
    swayY = dy;
  }

  /** still = for a finished picture, which has to fit whichever way the phone is held. */
  private static void lit(RuntimeShader s, boolean still) {
    if (still) {
      s.setFloatUniform("sway", 0, 0);
      return;
    }
    float x = Math.max(-.94f, Math.min(.94f, sunX + swing));
    s.setFloatUniform("sun", x, (float) Math.sqrt(1 - x * x), .85f * Math.min(1, Math.abs(x) * 1.6f));
    s.setFloatUniform("sway", swayX, swayY);
  }

  /**
   * Place, corners and bend of the next piece. A capsule keeps its half circles. grown = 0..1: glass appears by
   * beginning to bend, not only by fading in.
   */
  static void shape(RuntimeShader s, RectF r, float rad, float kind, float alpha, float shade, float grown) {
    float most = Math.min(r.width(), r.height()) / 2, own = Math.max(1, Math.min(rad, most)),
          soft = Scene.cl((most / own - 1) / .21f), band = own * of(kind, 5), fade = band * of(kind, 6),
          end = (float) Math.exp(-band / fade);
    s.setFloatUniform("r", r.left, r.top, r.width(), r.height());
    s.setFloatUniform("cor", own * (1 + .21f * soft));
    s.setFloatUniform("pw", 2 + .5f * soft);
    s.setFloatUniform("al", alpha);
    s.setFloatUniform("shade", shade);
    s.setFloatUniform("lens", band, fade,
        grown * band * of(kind, 7) * (float) Math.sqrt(Math.min(2.4f, most / own)) / (1 - end), end);
    s.setFloatUniform("rim", of(kind, 8), of(kind, 10));
    s.setFloatUniform("hair", of(kind, 9));
    s.setFloatUniform("sun", 0, 1, 0);
    s.setFloatUniform("tone", of(kind, 0), of(kind, 1), of(kind, 2), of(kind, 3));
  }

  /** The four numbers of the tone curve. */
  static float[] tone(float kind) { return new float[] {of(kind, 0), of(kind, 1), of(kind, 2), of(kind, 3)}; }

  /** The tone curve. */
  static final String TONE = "uniform float4 tone; half3 toned(half3 v) { half l = dot(v, half3(.3, .59, .11)); return "
      + "clamp(half3(half(tone.x) + l * (half(tone.y) - half(tone.z) * l)) + (v - l) * "
      + "half(tone.w), half3(0), half3(1)); }";

  /**
   * On the home screen the wallpaper lies behind; with "over" also a blurred picture of what is on it. clear = 1:
   * there is something out of focus behind it already, which it lets through.
   */
  private static String home(boolean over) {
    return "uniform shader mid; uniform shader soft; uniform shader wide; uniform float share; uniform float dull; "
        + "uniform float clear; uniform float2 sway;" + (over ? "uniform shader top; uniform float seen;" : "") + TONE
        + ("half3 look(float2 p, float2 o) { float2 b = p - o - sway; half3 v = dull < .01 ? mid.eval(b).rgb : "
            + "mix(mid.eval(b).rgb, soft.eval(b).rgb, half(dull)); if (share > .01) v = mix(v, wide.eval(p).rgb, "
            + "half(share));")
        + (over ? " half4 t = top.eval(p - o); v = mix(v, v * (1 - t.a) + t.rgb, half(seen));" : "") + " return v; }"
        + ("half4 body(half3 v, float2 p) { half a = half(1 - .80 * clear); return half4(toned(v) * a + half(.10 * "
            + "clear), a + half(.10 * clear)); }")
        + "half plain(float2 p) { return 0; }" + CORE;
  }

  static void init(Context c) throws Exception {
    if (wall != null) return;
    Bitmap pic = Wall.picture(c),
           full = pic.getWidth() != Size.px(W) || pic.getHeight() != Size.px(H)
        ? Bitmap.createScaledBitmap(pic, Size.px(W), Size.px(H), true)
        : pic;
    FutureTask<Bitmap> up = new FutureTask<>(() -> full.copy(Bitmap.Config.HARDWARE, false));
    new Thread(up, "wallpaper to the chip").start(); // 50 ms in which the small pictures below can be made
    Look l = new Look(Bitmap.createScaledBitmap(full, W / S, H / S, true));
    sh = new RuntimeShader(home(false));
    shOver = new RuntimeShader(home(true));
    String mix = "uniform shader a; uniform shader s; uniform float b; half4 main(float2 p) { return "
        + "half4(mix(a.eval(p).rgb, s.eval(p).rgb * .82 + half3(.004, .004, .012), half(b)), 1); }";
    ws = new RuntimeShader(mix);
    wl = new RuntimeShader(mix);
    use(l, up.get());
  }

  /**
   * Everything the glass has to know about a wallpaper: smaller and smaller copies of it, each softer than the one
   * before.
   */
  static final class Look {
    /** the soft one once more, tiny, for the plates of the icons (Style) */
    final int[] low;
    private final BitmapShader half, mid;
    /** out of focus */
    final BitmapShader soft;
    private final BitmapShader wide;

    /** h = the wallpaper in half its size. */
    Look(Bitmap h0) {
      Bitmap a = calm(h0), q = Bitmap.createScaledBitmap(a, W / 4, H / 4, true), z = calm(q),
             b = Bitmap.createScaledBitmap(q, W / B, H / B, true).copy(Bitmap.Config.ARGB_8888, true);
      int w = b.getWidth(), h = b.getHeight();
      int[] px = new int[w * h];
      b.getPixels(px, 0, w, 0, 0, w, h);
      for (int i = 0; i < 3; i++) {
        box(px, w, h, 2, true);
        box(px, w, h, 2, false);
      }
      b.setPixels(px, 0, w, 0, 0, w, h);
      Bitmap far = Bitmap.createScaledBitmap(b, W / 30, H / 30, true).copy(Bitmap.Config.ARGB_8888, true);
      w = far.getWidth();
      h = far.getHeight();
      px = new int[w * h];
      far.getPixels(px, 0, w, 0, 0, w, h);
      box(px, w, h, 1, true);
      box(px, w, h, 1, false);
      far.setPixels(px, 0, w, 0, 0, w, h); // about 40 pixels wide: no shapes any more, only colour
      Bitmap t = Bitmap.createScaledBitmap(b, LOW, LOW * H / W, true);
      low = new int[t.getWidth() * t.getHeight()];
      t.getPixels(low, 0, LOW, 0, 0, LOW, t.getHeight());
      half = tex(a, S);
      mid = tex(z, M);
      soft = tex(b, B);
      wide = tex(far, 30);
    }
  }

  static final int LOW = 54;
  private static volatile Look used, look;
  private static volatile Thread by;

  /** The one that is painted over now, and the one in use. */
  static Look used() { return Thread.currentThread() == by ? used : look; }

  static Look own() { return look; }

  /** Painting over another wallpaper than the one in use: no finished glass fits. */
  private static boolean foreign;

  private static void behind(Look l) {
    used = l;
    for (RuntimeShader x : new RuntimeShader[] {sh, shOver}) {
      x.setInputShader("mid", l.mid);
      x.setInputShader("soft", l.soft);
      x.setInputShader("wide", l.wide);
    }
    p.setShader(sh);
    pOver.setShader(shOver);
  }

  /** Paints something as if this were the wallpaper, for the cards of the gallery. Needs Scene's lock. */
  static void as(Look l, Runnable r) {
    foreign = true;
    by = Thread.currentThread();
    behind(l);
    try {
      r.run();
    } finally {
      foreign = false;
      by = null;
      behind(look);
    }
  }

  /** This is the wallpaper from now on. Needs Scene's lock once the home screen is there. */
  static void use(Look l, Bitmap picture) {
    look = l;
    behind(l);
    softP.setShader(l.soft);
    blur = l.soft;
    maskH = -1;
    heldOk = false;
    ws.setInputShader("s", l.soft);
    wl.setInputShader("s", l.soft);
    wl.setInputShader("a", l.half);
    wlp.setShader(wl);
    wall = picture;
    BitmapShader fs = new BitmapShader(wall, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    fs.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
    if (Size.K != 1) {
      Matrix m = new Matrix();
      m.setScale(1 / Size.K, 1 / Size.K);
      fs.setLocalMatrix(m);
    }
    ws.setInputShader("a", fs);
    wp.setShader(ws);
    edge.setShader(new ComposeShader(
        fs, new LinearGradient(0, FADE, 0, tray.top, 0, 0xFF000000, Shader.TileMode.CLAMP), BlendMode.DST_IN));
    bake();
    solid();
  }

  /**
   * Takes the edge off: the rim of the glass enlarges this picture, and a fine line in it would show steps. The mean
   * of four copies, each moved a little; nine looked the same and took longer.
   */
  private static Bitmap calm(Bitmap b) {
    Bitmap o = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
    Canvas k = new Canvas(o);
    Paint q = new Paint(Paint.FILTER_BITMAP_FLAG);
    k.drawBitmap(b, 0, 0, null);
    for (int i = 0; i < 4; i++) {
      q.setAlpha(255 / (i + 1));
      k.drawBitmap(b, i % 2 * 2.5f - 1.25f, i / 2 * 2.5f - 1.25f, q);
    }
    return o;
  }

  private static BitmapShader tex(Bitmap b, float s) {
    BitmapShader x = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    x.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
    Matrix m = new Matrix();
    m.setScale(s, s);
    x.setLocalMatrix(m);
    return x;
  }

  private static void box(int[] p, int w, int h, int r, boolean hor) {
    int n = hor ? w : h, m = hor ? h : w;
    int[] o = new int[n];
    for (int j = 0; j < m; j++) {
      for (int i = 0; i < n; i++) {
        int R = 0, G = 0, U = 0;
        for (int k = -r; k <= r; k++) {
          int q = Math.max(0, Math.min(n - 1, i + k)), v = p[hor ? j * w + q : q * w + j];
          R += v >> 16 & 255;
          G += v >> 8 & 255;
          U += v & 255;
        }
        int z = 2 * r + 1;
        o[i] = 0xFF000000 | R / z << 16 | G / z << 8 | U / z;
      }
      for (int i = 0; i < n; i++)
        p[hor ? j * w + i : i * w + j] = o[i];
    }
  }

  private static Bitmap dockB;
  private static final Paint dp = new Paint();

  /**
   * side = on its way out, with the last page. press = a finger is on it: it gives way a little and lights up from
   * inside, beginning at x, y. row = the colours of what is on the pages, off = how far the pages have moved: icons
   * that pass above the dock leave their light on its upper edge.
   */
  static void dock(Canvas c, float alpha, float side, float press, float x, float y, BitmapShader row, float off) {
    if (dockB == null || alpha <= .01f) return;
    dockR.set(DOCK_L + side, Scene.DOCK_T, W - DOCK_L + side, Scene.DOCK_T + Scene.DOCK_H);
    if (flat() && side == 0 && press < .01f) {
      dp.setAlpha(Math.round(255 * alpha));
      Size.draw(c, dockB, DOCK_L, Scene.DOCK_T, dp);
    } else {
      float own = swing, dull = soften;
      soften = 0;
      if (side == 0) swing = 0;
      dockR.inset(-5 * press, -4 * press);
      boolean same = heldX == sunX && heldA == swayX
          && heldB == swayY; // while only the pages move, nothing behind it changes: the picture made for the way the
                             // phone is held now will do. That is a third of the work of a frame
      if (side == 0 && press < .01f && same && Library.window && c.isHardwareAccelerated()) {
        if (!heldOk || !held.hasDisplayList()) {
          heldOk = true; /* Android empties it when our window is hidden */
          held.setPosition(DOCK_L, (int) Scene.DOCK_T, W - DOCK_L, (int) (Scene.DOCK_T + Scene.DOCK_H));
          held.setUseCompositingLayer(Size.K <= 1, null); /* enlarged, its lines would be soft */
          Canvas k = held.beginRecording();
          try {
            k.translate(-DOCK_L, -Scene.DOCK_T);
            panel(k, dockR, 112, CLEAR, 1);
          } finally {
            held.endRecording();
          }
        }
        held.setAlpha(alpha);
        c.drawRenderNode(held);
      } else {
        panel(c, dockR, 112, CLEAR, alpha);
        if (Library.window && !same) {
          heldX = sunX;
          heldA = swayX;
          heldB = swayY;
          heldOk = false;
        }
      }
      swing = own;
      soften = dull;
    }
    alpha *= 1 - Scene.cl(-side / (W * .3f));
    if (row != null && alpha > .01f) {
      gm.setScale(Scene.CELL, Scene.FALL);
      gm.postTranslate(-W - off + swayX, dockR.top - Scene.FALL / 2f);
      row.setLocalMatrix(gm);
      sp.setShader(row);
      sp.setAlpha(Math.round(255 * alpha));
      c.save();
      c.clipRect(dockR.left, dockR.top, dockR.right, dockR.top + Scene.FALL * (Scene.FALLS - 1.5f));
      c.drawRoundRect(dockR.left + 2, dockR.top + 2, dockR.right - 2, dockR.bottom, 116, 116, sp);
      c.restore();
    }
    if (press > .01f) {
      float far = 120 + 200 * press;
      gm.setScale(far, far);
      gm.postTranslate(x, y);
      spot.setLocalMatrix(gm);
      lp.setAlpha(Math.round(70 * Math.min(1, press) * alpha));
      c.drawRoundRect(dockR.left + 3, dockR.top + 3, dockR.right - 3, dockR.bottom - 3, 116, 116, lp);
    }
  }

  static boolean onDock(float x, float y, float more) {
    return x > DOCK_L - more && x < W - DOCK_L + more && y > Scene.DOCK_T - more
        && y < Scene.DOCK_T + Scene.DOCK_H + more;
  }

  /**
   * The dock for the way the phone is held now; only used by the home screen itself, because such a picture belongs to
   * one window.
   */
  private static final RenderNode held = new RenderNode("dock");
  private static float heldX, heldA, heldB;
  private static boolean heldOk;
  private static final RectF dockR = new RectF();
  private static final Matrix gm = new Matrix();
  private static final RadialGradient spot = new RadialGradient(
      0, 0, 1, new int[] {0xFFFFFFFF, 0x66FFFFFF, 0}, new float[] {0, .4f, 1}, Shader.TileMode.CLAMP);
  private static final Paint lp = new Paint(Paint.ANTI_ALIAS_FLAG), sp = new Paint(Paint.ANTI_ALIAS_FLAG);
  static {
    lp.setShader(spot);
    sp.setBlendMode(BlendMode.PLUS);
  }
  private static final int DOCK_L = 41;
  private static final Rect tray = new Rect(0, 2058 + Size.LOWER, W, H);
  private static final int FADE = 1998 + Size.LOWER;
  private static final Paint edge = new Paint();

  /**
   * The system wallpaper has the tray of another home screen painted into it. This puts plain wallpaper there. HyperOS
   * shows its copy about two shades brighter, so the patch reaches the screen edges and fades in at the top: on a
   * smooth picture a hard edge can be seen.
   */
  static void patch(Canvas c) {
    c.drawRect(0, FADE, W, tray.top, edge);
    c.drawBitmap(wall, Size.px(tray), tray, Size.P);
  }

  private static void bake() {
    dockB = still(new RectF(DOCK_L, Scene.DOCK_T, W - DOCK_L, Scene.DOCK_T + Scene.DOCK_H), 112, CLEAR);
  }

  /**
   * The fully blurred wallpaper as a finished screen-sized picture the display hardware can show by itself. Null if
   * this phone cannot do that. (A second one for the sharp wallpaper was tried: one full-screen layer too many for this
   * display chip.)
   */
  static HardwareBuffer blurred;

  private static void solid() { blurred = screen(1, 1.06f); }

  private static HardwareBuffer screen(float blur, float zoom) {
    try {
      RenderNode n = new RenderNode("screen");
      n.setPosition(0, 0, W, H);
      Canvas c = n.beginRecording();
      c.scale(zoom, zoom, W / 2f, H / 2f);
      wall(c, blur, null);
      n.endRecording();
      return Chip.paint(n, W, H, HardwareBuffer.USAGE_COMPOSER_OVERLAY);
    } catch (Exception e) {
      Log.w("HilariOS", "no screen layer", e);
      return null;
    }
  }

  /**
   * A smaller copy of an app's picture for the switcher, made by the graphics chip in a few milliseconds. top = height
   * of the status bar: the clock and the home bar are painted over with the row of pixels next to them, as the real
   * ones stay on screen. Null if it fails.
   */
  static Bitmap small(Bitmap b, int w, int h, int top) {
    RenderNode n = new RenderNode("small");
    n.setPosition(0, 0, w, h);
    Canvas c = n.beginRecording();
    float k = w / (float) b.getWidth(), z = w / (float) W, end = 2364 + Size.LOWER;
    Paint q = new Paint(Paint.FILTER_BITMAP_FLAG);
    c.drawColor(0xFF000000);
    c.save();
    c.scale(k, k);
    c.drawBitmap(b, 0, 0, q);
    c.restore();
    c.scale(z, z);
    c.drawBitmap(b, Size.row(0, top + 1, W), new RectF(0, 0, W, top + 1), q);
    c.drawBitmap(b, Size.row(316, end - 2, 764), new RectF(316, end, 764, end + 26), q);
    n.endRecording();
    return shoot(n, w, h, b.getColorSpace());
  }

  /** Lets the graphics chip paint this into a picture. Waits for it. Null if it fails. */
  static Bitmap shoot(RenderNode n, int w, int h, ColorSpace space) {
    try (HardwareBuffer o = Chip.paint(n, w, h, 0)) {
      return o == null ? null
                       : Bitmap.wrapHardwareBuffer(o, space != null ? space : ColorSpace.get(ColorSpace.Named.SRGB));
    } catch (Exception e) {
      Log.w("HilariOS", "no small picture", e);
      return null;
    }
  }

  /** Two small pictures at once that do not need each other. Null if it fails. */
  static Bitmap[] both(RenderNode a, int aw, int ah, RenderNode b, int bw, int bh) {
    try {
      HardwareBuffer[] o = Chip.both(a, aw, ah, b, bw, bh);
      if (o == null) return null;
      ColorSpace s = ColorSpace.get(ColorSpace.Named.SRGB);
      try (HardwareBuffer x = o[0]; HardwareBuffer y = o[1]) {
        return new Bitmap[] {Bitmap.wrapHardwareBuffer(x, s), Bitmap.wrapHardwareBuffer(y, s)};
      }
    } catch (Exception e) {
      Log.w("HilariOS", "no small pictures", e);
      return null;
    }
  }

  /** Glass that does not move over the wallpaper always looks the same, so it is painted once and reused. */
  static Bitmap still(RectF r, float rad, float kind) {
    Picture k = new Picture();
    Canvas c = k.beginRecording(Math.round(r.width()), Math.round(r.height()));
    c.translate(-r.left, -r.top);
    panel(c, r, rad, kind, 1, 0, true);
    k.endRecording();
    return Size.K == 1 ? Bitmap.createBitmap(k)
                       : Bitmap.createBitmap(k, Size.px(r.width()), Size.px(r.height()), Bitmap.Config.HARDWARE);
  }

  /** How blurred the wallpaper around the glass is: the rim bends what is really behind it. */
  static float soften;
  private static final Paint mp = new Paint();
  private static BitmapShader blur;
  private static float maskH;

  /**
   * Covers the top of the screen with the blurred wallpaper, fading out downwards, so whatever scrolls there
   * disappears softly.
   */
  static void mask(Canvas c, float h, float alpha) {
    if (alpha <= .01f) return;
    if (maskH != h) {
      maskH = h;
      mp.setColorFilter(DIM);
      mp.setShader(new ComposeShader(blur,
          new LinearGradient(
              0, 0, 0, h, new int[] {0xFF000000, 0xFF000000, 0}, new float[] {0, .72f, 1}, Shader.TileMode.CLAMP),
          PorterDuff.Mode.DST_IN));
    }
    mp.setAlpha(Math.round(255 * alpha));
    c.drawRect(0, 0, W, h, mp);
  }

  static void panel(Canvas c, RectF r, float rad, float kind, float alpha) { panel(c, r, rad, kind, alpha, 0); }

  static void panel(Canvas c, RectF r, float rad, float kind, float alpha, float clear) {
    panel(c, r, rad, kind, alpha, clear, false);
  }

  private static void panel(Canvas c, RectF r, float rad, float kind, float alpha, float clear, boolean still) {
    if (alpha <= .01f) return;
    shape(sh, r, rad, kind, alpha, 0, 1);
    lit(sh, still);
    sh.setFloatUniform("share", of(kind, 4));
    sh.setFloatUniform("dull", soften);
    sh.setFloatUniform("clear", clear);
    c.drawRect(r, p);
  }

  /**
   * Glass in front of icons: their colours shine through it and bend at its edge. behind = a blurred picture of them,
   * null = there is none yet; seen = how much of it.
   */
  static void over(Canvas c, RectF r, float rad, float kind, float alpha, Soft behind, float seen, float shade) {
    over(c, r, rad, kind, alpha, behind == null ? null : behind.lens(), seen, shade);
  }

  static void over(
      Canvas c, RectF r, float rad, float kind, float alpha, BitmapShader behind, float seen, float shade) {
    if (alpha <= .01f) return;
    if (behind == null || seen <= .004f) {
      panel(c, r, rad, kind, alpha, 0);
      return;
    }
    shape(shOver, r, rad, kind, alpha, shade, 1);
    lit(shOver, false);
    shOver.setFloatUniform("share", of(kind, 4));
    shOver.setFloatUniform("dull", Math.max(soften, seen));
    shOver.setFloatUniform("clear", 0);
    shOver.setFloatUniform("seen", seen);
    shOver.setInputShader("top", behind);
    c.drawRect(r.left - 14, r.top - 14, r.right + 14, r.bottom + 14, pOver);
  }

  /** Wallpaper with amount 0..1 of blur, painted in one pass and only outside hole (the part an app card hides). */
  static void wall(Canvas c, float blur, RectF hole) { wall(c, blur, hole, false); }

  /**
   * over = the blurred wallpaper is already on screen behind this, so only the sharp one is painted, more or less
   * see-through.
   */
  static void wall(Canvas c, float blur, RectF hole, boolean over) {
    if (over && blur > .997f) return;
    Paint k = null;
    if (over) {
      if (blur > .003f) {
        op.setAlpha(Math.round(255 * (1 - blur)));
        k = op;
      }
    } else if (blur > .995f) {
      softP.setColorFilter(DIM);
      k = softP;
    } else if (blur > .55f) {
      wl.setFloatUniform("b", blur);
      k = wlp;
    } else if (blur > .005f) {
      ws.setFloatUniform("b", blur);
      k = wp;
    }
    if (hole == null || hole.width() < 60) {
      part(c, 0, 0, W, H, k);
      return;
    }
    int l = Math.max(0, (int) Math.ceil(hole.left)), t = Math.max(0, (int) Math.ceil(hole.top)),
        r = Math.min(W, (int) hole.right), b = Math.min(H, (int) hole.bottom);
    if (r <= l || b <= t) {
      part(c, 0, 0, W, H, k);
      return;
    }
    part(c, 0, 0, W, t, k);
    part(c, 0, b, W, H, k);
    part(c, 0, t, l, b, k);
    part(c, r, t, W, b, k);
  }

  /**
   * For the home screen itself: the display hardware already shows the wallpaper behind the window, so only blur has
   * to be painted.
   */
  static void veil(Canvas c, float blur) {
    if (blur <= .005f) return;
    softP.setColorFilter(DIM);
    softP.setAlpha(Math.round(255 * Math.min(1, blur)));
    c.drawRect(0, 0, W, H, softP);
    softP.setAlpha(255);
  }

  private static void part(Canvas c, int l, int t, int r, int b, Paint k) {
    if (r <= l || b <= t) return;
    if (k == null || k == op) {
      src.set(l, t, r, b);
      c.drawBitmap(wall, Size.px(src), src, k == null ? Size.P : k);
    } else c.drawRect(l, t, r, b, k);
  }

  private static final Rect src = new Rect();
  private static RuntimeShader ws, wl;
  private static final Paint wp = new Paint(), wlp = new Paint(), op = new Paint(Paint.FILTER_BITMAP_FLAG);
  private static final ColorFilter DIM = new LightingColorFilter(0xFFD1D1D1, 0x00010103);

  private Glass() {}
}

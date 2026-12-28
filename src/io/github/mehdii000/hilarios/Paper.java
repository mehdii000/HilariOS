package io.github.mehdii000.hilarios;

import android.content.Context;
import android.graphics.*;
import android.util.Log;
import java.io.*;
import java.util.*;

/**
 * What a wallpaper can be. One entry each, like Module for the control centre: a name, its looks, and how it is
 * painted. The gallery, the glass, what is remembered and what Android gets to see know nothing about any of them.
 * Something new is one more add() below. A picture is less than that: put it into assets/walls (1080 x 2400), its file
 * name is its name. What is drawn by the graphics chip has a moment (t): standing still it is always the same one.
 * Something that moves would only have to count it on.
 */
final class Paper {
  static final int W = Scene.W, H = Scene.H;

  /**
   * Paints the whole screen. look = which of its looks, place = how much bigger than needed and which point of it is
   * in the middle (0..1), for what can be moved. Not on the main thread.
   */
  interface Art {
    void paint(Context c, Canvas to, int look, float[] place) throws IOException;
  }
  final String id, name;
  final Art art;
  /** One line of colours for every look, the round buttons below the card show them. */
  final int[][] looks;
  /** The owner's own picture, which has to be chosen first and can be moved. */
  final boolean photo;

  private Paper(String id, String name, int[][] looks, boolean photo, Art art) {
    this.id = id;
    this.name = name;
    this.looks = looks;
    this.photo = photo;
    this.art = art;
  }

  static final String OWN = "own", PHOTO = "photo";

  private static List<Paper> all;

  /** Everything there is, in the order of the gallery. */
  static synchronized List<Paper> all(Context c) {
    if (all != null) return all;
    List<Paper> l = new ArrayList<>();
    int[][] one = {{0}};
    l.add(new Paper(PHOTO, "Photo", one, true, (x, to, look, place) -> {
      try (InputStream i = new FileInputStream(Wall.photo(x))) {
        cover(to, decode(i), place);
      }
    }));
    l.add(new Paper(OWN, "Original", one, false, (x, to, look, place) -> picture(x, "wall.jpg", to)));
    try {
      long own = size(c, "wall.jpg");
      for (String f : c.getAssets().list("walls"))
        if (size(c, "walls/" + f) != own)
          l.add(new Paper(
              f, f.replaceAll("\\.\\w+$", ""), one, false, (x, to, look, place) -> picture(x, "walls/" + f, to)));
    } catch (IOException e) {
      Log.w("HilariOS", "no pictures", e);
    } // the same picture as the original one need not be there twice
    // dark, shade, colour, light
    drawn(l, "dunes", "Dunes", DUNES, .6f,
        new int[][] {{0x0B1026, 0x2B1B4E, 0xE8604C, 0xFFD9A0}, {0x07131C, 0x0C3B4A, 0x2FA79A, 0xCFFFE8},
            {0x140A1E, 0x4A1550, 0xE0558F, 0xFFD0D8}, {0x0B0C10, 0x23262E, 0x8A8F9C, 0xF4F1EA},
            {0x1A0D08, 0x5A2412, 0xE79A3C, 0xFFF0C0}});
    drawn(l, "silk", "Silk", SILK, .6f,
        new int[][] {{0x050716, 0x1B2A8C, 0xB14BD6, 0xFFC9E8}, {0x03110F, 0x07584F, 0x39C98C, 0xE6FFC2},
            {0x120407, 0x7A1022, 0xFF7A3C, 0xFFE2A8}, {0x08090C, 0x2A2D36, 0x9AA2B4, 0xFFFFFF},
            {0x04101F, 0x0D4E8F, 0x4FC6F0, 0xE8FBFF}});
    drawn(l, "horizon", "Horizon", HORIZON, .6f,
        new int[][] {{0x04060F, 0x1E3FAE, 0x4FA8FF, 0xEAF6FF}, {0x0B0410, 0x7A1F8C, 0xFF6FB0, 0xFFE6EE},
            {0x0D0503, 0x9A3412, 0xFF9A3C, 0xFFF1D0}, {0x020B0A, 0x0B6B5C, 0x46E0B0, 0xE8FFF4},
            {0x060607, 0x3A3C44, 0xA8ADBA, 0xFFFFFF}});
    // top, bottom
    drawn(l, "gradient", "Gradient", GRADIENT, 0,
        new int[][] {{0x1B1464, 0xE0568A}, {0x0B3C5D, 0x3FC1C9}, {0x3A1C71, 0xFF8A5C}, {0x0F2027, 0x4C8577},
            {0x41295A, 0x2F0743}, {0x8E2D56, 0xFFB35C}, {0x101820, 0x5B6C8F}, {0x5F2C82, 0x49A09D}});
    drawn(l, "color", "Color", GRADIENT, 0,
        new int[][] {{0x17181C}, {0x5C6470}, {0x8C2F39}, {0xB5602A}, {0xA98A2B}, {0x2F6B47}, {0x1F6E79}, {0x24508F},
            {0x4B3B8F}, {0x8A3C78}});
    return all = l;
  }

  static Paper of(Context c, String id) {
    for (Paper p : all(c))
      if (p.id.equals(id)) return p;
    return null;
  }

  // ---- pictures ------------------------------------------------------------------------------------------------
  private static long size(Context c, String f) throws IOException {
    try (InputStream i = c.getAssets().open(f)) {
      return i.available();
    }
  }

  private static Bitmap decode(InputStream i) throws IOException {
    Bitmap b = BitmapFactory.decodeStream(i);
    if (b == null) throw new IOException("not a picture");
    return b;
  }

  private static void picture(Context c, String f, Canvas to) throws IOException {
    try (InputStream i = c.getAssets().open(f)) {
      cover(to, decode(i), null);
    }
  }

  /** How a picture of this size has to lie to fill the screen. */
  static void lay(Matrix m, int w, int h, float[] place) {
    float k = Math.max(W / (float) w, H / (float) h) * (place == null ? 1 : place[0]),
          x = place == null ? .5f : place[1], y = place == null ? .5f : place[2];
    m.setScale(k, k);
    m.postTranslate(W / 2f - w * k * x, H / 2f - h * k * y);
  }

  /**
   * Keeps the place where the picture still fills the screen: bigger than needed (up to four times), and no edge comes
   * into view.
   */
  static void hold(float[] place, int w, int h) {
    place[0] = Math.max(1, Math.min(4, place[0]));
    float k = Math.max(W / (float) w, H / (float) h) * place[0], x = W / 2f / (w * k), y = H / 2f / (h * k);
    place[1] = Math.max(x, Math.min(1 - x, place[1]));
    place[2] = Math.max(y, Math.min(1 - y, place[2]));
  }

  private static void cover(Canvas c, Bitmap b, float[] place) {
    Matrix m = new Matrix();
    if (place != null) hold(place = place.clone(), b.getWidth(), b.getHeight());
    lay(m, b.getWidth(), b.getHeight(), place);
    c.drawBitmap(b, m, new Paint(Paint.FILTER_BITMAP_FLAG));
  }

  // ---- drawn by the graphics chip --------------------------------------------------------------------------------
  /** u = the place: 0..1 across, 0..2.22 down. A grain nobody sees keeps soft colours from showing steps. */
  private static final String HEAD =
      "uniform float3 dark; uniform float3 shade; uniform float3 hue; uniform float3 lit; uniform float t; float "
      + "ss(float a, float b, float v) { v = clamp((v - a) / (b - a), 0, 1); return v * v * (3 - 2 * v); } half4 "
      + "done(float3 v, float2 p) { float n = fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453); return "
      + "half4(half3(clamp(v + (n - .5) / 170, 0, 1)), 1); }";

  private static void drawn(List<Paper> l, String id, String name, String how, float t, int[][] looks) {
    l.add(new Paper(id, name, looks, false, (c, to, look, place) -> {
      RuntimeShader s = new RuntimeShader(HEAD + how);
      int[] k = looks[Math.max(0, Math.min(looks.length - 1, look))];
      String[] n = {"dark", "shade", "hue", "lit"};
      for (int i = 0; i < 4; i++) {
        int v = k[Math.min(i, k.length - 1)];
        s.setFloatUniform(n[i], (v >> 16 & 255) / 255f, (v >> 8 & 255) / 255f, (v & 255) / 255f);
      }
      s.setFloatUniform("t", t + look * 1.1f);
      Paint p = new Paint();
      p.setShader(s);
      to.drawRect(0, 0, W, H, p);
    }));
  }

  /**
   * Six ridges, one in front of the other: each throws a shadow on the one behind and catches the light where it faces
   * it.
   */
  private static final String DUNES =
      "half4 main(float2 p) { float2 u = p / 1080; float3 v = mix(dark, dark * .35 + shade * .65, ss(0, 1.25, u.y)) + "
      + "lit * exp(-distance(u, float2(.70, .80)) * 2.6) * .42;"
      + " for (int n = 0; n < 6; n++) { float i = float(n), k = i / 5, a = .115 - .045 * k, m = 2.6 + .5 * sin(i * "
      + "1.9), w = u.x * m + i * 2.1 + t; float g = u.y - (.98 + .215 * i + .02 * i * sin(i * 2.4 + t) + a * sin(w) "
      + "+ .03 * sin(u.x * 6.1 - i * 1.3 + t * 1.7)), s = a * 2.6 * cos(w), e = max(g, 0);"
      + " if (g < 0) v *= 1 - .42 * exp(g * 13); float up = clamp(.55 - s * 2.2, .08, 1); float3 f = mix(hue, shade, "
      + "ss(0, .42, g + .12 * s)) * (1 - .52 * k) + lit * (exp(-e * 95) * .5 * up * (1 - .5 * k) + exp(-e * 11) * .2 "
      + "* up * (1 - .6 * k)); v = mix(v, f, ss(-.0012, .0012, g)); } return done(v, p); }";

  /** Folds of cloth: the same place, bent four times. */
  private static final String SILK =
      "float fold(float2 u) { float2 q = float2(u.x * 1.15 + u.y * .42, u.y * .62 - u.x * .30); for (int n = 0; n < 4; "
      + "n++) { float i = float(n); q.x += .34 * sin(q.y * 2.1 + t + i * 1.7); q.y += .24 * sin(q.x * 2.6 - t * .7 + i "
      + "* 2.3); } return sin(q.x * 3.1 + q.y * 2.2); }"
      + " half4 main(float2 p) { float2 u = p / 1080; float a = fold(u), g = (fold(u + float2(.0006, .0011)) - a) / "
      + ".02; float3 v = mix(mix(dark, shade, ss(-1, .25, a)), hue, ss(0, 1.05, a + .35 * g) * .92); float h = "
      + "clamp(g, 0, 2); v = v * (.42 + .72 * clamp(.5 + .5 * g, 0, 1)) + lit * (h * h * h * .1 + ss(.8, 1, a) * "
      + ".1); return done(v * (1 - .33 * ss(.5, 0, u.y)), p); }";

  /** The edge of a planet with the light behind it. */
  private static final String HORIZON =
      "half4 main(float2 p) { float2 u = p / 1080, o = float2(.5 + .22 * sin(t), 2.98); float d = distance(u, o) - "
      + "1.42, a = ((u.x - o.x) / 1.42 - .16 * cos(t)) * 2.4, l = exp(-a * a), e = max(d, 0), i = max(-d, 0);"
      + " float3 sky = dark + (shade * exp(-e * 1.9) * .55 + hue * exp(-e * 5.2) * .62 + lit * exp(-e * 26) * .75) * "
      + "l, ground = dark * .3 + (shade * exp(-i * 3.4) * .38 + hue * exp(-i * 15) * .55 + lit * exp(-i * 85) * .95) "
      + "* l; return done(mix(sky, ground, ss(.0015, -.0015, d)), p); }";

  /** Two colours, or one that is a little lighter at the top, as Apple's plain ones are. */
  private static final String GRADIENT = "half4 main(float2 p) { float2 u = p / float2(1080, " + H
      + "); float s = distance(shade, dark) < .001 ? 1 : 0; "
      + ("float3 two = mix(dark, shade, ss(0, 1, u.y * .92 + (u.x - .5) * .22 + .04)), one = dark * (1.16 - .34 * "
          + "u.y) ")
      + "+ .015; return done(mix(two, one, s), p); }";
}

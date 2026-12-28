package io.github.mehdii000.hilarios;

import android.graphics.*;
import android.graphics.drawable.*;
import java.util.Arrays;
import java.util.Map;

/**
 * An icon taken apart: the ground, and the figure on it. That is all a dark, a clear or a tinted icon needs, and it
 * works for every app without its maker having done anything. Newer apps come in two layers anyway; from a flat picture
 * the ground is worked out: its colour runs along the edge, evenly or as a gradient, so a smooth surface is laid
 * through the pixels there (least squares, whatever does not fit counts less and less), and everything that differs
 * from it is the figure. If that does not work out, the icon stays in one piece and is only toned down. Our own
 * arithmetic; what the results should look like comes from pictures of iPhones. Costs a few milliseconds an icon, once:
 * the finished pictures are kept (Store.java).
 */
final class Parts {
  static final int S = 192, N = S * S;
  /** which edition of an icon: as it is, for the dark, only the figure in white (the plate comes from Style) */
  static final int FULL = 0, NIGHT = 1, BARE = 2;

  /** As always, opaque. */
  private final int[] whole;
  /** what is under the figure */
  private int[] ground;
  /** colour and how solid; null = it cannot be told apart */
  private int[] figure;
  /** the one-coloured version its makers have drawn */
  private float[] mono;
  /** the shape itself: 1 inside */
  private static final float[] IN = new float[N], RING = new float[N];
  static {
    for (int i = 0; i < N; i++) {
      float x = Math.abs((i % S + .5f) / S * 2 - 1), y = Math.abs((i / S + .5f) / S * 2 - 1),
            d = (float) Math.pow(Math.pow(x, 5) + Math.pow(y, 5), .2);
      IN[i] = d < 1 ? 1 : 0;
      RING[i] = d > .84f && d < .955f ? 1 : 0;
    }
  }

  private final int[] back, front, one;
  /** see RULES */
  private String rule = "";

  /**
   * back, front, one = the layers, if it has any. Nothing is worked out before somebody wants another edition than the
   * ordinary one.
   */
  Parts(int[] whole, int[] back, int[] front, int[] one) {
    this.whole = whole;
    this.back = back;
    this.front = front;
    this.one = one;
  }

  /**
   * Icons for which the arithmetic is not good enough: leave = the figure keeps its own black and white in the dark; a
   * number = the symbol of ours that stands for it in white; take = it gets the colour of its ground; open = one can
   * see through its holes; turn = black and white change places (keys).
   */
  private static final Map<String, String> RULES = Map.of("com.android.camera", "leave " + Signs.CAMERA,
      "com.snapchat.android", "take", "com.google.android.apps.docs", "open", "com.miui.calculator", "turn");

  Parts by(String pkg) {
    rule = RULES.getOrDefault(pkg, "");
    return this;
  }

  private boolean sorted;

  private void sort() {
    if (sorted) return;
    sorted = true;
    if (one != null) {
      float[] m = new float[N];
      for (int i = 0; i < N; i++)
        m[i] = (one[i] >>> 24) / 255f;
      float c = share(m);
      if (c > .02f && c < .72f) mono = m;
    }
    float n = 0, c = 0, pale = 0, ring = 0;
    for (int i = 0; i < N; i++) {
      if (RING[i] > 0) {
        ring++;
        if (light(whole[i]) > .93f && sat(whole[i]) < .06f) pale++;
      }
      if (front != null && IN[i] > 0) {
        n++;
        c += (front[i] >>> 24) / 255f;
      }
    }
    boolean good = front != null && c / n > .015f && c / n < .80f;
    if (!good || pale > .8f * ring)
      part(); // on a white ground white parts of the figure are holes, whichever layer they are in
    if (figure == null && good) {
      figure = front;
      ground = back;
      boolean[] free = new boolean[N];
      for (int i = 0; i < N; i++)
        free[i] = front[i] >>> 24 < 128;
      reach(free);
    }
  }

  private static float share(float[] a) {
    float c = 0, n = 0;
    for (int i = 0; i < N; i++)
      if (IN[i] > 0) {
        n++;
        c += a[i];
      }
    return c / n;
  }

  private static float r(int c) { return (c >> 16 & 255) / 255f; }

  private static float g(int c) { return (c >> 8 & 255) / 255f; }

  private static float b(int c) { return (c & 255) / 255f; }

  private static float light(int c) { return .3f * r(c) + .59f * g(c) + .11f * b(c); }

  private static float sat(int c) {
    float x = Math.max(r(c), Math.max(g(c), b(c))), n = Math.min(r(c), Math.min(g(c), b(c)));
    return x <= 0 ? 0 : (x - n) / Math.max(.18f, x);
  }

  private static int rgb(float a, float r, float g, float b) {
    return Math.round(255 * Scene.cl(a)) << 24 | Math.round(255 * Scene.cl(r)) << 16
        | Math.round(255 * Scene.cl(g)) << 8 | Math.round(255 * Scene.cl(b));
  }

  private static float step(float a, float b, float x) {
    float t = Scene.cl((x - a) / (b - a));
    return t * t * (3 - 2 * t);
  }

  // ---- taking it apart
  // -----------------------------------------------------------------------------------------------
  private static final int TERMS = 6;

  private static void terms(int i, double[] t) {
    double x = (i % S) / 96.0 - 1, y = (i / S) / 96.0 - 1;
    t[0] = 1;
    t[1] = x;
    t[2] = y;
    t[3] = x * x;
    t[4] = y * y;
    t[5] = x * y;
  }

  private void part() {
    if (!part(false)) scene = part(true);
  }

  /** sky = only the upper part of the edge has one colour: a landscape, which stands on the lower edge. */
  private boolean scene;

  private boolean part(boolean sky) {
    float[] edge = RING.clone();
    if (sky)
      for (int i = N * 42 / 100; i < N; i++)
        edge[i] = 0;
    double[][] k = new double[3][TERMS];
    float[] w = new float[N];
    int[] sort = new int[256];
    for (int ch = 0; ch < 3; ch++) {
      Arrays.fill(sort, 0);
      int n = 0;
      for (int i = 0; i < N; i++)
        if (edge[i] > 0) {
          sort[whole[i] >> 16 - 8 * ch & 255]++;
          n++;
        }
      int m = 0;
      for (int s = 0; s < n / 2; m++)
        s += sort[m];
      k[ch][0] = (m - 1) / 255.0;
    }
    float[] d = new float[N];
    for (int round = 0; round < 9; round++) {
      away(k, d);
      boolean all = round > 5;
      float soft = all ? .035f : .05f;
      for (int i = 0; i < N; i++) {
        float q = d[i] / soft;
        w[i] = IN[i] > 0 && (all ? d[i] < .09f : edge[i] > 0) ? 1 / (1 + q * q * q * q) : 0;
      }
      if (!fit(k, w, all ? TERMS : 3)) return false;
    }
    away(k, d);
    float ring = 0, fits = 0;
    for (int i = 0; i < N; i++)
      if (edge[i] > 0) {
        ring++;
        if (d[i] < .075f) fits++;
      }
    if (fits < (sky ? .8f : .62f) * ring) return false;
    boolean[] free = new boolean[N];
    for (int i = 0; i < N; i++)
      free[i] = d[i] < .055f;
    reach(free);
    int[] own = new int[N], line = new int[N];
    Arrays.fill(own, -1);
    int from = 0, to = 0;
    for (int i = 0; i < N; i++)
      if (far[i] >= 3) {
        own[i] = i;
        line[to++] = i;
      }
    while (from < to) {
      int i = line[from++], x = i % S;
      for (int j : new int[] {i - S, i + S, x > 0 ? i - 1 : -1, x < S - 1 ? i + 1 : -1})
        if (j >= 0 && j < N && own[j] < 0 && far[j] > 0) {
          own[j] = own[i];
          line[to++] = j;
        }
    }
    int[] near = widest(d, 3);
    float[] a = new float[N];
    double[] t = new double[TERMS];
    int[] fig = new int[N], gr = new int[N];
    for (int i = 0; i < N; i++) { // right at the edge a pixel is a mixture of the ground and of the nearest one that is
                                  // solid; further in it is what it is, unless it is a hole
      terms(i, t);
      int c = whole[i],
          f = own[i] >= 0 && Math.abs(own[i] % S - i % S) + Math.abs(own[i] / S - i / S) < 6 ? whole[own[i]]
                                                                                             : whole[near[i]];
      float gg = 0, gp = 0;
      float[] g = new float[3];
      for (int ch = 0; ch < 3; ch++) {
        double v = 0;
        for (int j = 0; j < TERMS; j++)
          v += k[ch][j] * t[j];
        g[ch] = Scene.cl((float) v);
        float u = (f >> 16 - 8 * ch & 255) / 255f - g[ch];
        gg += u * u;
        gp += ((c >> 16 - 8 * ch & 255) / 255f - g[ch]) * u;
      }
      float q = Scene.cl(gp / Math.max(1e-4f, gg));
      if (far[i] >= 3) {
        f = c;
        q = step(.03f, .10f, d[i]);
      }
      a[i] = far[i] == 0 ? 0 : q < .04f ? 0 : q > .96f ? 1 : q;
      gr[i] = rgb(1, g[0], g[1], g[2]);
      fig[i] = Math.round(255 * a[i]) << 24 | f & 0xFFFFFF;
    }
    float c = share(a);
    if (c < .015f || c > .82f) return false;
    figure = fig;
    ground = gr;
    return true;
  }

  /**
   * How many steps it is from here to the outside, up to 9; 0 = it is outside. Holes that the figure closes in count
   * as part of it (a white flash in a blue bubble), unless they are large (the inside of a ring).
   */
  private byte[] far;

  private void reach(boolean[] free) {
    int[] line = new int[N];
    byte[] f = new byte[N];
    Arrays.fill(f, (byte) 9);
    int from = 0, to = 0;
    for (int i = 0; i < N; i++)
      if (free[i] && IN[i] > 0 && RING[i] > 0 || IN[i] == 0) {
        f[i] = 0;
        line[to++] = i;
      }
    to = flood(free, f, line, from, to);
    boolean[] seen = new boolean[N];
    int[] own = new int[N];
    for (int i = 0; i < N; i++)
      if (free[i] && f[i] != 0 && !seen[i]) {
        int n = 0, m = 0;
        own[n++] = i;
        seen[i] = true;
        while (m < n) {
          int o = own[m++], x = o % S;
          for (int j : new int[] {o - S, o + S, x > 0 ? o - 1 : -1, x < S - 1 ? o + 1 : -1})
            if (j >= 0 && j < N && free[j] && f[j] != 0 && !seen[j]) {
              seen[j] = true;
              own[n++] = j;
            }
        }
        if (n > .14f * N || rule.equals("open"))
          for (int j = 0; j < n; j++) {
            f[own[j]] = 0;
            line[to++] = own[j];
          }
      }
    from = 0;
    while (from < to) {
      int i = line[from++], x = i % S;
      if (f[i] >= 8) continue;
      for (int j : new int[] {i - S, i + S, x > 0 ? i - 1 : -1, x < S - 1 ? i + 1 : -1})
        if (j >= 0 && j < N && f[j] == 9) {
          f[j] = (byte) (f[i] + 1);
          line[to++] = j;
        }
    }
    far = f;
  }

  private static int flood(boolean[] free, byte[] f, int[] line, int from, int to) {
    while (from < to) {
      int i = line[from++], x = i % S;
      for (int j : new int[] {i - S, i + S, x > 0 ? i - 1 : -1, x < S - 1 ? i + 1 : -1})
        if (j >= 0 && j < N && free[j] && f[j] != 0) {
          f[j] = 0;
          line[to++] = j;
        }
    }
    return to;
  }

  private void away(double[][] k, float[] d) {
    double[] t = new double[TERMS];
    for (int i = 0; i < N; i++) {
      terms(i, t);
      float m = 0;
      for (int ch = 0; ch < 3; ch++) {
        double v = 0;
        for (int j = 0; j < TERMS; j++)
          v += k[ch][j] * t[j];
        m = Math.max(m, Math.abs((whole[i] >> 16 - 8 * ch & 255) / 255f - Scene.cl((float) v)));
      }
      d[i] = m;
    }
  }

  private boolean fit(double[][] k, float[] w, int n) {
    double[][] m = new double[n][n + 3];
    double[] t = new double[TERMS];
    for (int i = 0; i < N; i++) {
      if (w[i] < .01f) continue;
      terms(i, t);
      for (int a = 0; a < n; a++) {
        double q = w[i] * t[a];
        for (int b = 0; b < n; b++)
          m[a][b] += q * t[b];
        for (int ch = 0; ch < 3; ch++)
          m[a][n + ch] += q * (whole[i] >> 16 - 8 * ch & 255) / 255.0;
      }
    }
    for (int a = 0; a < n; a++) {
      m[a][a] += 1e-3;
      int p = a;
      for (int b = a + 1; b < n; b++)
        if (Math.abs(m[b][a]) > Math.abs(m[p][a])) p = b;
      double[] s = m[a];
      m[a] = m[p];
      m[p] = s;
      if (Math.abs(m[a][a]) < 1e-6) return false;
      for (int b = 0; b < n; b++)
        if (b != a) {
          double q = m[b][a] / m[a][a];
          for (int c = a; c < n + 3; c++)
            m[b][c] -= q * m[a][c];
        }
    }
    for (int ch = 0; ch < 3; ch++) {
      Arrays.fill(k[ch], 0);
      for (int a = 0; a < n; a++)
        k[ch][a] = m[a][n + ch] / m[a][a];
    }
    return true;
  }

  /** Where, within r pixels, it differs most from the ground: what is solid there. */
  private static int[] widest(float[] v, int r) {
    int[] a = new int[N], b = new int[N];
    for (int y = 0; y < S; y++)
      for (int x = 0; x < S; x++) {
        int m = y * S + x;
        for (int k = Math.max(0, x - r); k <= Math.min(S - 1, x + r); k++)
          if (v[y * S + k] > v[m] + .002f) m = y * S + k;
        a[y * S + x] = m;
      }
    for (int y = 0; y < S; y++)
      for (int x = 0; x < S; x++) {
        int m = a[y * S + x];
        for (int k = Math.max(0, y - r); k <= Math.min(S - 1, y + r); k++)
          if (v[a[k * S + x]] > v[m] + .002f) m = a[k * S + x];
        b[y * S + x] = m;
      }
    return b;
  }

  // ---- putting it together again
  // -------------------------------------------------------------------------------------
  int[] make(int kind) {
    if (kind != FULL) sort();
    return kind == NIGHT ? night() : kind == BARE ? bare() : whole;
  }

  private float mean(int[] of, float[] by, boolean colour) {
    float s = 0, n = 0;
    for (int i = 0; i < N; i++)
      if (IN[i] > 0) {
        float w = by == null ? 1 : by[i];
        n += w;
        s += w * (colour ? sat(of[i]) : light(of[i]));
      }
    return n == 0 ? 0 : s / n;
  }

  /** Bright enough to be seen on the dark plate: first more light, then less colour. */
  private static int lift(int c, float least) {
    float l = light(c);
    if (l >= least) return c;
    float r = r(c), g = g(c), b = b(c), m = Math.max(.004f, Math.max(r, Math.max(g, b))),
          k = Math.min(1 / m, least / Math.max(.004f, l));
    r *= k;
    g *= k;
    b *= k;
    l = .3f * r + .59f * g + .11f * b;
    if (l < least) {
      float t = (least - l) / (1 - l);
      r += (1 - r) * t;
      g += (1 - g) * t;
      b += (1 - b) * t;
    }
    return rgb(1, r, g, b);
  }

  /** The dark plate, lighter at the top. */
  static int plate(int y) {
    float t = step(0, 1, y / (S - 1f)), v = Scene.mix(0x31, 0x14, t) / 255;
    return rgb(1, v, v, v * 1.03f);
  }

  /**
   * The figure on a dark plate. A plain white glyph takes over the colour of its ground, a plain black one turns white,
   * everything else keeps its colours, white included. A landscape gets a night sky. And it is lit: from above, with a
   * fine bright line on its upper edges, and a little of its colour falls on the plate around it.
   */
  private int[] night() {
    int[] o = new int[N];
    float gl = figure == null ? 0 : mean(ground, null, false), gs = figure == null ? 0 : mean(ground, null, true);
    if (figure == null) {
      float l = mean(whole, null, false), k = l > .62f ? .64f : l > .3f ? .80f : 1;
      for (int i = 0; i < N; i++)
        o[i] = rgb(1, r(whole[i]) * k, g(whole[i]) * k, b(whole[i]) * k);
      return o;
    }
    float white = 0, black = 0, all = 0;
    for (int i = 0; i < N; i++)
      if (IN[i] > 0) {
        int c = figure[i];
        float a = (c >>> 24) / 255f, p = a * (1 - step(.14f, .34f, sat(c)));
        all += a;
        if (light(c) > .70f) white += p;
        if (light(c) < .3f) black += p;
      }
    boolean take = !scene && gs > .22f && (rule.equals("take") || white > .86f * all || black > .86f * all),
            keys = rule.equals("turn"),
            turn = !take && !keys && gl > .5f && black > .55f * all && !rule.startsWith("leave");
    int base = middle(ground);
    float[] a = new float[N];
    int[] col = new int[N];
    if (gl < .17f && gs < .3f) {
      sort();
      for (int i = 0; i < N; i++) {
        int u = plate(i / S), c = whole[i], g = ground[i];
        float k = 1 - (figure[i] >>> 24) / 255f;
        o[i] = rgb(1, r(c) + k * (r(u) - r(g)), g(c) + k * (g(u) - g(g)), b(c) + k * (b(u) - b(g)));
      }
      return o;
    } // it is a dark one already: only the plate becomes the same as everywhere
    boolean[] low = sunk();
    for (int i = 0; i < N; i++) {
      int c = figure[i];
      a[i] = (c >>> 24) / 255f;
      if (!take && !turn && far[i] >= 3) {
        a[i] = 1;
        c = whole[i];
      }
      float l = light(c), plain = 1 - step(.14f, .34f, sat(c)), y = i / S / (float) S;
      if (take) {
        int g = vivid(blend(base, ground[i], step(.6f, 1, sat(ground[i]) / gs)));
        float v = white > black ? .12f + .88f * l : 1 - .75f * l;
        if (white > black) a[i] *= 1 - plain * (1 - step(.12f, .55f, l));
        c = blend(c, rgb(1, r(g) * v, g(g) * v, b(g) * v), plain);
      } else if (turn || keys) {
        float v = keys ? .96f - .69f * l : .97f - .85f * l;
        c = blend(c, rgb(1, v, v, v), plain);
      }
      if (low[i] && !keys && !rule.startsWith("leave")) c = lift(c, .34f);
      float s = (scene ? .90f : 1.05f) - .13f * step(.1f, .95f, y);
      col[i] = rgb(1, r(c) * s, g(c) * s, b(c) * s);
    }
    float[][] glow = new float[3][N];
    for (int i = 0; i < N; i++)
      if (IN[i] > 0) {
        glow[0][i] = r(col[i]) * a[i];
        glow[1][i] = g(col[i]) * a[i];
        glow[2][i] = b(col[i]) * a[i];
      }
    for (int ch = 0; ch < 3; ch++)
      glow[ch] = soft(soft(glow[ch], 14), 9);
    for (int i = 0; i < N; i++) {
      int y = i / S, u = plate(y);
      if (scene) u = blend(u, rgb(1, r(ground[i]) * .30f, g(ground[i]) * .30f, b(ground[i]) * .34f), .85f);
      float k = scene ? .10f : .17f, hi = y < 3 ? 0 : .26f * Math.max(0, a[i] - a[i - 2 * S]);
      u = rgb(1, r(u) + k * glow[0][i], g(u) + k * glow[1][i], b(u) + k * glow[2][i]);
      int c = col[i];
      o[i] = blend(u, rgb(1, r(c) + hi * (1 - r(c)), g(c) + hi * (1 - g(c)), b(c) + hi * (1 - b(c))), a[i]);
    }
    return o;
  }

  /**
   * Dark parts of the figure that touch the plate and would be lost on it. One that lies on something bright (a mouth
   * in a white face) may stay dark.
   */
  private boolean[] sunk() {
    boolean[] dark = new boolean[N], o = new boolean[N];
    int[] line = new int[N];
    int from = 0, to = 0;
    for (int i = 0; i < N; i++) {
      dark[i] = figure[i] >>> 24 > 60 && light(figure[i]) < .34f;
      if (dark[i] && far[i] < 4) {
        o[i] = true;
        line[to++] = i;
      }
    }
    while (from < to) {
      int i = line[from++], x = i % S;
      for (int j : new int[] {i - S, i + S, x > 0 ? i - 1 : -1, x < S - 1 ? i + 1 : -1})
        if (j >= 0 && j < N && dark[j] && !o[j]) {
          o[j] = true;
          line[to++] = j;
        }
    }
    return o;
  }

  /** As bright as this colour can be without getting paler: on a dark plate it is the only light there is. */
  private static int vivid(int c) {
    float m = Math.max(.004f, Math.max(r(c), Math.max(g(c), b(c)))), k = Math.min(1.35f, Math.max(1, .88f / m));
    return lift(rgb(1, r(c) * k, g(c) * k, b(c) * k), .36f);
  }

  /** The mean colour. */
  private static int middle(int[] p) {
    float r = 0, g = 0, b = 0, n = 0;
    for (int i = 0; i < N; i++)
      if (IN[i] > 0) {
        n++;
        r += r(p[i]);
        g += g(p[i]);
        b += b(p[i]);
      }
    return rgb(1, r / n, g / n, b / n);
  }

  private static int blend(int a, int b, float t) {
    return rgb(1, Scene.mix(r(a), r(b), t), Scene.mix(g(a), g(b), t), Scene.mix(b(a), b(b), t));
  }

  /**
   * Only the figure, in white, more or less solid: what stands out most is white, the rest keeps its distance from it.
   * See-through everywhere else.
   */
  private int[] bare() {
    float[] m = mono;
    int cut = rule.indexOf(' ');
    if (cut > 0) {
      Bitmap b = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
      Signs.draw(new Canvas(b), Integer.parseInt(rule.substring(cut + 1)), S / 2f, S / 2f, S * .62f, 0xFFFFFFFF, 1);
      int[] p = new int[N];
      b.getPixels(p, 0, S, 0, 0, S, S);
      m = new float[N];
      for (int i = 0; i < N; i++)
        m[i] = (p[i] >>> 24) / 255f;
    }
    if (m == null && figure != null) {
      m = new float[N];
      float[] k = new float[N];
      int[] sort = new int[101];
      int n = 0, base = middle(ground);
      for (int i = 0; i < N; i++) {
        int c = figure[i];
        k[i] = Math.max(Math.abs(light(c) - light(base)),
            .8f * Math.max(Math.abs(r(c) - r(base)), Math.max(Math.abs(g(c) - g(base)), Math.abs(b(c) - b(base)))));
        if (IN[i] > 0 && c >>> 24 > 150) {
          sort[Math.round(100 * Scene.cl(k[i]))]++;
          n++;
        }
      }
      int top = 100;
      for (int s = 0; top > 1 && s < n * .12f; top--)
        s += sort[top];
      for (int i = 0; i < N; i++) {
        float t = Scene.cl(k[i] * 100 / top);
        m[i] = (figure[i] >>> 24) / 255f * (.43f + .57f * t * t) * step(.04f, Math.min(.12f, .5f * top / 100), k[i]);
      }
    } /* a glow runs out instead of ending in an edge */
    if (m == null) {
      m = new float[N];
      float lo = 1, hi = 0, edge = 0, n = 0;
      for (int i = 0; i < N; i++)
        if (IN[i] > 0) {
          float l = light(whole[i]);
          lo = Math.min(lo, l);
          hi = Math.max(hi, l);
          if (RING[i] > 0) {
            edge += l;
            n++;
          }
        }
      boolean turn = hi > lo && (edge / n - lo) / (hi - lo) > .5f;
      for (int i = 0; i < N; i++) {
        float t = hi > lo ? (light(whole[i]) - lo) / (hi - lo) : 1;
        m[i] = turn ? 1 - t : t;
      }
    }
    float[] low = soft(m, 4);
    int[] o = new int[N];
    for (int i = 0; i < N;
        i++) { // a second, thinner piece of glass on the plate: a little shadow below it, and light from above on both
      int y = i / S;
      float a = Scene.cl(m[i]) * .97f, s = i >= 4 * S ? low[i - 4 * S] * .20f * (1 - a) : 0,
            up = .13f * (1 - step(0, .55f, y / (float) S)) * (1 - a), v = 1 - .10f * step(.25f, 1, y / (float) S),
            all = a + s + up;
      o[i] =
          all < .004f ? 0 : rgb(all, (a * v + up) / all, (a * v + up) / all, (a * Math.min(1, v + .015f) + up) / all);
    }
    return o;
  }

  /** Out of focus, for shadow and glow. */
  private static float[] soft(float[] v, int r) {
    float[] a = v;
    float n = 2 * r + 1;
    for (int k = 0; k < 2; k++)
      for (int turn = 0; turn < 2; turn++) {
        float[] b = new float[N];
        for (int y = 0; y < S; y++) {
          float s = 0;
          for (int x = -r; x < S; x++) {
            if (x + r < S) s += turn == 0 ? a[y * S + x + r] : a[(x + r) * S + y];
            if (x > r) s -= turn == 0 ? a[y * S + x - r - 1] : a[(x - r - 1) * S + y];
            if (x >= 0) {
              if (turn == 0) b[y * S + x] = s / n;
              else b[x * S + y] = s / n;
            }
          }
        }
        a = b;
      }
    return a;
  }

  /** For the tool that shows them side by side (tests/icons). */
  String how() {
    sort();
    return (mono != null ? "own " : "") + (figure == null ? "whole" : scene ? "landscape" : "parted");
  }
}

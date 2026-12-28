package io.github.mehdii000.hilarios;

import android.graphics.*;

/**
 * What the switcher shows of an app its owner has locked: the app behind a pane of our glass (Glass.CORE), so far out
 * of focus that no word, number or face can be made out, with a small lock on it. The glass forms from the finger that
 * lets go of the card, and clears up while a tapped card grows, so that nobody has to wait for it. An iPhone has
 * nothing like it, the motion is ours. Kept in memory only, and nothing sharp: that part lasts as long as the card is
 * in the hand (thaw).
 */
final class Frost {
  private static final int PW = Deck.PW, PH = Deck.PH, S = 72;

  /** The finished pane, and the same without its edge, for a card larger than usual. */
  private final Bitmap pane;
  final Bitmap plain;
  private final BitmapShader paneS, plainS;
  /** The app as it is, and slightly out of focus. */
  private BitmapShader clean, mid;

  /** The app is bright in the middle: then the lock is dark, as Apple does it. */
  private final boolean bright;

  private Frost(Bitmap pane, Bitmap plain, Bitmap clean, Bitmap mid, boolean bright) {
    this.bright = bright;
    this.pane = pane;
    this.plain = plain;
    paneS = tex(pane);
    plainS = tex(plain);
    this.clean = tex(clean);
    this.mid = tex(mid);
  }

  boolean sharp() { return clean != null; }

  void thaw() {
    if (clean == null) return;
    clean = mid = null;
    FORM.setInputShader("clean", plainS);
    FORM.setInputShader("mid", plainS);
    form.setShader(null); /* or the last picture would live on in there */
  }

  private static BitmapShader tex(Bitmap b) {
    BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    s.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
    Matrix m = new Matrix();
    m.setScale(PW / (float) b.getWidth(), PH / (float) b.getHeight());
    s.setLocalMatrix(m);
    return s;
  }

  // ---- making it: only on the one worker thread (Library.work) -----------------------------------------------
  /** The last bit is a little noise, less than anybody can see: without it such soft colours show stripes. */
  private static final String LOOK = "uniform shader near; uniform shader wide; uniform float share;" + Glass.TONE
      + ("half3 look(float2 p, float2 o) { return mix(near.eval(p - o).rgb, wide.eval(p).rgb, half(share)); } half4 "
          + "body(half3 v, float2 p) { return half4(toned(v) + half(fract(sin(dot(p, float2(12.9898, 78.233))) * "
          + "43758.5) - .5) / 170, 1); } half plain(float2 p) { return 0; }");
  private static final RuntimeShader GLASS = new RuntimeShader(LOOK + Glass.CORE),
                                     FLAT = new RuntimeShader(
                                         LOOK + "half4 main(float2 p) { return body(look(p, float2(0)), p); }");
  private static final float SHARE = .34f;

  /** brighter than the glass of a menu: a white app may stay a bright one */
  private static final float KIND = .6f;

  /**
   * shot = the screen, or the small picture of it a card already had. top = height of the status bar. Null if it
   * fails, or if Android gave a black picture because the app allows none.
   */
  static Frost make(Bitmap shot, int top) {
    Bitmap clean = shot.getWidth() == Size.px(PW) ? shot : Glass.small(shot, Size.px(PW), Size.px(PH), top),
           mid = clean == null ? null : Soft.blur(clean, 270, 600, 3.2f),
           a = mid == null ? null : Soft.blur(mid, 135, 300, 3.4f),
           near = a == null ? null : Soft.blur(a, S, S * PH / PW, 3.8f),
           wide = near == null ? null : Soft.blur(near, S / 2, S * PH / PW / 2, 3.6f),
           look = wide == null ? null : near.copy(Bitmap.Config.ARGB_8888, false);
    if (look == null) return null;
    boolean black = true;
    for (int y = S / 8; black && y < look.getHeight(); y += 5)
      for (int x = 2; x < S; x += 5)
        if ((look.getPixel(x, y) & 0xF8F8F8) != 0) {
          black = false;
          break;
        }
    if (black) return null;
    float l = 0;
    for (int y = 74; y < 87; y++)
      for (int x = 30; x < 42; x++)
        l += Style.light(look.getPixel(x, y)) / 156;
    float[] t = Glass.tone(KIND);
    boolean bright = t[0] + l * (t[1] - t[2] * l) > .60f;
    RectF all = new RectF(0, 0, PW, PH);
    Glass.shape(GLASS, all, Stage.round(PW), KIND, 1, 0, 1);
    GLASS.setFloatUniform("cor", Stage.round(PW));
    GLASS.setFloatUniform("pw", 2); /* the corners of a card are true arcs, like those of the screen */
    FLAT.setFloatUniform("tone", Glass.tone(KIND));
    for (RuntimeShader s : new RuntimeShader[] {GLASS, FLAT}) {
      s.setInputShader("near", tex(near));
      s.setInputShader("wide", tex(wide));
      s.setFloatUniform("share", SHARE);
    }
    Paint g = new Paint(), f = new Paint();
    g.setShader(GLASS);
    f.setShader(FLAT);
    RenderNode n = new RenderNode("pane");
    n.setPosition(0, 0, PW, PH);
    Canvas c = n.beginRecording();
    c.drawRect(all, f); /* also outside its corners: a card that grows has other ones */
    c.drawRect(all, g);
    n.endRecording();
    Bitmap pane = Glass.shoot(n, PW, PH, null);
    n = new RenderNode("plain");
    n.setPosition(0, 0, 135, 300);
    c = n.beginRecording();
    c.scale(135f / PW, 300f / PH);
    c.drawRect(all, f);
    n.endRecording();
    Bitmap plain = Glass.shoot(n, 135, 300, null);
    if (pane == null || plain == null) return null;
    Frost o = new Frost(pane, plain, clean, mid, bright);
    if (!warm) {
      warm = true;
      o.warm();
    }
    return o;
  }

  /** The motion once where nobody sees it: preparing a shader takes the chip a few pictures' time. */
  private static boolean warm;

  private void warm() {
    RuntimeShader f = new RuntimeShader(FORMING);
    f.setInputShader("clean", tex(plain));
    f.setInputShader("mid", tex(plain));
    f.setInputShader("pane", tex(plain));
    RenderNode n = new RenderNode("warm");
    n.setPosition(0, 0, 60, 60);
    Canvas c = n.beginRecording();
    Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
    f.setFloatUniform("at", 30, 30);
    f.setFloatUniform("go", 20);
    f.setFloatUniform("glow", 1);
    q.setShader(f);
    c.drawRoundRect(0, 0, 60, 60, 9, 9, q);
    n.endRecording();
    Glass.shoot(n, 60, 60, null);
  }

  // ---- showing it: motion thread ------------------------------------------------------------------------------
  /**
   * The edge of the glass while it runs over the card: it bends and shines like every other edge of our glass, with a
   * gleam at one place and at the one opposite, and throws a little shadow on what is not covered. at = where it began,
   * go = how far it has come.
   */
  private static final String EDGE =
      "uniform float2 at; uniform float go; uniform float glow; half shine(float2 n, float u, half3 v) { float e = "
      + "dot(n, float2(.42, .907)); e *= e; return half(glow * (.07 + .72 * e * e * e) * exp(-u / 3.4)) * (1 - .55 * "
      + "dot(v, half3(.3, .59, .11))); } half dim(float u) { return half(.21 * glow * exp(u / 11)); }";
  private static final String FORMING = "uniform shader clean; uniform shader mid; uniform shader pane;" + EDGE
      + ("half4 main(float2 p) { float2 v = p - at; float d = length(v), u = go - d; if (u <= 0) return "
          + "half4(clean.eval(p).rgb * (1 - dim(u)), 1); if (u >= 300) return pane.eval(p); float2 n = v / max(d, 1), "
          + "q "
          + "= p - n * 36 * exp(-u / 26); half3 c = u < 120 ? mix(clean.eval(q).rgb, mid.eval(q).rgb, "
          + "half(smoothstep(0, 90, u))) : mix(mid.eval(q).rgb, pane.eval(q).rgb, half(smoothstep(120, 300, u))); "
          + "return half4(min(c + shine(n, u, c), half3(1)), 1); }");
  private static final RuntimeShader FORM = new RuntimeShader(FORMING);
  private static final Paint form = new Paint(Paint.ANTI_ALIAS_FLAG),
                             p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG),
                             body = new Paint(Paint.ANTI_ALIAS_FLAG), bow = new Paint(Paint.ANTI_ALIAS_FLAG);
  static {
    bow.setStyle(Paint.Style.STROKE);
    bow.setStrokeWidth(8);
  }
  private static final RectF all = new RectF(0, 0, PW, PH);
  private static final Path hook = new Path();

  private static float far(float x, float y) { return (float) Math.hypot(Math.max(x, PW - x), Math.max(y, PH - y)); }

  /**
   * ice = how much of the glass has formed; x, y = where that began, on the card. clear = how much of the app behind
   * our sheet shows through already; still = how far the blurred picture has moved to where that app really is, so that
   * nothing is seen twice. sign = how much of the lock shows.
   */
  void draw(Canvas c, RectF r, float rad, float al, ColorFilter shade, float ice, float clear, float still, float x,
      float y, float sign) {
    float z = r.width() / PW, k = rad / z;
    c.save();
    c.translate(r.left, r.top);
    c.scale(z, z);
    all.bottom = r.height() / z;
    BlendMode way = clear > 0 ? BlendMode.SRC : null;
    al *= 1 - clear;
    form.setBlendMode(way);
    p.setBlendMode(
        way); // SRC: what lies under the card is wiped away, so that the app behind our sheet shows through it
    if (ice < 1 && clean != null) {
      FORM.setInputShader("clean", clean);
      FORM.setInputShader("mid", mid);
      FORM.setInputShader("pane", paneS);
      FORM.setFloatUniform("at", x, y);
      FORM.setFloatUniform("go", (far(x, y) + 300) * ice);
      FORM.setFloatUniform("glow", 1);
      form.setShader(FORM);
      form.setColorFilter(shade);
      form.setAlpha(Math.round(255 * al));
      c.drawRoundRect(all, k, k, form);
    } else {
      float grown = Scene.cl((z - 1.004f) / .10f);
      p.setColorFilter(shade);
      if (grown > 0) {
        fit(r, z, still);
        p.setShader(plainS);
        p.setAlpha(Math.round(255 * al));
        c.drawRoundRect(all, k, k, p);
        p.setBlendMode(null);
      }
      if (grown < 1) {
        p.setShader(paneS);
        p.setAlpha(Math.round(255 * al * (1 - grown)));
        c.drawRoundRect(all, k, k, p);
      }
    }
    float open = Math.max(Scene.cl((z - 1) / .06f), 1 - Soft.smooth((ice - .80f) / .09f)),
          seen = sign * al * Soft.smooth((ice - .5f) / .3f) * Scene.cl((1.15f - z) / .08f);
    if (seen > .01f) lock(c, seen, open, bright ? 0xFF1C1C20 : 0xFFFFFFFF);
    c.restore();
  }

  /**
   * still = 0: the picture grows with its card. 1: it lies where the app lies on the screen, and the card is only a
   * window onto it.
   */
  private void fit(RectF r, float z, float still) {
    float bw = plain.getWidth(), bh = plain.getHeight(), a = 1 - still;
    M.setScale((PW * a + Scene.W / z * still) / bw, (PH * a + Scene.H / z * still) / bh);
    M.postTranslate(-r.left / z * still, -r.top / z * still);
    plainS.setLocalMatrix(M);
  }

  private static final Matrix M = new Matrix();

  /**
   * The lock in the middle. open = its bow is up: it closes when the glass has formed, and opens again when the card
   * is tapped.
   */
  private static void lock(Canvas c, float a, float open, int col) {
    body.setColor(col);
    bow.setColor(col);
    int n = Math.round((col == 0xFFFFFFFF ? 240 : 205) * a);
    body.setAlpha(n);
    bow.setAlpha(n);
    c.save();
    c.translate(PW / 2f, PH / 2f);
    c.scale(1.12f, 1.12f);
    c.translate(-48, -50);
    float up = 11 * open;
    hook.rewind();
    hook.moveTo(33, 42);
    hook.lineTo(33, 29 - up);
    hook.arcTo(33, 14 - up, 63, 44 - up, 180, 180, false);
    hook.lineTo(63, 42 - up);
    c.drawPath(hook, bow);
    c.drawRoundRect(22, 42, 74, 84, 11, 11, body);
    c.restore();
  }
}

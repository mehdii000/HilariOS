package io.github.mehdii000.hilarios;

import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.util.Log;
import android.view.*;

/**
 * "Customize": hold the home screen, Edit, and choose what the icons wear (Style). A sheet of glass at the bottom, and
 * the real home screen above it shows every choice at once; there is no "save". The four pictures go through the very
 * same steps as the icons of your apps. Below them only what the chosen kind needs, and the sheet grows with it. A tap
 * beside it, the cross, back, or pulling it down closes it. Everything here belongs to the main thread and needs
 * Scene's lock.
 */
final class Looks {
  private static final int W = Scene.W, H = Scene.H, IC = Scene.IC, WARM = 0xFFFFF7EC;
  private static final String[] NAMES = {"Default", "Dark", "Clear", "Tinted"}, TWO = {"Always", "Auto"},
                                THREE = {"Light", "Dark", "Auto"};

  /** Seen from the upper edge of the sheet. */
  private static final float SIDE = 30;

  /** clear of the bar for the gestures */
  private static final float LOW = 50, IN = 48, TITLE = 92, TILES = 150, NAME = TILES + IC + 46, BASE = NAME + 74,
                             TRACK = 60, HUE = BASE + 32, FORCE = HUE + 106, DOTS = FORCE + 108, SEG = 96, FOOT = 62,
                             THUMB = 36, DOT = 38, APART = 104;

  private static final Spring open = new Spring(.42f, .90f), pull = new Spring(.34f, .90f);

  /** the two sliders and the colours are there */
  private static final Spring rich = new Spring(.38f, 1);

  /** light, dark, auto */
  private static final Spring seg = new Spring(.38f, 1);

  /** two of them or three */
  private static final Spring three = new Spring(.30f, 1), at = new Spring(.34f, .86f), left = new Spring(.32f, .88f),
                              wide = new Spring(.32f, .88f), hue = new Spring(.13f, 1), force = new Spring(.13f, 1),
                              row = new Spring(.38f, 1), press = new Spring(.22f, .85f);

  /** the picture behind the glass has other icons on it now */
  private static final Spring swap = new Spring(.40f, 1);
  private static final Spring[] ALL = {open, pull, rich, seg, three, at, left, wide, hue, force, row, press, swap};
  private static Soft behind, before;
  /** a colour of the wallpaper is shown this strong, wherever the slider is */
  private static final float FULL = .62f;
  private static boolean up;
  private static Home.Pad pad;
  private static float[] own = {};
  private static final Bitmap[] tiles = new Bitmap[3];

  static boolean up() { return up; }

  // ---- in and out
  // ----------------------------------------------------------------------------------------------------------
  static void open(Home.Pad p) {
    if (up) return;
    pad = p;
    Edit.finish();
    up = true;
    hit = NO;
    eat = false;
    int v = ++visit;
    ready();
    Style.again(Gestures.real(p.getContext()));
    Style.repainted();
    aim();
    if (open.x <= 0) {
      for (Spring s : ALL)
        s.set(s.to);
      press.set(0);
      pull.set(0);
      swap.set(1);
      behind = before = null;
      open.set(0);
    }
    open.to = 1;
    Context c = Gestures.real(p.getContext());
    p.postDelayed(() -> {
      if (up && v == visit) Store.wide(c, true);
    }, 480);
    Log.i("HilariOS", "customize open, " + own.length + " colours in the wallpaper");
    p.run();
  }

  private static int visit;

  /** The four pictures. Takes a moment the first time: done on the side as soon as the menu opens. */
  static synchronized void ready() {
    if (tiles[0] != null) return;
    Parts p = sample();
    for (int k = 2; k >= 0; k--) {
      Bitmap b = Scene.icon(p, k);
      b.prepareToDraw();
      tiles[k] = b;
    }
  }

  static void close() {
    if (!up) return;
    let();
    up = false;
    open.to = 0;
    Store.wide(Gestures.real(pad.getContext()), false);
    ((Home) pad.getContext()).modal();
    Log.i("HilariOS", "customize closed");
    pad.run();
  }

  /** Something else covers the home screen. */
  static void drop() {
    if (up) close();
    open.set(0);
    clear();
  }

  /** Nothing of it stays behind. */
  private static void clear() {
    behind = before = null;
    under.clear();
    above.clear();
  }

  /** That home screen is gone for good. */
  static void forget(Home.Pad p) {
    if (pad == p) {
      drop();
      pad = null;
    }
  }

  /** Another wallpaper, so other colours. */
  static void repainted() {
    if (!up) return;
    own = Style.hues();
    aim();
  }

  /** Where everything goes for what is chosen now. */
  private static void aim() {
    int k = Style.kind;
    at.to = k;
    seg.to = k == Style.DEFAULT ? 0 : 1;
    rich.to = k == Style.TINTED ? 1 : 0;
    row.to = own.length > 0 ? 1 : 0;
    if (hit != HUES) hue.to = Style.hue;
    if (hit != FORCES) force.to = Style.force;
    if (k == Style.DEFAULT) return;
    int n = k == Style.DARK ? 2 : 3;
    float w = 1f / n, l = nth(k) * w;
    if (n != parts || seg.x < .01f) {
      oldLeft = left.x;
      oldWide = wide.x;
      parts = n;
      left.set(l);
      wide.set(w);
      three.to = n - 2;
      if (seg.x < .01f) three.set(three.to);
    }
    left.to = l;
    wide.to = w;
  }

  /**
   * How many there are to choose from, and where the capsule was in the other arrangement: that one fades away where
   * it is.
   */
  private static int parts;
  private static float oldLeft, oldWide;

  private static int nth(int k) { return k == Style.DARK ? Style.tone[k] == Style.AUTO ? 1 : 0 : Style.tone[k]; }

  private static float dots() { return 144 * row.x; }

  private static float seg() { return Scene.mix(BASE, DOTS - 62 + dots(), rich.x); }

  private static float tall() { return Scene.mix(BASE + 4, seg() + SEG + FOOT, seg.x); }

  private static void sheet(RectF o) {
    float h = tall(), y = H - LOW - h + (1 - open.x) * (h + LOW + 30) + (pull.x > 0 ? pull.x : pull.x * .25f);
    o.set(SIDE, y, W - SIDE, y + h + (open.x > 1 ? (open.x - 1) * (h + LOW + 30) : 0));
  }

  static boolean step(float dt) {
    Soft b = Soft.now;
    if (up && b != null && b != behind && b.fits()) {
      before = behind;
      behind = b;
      if (before != null) {
        swap.set(0);
        swap.to = 1;
      }
    }
    boolean busy = false;
    for (Spring s : ALL)
      if (s.x != s.to || s.v != 0) {
        s.step(dt);
        busy |= !s.rest(s == pull ? .3f : .0015f);
      }
    if (!up && open.x <= 0 && behind != null) clear();
    return busy;
  }

  // ---- touch
  // ---------------------------------------------------------------------------------------------------------------
  private static final int NO = 0, OUT = 1, CROSS = 2, BODY = 3, HUES = 4, FORCES = 5, TONE = 6, TILE = 10, COLOUR = 20;
  private static int hit, end, last;
  private static float x0, y0;
  private static boolean moved;
  private static VelocityTracker vt;
  private static final RectF r = new RectF(), q = new RectF();

  private static float mid(int n) { return r.left + 22 + (r.width() - 44) * (n + .5f) / 4; }

  private static float dot(int n) { return r.right - IN - DOT - (own.length - 1 - n) * APART; }

  /** What is seen there now, also while the sheet still grows. */
  private static int aim(float x, float y) {
    sheet(r);
    if (!r.contains(x, y)) return OUT;
    y -= r.top;
    if (x > r.right - 170 && y < 150) return CROSS;
    if (y > TILES - 24 && y < NAME + 46)
      return TILE + Math.max(0, Math.min(3, (int) ((x - r.left - 22) / (r.width() - 44) * 4)));
    if (seg.to == 0) return BODY;
    float s = seg();
    if (y > s - 14)
      return seg.x > .6f && Math.abs(three.x - three.to) < .3f && y < s + SEG + 30 && x > r.left + 20
              && x < r.right - 20
          ? TONE
          : BODY;
    if (rich.to == 1 && rich.x > .7f) {
      if (Math.abs(y - HUE) < 52) return HUES;
      if (Math.abs(y - FORCE) < 52) return FORCES;
      if (own.length > 0 && Math.abs(y - DOTS) < 56)
        for (int n = 0; n < own.length; n++)
          if (Math.abs(x - dot(n)) < APART / 2) return COLOUR + n;
    }
    return BODY;
  }

  /**
   * This finger came down on the sheet, or while it was there: nothing behind it gets to know, also not while the
   * sheet is still leaving.
   */
  private static boolean eat;

  static boolean mine(MotionEvent e) {
    if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
      eat = up;
      if (!up && open.x > .08f) {
        sheet(r);
        eat = r.contains(e.getX(), e.getY());
      }
    }
    return eat || up;
  }

  static void touch(MotionEvent e) {
    float x = e.getX(), y = e.getY();
    if (!up) return;
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        hit = open.x < .6f ? NO : aim(x, y);
        x0 = x;
        y0 = y;
        moved = glued = false;
        end = 0;
        if (vt != null) vt.recycle();
        vt = VelocityTracker.obtain();
        vt.addMovement(e);
        if (hit > BODY || hit == CROSS) {
          last = hit;
          press.to = 1;
        }
        if (hit == HUES || hit == FORCES) slide(x, true);
        break;
      case MotionEvent.ACTION_POINTER_DOWN:
      case MotionEvent.ACTION_CANCEL:
        let();
        break;
      case MotionEvent.ACTION_MOVE:
        if (hit != NO) {
          vt.addMovement(e);
          drag(x, y);
        }
        break;
      case MotionEvent.ACTION_UP:
        if (hit == NO) break;
        vt.addMovement(e);
        drag(x, y);
        int h = hit;
        vt.computeCurrentVelocity(1000, 9000);
        float v = vt.getYVelocity();
        let();
        if (h == BODY && moved) {
          pull.v = v;
          if (pull.x > 170 || pull.x > 20 && v > 700) {
            Buzz.play(Buzz.TICK);
            close();
          }
        } else if (h == CROSS || h == OUT) {
          if (h == CROSS) Buzz.play(Buzz.TAP);
          close();
        } else if (h > BODY) tapped(h, x);
        break;
    }
    pad.run();
  }

  private static void drag(float x, float y) {
    if (hit == HUES || hit == FORCES) {
      slide(x, false);
      return;
    }
    if (!moved && Math.hypot(x - x0, y - y0) > 28) {
      boolean down = Math.abs(y - y0) > Math.abs(x - x0);
      if (hit == TONE && !down) return;
      moved = true;
      press.to = 0;
      hit = down && hit != OUT ? BODY : hit == BODY ? BODY : NO;
      y0 += Math.copySign(Math.min(28, Math.abs(y - y0)), y - y0);
    }
    if (hit == BODY && moved) {
      pull.x = pull.to = y - y0;
      pull.v = 0;
    }
  }

  /** The finger is gone, or does not count any more. */
  private static void let() {
    if (hit == HUES || hit == FORCES) Style.done();
    hit = NO;
    press.to = 0;
    if (up) pull.to = 0;
  }

  /** Something comes first: a call, another app. */
  static void cancel() {
    if (hit != NO) {
      let();
      if (pad != null) pad.run();
    }
  }

  static boolean sliding() { return hit == HUES || hit == FORCES; }

  /** The knob comes to the finger, and from then on it sticks to it. */
  private static boolean glued;

  private static void slide(float x, boolean first) {
    sheet(r);
    float a = r.left + IN + TRACK / 2, v = Scene.cl((x - a) / (r.width() - 2 * IN - TRACK));
    int s = v == 0 ? -1 : v == 1 ? 1 : 0;
    if (s != 0 && s != end && !first) Buzz.play(Buzz.TICK);
    end = s;
    Spring k = hit == HUES ? hue : force;
    glued |= Math.abs(k.x - v) < .03f;
    if (glued) k.set(v);
    else k.to = v;
    boolean far = first && !glued;
    if (hit == HUES) Style.colour(v, Style.force, -1, far);
    else Style.colour(Style.hue, v, Style.from, far);
  }

  private static void tapped(int h, float x) {
    Context c = pad.getContext();
    int k = h >= TILE && h < COLOUR ? h - TILE : Style.kind, t = Style.tone[k];
    if (h == TONE) {
      int n = k == Style.DARK ? 2 : 3,
          i = Math.max(0, Math.min(n - 1, (int) ((x - r.left - IN) / (r.width() - 2 * IN) * n)));
      t = n == 2 ? i == 0 ? Style.NIGHT : Style.AUTO : i;
    }
    if (h >= COLOUR) {
      if (h - COLOUR >= own.length || Style.from == h - COLOUR && Style.hue == own[h - COLOUR] && Style.force >= .35f)
        return;
      Buzz.play(Buzz.TAP);
      Style.colour(own[h - COLOUR], Math.max(.35f, Style.force), h - COLOUR, true);
      Style.done();
    } else {
      if (h != TONE && h < TILE || k == Style.kind && t == Style.tone[k]) return;
      Buzz.play(Buzz.TAP);
      Style.choose(c, k, t);
    }
    aim();
  }

  // ---- drawing
  // -------------------------------------------------------------------------------------------------------------
  private static final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private static final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);

  /**
   * A little weather: it has a ground, something white and something in colour, so one sees what each kind does to an
   * icon.
   */
  private static Parts sample() {
    int s = Parts.S;
    int[] back = Scene.paint(k -> {
      Paint g = new Paint();
      g.setShader(new LinearGradient(0, 0, 0, s, 0xFF1C7DF2, 0xFF7CC4FA, Shader.TileMode.CLAMP));
      k.drawPaint(g);
    }),
          front = Scene.paint(k -> {
            Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
            g.setColor(0xFFFFD02E);
            k.drawCircle(72, 76, 31, g);
            Path c = new Path();
            c.addRoundRect(42, 96, 158, 144, 24, 24, Path.Direction.CW);
            c.addCircle(112, 93, 32, Path.Direction.CW);
            c.addCircle(74, 108, 21, Path.Direction.CW);
            Path one = new Path();
            one.op(c, c, Path.Op.UNION);
            g.setColor(0xFFFFFFFF);
            k.drawPath(one, g);
          });
    return new Parts(Scene.paint(k -> {
      k.drawBitmap(back, 0, s, 0, 0, s, s, true, null);
      k.drawBitmap(front, 0, s, 0, 0, s, s, true, null);
    }),
        back, front, null);
  }

  private static float pressed(int what) { return last == what ? press.x : 0; }

  private static void white(float a) {
    p.setStyle(Paint.Style.FILL);
    p.setColor(0xFFFFFFFF);
    p.setAlpha(Math.round(255 * Scene.cl(a)));
  }

  private static void say(Canvas c, String s, float x, float y, float size, Typeface f, float a, Paint.Align al) {
    tp.setTypeface(f);
    tp.setTextSize(size);
    tp.setTextAlign(al);
    tp.setColor(WARM);
    tp.setAlpha(Math.round(255 * Scene.cl(a)));
    c.drawText(s, x, y, tp);
  }

  /**
   * The glass. While a slider moves or the picture behind it fades, the sheet itself stands still, but everything on
   * it is painted again all the time. Then finished layers of it are used, or the graphics chip would be late (9 ms
   * measured where 8.3 are allowed).
   */
  private static void glass(Canvas c) {
    if (swap.x >= 1) before = null;
    float a = before == null ? 1 : Scene.cl(swap.x);
    boolean still = r.top == wasT && c.isHardwareAccelerated() && (sliding() || before != null);
    wasT = r.top;
    if (before != null)
      if (still) under.draw(c, before, 1);
      else pane(c, before, 1);
    if (still) above.draw(c, behind, a);
    else {
      pane(c, behind, a);
      under.of = above.of = null;
    }
  }

  private static void pane(Canvas c, Soft b, float a) { Glass.over(c, r, 104, Glass.TINTED, a, b, SEEN, .14f); }

  private static float wasT;
  private static final Layer under = new Layer(), above = new Layer();

  private static final class Layer {
    private static final int EDGE = 40; /* room for the shadow around it */
    private final RenderNode n = new RenderNode("sheet");
    private Soft of;
    private Glass.Look look;
    private float top, sun;
    private int l, t;

    void draw(Canvas c, Soft b, float a) {
      if (of == null || of != b || top != r.top || look != Glass.used() || Math.abs(sun - Glass.sunX) > .08f
          || !n.hasDisplayList()) {
        l = (int) r.left - EDGE;
        t = (int) r.top - EDGE;
        n.setPosition(
            0, 0, Size.px((float) Math.ceil(r.width()) + 2 * EDGE), Size.px((float) Math.ceil(r.height()) + 2 * EDGE));
        n.setUseCompositingLayer(true, null);
        RecordingCanvas k = n.beginRecording();
        try {
          Size.on(k);
          k.translate(-l, -t);
          pane(k, b, 1);
        } finally {
          n.endRecording();
        }
        of = b;
        top = r.top;
        look = Glass.used();
        sun = Glass.sunX;
      }
      n.setAlpha(a);
      c.save();
      c.translate(l, t);
      c.scale(1 / Size.K, 1 / Size.K);
      c.drawRenderNode(n);
      c.restore();
    }

    void clear() {
      of = null;
      look = null;
      n.discardDisplayList();
    }
  }

  /** How much of the icons behind it the glass shows. All of it would stain the colours one is choosing. */
  private static final float SEEN = .5f;

  static void draw(Canvas c) {
    if (open.x <= .001f && !up) return;
    sheet(r);
    if (r.top >= H) return;
    glass(c);
    float x = r.right - 84, y = r.top + 78, k = 1 - .06f * pressed(CROSS), t = r.top;
    c.save();
    c.clipRect(r);
    say(c, "Customize", r.centerX(), t + TITLE, 46, Scene.semi, 1, Paint.Align.CENTER);
    white(.16f + .10f * pressed(CROSS));
    c.drawCircle(x, y, 42 * k, p);
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(5.4f);
    p.setStrokeCap(Paint.Cap.ROUND);
    p.setColor(WARM);
    c.drawLine(x - 12, y - 12, x + 12, y + 12, p);
    c.drawLine(x + 12, y - 12, x - 12, y + 12, p);
    float cap = mix(at.x), wd = half(at.x);
    white(.22f);
    c.drawRoundRect(cap - wd, t + NAME - 31, cap + wd, t + NAME + 31, 31, 31, p);
    for (int n = 0; n < 4; n++) {
      float h = IC / 2f * (1 - .05f * pressed(TILE + n)), m = mid(n), v = t + TILES + IC / 2f;
      q.set(m - h, v - h, m + h, v + h);
      white(1);
      Style.icon(c,
          tiles[n == Style.DEFAULT  ? Parts.FULL
                  : n == Style.DARK ? Style.deep(n) ? Parts.NIGHT : Parts.FULL
                                    : Parts.BARE],
          q, p, pressed(TILE + n), Style.dress(n));
      say(c, NAMES[n], m, t + NAME + 12.5f, 36, Scene.med, .82f + .18f * Scene.cl(1 - Math.abs(at.x - n)),
          Paint.Align.CENTER);
    }
    float a = Soft.smooth((rich.x - .25f) / .7f);
    if (a > .004f) {
      c.save();
      c.clipRect(r.left, t, r.right, t + seg() - 16);
      track(c, t + HUE, hue.x, rainbow(), a, pressed(HUES));
      float at = Style.hue;
      int worn = Style.tone(at, 1);
      track(c, t + FORCE, force.x,
          new LinearGradient(r.left + IN, 0, r.right - IN, 0,
              new int[] {Style.mix(worn, 0xFFFFFFFF, .85f), Style.tone(at, .5f), Style.tone(at, 1)}, null,
              Shader.TileMode.CLAMP),
          a, pressed(FORCES));
      if (own.length > 0) {
        say(c, "From Wallpaper", r.left + IN + 4, t + DOTS + 13.5f, 39, Scene.med, a * .92f, Paint.Align.LEFT);
        for (int n = 0; n < own.length; n++)
          colour(c, n, t + DOTS, a);
      }
      c.restore();
    }
    a = Soft.smooth((seg.x - .3f) / .65f);
    if (a > .004f) tones(c, t + seg(), a);
    c.restore();
  }

  /** Between two names the capsule has something of both widths. */
  private static float half(float v) {
    int n = Math.max(0, Math.min(2, (int) v));
    return Scene.mix(name(n), name(n + 1), v - n);
  }

  private static float name(int n) {
    tp.setTypeface(Scene.med);
    tp.setTextSize(36);
    return tp.measureText(NAMES[n]) / 2 + 24;
  }

  private static float mix(float v) { return mid(0) + (mid(1) - mid(0)) * v; }

  private static LinearGradient rain;
  private static float rainF, rainX;

  private static LinearGradient rainbow() {
    float f = .72f + .28f * Style.force;
    if (rain == null || f != rainF || rainX != r.left) {
      rainF = f;
      rainX = r.left;
      int[] v = new int[13];
      for (int i = 0; i < 13; i++)
        v[i] = Style.tone(i / 12f, f);
      rain =
          new LinearGradient(r.left + IN + TRACK / 2, 0, r.right - IN - TRACK / 2, 0, v, null, Shader.TileMode.CLAMP);
    }
    return rain;
  }

  private static void track(Canvas c, float y, float v, Shader s, float a, float pressed) {
    p.setStyle(Paint.Style.FILL);
    p.setColor(0xFFFFFFFF);
    p.setShader(s);
    p.setAlpha(Math.round(255 * a));
    c.drawRoundRect(r.left + IN, y - TRACK / 2, r.right - IN, y + TRACK / 2, TRACK / 2, TRACK / 2, p);
    p.setShader(null);
    float x = r.left + IN + TRACK / 2 + Scene.cl(v) * (r.width() - 2 * IN - TRACK), g = THUMB * (1 + .14f * pressed);
    knob(c, x, y, g, Style.now(), a);
  }

  private static void knob(Canvas c, float x, float y, float g, int col, float a) {
    for (int i = 3; i > 0; i--) {
      p.setColor(0xFF000000);
      p.setAlpha(Math.round((i == 1 ? 34 : i == 2 ? 20 : 10) * a));
      c.drawCircle(x, y + 2, g + i * 2.4f - 1, p);
    }
    white(a);
    c.drawCircle(x, y, g, p);
    p.setColor(col);
    p.setAlpha(Math.round(255 * a));
    c.drawCircle(x, y, g - 7.5f, p);
  }

  private static void colour(Canvas c, int n, float y, float a) {
    float k = 1 - .08f * pressed(COLOUR + n), x = dot(n);
    boolean on = Style.from >= 0 && Math.min(Style.from, own.length - 1) == n;
    p.setStyle(Paint.Style.FILL);
    p.setColor(Style.tone(own[n], FULL));
    p.setAlpha(Math.round(255 * a));
    c.drawCircle(x, y, (on ? DOT - 9 : DOT) * k, p);
    p.setStyle(Paint.Style.STROKE);
    p.setColor(0xFFFFFFFF);
    p.setStrokeWidth(on ? 5 : 2);
    p.setAlpha(Math.round((on ? 255 : 60) * a));
    c.drawCircle(x, y, (on ? DOT - 1 : DOT - 1) * k, p);
    p.setStyle(Paint.Style.FILL);
  }

  private static void tones(Canvas c, float y, float a) {
    float l = r.left + IN, w = r.width() - 2 * IN, k = Scene.cl(three.x), two = Scene.cl(1 - 1.7f * k),
          all = Scene.cl(1.7f * k - .7f), here = parts == 3 ? all : two;
    p.setStyle(Paint.Style.FILL);
    p.setColor(0xFF000000);
    p.setAlpha(Math.round(64 * a));
    c.drawRoundRect(l, y, l + w, y + SEG, SEG / 2, SEG / 2, p);
    capsule(c, l + left.x * w, wide.x * w, y, a * here);
    if (here < 1 && oldWide > 0) capsule(c, l + oldLeft * w, oldWide * w, y, a * (parts == 3 ? two : all));
    for (int i = 0; i < 2; i++)
      say(c, TWO[i], l + w * (i + .5f) / 2, y + SEG / 2 + 14, 40, Scene.med, a * two, Paint.Align.CENTER);
    for (int i = 0; i < 3; i++)
      say(c, THREE[i], l + w * (i + .5f) / 3, y + SEG / 2 + 14, 40, Scene.med, a * all, Paint.Align.CENTER);
  }

  private static void capsule(Canvas c, float x, float w, float y, float a) {
    if (a < .004f) return;
    float g = 7 + 2 * pressed(TONE);
    white(.25f * a);
    c.drawRoundRect(x + g, y + g, x + w - g, y + SEG - g, SEG / 2 - g, SEG / 2 - g, p);
  }

  private Looks() {}
}

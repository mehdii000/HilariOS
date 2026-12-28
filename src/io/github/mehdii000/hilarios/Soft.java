package io.github.mehdii000.hilarios;

import android.graphics.*;
import android.os.SystemClock;
import android.util.Log;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * The home screen out of focus, the way an iPhone shows it behind an open folder, the app switcher and an app on its
 * way home. Blurring it live would be too slow for 120 pictures a second. So two small pictures of it, slightly and
 * fully blurred, are made whenever it comes to rest, and a motion only fades from the sharp one over the first to the
 * second.
 */
final class Soft {
  private static final int D = 4, W = Scene.W / D, H = (Scene.H + 2 * D - 1) / (2 * D) * 2;

  /** Everything the home screen shows; and the page behind whatever is open on it (a folder, a group, the list). */
  static volatile Soft now, under;

  /** The whole home screen without the one icon that is in the air. Otherwise there would be two of it. */
  static volatile Soft gone;
  final Scene.Item hide;
  private Bitmap near, far;

  /** nothing but colours, for behind the search */
  private Bitmap mist;
  private RenderNode n;
  private final float page, grid, lines;
  private final Scene.Item open, omitted;
  private final float sheet;
  private final long made = SystemClock.uptimeMillis();
  private final boolean listing;
  private final int stamp;

  /** what the search showed, 0 = it was closed */
  private final int face;
  private final float found;

  /**
   * Needs Scene's lock. page = only the page itself, without this folder, which is about to open. hide = an icon that
   * is not drawn.
   */
  private Soft(Scene.Item without, boolean page, Scene.Item hide) {
    this.hide = hide;
    omitted = without;
    sheet = Library.sheet.y;
    this.page = Scene.pageX;
    grid = Library.grid.y;
    lines = Library.lines.y;
    open = page ? null : Scene.open;
    listing = !page && Library.listing;
    face = page ? 0 : Find.face();
    found = Find.page.y;
    stamp = Scene.stamp;
    n = new RenderNode("soft");
    n.setPosition(0, 0, W, H);
    Canvas k = n.beginRecording();
    try {
      k.scale(1f / D, 1f / D);
      Scene.page(k, without, page, hide);
    } finally {
      n.endRecording();
    }
  }

  /**
   * The blur is done by a shader of our own: Android leaves its own blur effect out when it paints into a picture. The
   * second one is made from the first, at half its size.
   */
  private boolean bake() {
    Bitmap sharp = Glass.shoot(n, W, H, null);
    n = null;
    if (sharp == null) return false;
    near = blur(sharp, W, H, 2.5f);
    far = near == null ? null : blur(near, W / 2, H / 2, 4.4f);
    mist = far == null ? null : blur(far, W / 4, H / 4, 6.4f);
    return mist != null;
  }

  private static final String WIDE =
      "uniform shader src; uniform float2 size; uniform float s; uniform float2 end; half4 wide(float2 p) { "
      + "half4 v = half4(0); half n = 0; for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) { float2 o = "
      + "float2(float(i), float(j)) * .62; half g = half(exp(-dot(o, o) * .5)); v += src.eval(clamp((p + o * s) * "
      + "size, float2(.5), end)) * g; "
      + "n += g; } return v / n; } ";
  private static final RuntimeShader GAUSS = new RuntimeShader(WIDE + "half4 main(float2 p) { return wide(p); }");

  /** s = how strong, in pixels of the new picture. Only ever called on the one worker thread. */
  static Bitmap blur(Bitmap b, int w, int h, float s) { return Glass.shoot(aim(GAUSS, b, w, h, s), w, h, null); }

  private static RenderNode aim(RuntimeShader x, Bitmap b, int w, int h, float s) {
    x.setFloatUniform("size", b.getWidth() / (float) w, b.getHeight() / (float) h);
    x.setFloatUniform("s", s);
    x.setFloatUniform("end", b.getWidth() - .5f, b.getHeight() - .5f);
    return paint(x, b, w, h);
  }

  /** A picture far out of focus, small. Null if it fails. */
  static Bitmap haze(Bitmap b) {
    Bitmap a = blur(b, W, H, 2.5f);
    return a == null ? null : blur(a, W / 2, H / 2, 4.4f);
  }

  /**
   * For the control centre: the same two pictures with the light taken down, so that white writing can be read on
   * them, whatever the app looks like. shot = a picture of the screen (or the wallpaper, of which the middle is taken
   * when the phone lies on its side), home = the home screen at rest, if that is what is behind. w, h = the screen as
   * it is held. Only on the worker thread. Null if it fails.
   */
  static Bitmap[] backdrop(Bitmap shot, Soft home, int w, int h, BooleanSupplier still) {
    if (shot == null && home == null) return null;
    w /= D;
    h /= D;
    float s = shot == null ? 1.6f : 2.5f;
    RenderNode near = through(DUSK, small(shot, home, w, h), w, h, s),
               g = through(GAUSS, small(shot, home, w, h), w, h, s);
    int fw = w / 2, fh = h / 2;
    RenderNode half = new RenderNode("half");
    half.setPosition(0, 0, fw, fh);
    Canvas c = half.beginRecording();
    c.scale(fw / (float) w, fh / (float) h);
    c.drawRenderNode(g);
    half.endRecording();
    return still.getAsBoolean() ? Glass.both(near, w, h, through(DUSK, half, fw, fh, 4.4f), fw, fh) : null;
  }

  /** What is behind the panel, small. */
  private static RenderNode small(Bitmap shot, Soft home, int w, int h) {
    RenderNode n = new RenderNode("backdrop");
    n.setPosition(0, 0, w, h);
    Canvas c = n.beginRecording();
    Rect all = new Rect(0, 0, w, h), of = null;
    Paint q = new Paint(Paint.FILTER_BITMAP_FLAG);
    Bitmap u = shot != null ? shot : Glass.wall;
    int tall = Math.round(u.getWidth() * (float) h / w);
    if (tall < u.getHeight() * .95f)
      of = new Rect(0, (u.getHeight() - tall) / 2, u.getWidth(), (u.getHeight() + tall) / 2);
    c.drawBitmap(u, of, all, q);
    if (shot == null) c.drawBitmap(home.near, null, all, q);
    n.endRecording(); // the home screen's own pictures are see-through where only the wallpaper is
    return n;
  }

  /** What is painted there, seen through this shader. Several of these are one single order to the chip. */
  private static RenderNode through(RuntimeShader x, RenderNode of, int w, int h, float s) {
    x.setFloatUniform("size", 1, 1);
    x.setFloatUniform("s", s);
    x.setFloatUniform("end", w - .5f, h - .5f);
    RenderNode o = new RenderNode("through");
    o.setPosition(0, 0, w, h);
    o.beginRecording().drawRenderNode(of);
    o.endRecording();
    o.setRenderEffect(RenderEffect.createRuntimeShaderEffect(x, "src"));
    return o;
  }

  /** This shader over all of a picture, reading from b. */
  private static RenderNode paint(RuntimeShader s, Bitmap b, int w, int h) {
    BitmapShader x = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    x.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
    s.setInputShader("src", x);
    Paint q = new Paint();
    q.setShader(s);
    q.setBlendMode(BlendMode.SRC);
    RenderNode o = new RenderNode("soft");
    o.setPosition(0, 0, w, h);
    o.beginRecording().drawRect(0, 0, w, h, q);
    o.endRecording();
    return o;
  }

  /**
   * The same for one small piece of glass that comes out over whatever is there (Volume.java): only this part of the
   * screen, and both kinds of blur in one picture. The screen around it stays bright, so it is hardly taken down. hole
   * = where the bar itself is in that picture.
   */
  static Bitmap pane(Bitmap shot, Soft home, Rect part, Rect hole) {
    int w = part.width() / D, h = part.height() / D;
    RenderNode n = new RenderNode("pane");
    n.setPosition(0, 0, w, h);
    Canvas c = n.beginRecording();
    Rect all = new Rect(0, 0, w, h), real = Size.px(part);
    Paint q = new Paint(Paint.FILTER_BITMAP_FLAG);
    c.drawBitmap(shot != null ? shot : Glass.wall, real, all, q);
    if (shot == null)
      c.drawBitmap(home.near, new Rect(part.left / D, part.top / D, part.right / D, part.bottom / D), all, q);
    if (shot != null && hole != null) {
      c.scale(w / (float) real.width(), h / (float) real.height());
      c.translate(-real.left, -real.top);
      Volume.cover(c, shot, hole);
    }
    n.endRecording();
    Bitmap k = Glass.shoot(n, w, h, null), a = k == null ? null : blur(k, w, h, 1.7f),
           b = a == null ? null : blur(a, w / 2, h / 2, 4.4f);
    if (b == null) return null;
    n = new RenderNode("both");
    n.setPosition(0, 0, w, h);
    c = n.beginRecording();
    c.drawBitmap(b, null, all, q);
    q.setAlpha(95); /* the share the small blur has in Glass.KIND */
    c.drawBitmap(a, 0, 0, q);
    n.endRecording();
    k = Glass.shoot(n, w, h, null);
    return k == null ? null : tone(k, .94f, .74f, 1.32f);
  }

  /** what lies behind the control centre over this home screen, and the wallpaper it was made with */
  private volatile Bitmap[] dim;
  private Bitmap wall;

  /** Ready before a finger pulls, or null. It hardly ever changes, and made on demand it came 0.1 s late. */
  Bitmap[] dim() { return wall == Glass.wall ? dim : null; }

  /** A moment after the home screen has come to rest: a motion needs the graphics chip for itself. */
  private void soon() {
    if (dim() != null || waiting) return;
    waiting = true;
    Library.work.schedule(() -> {
      waiting = false;
      try {
        prepare();
      } catch (RuntimeException e) {
        Log.w("HilariOS", "nothing ready for the control centre", e);
      }
    }, 250, TimeUnit.MILLISECONDS);
  }

  private volatile boolean waiting;

  private void prepare() {
    Gestures g = Gestures.self;
    if (now != this || dim() != null || !Home.front || g == null || !g.stage.idle())
      return; // the next time it comes to rest, then
    Bitmap with = Glass.wall;
    Bitmap[] b = backdrop(null, this, Scene.W, Scene.H, () -> now == this);
    if (b == null) return;
    wall = with;
    dim = b;
  }

  private static final String LESS =
      "uniform float3 how; half4 less(half3 v) { half l = dot(v, half3(.3, .59, .11)); v "
      + "= mix(half3(l), v, half(how.z)); return half4(clamp(v * mix(half(how.x), half(how.y), "
      + "smoothstep(half(.05), half(.8), l)), 0, 1), 1); } ";

  private static final RuntimeShader TONE =
      new RuntimeShader("uniform shader src; " + LESS + "half4 main(float2 p) { return less(src.eval(p).rgb); }");

  /** The blur and less light in one step, for the control centre. */
  private static final RuntimeShader DUSK =
      new RuntimeShader(WIDE + LESS + "half4 main(float2 p) { return less(wide(p).rgb); }");

  static { DUSK.setFloatUniform("how", .86f, .44f, 1.38f); }

  /** What is left of the light where it is dark and where it is bright, and how strong the colours are. */
  private static Bitmap tone(Bitmap b, float dark, float bright, float colour) {
    int w = b.getWidth(), h = b.getHeight();
    TONE.setFloatUniform("how", dark, bright, colour);
    return Glass.shoot(paint(TONE, b, w, h), w, h, null);
  }

  /** Makes the picture of the whole home screen again if anything changed. Returns at once. */
  static void ask() { make(null, false, null); }

  /** The page behind this folder or group. A finger is on it, so it will probably open. */
  static void ask(Scene.Item folder) { make(folder, true, null); }

  /** The home screen without the icon of the app that opens or comes back. */
  static void less(Scene.Item icon) {
    Soft g = gone;
    if (icon == null) return;
    synchronized (Scene.class) {
      if (g != null && g.good(icon)) return;
    }
    make(null, false, icon);
  }

  private static void make(Scene.Item without, boolean page, Scene.Item hide) {
    Library.work.execute(() -> {
      try {
        long t = SystemClock.uptimeMillis();
        Soft s;
        synchronized (Scene.class) {
          if (!Scene.ready || Scene.pageX % Scene.W != 0) return;
          Soft o = hide != null ? gone : now;
          if (!page
              && (still(o, hide) || Scene.fold.x != Scene.fold.to || Library.list.x != Library.list.to
                  || Find.show.x != Find.show.to))
            return;
          s = new Soft(without, page, hide);
        }
        if (!s.bake()) return;
        if (page) {
          synchronized (Scene.class) {
            if (without == null ? Scene.open != null
                                : Library.listing || Find.on || Scene.open != null && Scene.open != without)
              return;
            under = s;
          }
          if (without == null) Home.move();
          else if (Scene.open != null) Home.redraw(null);
        } else {
          if (hide != null) gone = s;
          else {
            now = s;
            s.soon();
          }
          Home.over();
          Gestures g = Gestures.self;
          if (g != null) g.ui.post(g.stage::poke);
        } /* something may be waiting for it without moving */
        Log.i("HilariOS",
            (page ? "page"
                    : hide != null ? "rest of the home screen"
                                   : "home screen")
                + " blurred in " + (SystemClock.uptimeMillis() - t) + " ms");
      } catch (RuntimeException e) {
        Log.e("HilariOS", "blur", e);
      }
    });
  }

  private static boolean still(Soft o, Scene.Item hide) {
    if (o == null || !o.good(hide)) return false;
    if (hide == null) o.soon();
    return true;
  }

  /** Good enough to go on using. The one without an icon is made at every touch, so there it only has to be recent. */
  private boolean good(Scene.Item hide) {
    return this.hide == hide && fits() && (!old() || hide != null && SystemClock.uptimeMillis() - made < 2000);
  }

  boolean old() { return stamp != Scene.stamp; }

  /** For what is open on the page now. */
  private boolean suits() { return behind() && omitted == Scene.open; }

  /**
   * What to put behind whatever is open on the page. The picture without the open folder can be late after a quick
   * tap; until then the one of the whole page does, the folder covers its own tile anyway.
   */
  static Soft beneath() {
    Soft s = under;
    if (s != null && s.suits()) return s;
    s = now;
    return s != null && s.open == null && !s.listing && s.face == 0 && s.behind() ? s : null;
  }

  /** Still shows what the home screen shows. The clock may be a minute behind; nobody can read it. */
  boolean fits() {
    return behind() && open == Scene.open && (open == null || Math.abs(sheet - Library.sheet.y) < 1)
        && listing == Library.listing && (!listing || Math.abs(lines - Library.lines.y) < 1) && face == Find.face()
        && (face == 0 || Math.abs(found - Find.page.y) < 1);
  }

  /** Shows the page that is there now. */
  boolean behind() {
    return page == Scene.pageX
        && (page < Scene.pages.size() * Scene.W || Math.abs(grid - Library.grid.y) < 1 || pulled() < 0);
  }

  /** The library pulled down past its top: the same picture, only lower. */
  private float pulled() {
    return page >= Scene.pages.size() * Scene.W && grid == 0 && Library.grid.y < 0 ? Library.grid.y : 0;
  }

  /**
   * The list or the search is about to open over the page. If there is no picture of it yet, right after a change, it
   * comes a moment later.
   */
  static void cover() {
    Soft s = now;
    if (s != null && s.open == null && !s.listing && s.face == 0 && s.behind()) under = s;
    else make(null, true, null);
  }

  static float smooth(float v) {
    v = Scene.cl(v);
    return v * v * (3 - 2 * v);
  }

  /** How much of the sharp home screen still shows with this much blur (0..1). */
  static float sharp(float b) { return 1 - smooth(b / .34f); }

  private static final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
  private static final RectF to = new RectF();
  private static final Rect of = new Rect();
  private static final ColorFilter DIM = new LightingColorFilter(0xFFD4D4D4, 0),
                                   DEEP = new LightingColorFilter(0xFFC2C2C2, 0);

  /** The fully blurred one for glass that lies in front of it (Glass.over). */
  private BitmapShader lens, haze;

  BitmapShader lens() {
    if (lens == null) lens = lens(far);
    return lens;
  }

  /** The same for the search, which has nothing but colours behind it. */
  BitmapShader haze() {
    if (haze == null) haze = lens(mist);
    return haze;
  }

  private static BitmapShader lens(Bitmap b) {
    BitmapShader x = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    x.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
    Matrix m = new Matrix();
    m.setScale(Scene.W / (float) b.getWidth(), H * D / (float) b.getHeight());
    x.setLocalMatrix(m);
    return x;
  }

  /**
   * Goes under the sharp one. Each picture fades out only once the next one is fully there behind it, so nothing gets
   * see-through on the way. hole = the part an app hides.
   */
  /**
   * Still further out of focus: only colours are left. It fills the screen and does not shrink with the page, or its
   * edge would be a frame around everything.
   */
  void mist(Canvas c, float a) {
    if (a > .004f) synchronized (Soft.class) {
        p.setColorFilter(DEEP);
        p.setAlpha(Math.round(255 * Math.min(1, a)));
        to.set(0, 0, Scene.W, H * D);
        c.drawBitmap(mist, null, to, p); /* its width is no whole part of the screen */
      }
  }

  void draw(Canvas c, float b, float a, RectF hole) {
    float side = page - Scene.pageX, off = pulled();
    if (side == 0 && off == 0) {
      both(c, b, a, hole);
      return;
    }
    // The page has moved on since: its picture goes along, the dock and the capsule above it stay.
    boolean lib = page >= Scene.pages.size() * Scene.W;
    c.save();
    if (!lib) c.clipRect(0, 0, Scene.W, 1935 + Size.LOWER);
    c.translate(side, -off);
    both(c, b, a, null);
    c.restore();
    if (lib) return;
    c.save();
    c.clipRect(0, 1935 + Size.LOWER, Scene.W, Scene.H);
    c.translate(-Library.near() * Scene.W, 0);
    both(c, b, a, null);
    c.restore();
  }

  private void both(Canvas c, float b, float a, RectF hole) {
    synchronized (Soft.class) {
      float f = Scene.cl((b - .28f) / .08f), m = Scene.cl(b / .06f) * (1 - smooth((b - .36f) / .44f));
      if (f * a > .004f) {
        p.setColorFilter(DIM);
        p.setAlpha(Math.round(255 * f * a));
        paint(c, far, hole);
      }
      if (m * a > .004f) {
        p.setColorFilter(null);
        p.setAlpha(Math.round(255 * m * a));
        paint(c, near, hole);
      }
    }
  }

  private static void paint(Canvas c, Bitmap b, RectF h) {
    int D = Scene.W / b.getWidth(), W = b.getWidth(), H = b.getHeight();
    if (h != null) {
      int l = Math.max(0, (int) Math.ceil(h.left / D)), t = Math.max(0, (int) Math.ceil(h.top / D)),
          r = Math.min(W, (int) Math.floor(h.right / D)), u = Math.min(H, (int) Math.floor(h.bottom / D));
      if (r - l > 20 && u - t > 20) {
        part(c, b, D, 0, 0, W, t);
        part(c, b, D, 0, u, W, H);
        part(c, b, D, 0, t, l, u);
        part(c, b, D, r, t, W, u);
        return;
      }
    }
    part(c, b, D, 0, 0, W, H);
  }

  private static void part(Canvas c, Bitmap b, int D, int l, int t, int r, int u) {
    if (r <= l || u <= t) return;
    of.set(l, t, r, u);
    to.set(l * D, t * D, r * D, u * D);
    c.drawBitmap(b, of, to, p);
  }
}

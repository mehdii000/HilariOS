package io.github.mehdii000.hilarios;

import android.app.PendingIntent;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.*;
import android.os.Process;
import android.provider.Settings;
import android.util.Log;
import android.view.*;
import android.widget.FrameLayout;
import java.io.File;
import java.nio.file.Files;
import java.util.*;

/**
 * A see-through sheet above everything. It only exists while something is moving (an app opening, an app following
 * your finger, the back arrow) and while the app switcher is open.
 */
final class Stage extends View implements Choreographer.FrameCallback {
  static final int NONE = 0, OPEN = 1, DRAG = 2, HOME = 3, CANCEL = 4, DECK = 5, BACK = 6, WARM = 7;
  volatile int mode = NONE;
  private final Gestures g;
  private WindowManager wm;
  private WindowManager.LayoutParams lp;
  private boolean running, attached, below;
  private long last;
  private volatile long began;
  private int bg;
  int top = 100;
  private static int corner = 102;
  private Bitmap shot;
  private BitmapShader shotS;
  private Scene.Item item;
  private volatile String pkg;
  private volatile boolean appSeen;
  private float fade = 1, dim;

  /**
   * The app is on screen for real and our own window has just gone from it. Android says so a good 40 ms before it
   * stops the home screen. When an app starts from nothing its empty first window has the same effect, so this only
   * counts if the app has already announced itself.
   */
  private boolean vacated;

  void vacated() {
    if (mode == OPEN && appSeen) {
      vacated = true;
      log("app is there");
      poke();
    }
  }

  /**
   * landed = the flying icon is in place; clear = the real home screen is showing behind this sheet; expired =
   * something never answered, so stop waiting.
   */
  private boolean landed, clear, handed, expired;

  /**
   * The way home of an app that had hardly begun to open. early = the home screen had not even left yet, leftAt = how
   * often it had left until then; came = when it was back in front; patient = we have already waited longer once; other
   * = something else has come to the front.
   */
  private boolean early, patient;
  private volatile boolean other;
  private int leftAt;
  private long came;
  private final Spring cx = new Spring(.4f, .86f), cy = new Spring(.4f, .86f), w = new Spring(.4f, 1),
                       h = new Spring(.4f, 1), veil = new Spring(.4f, 1), arrow = new Spring(.22f, .8f);
  private final Spring[] all = {cx, cy, w, h, veil};
  private float ay;
  private boolean right, armed;
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG),
                      ip = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private final Matrix m = new Matrix();
  private final RectF r = new RectF(), aim = new RectF(), hole = new RectF(), sq = new RectF(), dst = new RectF();
  private final Rect one = new Rect();
  private final Path chevron = new Path();

  /** The last picture of a few apps, kept in memory only, so they open from where you left them. */
  private final LinkedHashMap<String, Bitmap> memory = new LinkedHashMap<>(8, .75f, true) {
    @Override
    protected boolean removeEldestEntry(Map.Entry<String, Bitmap> e) {
      return size() > 3;
    }
  };

  /**
   * The other apps are on screen too. hero = the card the springs move, under = the app that is really there behind
   * this sheet, fly = the hero goes to its icon while the others leave, there = the home screen was behind the cards
   * all along, pre = how far the home screen was already pushed back.
   */
  final Deck deck;
  private volatile boolean dealt;
  private Deck.Card hero, under;
  private boolean fly, coming, there;
  private float pre;
  private final RectF seat = new RectF(), box = new RectF();
  private final Map<String, Bitmap> fresh = new HashMap<>();
  private final Runnable cool = this::cool, wake = this::poke, late = this::late;

  private void late() {
    long now = SystemClock.uptimeMillis();
    if (mode == HOME && Home.front && came != 0 && !Home.settled && now < came + BACK_IN) {
      postDelayed(late, came + BACK_IN + 20 - now);
      return;
    }
    if (mode == HOME && !Home.front && !patient && !other) {
      patient = true;
      log("the home screen takes its time");
      postDelayed(late, 1500);
      return;
    } /* without it, letting go would show the app again, over the whole screen */
    expired = true;
    poke();
  }

  /**
   * The home screen's icons and widgets as one ready-made picture on the graphics chip. It is painted before the
   * motion starts; after that every frame only moves and fades it.
   */
  private final RenderNode icons = new RenderNode("icons");
  private Scene.Item iHide;
  private float iPage, iFold;
  private int iStamp;
  private float iSun, iSway;
  private long iMinute;
  {
    icons.setPosition(0, 0, Size.px(Scene.W), Size.px(Scene.H));
    icons.setUseCompositingLayer(true, null);
    icons.setPivotX(Scene.W / 2f * Size.K);
    icons.setPivotY(Scene.H / 2f * Size.K);
    icons.setTranslationX(Scene.W / 2f * (1 - Size.K));
    icons.setTranslationY(Scene.H / 2f * (1 - Size.K)); /* as fine as the screen, and drawn on the sheet */
  }

  private void prepare(Scene.Item hide) {
    synchronized (Scene.class) {
      if (icons.hasDisplayList() && iHide == hide && iPage == Scene.pageX && iFold == Scene.fold.x
          && iStamp == Scene.stamp && Math.abs(iSun - Glass.sunX) < .05f && Math.abs(iSway - Glass.swayY) < 2
          && iMinute == System.currentTimeMillis() / 60000)
        return;
      iMinute = System.currentTimeMillis() / 60000; /* or the clock would jump at the end */
      iHide = hide;
      iSun = Glass.sunX;
      iSway = Glass.swayY;
      iStamp = Scene.stamp;
      iPage = Scene.pageX;
      iFold = Scene.fold.x;
      Canvas k = icons.beginRecording();
      try {
        Size.on(k);
        Scene.front(k, hide);
      } finally {
        icons.endRecording();
      }
    }
  }

  /** The same home screen out of focus. While something is in front of it, it is blurred, not gone. */
  private Soft haze;
  private boolean asked;

  private void focus() {
    asked = false;
    Soft.less(item);
    synchronized (Scene.class) {
      if (haze != null && (haze.hide != null && haze.hide != item || !haze.fits())) haze = null;
    }
    blurred();
  }

  /**
   * The best picture there is. A newer one takes over as soon as it is ready; until then an old one is better than
   * none.
   */
  private Soft blurred() {
    Soft s = Soft.gone;
    if (item == null || s == null || s.hide != item) s = haze != null && haze.hide != null ? haze : Soft.now;
    if (s != null && s != haze) synchronized (Scene.class) {
        if (s.fits()) haze = s;
      }
    if (haze == null && s != Soft.now) synchronized (Scene.class) {
        s = Soft.now;
        if (s != null && s.fits()) haze = s;
      }
    if (!asked && (haze == null || item == null && haze.old())) {
      asked = true;
      Soft.ask();
    }
    return haze;
  }

  /** The home screen behind an app or the cards: blur 0..1, size, and the part of the screen that is hidden anyway. */
  private void page(Canvas c, float blur, float s, RectF gap) {
    Soft f = blurred();
    if (f != null) {
      if (gap != null) {
        gapS.set((gap.left - Scene.W / 2f) / s + Scene.W / 2f, (gap.top - Scene.H / 2f) / s + Scene.H / 2f,
            (gap.right - Scene.W / 2f) / s + Scene.W / 2f, (gap.bottom - Scene.H / 2f) / s + Scene.H / 2f);
      }
      c.save();
      c.scale(s, s, Scene.W / 2f, Scene.H / 2f);
      f.draw(c, blur, 1, gap == null ? null : gapS);
      c.restore();
    }
    float a = f != null ? Soft.sharp(blur) : Scene.cl(1 - blur * 1.25f);
    if (a > .004f) {
      prepare(item);
      icons.setAlpha(a);
      icons.setScaleX(s / Size.K);
      icons.setScaleY(s / Size.K);
      c.drawRenderNode(icons);
    } else hold(c);
  }

  private final RectF gapS = new RectF(), gapW = new RectF();

  /** Keeps the picture alive on the graphics chip without showing it. */
  private void hold(Canvas c) {
    if (!icons.hasDisplayList()) return;
    icons.setAlpha(.01f);
    c.save();
    c.clipRect(0, 0, 1, 1);
    c.drawRenderNode(icons);
    c.restore();
  }

  /**
   * A solid layer right behind this sheet with the blurred wallpaper on it. Android skips everything a solid layer
   * hides (the old app and its own closing motion), which it would otherwise blend again for every frame, and the
   * graphics chip has less wallpaper to paint. It comes and goes in the same frame as the drawing that needs it.
   */
  private SurfaceControl solid;
  private boolean solidOn, bare;
  private SurfaceView base;
  private FrameLayout root;
  private int warming;

  private void solid(boolean on) {
    if (on == solidOn || Glass.blurred == null) return;
    AttachedSurfaceControl top = getRootSurfaceControl();
    SurfaceControl place = base.getSurfaceControl();
    if (top == null || on && (place == null || !place.isValid())) return;
    SurfaceControl.Transaction t = new SurfaceControl.Transaction(); // not there yet: the next frame tries again
    if (on) {
      if (solid == null) {
        solid = new SurfaceControl.Builder()
                    .setName("GlassSolid")
                    .setBufferSize(Scene.W, Scene.H)
                    .setFormat(PixelFormat.RGBA_8888)
                    .setOpaque(true)
                    .build();
        t.setBuffer(solid, Glass.blurred).setScale(solid, Size.K, Size.K);
      }
      t.reparent(solid, place).setVisibility(solid, true);
    } else t.setVisibility(solid, false);
    if (top.applyTransactionOnDraw(t)) solidOn = on;
  }

  /** The wallpaper is another one. The next motion takes the new picture. */
  void repainted() {
    unsolid();
    if (solid == null) return;
    try (SurfaceControl.Transaction t = new SurfaceControl.Transaction()) {
      t.reparent(solid, null).apply();
    }
    solid.release();
    solid = null;
  }

  private void unsolid() {
    if (solidOn) try (SurfaceControl.Transaction t = new SurfaceControl.Transaction()) {
        t.setVisibility(solid, false).apply();
      }
    solidOn = false;
  }

  /**
   * Android gives this app less processor time the moment another app opens, which is exactly when the motion has to
   * be smooth. Both drawing threads need only 1 to 3 ms per frame, so they go first.
   */
  private static final int FIRST = -14;
  private int render;

  void first() {
    if (render == 0) {
      render = -1;
      File[] all = new File("/proc/self/task").listFiles();
      if (all != null)
        for (File f : all)
          try {
            if (new String(Files.readAllBytes(new File(f, "comm").toPath())).trim().equals("RenderThread"))
              render = Integer.parseInt(f.getName());
          } catch (Exception e) {
          }
    }
    try {
      if (Process.getThreadPriority(Process.myTid()) != FIRST) Process.setThreadPriority(FIRST);
      if (render > 0 && Process.getThreadPriority(render) != FIRST) Process.setThreadPriority(render, FIRST);
    } catch (Exception e) {
    }
  }

  Stage(Gestures g) {
    super(g);
    this.g = g;
    deck = new Deck(g);
    wm = g.getSystemService(WindowManager.class);
  }

  private void seen(boolean v) { root.setVisibility(v ? VISIBLE : GONE); }

  /**
   * Android leaves out what no view covers, as there is a second surface in this window, and it forgets that this view
   * is enlarged: a strip at the right and at the bottom would stay empty.
   */
  @Override
  public boolean gatherTransparentRegion(Region r) {
    boolean b = super.gatherTransparentRegion(r);
    if (Size.K != 1 && r != null) r.setEmpty();
    return b;
  }

  void attach() {
    if (attached) return;
    WindowManager.LayoutParams l = lp = Gestures.params(Scene.W, Scene.H, Gravity.TOP | Gravity.LEFT);
    l.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
    l.preferredRefreshRate = 120;
    l.setTitle("GlassStage");
    below = Settings.canDrawOverlays(getContext());
    wm = (below ? Gestures.real(g) : g).getSystemService(WindowManager.class);
    if (below) l.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
    WindowInsets in = wm.getCurrentWindowMetrics().getWindowInsets();
    top = Size.up(in.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top);
    RoundedCorner k = in.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT);
    if (k != null) corner = Math.round(Size.in(k.getRadius()));
    root = new FrameLayout(getContext());
    base = new SurfaceView(getContext());
    base.getHolder().setFormat(PixelFormat.TRANSLUCENT);
    root.addView(base, Size.px(Scene.W), Size.px(Scene.H));
    root.addView(Size.fit(this), Scene.W, Scene.H);
    root.setVisibility(GONE);
    try {
      wm.addView(root, l);
      attached = true;
    } finally {
      if (!attached) root.removeAllViews();
    }
  }

  /** HyperOS can take the drawing permission away and give it back; follow it. */
  void recheck() {
    if (attached && mode == NONE && below != Settings.canDrawOverlays(getContext())) {
      detach();
      attach();
      g.island.raise();
    }
  }

  void detach() {
    if (!attached) return;
    drop();
    Choreographer.getInstance().removeFrameCallback(this);
    running = false;
    attached = false;
    try {
      wm.removeViewImmediate(root);
    } finally {
      root.removeAllViews();
    }
  }

  boolean idle() { return mode == NONE || mode == WARM; }

  /**
   * Finger is down on an icon or on the home bar: get the drawing surface ready now, so the first moving frame is not
   * late.
   */
  void warm(Scene.Item i) {
    if (mode != NONE || !attached) return;
    mode = WARM;
    first();
    if (i != null) prepare(i);
    touch(below);
    seen(true);
    warming = 4;
    invalidate();
    removeCallbacks(cool);
    postDelayed(cool, 700);
  }

  void cool() {
    if (mode == WARM) drop();
  }

  void forget() { memory.clear(); }

  void forget(String p) {
    memory.remove(p);
    fresh.remove(p);
  }

  void secret(String p) {
    forget(p);
    Deck.Card c = deck.find(p);
    if (c != null && c.frost == null) {
      Bitmap b = c.pic;
      c.picture(null, false);
      frost(p, b);
    }
    if (p.equals(pkg) && mode != DRAG && mode != HOME) {
      picture(null);
      this.p.setShader(null);
      if (attached) invalidate();
    }
  }

  /** The app grows out of the island over another app: what is behind it stays as it is. */
  private boolean over, overNext;

  void openFrom(Scene.Item i, RectF from, PendingIntent via) {
    if (!idle() || !attached) return;
    g.control.leave();
    overNext = !Home.front;
    open(i, from, 0);
    int n = trip = g.nav;
    g.launch(i, n, via);
  }

  private void show(int mo) {
    mode = mo;
    over = overNext;
    overNext = false;
    caught = false;
    fade = 1;
    if (mo != BACK) focus();
    began = SystemClock.uptimeMillis();
    clearing = landed = clear = handed = expired = bare = empty = vacated = early = patient = other = thin = false;
    came = heldTill = 0;
    removeCallbacks(gone);
    removeCallbacks(cool);
    removeCallbacks(late);
    removeCallbacks(guest);
    removeCallbacks(wake);
    if (mo == OPEN) postDelayed(wake, 430);
    if (mo == OPEN || mo == HOME) {
      postDelayed(wake, mo == HOME ? 920 : 620);
      postDelayed(late, mo == HOME ? 1800 : 1500);
    }
    touch(mo != BACK && below);
    seen(true);
    if (mo != BACK && !over) solid(true);
    run();
  }

  /**
   * Android dims see-through sheets that ignore touches (its guard against hidden overlays), so while a card is moving
   * this one takes them and hands them to the home screen.
   */
  private void touch(boolean take) {
    int f = take ? lp.flags & ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                 : lp.flags | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
    if (f != lp.flags) {
      lp.flags = f;
      wm.updateViewLayout(root, lp);
    }
  }

  private boolean finger, empty, hidden;
  private final Runnable gone = () -> {
    if (mode == HOME && empty && !finger) drop();
  };

  /** You can already use the home screen while an app is still flying back to it. */
  @Override
  public boolean onTouchEvent(MotionEvent e) {
    int a = e.getActionMasked();
    if (a == MotionEvent.ACTION_DOWN) {
      cards = mode == DECK;
      removeCallbacks(gone);
    }
    if (cards) {
      cards(e);
      return true;
    }
    Home h = Home.self;
    if (a == MotionEvent.ACTION_DOWN) finger = mode == HOME && h != null;
    if (!finger) return true;
    if (h != null) {
      MotionEvent k = MotionEvent.obtain(e);
      h.runOnUiThread(() -> {
        h.touch(k);
        k.recycle();
      });
    }
    if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
      finger = false;
      if (empty) postDelayed(gone, 60);
    }
    return true;
  }

  /**
   * The flight is over. If a finger is still down, this sheet stays, empty, until it lifts; otherwise that touch would
   * be cut off.
   */
  private void leave() {
    picture(null);
    p.setShader(null);
    if (!finger) {
      drop();
      return;
    }
    empty = bare = true;
    solid(false);
    if (Scene.flying != null) {
      Scene.flying = null;
      Home.redraw(null);
    }
    invalidate();
  }

  private void run() {
    invalidate();
    if (!running) {
      running = true;
      last = 0;
      Choreographer.getInstance().postFrameCallback(this);
    }
  }

  /** Something this sheet was waiting for has happened. */
  void poke() {
    if (!idle()) run();
  }

  void drop() {
    if (mode == OPEN && !appSeen && pkg != null) g.missing(pkg);
    Home o = Home.self;
    if (o != null) o.lit();
    mode = NONE;
    empty = finger = false;
    unsolid();
    removeCallbacks(late);
    removeCallbacks(wake);
    removeCallbacks(cool);
    if (attached) seen(false);
    shot = null;
    shotS = null;
    p.setShader(null);
    item = null;
    haze = null;
    plate = caught = false;
    icons.discardDisplayList();
    iHide = null;
    if (Scene.flying != null) {
      Scene.flying = null;
      Home.redraw(null);
    }
    deck.thaw();
    if (dealt) {
      undeal();
      if (Home.front) {
        g.settle();
        Home.redraw(null);
      }
    }
    if (!fresh.isEmpty()) {
      removeCallbacks(shrink);
      postDelayed(shrink, 300);
    }
    g.edges();
  }

  /** The cards are gone. */
  private void undeal() {
    removeCallbacks(rest);
    removeCallbacks(tossing);
    removeCallbacks(stuck);
    menu.clear();
    hands.clear();
    order.clear();
    if (!thin) g.end(null); /* a page that has not opened yet stays away */
    dealt = fly = along = parting = false;
    hero = under = null;
    deck.end();
  }

  /** Swaps the full-size picture of the app you left for a small one, once nothing moves any more. */
  private final Runnable shrink = this::shrink;

  private void shrink() {
    if (fresh.isEmpty()) return;
    removeCallbacks(shrink);
    if (!idle() && mode != DECK) {
      postDelayed(shrink, 400);
      return;
    }
    for (Map.Entry<String, Bitmap> f : fresh.entrySet()) {
      String of = f.getKey();
      Bitmap b = f.getValue();
      g.later(() -> {
        Bitmap z = Glass.small(b, Size.px(Deck.PW), Size.px(Deck.PH), top);
        g.ui.post(() -> {
          Deck.Card c = deck.find(of);
          if (c != null && c.pic == b) {
            c.picture(z, false);
            if (mode == DECK) invalidate();
          }
        });
      });
    }
    fresh.clear();
  }

  /** A locked app: only what can be seen of it behind the glass is kept, with its card, in memory. */
  private void frost(String p, Bitmap b) {
    if (b == null || g.gate()) return;
    Deck.Card d = deck.find(p);
    int job = d == null ? 0 : ++d.job;
    if (d != null) d.due = true;
    Library.work.execute(() -> {
      long t = SystemClock.uptimeMillis();
      Frost z = null;
      Thread me = Thread.currentThread();
      int calm = me.getPriority();
      try {
        me.setPriority(Thread.NORM_PRIORITY + 1); /* the finger may let go any moment */
        z = Frost.make(b, top);
      } catch (RuntimeException e) {
        Log.w("HilariOS", "no glass for a card", e);
      } finally {
        me.setPriority(calm);
      }
      Frost f = z;
      long took = SystemClock.uptimeMillis() - t;
      g.ui.post(() -> {
        Deck.Card c = deck.find(p);
        if (c == null || c != d || c.job != job) return;
        c.due = false;
        if (!g.guarded(p) || mode == CANCEL && c == hero && c.frost == null)
          return; /* on its way back into the app: too late, the next swipe makes a new one */
        c.frost(f);
        if (f != null && !(p.equals(pkg) && (mode == DRAG || mode == DECK && c.bare()))) f.thaw();
        Log.i("HilariOS",
            f == null ? "a locked app without a picture" : "a locked app behind glass, made in " + took + " ms");
        if (mode == DECK) run();
      });
    });
  }

  private void picture(Bitmap b) {
    shot = b;
    shotS = b == null ? null : new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
  }

  private void rect(RectF o) {
    float a = Math.max(20, w.x), b = Math.max(20, h.x);
    o.set(cx.x - a / 2, cy.x - b / 2, cx.x + a / 2, cy.x + b / 2);
  }

  /**
   * The icon belongs to its page. If you swipe on, or scroll the library, while an app is still on its way back, it
   * goes along with its place there instead of staying under the finger. at = where things were when the flight began.
   */
  private float pageAt, nearAt, rowAt, seenX, seenY;
  private int listAt;
  private boolean docked;

  private static int list() { return Find.on ? 4 : Library.listing ? 3 : Scene.open != null ? 2 : 1; }

  private static float row(int l) {
    return l == 4 ? Find.page.y : l == 3 ? Library.lines.y : l == 2 ? Library.sheet.y : Library.grid.y;
  }

  private void anchor() {
    synchronized (Scene.class) {
      pageAt = Scene.pageX;
      nearAt = Library.near();
      listAt = list();
      rowAt = row(listAt);
      docked = Scene.dock.contains(item);
      seenX = seenY = 0;
    }
  }

  private float wayX() {
    return mode != HOME || item == null ? 0 : docked ? (nearAt - Library.near()) * Scene.W : pageAt - Scene.pageX;
  }

  private float wayY() {
    return mode != HOME || item == null || docked || listAt != list()
            || listAt == 1 && pageAt < Scene.pages.size() * Scene.W
        ? 0
        : rowAt - row(listAt);
  }

  private void box(RectF o) {
    cx.to = o.centerX();
    cy.to = o.centerY();
    w.to = o.width();
    h.to = o.height();
  }

  /** Icon grows into the app, which has been asked for already. */
  void open(Scene.Item i, RectF from, float press) {
    if (dealt) undeal();
    trip = -1;
    plate = false;
    turn = TURN;
    ease = 1;
    boolean busy = mode == HOME && item == i;
    if (busy) {
      cx.x += wayX();
      cy.x += wayY();
    }
    item = i;
    pkg = i.cn.getPackageName();
    g.expect(pkg);
    appSeen = false;
    dim = press;
    Scene.flying = null;
    g.skipHome();
    hidden = Home.stopped;
    picture(kept(pkg));
    bg = plain();
    if (!busy) {
      float k = 1 - .025f * press;
      cx.set(from.centerX());
      cy.set(from.centerY());
      w.set(from.width() * k);
      h.set(from.height() * k);
      veil.set(0);
      most.set(1);
    }
    cx.tune(.23f, .92f);
    cy.tune(.25f, .92f);
    w.tune(.25f, 1);
    h.tune(.265f, 1);
    veil.tune(.28f, 1);
    aim.set(0, 0, Scene.W, Scene.H);
    box(aim);
    w.to *= PAST;
    h.to *= PAST;
    veil.to = 1; // aims slightly past full size so it arrives crisply instead of creeping
    show(OPEN);
  }

  private static final float PAST = 1.025f, TURN = .46f;

  /**
   * An app was caught while it was still opening; it has no picture of its own yet, only a plain sheet with its icon;
   * how much further up the finger seems to be than it is; how far the card is from the finger's own place.
   */
  private boolean caught, plate;
  private float more, offX, offY;

  /**
   * Below this width (0 = icon, 1 = screen) the flying card starts to turn square; and 0..1 right after letting go, so
   * a card that is small already does not jump into that shape.
   */
  private float turn = TURN, ease = 1;

  /**
   * A finger takes hold of an app that is still growing. It stays where it is and follows from there. A photo is no
   * use here: it would show this very sheet.
   */
  boolean seize(float x0, float dx, float up) {
    if (mode != OPEN && mode != CANCEL || mode == OPEN && fade < 1 || dealt && !along && deck.apart.x < .7f)
      return false;
    if (dealt) {
      Bitmap b = hero.pic;
      undeal();
      if (shot == null) {
        picture(b);
        loose = false;
      }
    }
    float s = Math.max(.42f, Math.min(1, w.x / Scene.W));
    more = (1 - s) * .7f * Scene.H - Math.max(0, up);
    offX = cx.x - (x0 + dx - (x0 - Scene.W / 2f) * s);
    offY = cy.x - (Scene.H - (up + more) - Scene.H * s / 2);
    plate = shot == null;
    cx.tune(.09f, 1);
    cy.tune(.09f, 1);
    w.tune(.10f, 1);
    h.tune(.10f, 1);
    veil.to = 1;
    show(DRAG);
    caught = true;
    turn = TURN;
    ease = 1;
    log("caught while opening");
    return true;
  }

  /**
   * The app is on screen for real and this sheet is only fading out above it: take it away at once. Whoever took hold
   * of it now would bring its old picture back over the whole screen.
   */
  boolean arrived() {
    if (mode != OPEN || fade >= 1) return false;
    if (fade > .75f && held()) {
      fade = 1;
      return false;
    }
    log("the app is there already, let go of the sheet");
    drop();
    return true;
  }

  /**
   * A finger has just come down on the home bar while this sheet is still whole: it stays for a moment, because that
   * finger most likely wants to take hold of it. Otherwise the app would pop up right under the finger, only to fly
   * home.
   */
  void hold() {
    if (mode != OPEN) return;
    heldTill = SystemClock.uptimeMillis() + 160;
    postDelayed(wake, 165);
  }

  private long heldTill;

  private boolean held() { return SystemClock.uptimeMillis() < heldTill; }

  private int plain() {
    return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES
        ? 0xFF101114
        : 0xFFFFFFFF;
  }

  private Bitmap kept(String pkg) {
    if (g.secret(pkg)) return null;
    Bitmap b = memory.get(pkg);
    if (b != null) return b;
    Deck.Card c = deck.find(pkg);
    return c == null ? null : c.pic;
  }

  void log(String s) {
    if (!idle()) Log.i("HilariOS", s + " after " + (SystemClock.uptimeMillis() - began) + " ms");
  }

  /**
   * Something else (a call) came while an app was flying home, and the home screen did not: show it. Not at once,
   * because an app that was just closed can still hand over to another one, and that would flash.
   */
  private final Runnable guest = this::guest;

  private void guest() {
    if (mode == HOME && other && !Home.front) {
      log("another app is in front");
      g.interrupted();
      drop();
    }
  }

  void appWindow(String p, boolean strange) {
    if ((mode == OPEN || caught) && p.equals(pkg)) {
      appSeen = true;
      log("app window");
      g.ui.post(wake);
    }
    g.ui.post(() -> {
      g.stale(p);
      if (strange && mode == HOME) {
        other = true;
        removeCallbacks(guest);
        postDelayed(guest, 600);
      }
      if (mode == DECK && parting && !coming && PAGE.contains(p)) {
        thin = true;
        run();
      } else if (mode == DECK && (under == null || !p.equals(under.pkg)) || mode == DRAG && !p.equals(pkg)
          || strange && (mode == HOME && g.leaving() || mode == OPEN && trip >= 0 && g.launched != trip)) {
        log("another app came to the front");
        g.interrupted();
        drop();
      }
      deck.used(p, mode != DECK && mode != DRAG);
    });
  } // a call, for example

  /** Finger is dragging the app up. */
  /**
   * This picture is not kept as it is: the app is a locked one, or it is not certain yet that it is the one in front
   * (Gestures.sure).
   */
  private boolean loose;

  void grab(Bitmap b, String app, boolean known) {
    boolean sure = known && g.sure(app);
    Deck.Card old = app == null ? null : deck.find(app);
    if (old != null) {
      old.job++;
      old.due = false;
    } /* glass still being made shows an older moment */
    loose = !sure || g.secret(app);
    if (dealt) undeal();
    pkg = app;
    item = pkg == null ? null : Scene.find(pkg, aim);
    prepare(item);
    picture(b);
    bg = plain();
    if (app != null && b != null && !loose) {
      memory.put(app, b);
      fresh.put(app, b);
      Deck.Card c = deck.find(app);
      if (c != null) c.picture(b, true);
    } else if (sure && g.guarded(app)) frost(app, b);
    cx.set(Scene.W / 2f);
    cy.set(Scene.H / 2f);
    w.set(Scene.W);
    h.set(Scene.H);
    veil.set(1);
    most.set(LIGHT);
    more = offX = offY = 0;
    plate = false;
    cx.tune(.065f, 1);
    cy.tune(.065f, 1);
    w.tune(.075f, 1);
    h.tune(.075f, 1);
    show(DRAG);
  }

  /** Size of the card for a finger this far up. It gets harder to make it smaller than .4. */
  private static float size(float up) {
    float s = 1 - Math.max(0, up) / (.7f * Scene.H);
    return s > .4f ? s : .4f - .25f * (1 - (float) Math.exp((s - .4f) / .25f));
  }

  /** The card hangs on the finger by its lower edge, at the spot where it was picked up. */
  private float fingerX;

  void follow(float x0, float dx, float up) {
    if (mode != DRAG) return;
    fingerX = x0 + dx;
    up = Math.max(0, up + more);
    if (along) {
      if (there) {
        dx = dx > Scene.W + Deck.GAP ? Scene.W + Deck.GAP + band(dx - Scene.W - Deck.GAP) : dx;
        veil.to = Scene.cl(dx / (Scene.W * .7f));
        up *= .5f;
      } else if (dx > 0 ? deck.next(hero, 1) == null : deck.next(hero, -1) == null) dx = dx > 0 ? band(dx) : -band(-dx);
    }
    float s = size(up);
    w.to = Scene.W * s;
    h.to = Scene.H * s;
    cx.to = x0 + dx - (x0 - Scene.W / 2f) * s + offX;
    cy.to = Scene.H - up - h.to / 2 + offY;
    run();
  }

  /** Apple's own way of giving less and less beyond an end. */
  private static float band(float x) { return .55f * x * Scene.W / (Scene.W + .55f * x); }

  /** Let go: the card carries on at the speed your finger gave it, then curves into its icon. */
  void home(float vx, float vy, float up) {
    if (mode != DRAG) return;
    along = false;
    if (!dealt) g.settle();
    up += more;
    float at = Scene.cl((w.x - Scene.IC) / (Scene.W - Scene.IC));
    if (!caught) {
      turn = Math.min(TURN, at);
      ease = 0;
    }
    item = pkg == null ? null : Scene.find(pkg, aim);
    if (item == null) aim.set(Scene.W / 2f - 60, 1150, Scene.W / 2f + 60, 1270);
    vy = Math.max(-6500, Math.min(6500, vy));
    float k = (size(up - 1) - size(up + 1)) / 2;
    cx.v = vx;
    cy.v = vy * (1 - k * Scene.H / 2);
    w.v = vy * k * Scene.W;
    h.v = vy * k * Scene.H;
    if (dealt) {
      rect(seat);
      fly = true;
      if (shot == null && hero.pic != null) picture(hero.pic);
      deck.farewell(hero, seat);
      deck.out.tune(.36f, 1);
      deck.out.to = 1;
    }
    cx.tune(.40f, .84f);
    cy.tune(.44f, .84f);
    w.tune(.38f, .94f);
    h.tune(.33f, .94f);
    veil.tune(.36f, 1);
    box(aim);
    veil.to = 0;
    anchor();
    boolean soon = caught && Home.front;
    int left = Home.left;
    show(HOME);
    early = soon;
    leftAt = left;
    await(item);
  }

  /** Waits until the real home screen, without the icon in the air, is drawn behind this sheet. */
  private void await(Scene.Item i) {
    Scene.flying = i;
    long id = began;
    Home.redraw(() -> g.ui.post(() -> {
      if (mode == HOME && began == id) {
        clear = true;
        log("home behind");
        run();
      }
    }));
  }

  private void tune(float resp, float z) {
    for (Spring s : all)
      if (s != veil) s.tune(resp, z);
  }

  void cancel() {
    if (mode != DRAG) return;
    tune(.28f, 1);
    aim.set(0, 0, Scene.W, Scene.H);
    box(aim);
    if (dealt && !along) deck.enter.to = 0;
    if (caught) {
      hidden = Home.stopped;
      w.to *= PAST;
      h.to *= PAST;
      show(OPEN);
      return;
    } // the app may not be there yet, so finish the opening
    if (!along) past();
    show(CANCEL);
  }

  // ---- the app switcher -------------------------------------------------------------------------------------
  boolean open() { return mode == DECK; }

  /** The finger pauses with an app in hand: the other apps slide in next to it, while it keeps following the finger. */
  boolean deal() {
    if (along && !there) {
      along = false;
      deck.pos.set(Math.min(deck.left() - 1, hero.slot.x + 1));
      return true;
    }
    if (mode != DRAG || dealt || pkg == null) return dealt;
    begin(false);
    deck.pos.set(deck.left() > 1 ? 1 : 0);
    deck.enter.to = 1;
    run();
    return true;
  }

  private void begin(boolean row) {
    dealt = true;
    along = row;
    coming = there = false;
    hero = under = deck.begin(pkg, row);
    if (loose || g.secret(pkg)) hero.bare(shot);
    else if (hero.pic == null && shot != null) hero.picture(shot, Size.whole(shot));
    deck.stack.set(0);
    if (row) {
      full(deck.next(hero, 1));
      full(deck.next(hero, -1));
    }
  }

  /** Side by side a card is as large as the screen: the large picture, if there still is one. */
  private void full(Deck.Card c) {
    Bitmap b = c == null ? null : memory.get(c.pkg);
    if (b != null) {
      c.picture(b, true);
      fresh.put(c.pkg, b);
    }
  }

  /**
   * The finger moves along the home bar: the apps lie side by side at full size and go with it, each only as far as
   * the next one.
   */
  private boolean along;

  boolean along() { return along; }

  boolean slide() {
    if (mode != DRAG || dealt || pkg == null) return along;
    begin(true);
    deck.pos.set(hero.slot.x);
    run();
    return true;
  }

  /** The same from the home screen: the last app comes in from the left, over it. */
  boolean slideHome() {
    if (!idle() || !attached) return false;
    bg = plain();
    hero = deck.begin(null, false);
    if (hero == null) {
      deck.end();
      return false;
    }
    dealt = coming = there = along = true;
    fly = plate = false;
    under = null;
    item = null;
    pkg = null;
    picture(null);
    deck.pos.set(0);
    deck.stack.set(0);
    deck.enter.set(1);
    full(hero);
    pre = 0;
    more = offY = 0;
    offX = -Scene.W - Deck.GAP;
    cx.set(Scene.W / 2f + offX);
    cy.set(Scene.H / 2f);
    w.set(Scene.W);
    h.set(Scene.H);
    cx.tune(.065f, 1);
    cy.tune(.065f, 1);
    w.tune(.075f, 1);
    h.tune(.075f, 1);
    veil.set(0);
    veil.tune(.16f, 1);
    getViewTreeObserver().registerFrameCommitCallback(() -> {
      Home o = Home.self;
      if (o != null) o.freeze();
    });
    prepare(null);
    show(DRAG);
    touch(true);
    g.sides(false);
    return true;
  }

  /**
   * Let go while moving along: the app in the direction of a flick, or the nearest one, fills the screen. dx = how far
   * the finger has come.
   */
  void land(float vx) { land(vx, false); }

  /** stay = Android took the finger away: nothing changes. */
  void land(float vx, boolean stay) {
    if (mode != DRAG || !along) return;
    if (stay) {
      if (there) {
        mode = DECK;
        leaveDeck();
      } else cancel();
      return;
    }
    float way = w.to + Deck.GAP, s = (cx.to - Scene.W / 2f) / way, t = s + vx * .10f / way;
    int by = Math.abs(vx) > 380 ? vx > 0 ? s > -.02f ? 1 : 0
            : s < .02f                   ? -1
                                         : 0
                                : Math.round(Scene.cl(Math.abs(t)) * .98f) * (t > 0 ? 1 : -1);
    if (there) {
      if (by >= 0 && (vx > 380 || s + 1 > .42f)) pick(hero, vx);
      else {
        mode = DECK;
        leaveDeck();
      }
      return;
    }
    Deck.Card c = by == 0 ? null : deck.next(hero, by);
    Log.i("HilariOS", "along: " + (c == null ? "stays" : by > 0 ? "to the app before" : "to the app after"));
    if (c == null || !c.app()) {
      cancel();
      cx.v = vx * .3f;
      return;
    }
    deck.stay(c);
    pick(c, vx);
    g.passing();
  }

  /** The same from the home screen: the whole stack comes in from the left. */
  boolean dealHome(float lift) {
    if (!idle() || !attached || deck.left() == 0) return false;
    dealt = coming = there = true;
    fly = false;
    bg = plain();
    along = false;
    hero = deck.begin(null, false);
    if (hero == null) {
      dealt = there = coming = false;
      deck.end();
      return false;
    }
    under = null;
    item = null;
    pkg = null;
    picture(null);
    deck.pos.set(0);
    deck.stack.set(1);
    deck.enter.set(1);
    deck.out.set(1);
    deck.out.tune(.46f, .94f);
    pre = lift;
    seat(true);
    rect(r);
    deck.farewell(hero, r);
    deck.peek(r);
    getViewTreeObserver().registerFrameCommitCallback(() -> {
      Home o = Home.self;
      if (o != null) o.freeze();
    });
    veil.set(0);
    veil.tune(.45f, 1);
    veil.to = 1;
    prepare(null);
    show(DECK);
    touch(true);
    g.sides(false);
    return true;
  }

  /** Finger off after calling up the cards from the home screen: now they come in all the way. */
  void present() {
    if (mode == DECK && deck.out.to > 0 && deck.out.to < 1) {
      deck.out.tune(.44f, .92f);
      deck.out.to = 0;
      run();
    }
  }

  /** Whose window the page of an app in Settings is: HyperOS keeps it in its Security app. */
  private static final Set<String> PAGE = Set.of("com.android.settings", "com.miui.securitycenter");

  /** Finger off: the cards settle into a stack with the previous app in the middle. */
  void settle() {
    if (mode != DRAG || !dealt) return;
    plate = false;
    if (loose || g.secret(pkg)) {
      picture(null);
      p.setShader(null);
      hero.let((fingerX - cx.x + w.x / 2) / w.x * Deck.PW, Deck.PH + 40);
    }
    pre = 1;
    item = null;
    tune(.531f, .94f);
    deck.rest(hero, seat);
    box(seat);
    deck.stack.tune(.531f, .94f);
    deck.stack.to = 1;
    deck.enter.to = 1;
    show(DECK);
    touch(true);
    g.sides(false);
    none();
  }

  /** Keeps the hero's springs on its seat while the row scrolls underneath. */
  private void seat(boolean now) {
    deck.rest(hero, seat);
    float x = seat.centerX(), y = seat.centerY(), a = seat.width(), b = seat.height();
    if (now) {
      cx.set(x);
      cy.set(y);
      w.set(a);
      h.set(b);
      return;
    }
    cx.x += x - cx.to;
    cx.to = x;
    cy.x += y - cy.to;
    cy.to = y;
    w.x += a - w.to;
    w.to = a;
    h.x += b - h.to;
    h.to = b;
  }

  void rise(float up) {
    if (mode != DECK) return;
    deck.rise.to = up <= 0 ? 0 : -up * .22f;
    run();
  }

  /** Back to the home screen: the stack leaves to the left. */
  void leaveDeck() {
    if (mode != DECK) return;
    menu.close();
    removeCallbacks(rest);
    along = false;
    item = null;
    pkg = null;
    rect(r);
    deck.farewell(hero, r);
    deck.out.tune(.44f, 1);
    deck.out.to = 1;
    for (Spring s : all)
      if (s != veil) s.set(s.x);
    veil.tune(.42f, 1);
    veil.to = 0;
    prepare(null);
    show(HOME);
    await(null);
  }

  /** The home screen came to the front by itself, for example through a home key. */
  void homeCame() {
    home0();
    if (idle()) g.settle();
  }

  private void home0() {
    if (mode == DECK && !coming) leaveDeck();
    else if (mode == DRAG) {
      g.interrupted();
      drop();
    } else if (mode == HOME && !handed && !(dealt && there)) {
      came = SystemClock.uptimeMillis();
      clear = false;
      await(item);
      postDelayed(wake, BACK_IN + 20);
    }
  }

  /** A card went away by itself, because its app was removed from the phone. */
  /** The app of this card is gone from the phone. */
  void lost(Deck.Card c) {
    if (menu.card == c) {
      menu.clear();
      deck.hold(null);
      if (order.isEmpty() && parting) {
        removeCallbacks(stuck);
        g.end(null);
        parting = false;
      }
    }
    for (Hand h : hands)
      if (h.card == c) {
        h.does = IDLE;
        h.card = null;
      }
    if (under == c) under = null;
    none();
  }

  private void none() {
    if (mode == DECK && deck.left() == 0) {
      leaveDeck();
      g.homeIfNeeded();
    } else poke();
  }

  /** The phone was turned: cards made for an upright screen no longer fit. */
  boolean turned() {
    if (mode != DECK && mode != DRAG && mode != CANCEL) return false;
    drop();
    return true;
  }

  /** Home was pressed while the home screen was already in front, behind the cards. */
  void homeKey() {
    if (mode == DECK) leaveDeck();
  }

  /** A card was tapped: move closer to it until it fills the screen. */
  private void pick(Deck.Card c) { pick(c, 0); }

  /** Full size, and nothing goes further than that. */
  private void arrive() {
    if (w.x >= Scene.W) w.set(Scene.W);
    if (h.x >= Scene.H) h.set(Scene.H);
    stop(cx, Scene.W / 2f);
    stop(cy, Scene.H / 2f);
  }

  private static void stop(Spring s, float at) {
    if (s.to != at && (s.to - at) * (s.x - at) > 0) s.set(at);
  }

  /**
   * Aims a little past the end, all four by the same share, so the card arrives everywhere at once and crisply instead
   * of creeping up to it.
   */
  private void past() {
    for (Spring s : new Spring[] {cx, cy, w, h})
      s.to += (s.to - s.x) * .083f;
  }

  /** The app is still there right behind this card: it shows through while the card grows. */
  private boolean clearing;

  /** vx = the finger was moving along the home bar when it let go. */
  private void pick(Deck.Card c, float vx) {
    rect(r);
    deck.now(c, hero, r, seat);
    seat.offset(deck.slid(), -deck.rise.x - c.up.x);
    hero = c;
    g.expect(c.pkg);
    cx.set(seat.centerX());
    cy.set(seat.centerY());
    w.set(seat.width());
    h.set(seat.height());
    c.press.set(0);
    aim.set(0, 0, Scene.W, Scene.H);
    deck.rise.to = 0;
    if (along) {
      cx.v = Math.max(-7000, Math.min(7000, vx));
      tune(.32f, 1);
      veil.tune(.3f, 1);
    } else {
      deck.apart.to = 1;
      tune(.336f, 1);
    }
    box(aim);
    if (c == under) {
      show(CANCEL);
      clearing = c.frost != null;
      if (!along) past();
      return;
    } // it is still there, right behind this sheet
    item = c.item;
    pkg = c.pkg;
    appSeen = false;
    dim = 0;
    Scene.flying = null;
    plate = false;
    turn = TURN;
    ease = 1;
    g.skipHome();
    hidden = Home.stopped;
    picture(null);
    Bitmap b = memory.get(pkg);
    if (b != null) {
      c.picture(b, true);
      fresh.put(pkg, b);
    }
    if (along) {
      w.to *= PAST;
      h.to *= PAST;
    } else past();
    veil.to = 1;
    int n = trip = g.nav;
    g.launch(c.item, n);
    show(OPEN);
  }

  /** The number of the trip a tapped card started; -1 = opened from an icon. */
  private int trip = -1;

  /**
   * One finger on the cards. The first one scrolls, opens or holds; every one of them can push a card of its own away,
   * as on an iPhone.
   */
  private static final class Hand {
    int id;
    float x, y, tx, ty;
    Deck.Card card;
    /** it was alone when it came down: only this one scrolls, opens and holds */
    boolean first;
    /**
     * may choose a row of the menu: the finger that opened it only after it has moved, or lifting it would press
     * whatever came up under it
     */
    boolean armed;
    /**
     * NEW = not known yet, ROW = scrolls, AWAY = pushes a card up, MENU = on the menu, IDLE = means nothing any more
     */
    int does;
  }

  private static final int NEW = 0, ROW = 1, AWAY = 2, MENU = 3, IDLE = 4;
  private boolean cards, brake;
  private VelocityTracker vt;
  private final ArrayList<Hand> hands = new ArrayList<>(3);
  private final Hold menu = new Hold();
  private static final int LONG = 480;
  private final Runnable rest = this::rest;

  private Hand hand(int id) {
    for (Hand h : hands)
      if (h.id == id) return h;
    return null;
  }

  private boolean doing(int what) {
    for (Hand h : hands)
      if (h.does == what) return true;
    return false;
  }

  private void cards(MotionEvent e) {
    if (mode != DECK) return;
    int a = e.getActionMasked(), i = e.getActionIndex();
    if (a == MotionEvent.ACTION_DOWN) {
      if (vt != null) vt.recycle();
      vt = VelocityTracker.obtain();
      for (Hand h : hands)
        lost(h); /* the end of the last touch never came */
      hands.clear();
    }
    if (vt == null) return;
    vt.addMovement(e);
    switch (a) {
      case MotionEvent.ACTION_DOWN:
      case MotionEvent.ACTION_POINTER_DOWN:
        touchDown(e.getPointerId(i), e.getX(i), e.getY(i), a == MotionEvent.ACTION_DOWN);
        break;
      case MotionEvent.ACTION_MOVE:
        for (int n = 0; n < e.getPointerCount(); n++) {
          Hand h = hand(e.getPointerId(n));
          if (h != null) move(h, e.getX(n), e.getY(n));
        }
        break;
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_POINTER_UP: {
        Hand h = hand(e.getPointerId(i));
        if (h == null) break;
        move(h, e.getX(i), e.getY(i));
        hands.remove(h);
        if ((e.getFlags() & MotionEvent.FLAG_CANCELED) != 0) {
          lost(h);
          break;
        } /* the palm of a hand */
        vt.computeCurrentVelocity(1000, 9000);
        up(h, vt.getXVelocity(h.id), vt.getYVelocity(h.id));
        break;
      }
      case MotionEvent.ACTION_CANCEL:
        for (Hand h : new ArrayList<>(hands))
          lost(h);
        hands.clear();
        break;
    }
    if (mode == DECK) run();
  }

  private void touchDown(int id, float x, float y, boolean first) {
    removeCallbacks(rest);
    Hand h = new Hand();
    h.first = first;
    h.id = id;
    h.x = h.tx = x;
    h.y = h.ty = y;
    if (menu.up()) {
      if (first) {
        h.does = MENU;
        h.armed = true;
        menu.touch(x, y);
        hands.add(h);
      }
      return;
    }
    if (parting || !first && doing(ROW)) return;
    rect(r);
    h.card = deck.hit(x, y, hero, r);
    for (Hand o : hands)
      if (o.card != null && o.card == h.card) return;
    if (!first && h.card == null) return;
    hands.add(h);
    if (first) {
      brake = deck.racing();
      deck.grip(h.card);
      if (h.card != null && !brake) {
        h.card.press.to = 1;
        postDelayed(rest, LONG);
      }
    }
  }

  private void move(Hand h, float x, float y) {
    h.x = x;
    h.y = y;
    Deck.Card c = h.card;
    if (h.does == MENU) {
      h.armed |= Math.hypot(x - h.tx, y - h.ty) > 40;
      if (h.armed && menu.touch(x, y)) g.tap(Buzz.TICK);
      return;
    }
    if (c != null && c.tossed) return; // that app was just removed from the phone
    if (h.does == NEW && Math.hypot(x - h.tx, y - h.ty) > 24) {
      removeCallbacks(rest);
      if (c != null) c.press.to = 0;
      boolean tall = Math.abs(y - h.ty) > Math.abs(x - h.tx);
      h.does = tall && c != null ? AWAY : h.first && !doing(AWAY) ? ROW : IDLE;
      h.tx = x;
      h.ty = y;
      if (h.does == AWAY) deck.lift(c);
    }
    if (h.does == ROW) deck.drag(x - h.tx);
    else if (h.does == AWAY) {
      float d = y - h.ty;
      c.up.set(d < 0 ? d : 90 * d / (d + 260));
    }
  }

  /** The finger is gone without having meant anything. */
  private void lost(Hand h) {
    removeCallbacks(rest);
    if (h.does == MENU) {
      menu.touch(-1, -1);
      return;
    }
    if (h.card != null && !h.card.tossed) {
      h.card.press.to = 0;
      h.card.hand = false;
      if (h.does == AWAY) h.card.up.to = 0;
    }
    if (h.does == ROW) deck.fling(h.x - h.tx, 0);
  }

  private void up(Hand h, float vx, float vy) {
    removeCallbacks(rest);
    Deck.Card c = h.card;
    if (h.does == MENU) {
      if (!h.armed) return;
      boolean on = menu.on(h.x, h.y);
      Runnable go = menu.let(h.x, h.y);
      if (go != null) {
        g.tap(Buzz.TAP);
        go.run();
      } else if (!on && !fresh(h) && !menu.on(h.tx, h.ty)) menu.close(); /* slid off a row: never mind, it stays */
      return;
    }
    if (c != null) {
      c.press.to = 0;
      if (c.tossed) return;
    }
    switch (h.does) {
      case NEW:
        if (!h.first || !hands.isEmpty()) return;
        if (brake) deck.fling(0, 0);
        else if (c != null) pick(c);
        else {
          leaveDeck();
          g.homeIfNeeded();
        }
        return;
      case ROW:
        deck.fling(h.x - h.tx, vx);
        return;
      case AWAY:
        c.hand = false;
        float at = c.up.x;
        if (at < -60 && at + vy * .30f < -760 && deck.may(c)) away(c, vy);
        else {
          c.up.tune(.34f, .86f);
          c.up.v = vy;
          c.up.to = 0;
        }
        return;
    }
  }

  /** The finger that opened the menu has not left the card yet: lifting it there leaves the menu open. */
  private boolean fresh(Hand h) { return h.card != null; }

  /**
   * A card is thrown away. The app itself cannot be closed (docs/switcher.md), but everything one would notice of it:
   * it begins afresh the next time, and what it plays stops.
   */
  private void away(Deck.Card c, float v) {
    boolean here = c == under;
    Log.i("HilariOS", here ? "threw away the app in front" : "threw a card away");
    deck.toss(c, v);
    g.tap(Buzz.TAP);
    farewell(c);
    if (here) {
      under = null;
      coming = true;
    }
    if (deck.left() == 0) {
      leaveDeck();
      g.homeIfNeeded();
    } else {
      if (here) g.homeIfNeeded();
      run();
    }
  }

  private void farewell(Deck.Card c) {
    g.afresh.add(c.pkg);
    forget(c.pkg);
    Notices.hush(c.pkg);
  }

  /** The finger rests on a card: its menu. */
  private void rest() {
    if (mode != DECK || hands.size() != 1 || hands.get(0).does != NEW || !hands.get(0).first) return;
    Hand h = hands.get(0);
    Deck.Card c = h.card;
    if (c == null || c.tossed || parting) return;
    h.does = MENU;
    h.tx = h.x;
    h.ty = h.y;
    ArrayList<Menu.Row> l = new ArrayList<>();
    if (c.app()) l.add(new Menu.Row("Force Stop…", Menu.STOP, false, () -> end(c)));
    l.add(new Menu.Row("Close All", Menu.ALL, true, this::all));
    menu.show(deck, c, l);
    g.tap(Buzz.GRIP);
    Log.i("HilariOS", "menu of a card");
    run();
  }

  /**
   * Only the owner may end an app for real, on its page in Settings. Once that is done its card goes too
   * (Gestures.ended).
   */
  private void end(Deck.Card c) {
    menu.fold();
    parting = true;
    postDelayed(stuck, 2000);
    g.end(c.pkg);
  }

  private final Runnable stuck = this::stuck;

  private void stuck() {
    g.end(null);
    parting = false;
    menu.back();
    run();
  }

  /** All of them, one after the other, beginning with the one that was held. */
  private void all() {
    menu.fold();
    parting = true;
    order.clear();
    for (Deck.Card c : deck.cards)
      if (!c.tossed && deck.may(c)) order.add(c);
    float f = deck.pos.x;
    order.sort((a, b)
                   -> Float.compare(
                       a == menu.card ? -1 : Math.abs(a.slot.x - f), b == menu.card ? -1 : Math.abs(b.slot.x - f)));
    under = null;
    coming = true;
    g.homeIfNeeded();
    Log.i("HilariOS", "all cards go");
    tossing.run();
  }

  private final ArrayList<Deck.Card> order = new ArrayList<>();
  private final Runnable tossing = this::tossing;

  private void tossing() {
    if (mode != DECK) return;
    if (order.isEmpty()) {
      leaveDeck();
      return;
    }
    Deck.Card c = order.remove(0);
    if (!c.tossed) {
      deck.up(c);
      farewell(c);
    }
    run();
    postDelayed(tossing, order.isEmpty() ? 150 : 38);
  }

  /**
   * The cards are about to go, whatever a finger does now; and they fade, because the app that comes is already there.
   */
  private boolean parting, thin;

  void back(boolean right, float y, float pull) {
    if (!idle() && mode != BACK) return;
    this.right = right;
    ay = y;
    armed = pull >= 1;
    if (mode != BACK) {
      arrow.set(0);
      arrow.to = pull;
      show(BACK);
    } else {
      arrow.to = pull;
      run();
    }
  }

  void backEnd() {
    if (mode == BACK) {
      arrow.to = 0;
      landed = true;
      run();
    }
  }

  /**
   * How strong the blur behind is at most. An app on your finger or on its way home only softens the home screen; full
   * blur is for the cards and for opening.
   */
  private static final float LIGHT = .27f;
  private final Spring most = new Spring(.22f, 1);

  /**
   * How far the home screen is from its normal look. Reaches exactly 0 while the icon is still settling, so the real
   * one can take over early.
   */
  private float away() { return mode == HOME ? Math.max(0, (veil.x - .07f) / .93f) : veil.x; }

  /** The real home screen is drawn and nothing of the old app is left on top of it. */
  private boolean real() {
    return clear
        && (dealt && there
            || Home.front && (!early || Home.left != leftAt)
                && (Home.settled || SystemClock.uptimeMillis() > Math.max(began + 900, came + BACK_IN)));
  }

  /**
   * Android does not always say that its own motion is over, least of all when an app is closed before it was there.
   * This long after the home screen came back it is.
   */
  private static final int BACK_IN = 450;

  private static boolean near(Spring s, float d) { return Math.abs(s.x - s.to) < d && Math.abs(s.v) < 110; }

  @Override
  public void doFrame(long t) {
    running = false;
    if (idle() || empty) return;
    first();
    float dt = last == 0 ? 1 / 120f : Math.min(.034f, (t - last) / 1e9f);
    last = t;
    long age = SystemClock.uptimeMillis() - began;
    boolean moving = false;
    if (mode == BACK) {
      arrow.step(dt);
      moving = !arrow.rest(.004f);
      if (landed && !moving) {
        if (g.leftBack()) {
          mode = WARM;
          invalidate();
          removeCallbacks(cool);
          postDelayed(cool, 600);
        } else drop();
        return;
      }
    } else {
      if (dealt) {
        moving |= deck.step(dt) | menu.step(dt);
        if (mode == DECK) seat(false);
      }
      for (Spring s : all) {
        s.step(dt);
        moving |= !s.rest(s == veil ? .0015f : .3f);
      }
      if (dim > 0) {
        dim = Math.max(0, dim - dt / .12f);
        moving = true;
      }
      if (ease < 1) {
        ease = Math.min(1, ease + dt / .11f);
        moving = true;
      }
      if (mode != CANCEL) most.to = dealt || mode == OPEN ? 1 : LIGHT;
      most.step(dt);
      moving |= !most.rest(.004f);
      switch (mode) {
        case OPEN:
          arrive();
          boolean full = w.x == Scene.W && h.x == Scene.H
              && (along ? Math.abs(cx.x - Scene.W / 2f) < 1.5f && Math.abs(cx.v) < 90
                          && Math.abs(cy.x - Scene.H / 2f) < 1.5f
                        : Math.abs(cx.x - Scene.W / 2f) < 24);
          if (full) {
            cx.set(Scene.W / 2f);
            cy.set(Scene.H / 2f);
            if (!landed) {
              landed = true;
              log("full size");
            }
            if (!dealt && dim == 0 && ease == 1) {
              veil.set(1);
              most.set(1);
              moving = false;
            }
          } /* nothing behind it can be seen any more: leave the chip to the app that is starting */
          if (full && !held()
              && (vacated || Home.stopped && (appSeen && (!hidden || age > 420) || age > 600) || expired)) {
            fade -= dt / (hero != null && dealt && hero.frost != null ? .07f : .042f);
            moving = true;
          }
          break;
        case DECK:
          if (thin) {
            fade -= dt / .16f;
            moving = true;
          }
          break;
        case CANCEL:
          if (!along) arrive();
          if (!along && w.x == Scene.W && h.x == Scene.H && Math.abs(cx.x - Scene.W / 2f) < 24
              || near(w, 3) && near(h, 4) && near(cx, 3) && near(cy, 3))
            fade = 0;
          break;
        case HOME:
          if (item != null) {
            float x = wayX(), y = wayY();
            if (x != seenX || y != seenY || Scene.pageX % Scene.W != 0) moving = true;
            if ((x != 0 || y != 0) && seenX == 0 && seenY == 0) veil.tune(.16f, 1);
            seenX = x;
            seenY = y;
          } /* you are already moving on, so the home screen gets sharp at once */
          if (!landed && near(w, 1.5f) && near(h, 1.5f) && near(cx, 1.5f) && near(cy, 1.5f) && away() <= 0
              && (!dealt || deck.out.x > .97f)) {
            landed = true;
            log("icon landed");
          }
          // The real icon appears under the flying one first, and only then does this sheet go away: no gap, no blink.
          if (landed && real() && !handed) {
            handed = true;
            if (item == null) fade = 0;
            else {
              Scene.flying = null;
              long id = began;
              Home.redraw(() -> g.ui.post(() -> {
                if (mode == HOME && began == id) {
                  log("home took over");
                  leave();
                }
              }));
            }
          }
          if (expired) fade = 0;
      }
      if (fade <= 0) {
        log("stage " + mode + " done");
        if (mode == HOME) leave();
        else drop();
        return;
      }
    }
    bare = mode == HOME && real() && away() <= 0;
    if (mode != BACK) solid(fade >= 1 && !bare && !over && !(mode == CANCEL && clearing));
    if (mode == DECK && !moving && !fresh.isEmpty()) shrink();
    invalidate();
    if (moving) {
      running = true;
      Choreographer.getInstance().postFrameCallback(this);
    } // nothing moving = nothing drawn
  }

  @Override
  protected void onDraw(Canvas c) {
    if (mode == WARM) {
      hold(c);
      if (--warming > 0) postInvalidateOnAnimation();
    } /* four empty frames: Android sets up all its screen memory now, not in the middle of the motion */
    if (idle() || empty) return;
    if (mode == BACK) {
      arrow(c);
      return;
    }
    float fa = Scene.cl(fade), out = away();
    rect(r);
    r.offset(wayX(), wayY());
    boolean full = r.left <= 0 && r.top <= 0 && r.right >= Scene.W && r.bottom >= Scene.H;
    if (dealt) {
      stack(c, fa, out);
      if (!fly) return;
    }
    float at = Scene.cl((r.width() - Scene.IC) / (Scene.W - Scene.IC)), rad = round(r.width()),
          icon =
              item == null || (mode == DRAG || mode == CANCEL) && !caught ? 0 : Soft.smooth((.21f - at) / .16f) * ease,
          ghost = item == null && mode == HOME ? Scene.cl(at * 3) : 1;
    // First the card turns square, then the icon comes in over what is left of the app. The other way round you would
    // see two pictures at once.
    if (item != null && (mode != DRAG && mode != CANCEL || caught)) {
      float q = Soft.smooth((turn - at) / Math.max(.12f, turn - .20f)) * ease,
            tall = Scene.mix(r.height(), r.width(), q) / 2, y = r.centerY();
      if (r.height() > r.width()) {
        r.top = y - tall;
        r.bottom = y + tall;
      }
    }
    // While fading, only the card fades: what is behind it is already the real screen. The home scene is painted around
    // the card, never under it, and not at all once the real one is there.
    if (!full && fa >= 1 && !bare && !dealt && !over) {
      hole.set(r);
      hole.inset(rad * .3f, rad * .3f);
      boolean solid =
          ghost >= 1 && ((mode == OPEN || plate) && shot == null ? at > .09f : icon < .004f || shot != null);
      gapW.set(hole);
      Scene.back(c, out * most.x, solid ? hole : null, solidOn);
      page(c, out * most.x, 1 - .10f * out, solid ? gapW : null);
    }
    float side = Math.min(r.width(), r.height()) / 2; // the icon keeps its shape while the card around it stretches
    if ((mode == OPEN || fly || plate) && shot == null) {
      p.setShader(null);
      p.setColor(bg);
      p.setAlpha(Math.round(255 * fa * ghost * Scene.cl(at * 12)));
      c.drawRoundRect(r, rad, rad, p);
      side = fly        ? Scene.mix(Math.min(138, 96 * r.width() / Deck.PW), side, icon)
          : side <= 150 ? side
                        : Scene.mix(150, 138, at);
      icon = 1;
    } // no picture: protected apps do not allow one
    else if (shot != null && icon < .995f) {
      float k = r.width() / shot.getWidth(), z = r.width() / Scene.W;
      m.setScale(k, k);
      m.postTranslate(r.left, r.top);
      shotS.setLocalMatrix(m);
      p.setShader(shotS);
      p.setAlpha(Math.round(255 * ghost * fa));
      boolean strip = mode == OPEN && below && fa < 1 && icon <= 0
          && Size.whole(shot); /* fading: the painted-over strip replaces the old status bar instead of lying
                                            on it, or an old island would shine through */
      if (strip) {
        c.save();
        c.clipRect(r.left, r.top + top * z, r.right, r.bottom);
      }
      c.drawRoundRect(r, rad, rad, p);
      if (strip) c.restore();
      if (icon < .6f && Size.whole(shot))
        clean(c, k, z, (mode == OPEN && below ? 1 : Scene.cl((1 - at) * 90)) * ghost * fa * (1 - icon),
            (full ? 0 : ghost) * fa * (1 - icon), rad);
    }
    if (icon > .004f && item != null) {
      sq.set(r.centerX() - side, r.centerY() - side, r.centerX() + side, r.centerY() + side);
      ip.setAlpha(Math.round(255 * icon * fa));
      Style.icon(c, item.icon, sq, ip, dim);
      if (item.unread > 0 && at < .083f && !item.lib && (mode == OPEN || mode == HOME && aim.width() > 120))
        synchronized (Scene.class) { Scene.badge(c, sq, item.unread, fa * Scene.cl(1 - at * 12), null); }
    }
    if (!below) {
      p.setShader(null);
      p.setColor(0xFFB9B9BB);
      p.setAlpha(mode == OPEN && at > .9f ? 0 : Math.round(235 * fa));
      c.drawRoundRect(327, 2372 + Size.LOWER, 753, 2383 + Size.LOWER, 6, 6, p);
    } // stands in for the home bar this sheet covers
  }

  /** The switcher: blurred wallpaper, the home screen coming or going, and the cards. */
  private void stack(Canvas c, float fa, float out) {
    box.set(fly ? seat : r);
    deck.place(hero, box, fly ? hero : null, hole);
    if (fly && r.width() > 480) {
      hole.set(r);
      hole.inset(38, 38);
    } // from here on it turns into its icon and no longer hides all of that
    if (fa >= 1 && !bare) {
      boolean gap = !hole.isEmpty();
      gapW.set(hole);
      Scene.back(c, out * most.x, gap ? hole : null, solidOn);
      page(c, out * most.x, 1 - .10f * (mode == DECK ? pre + (1 - pre) * out : out), gap ? gapW : null);
    }
    int dark = Math.round(82 * Scene.cl(menu.open.x) * fa);
    if (dark > 0) c.drawColor(dark << 24 | 0x04050A);
    if (hero != null) {
      boolean back = mode == CANCEL && clearing;
      hero.clear = back ? Soft.smooth((r.width() - 830) / 215) : 0;
      hero.still = back ? Soft.smooth((r.width() - Deck.PW) / 105) : 0;
    }
    deck.draw(c, hero, fly ? hero : null, fa, bg);
    if (menu.seen()) menu.draw(c, haze);
  }

  /**
   * Corner radius of a card this wide: the screen's own when full, a little rounder in the switcher, the icon's shape
   * at the end.
   */
  static float round(float w) {
    float at = Scene.cl((w - Scene.IC) / (Scene.W - Scene.IC));
    return at > .645f ? Scene.mix(117, corner, (at - .645f) / .355f) : Scene.mix(.235f * w, 117, at / .645f);
  }

  /**
   * Takes the clock and the home bar out of the shrinking picture by stretching the row of pixels next to them: the
   * real ones stay where they are. k = from the picture to the card, z = from the sheet to it.
   */
  private final Rect foot = Size.row(316, 2362 + Size.LOWER, 764);

  private void clean(Canvas c, float k, float z, float al, float bar, float rad) {
    float end = r.top + (2364 + Size.LOWER) * z;
    if (end < r.bottom && bar > .01f) {
      ip.setAlpha(Math.round(255 * bar));
      dst.set(r.left + 316 * z, end, r.left + 764 * z, Math.min(r.bottom, end + 26 * z));
      c.drawBitmap(shot, foot, dst, ip);
    }
    if (al < .01f) return;
    ip.setAlpha(Math.round(255 * al));
    float x = r.left, y = r.top;
    m.setScale(k, 4000);
    m.postTranslate(x, y - (Size.px(top) + 1.5f) * 4000);
    shotS.setLocalMatrix(m);
    p.setAlpha(ip.getAlpha());
    c.save();
    c.clipRect(x, y, r.right, y + top * z);
    c.drawRoundRect(r, rad, rad, p);
    c.restore();
  }

  private void arrow(Canvas c) {
    float a = Math.min(1.15f, arrow.x), x = -62 + 104 * a, s = 46 * (.72f + .28f * Math.min(1, a));
    if (right) x = Scene.W - x;
    p.setShader(null);
    p.setStyle(Paint.Style.FILL);
    p.setColor(armed ? 0xFFFFF7EC : 0xCC23262F);
    p.setAlpha(Math.round((armed ? 245 : 215) * Scene.cl(a * 1.4f)));
    c.drawCircle(x, ay, s, p);
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(7);
    p.setStrokeCap(Paint.Cap.ROUND);
    p.setStrokeJoin(Paint.Join.ROUND);
    p.setColor(armed ? 0xFF23262F : 0xFFFFF7EC);
    p.setAlpha(Math.round(255 * Scene.cl(a * 1.4f)));
    chevron.rewind();
    chevron.moveTo(x + 7, ay - 17);
    chevron.lineTo(x - 10, ay);
    chevron.lineTo(x + 7, ay + 17);
    c.drawPath(chevron, p);
    p.setStyle(Paint.Style.FILL);
  }
}

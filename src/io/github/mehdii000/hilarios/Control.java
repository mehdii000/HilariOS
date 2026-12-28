package io.github.mehdii000.hilarios;

import android.accessibilityservice.AccessibilityService;
import android.app.*;
import android.app.AppOpsManager;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.os.PowerManager;
import android.os.Process;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.provider.Settings;
import android.telephony.SignalStrength;
import android.telephony.TelephonyManager;
import android.text.*;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The control centre, pulled down anywhere on the right half of the top edge, upright, sideways and on the lock screen.
 * HyperOS's own one only comes with the button at the top left (Gestures.xiaomi). Module.java says what there is,
 * Grid.java where it is, Arrange.java changes that, Big.java holds what a longer touch opens. Wi-Fi and Bluetooth go
 * through a tiny second app (radio/), because Android refuses them to apps as new as this one; the rest of what only
 * Android may switch is in Switches.java. There is no window while it is closed and nothing is watched. Everything here
 * belongs to the motion thread, all questions to Android go to the slow one.
 */
final class Control implements Choreographer.FrameCallback {
  /**
   * Measured on Apple's own pictures (1 point = 2.75 pixels here): four columns, S wide with GAP between them. ROUND =
   * the corners of everything two cells high; PAD, DOT = the round buttons in there, around the middle of the corner,
   * so that the glass around them is equally wide everywhere; IN = pictures and words, which have corners and need
   * more. TOP = the two small buttons.
   */
  static final int S = 188, GAP = 44, X = 98, Y = 357, WIDE = 2 * S + GAP, ROUND = 112, DOT = 152,
                   PAD = ROUND - DOT / 2, IN = 50, TOP = 100, STEP = S + GAP;

  /** Every button has a number. */
  static final int PLANE = 0, DATA = 1, WIFI = 2, BLUE = 3, TURN = 4, BELL = 5, MOON = 6, TORCH = 7, TIMER = 8,
                   CALC = 9, CAMERA = 10, CALLS = 11;

  /** HyperOS's own panel */
  static final int MORE = 12, LIGHT = 13, SOUND = 14, MUSIC = 15, POWER = 16, SAVER = 17, SCAN = 18, DARK = 19,
                   NIGHT = 20, AUTO = 21, HOT = 22, PLACE = 23, NFC = 24, AWAKE = 25, LOCK = 26, SHOT = 27, SLEEP = 28,
                   VPN = 29;

  /** the block with the first four */
  static final int LINKS = 30;

  /** arranging */
  static final int PLUS = 31, COUNT = 32;

  /** and this many places for apps */
  static final int MOST = COUNT + 16;

  static final int WHITE = 0xFFFFFFFF, INK = 0xFF1C1C1E, GREEN = 0xFF5BCD75, SKY = 0xFF1F95FF, ORANGE = 0xFFFE8F3D,
                   RED = 0xFFFC676A, INDIGO = 0xFF6055F6, SUN = 0xFFFDCC03, SEA = 0xFF00C0E7;

  /** the glass itself, a round button on it, and a tile that is on */
  static final int GLASS = 0x00FFFFFF, DIM = 0x2BFFFFFF, LIT = 0xF7FFFDFA;

  /**
   * want = what was asked for, as long as Android has not said so itself. kick = its symbol moves once when it is
   * switched.
   */
  static final class Tile {
    final RectF at = new RectF();
    float late;
    int row;
    final Spring press = new Spring(.24f, .60f), on = new Spring(.28f, 1), kick = new Spring(.42f, .26f);

    /**
     * the light its colour throws into the glass: it follows the button, and lingers a moment when that has gone out
     */
    final Spring light = new Spring(.46f, 1);

    /** where it is on its way to its cell, and how big */
    final Spring x = new Spring(.36f, .84f), y = new Spring(.36f, .84f), w = new Spring(.36f, .84f),
                 h = new Spring(.36f, .84f);

    /** 0 = not there (any more) */
    final Spring here = new Spring(.30f, .78f);
    boolean want;
    long until;
    /** which tap was the last one, and which one Android has been told of */
    volatile int asked, done;
    String state = "";

    boolean on() { return on.to > .5f; }

    /** A push from where it is, not a jump: it swells within a tenth of a second and swings out. */
    void kick() {
      kick.to = 0;
      kick.v = 21;
    }

    {
      here.set(1);
    }

    void go(RectF r, boolean now) {
      x.to = r.left;
      y.to = r.top;
      w.to = r.width();
      h.to = r.height();
      if (now) {
        x.set(x.to);
        y.set(y.to);
        w.set(w.to);
        h.set(h.to);
        at.set(r);
      }
    }

    /** Shortened once and not for every picture. */
    private String full = "", cut = "";
    private float size, room;

    String fit(Control c, String s, float z, float w) {
      w = Math.round(w / 8) * 8;
      if (z != size || w != room || !s.equals(full)) {
        full = s;
        size = z;
        room = w;
        c.font(Scene.semi, z);
        cut = c.cut(s, w);
      }
      return cut;
    }

    boolean step(float dt) {
      if (x.rest(.2f) & y.rest(.2f) & w.rest(.2f) & h.rest(.2f)) {
        if (Math.abs(at.left - x.x) + Math.abs(at.top - y.x) + Math.abs(at.width() - w.x) + Math.abs(at.height() - h.x)
            < .01f)
          return false;
      } else {
        x.step(dt);
        y.step(dt);
        w.step(dt);
        h.step(dt);
      }
      at.set(x.x, y.x, x.x + w.x, y.x + h.x);
      return true;
    }
  }

  final Tile[] tiles = new Tile[MOST];
  {
    for (int i = 0; i < MOST; i++)
      tiles[i] = new Tile();
  }
  final Gestures g;
  private Pane pane;
  private boolean running;
  private long last;

  /**
   * open = 0..1 and a little more when pulled further, pic = the blurred picture behind it, fade = all of it goes at
   * once because something else opens, over = how far a slider has been pushed past its end, word = the line of text at
   * the top.
   */
  final Spring open = new Spring(.42f, .80f), pic = new Spring(.12f, 1), fade = new Spring(.15f, 1),
               light = new Spring(.18f, 1), sound = new Spring(.18f, 1), over = new Spring(.30f, .5f),
               word = new Spring(.24f, 1);
  private final Spring[] springs = {open, pic, fade, light, sound, over, word};
  private Bitmap[] back;
  private volatile int run;
  private String time = "", power = "", words = "", net = "";
  private float filled = 1;
  /** in per cent, on the cable, and for how long there will be some */
  int charge;
  boolean plugged;
  String lasts = "";
  private int bars;
  private boolean charging, saving;
  final RectF group = tiles[LINKS].at;
  final Grid grid = new Grid();
  final Arrange arr;
  private final RectF screen = new RectF();
  /** The apps on this phone that make a tunnel (VPN). */
  volatile List<String[]> tunnels = List.of();
  /** What this phone has. */
  volatile boolean[] exists = new boolean[MOST];

  /** The app that was in front when it opened; null = the home screen. When another one comes, it closes. */
  volatile String under;

  /**
   * The screen as it is held, and where the tiles begin. TALL = how far the finger has to go until all of it is there.
   */
  int W, H, tall;
  float X0, Y0;
  boolean wide;
  final Big big;

  Control(Gestures g) {
    this.g = g;
    big = new Big(this);
    arr = new Arrange(this);
    layout(Scene.W, Scene.H);
    fade.set(1);
    g.later(this::arranged);
  }

  /**
   * Upright eight rows; on its side the first four are on the left and the rest next to them, so that every row stays
   * together, as on an iPhone.
   */
  private void layout(int w, int h) {
    if (w == W && h == H) return;
    W = w;
    H = h;
    wide = w > h;
    tall = wide ? 430 : 760;
    X0 = wide ? (w - 8 * S - 8 * GAP) / 2f : X;
    Y0 = wide ? (h - 4 * S - 3 * GAP) / 2f + 36 : Y;
    screen.set(0, 0, w, h);
    spread(true);
    float y = wide ? Y0 + 42 : TOP, m = wide ? X0 - 150 : X;
    tiles[MORE].at.set(m, y - 42, m + 84, y + 42);
    tiles[PLUS].at.set(
        m + (wide ? 0 : 118), y - 42 + (wide ? 118 : 0), m + 84 + (wide ? 0 : 118), y + 42 + (wide ? 118 : 0));
    tiles[POWER].at.set(w - m - 84, y - 42, w - m, y + 42);
    tiles[POWER].late = .105f;
    big.layout();
  }

  private final RectF cell = new RectF();
  /** What is on the panel, in the order it is drawn. */
  private List<Grid.Place> shown0 = List.of();

  /** Sends everything to its cell. now = without a motion. */
  void spread(boolean now) {
    shown0 = wide ? grid.wide() : grid.all;
    for (Grid.Place p : shown0) {
      Tile t = tiles[p.m.n];
      place(cell, p.c, p.r, p.w, p.h);
      if (p.m.n != arr.held()) t.go(cell, now);
      t.late = Math.min(.31f, (3 - p.c) * .035f + p.r * .036f);
      t.row = p.r;
    }
    links();
  }

  /** The four round buttons go where their block goes. */
  private void links() {
    if (!grid.has(LINKS)) return;
    float in = WIDE - PAD - DOT;
    for (int i = 0; i < 4; i++) {
      float x = group.left + (i % 2 == 0 ? PAD : in), y = group.top + (i / 2 == 0 ? PAD : in);
      tiles[i].at.set(x, y, x + DOT, y + DOT);
    }
  }

  /** Is this button to be seen, alone or in its block? */
  boolean there(int n) {
    boolean l = false;
    for (Grid.Place p : shown0) {
      if (p.m.n == n) return true;
      l |= p.m.n == LINKS;
    }
    return l && n >= 0 && n <= BLUE;
  }

  /** Slow thread: has somebody arranged it anew, or has it just been read for the first time? */
  private void arranged() {
    String s = grid.load(g.getExternalFilesDir(null));
    if (s != null)
      g.ui.post(() -> {
        if (arr.up()) return;
        grid.all = Grid.read(s);
        spread(true);
        go();
        g.later(() -> {
          grid.taken();
          apps();
        });
      });
    else apps();
  }

  /**
   * Slow thread: icons and names for the apps on the panel. One that is gone from the phone goes from here too, but
   * only the second time it is missing: while it is being updated it is gone for a moment as well.
   */
  private void apps() {
    for (Grid.Place p : grid.all) {
      Module m = p.m;
      if (m.cn == null) continue;
      try {
        g.getPackageManager().getActivityInfo(m.cn, 0);
      } catch (PackageManager.NameNotFoundException e) {
        long now = SystemClock.elapsedRealtime();
        g.ui.post(() -> {
          if (m.lost == 0) m.lost = now;
          else if (now - m.lost > 60000 && !arr.up()) {
            grid.all = Grid.without(grid.all, m);
            Module.tidy(grid.all);
            spread(true);
            List<Grid.Place> l = grid.all;
            g.later(() -> grid.save(l));
            go();
          }
        });
        continue;
      }
      if (m.app != null && m.lost == 0) continue;
      Scene.Item i = null;
      synchronized (Scene.class) {
        for (Scene.Item o : Library.all)
          if (m.cn.equals(o.cn)) i = o;
        if (i == null) i = Scene.any(m.cn.getPackageName());
      }
      Scene.Item had = i;
      if (had != null)
        g.ui.post(() -> {
          m.is(had);
          go();
        });
    }
  }

  /** The same grid for the pages. */
  void place(RectF o, float c, float r, int w, int h) {
    if (wide && r >= 4) {
      r -= 4;
      c += 4 + GAP / (float) STEP;
    }
    float x = X0 + c * STEP, y = Y0 + r * STEP;
    o.set(x, y, x + w * S + (w - 1) * GAP, y + h * S + (h - 1) * GAP);
  }

  boolean open() { return pane != null && open.to > 0 && fade.to > 0; }

  // ---- coming and going ------------------------------------------------------------------------------------------
  /**
   * pulled = the finger has really moved down, shown = there may be something on screen (never before the picture of
   * the app is taken, or the panel would be in it), held = a finger is in the corner, so it must not go away now.
   */
  private float x0, y0, from;
  private long heard;
  /**
   * dead = this pull was interrupted (another app, a call, the screen turned): nothing until a new finger comes down.
   */
  private boolean pulled, shown, taken, drag, held, dead;

  /** Android's own shade came down behind this panel (Gestures.robbed). */
  private boolean doubled;

  /** Where the finger really came down; y0 moves with the pull. */
  private float top;

  /** Whichever way this panel goes, the shade behind it goes first. */
  private void single() {
    if (doubled) g.behindNoMore();
    doubled = false;
  }

  private final Runnable must = () -> {
    taken = true;
    begin();
  };

  /**
   * A finger in the corner, handed on by the window that catches touches. Every pull counts, also while an app is
   * still flying, right after closing, and a flick so quick that Android reports only its beginning and its end.
   */
  void touch(MotionEvent e) {
    float x = Size.x(e), y = Size.y(e), d = y - y0;
    long t = e.getEventTime();
    heard = SystemClock.uptimeMillis();
    if (dead && e.getActionMasked() != MotionEvent.ACTION_DOWN) return;
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        x0 = x;
        y0 = top = y;
        pace.start(y, t);
        let();
        pulled = dead = false;
        held = true;
        if (pane == null) prepare();
        from = pane == null ? 0 : Math.max(0, open.x);
        if (pane != null && shown) {
          open.tune(.09f, 1);
          open.to = open.x;
        }
        break;
      case MotionEvent.ACTION_MOVE:
        pace.mark(y, t);
        if (!pulled && d > 12 && d > Math.abs(x - x0) * .5f) {
          catchUp();
          y0 += 12;
          d -= 12;
        }
        if (pulled) {
          pull(from * tall + d);
          begin();
        }
        break;
      case MotionEvent.ACTION_UP:
        held = false;
        if (!pulled && d > 36 && d > Math.abs(x - x0) * .5f) {
          catchUp();
          pull(from * tall + d);
          begin();
          land(true);
          break;
        }
        if (!pulled) {
          if (shown) settle(false);
          else drop();
          g.through(x, y);
          break;
        }
        float v = pace.at(y, t);
        land(d > 44 && v > -300 || v > 700);
        break;
      case MotionEvent.ACTION_CANCEL:
        held = false;
        if (g.robbed(top) && y - top > 30) {
          if (!pulled) catchUp();
          pull(from * tall + d);
          begin();
          land(true);
          doubled = true;
          g.behind();
        } else if (pulled && y - y0 > 44 && pace.at(y, t) > 700) {
          begin();
          land(true);
        } else if (shown || pulled) settle(false);
        else drop(); // on the lock screen HyperOS takes very quick flicks away half way: still meant as one
    }
  }

  /**
   * Touches on something that lies over the lock screen do not count for Android: the phone went dim under the finger,
   * and the next tap only woke it. So the panel keeps the screen on there, and leaves by itself when nobody has touched
   * it for a while.
   */
  private static final int REST = 20000;
  private final Runnable rest = this::rest;

  private void rest() {
    if (pane == null || !g.shut) return;
    long left = heard + REST - SystemClock.uptimeMillis();
    if (left > 0 || held || mode != NONE) g.ui.postDelayed(rest, Math.max(left, 2000));
    else close();
  }

  private void catchUp() {
    if (pane == null) prepare();
    pulled = drag = true;
    fade.to = 1;
    if (pane != null) pane.reach();
    g.forget();
  }

  /** when the panel was last begun, for the log */
  private long since;

  /**
   * Without a finger in the corner: from the island, or from just below the status bar on the home screen. x, y = where
   * it began, on the sheet.
   */
  void adopt(float x, float y, MotionEvent now) {
    MotionEvent e =
        MotionEvent.obtain(now.getDownTime(), now.getEventTime(), MotionEvent.ACTION_DOWN, x * Size.K, y * Size.K, 0);
    touch(e);
    e.recycle();
    touch(now);
  }

  /** By itself, instead of HyperOS's. */
  void show() {
    if (open()) return;
    if (pane == null) prepare();
    if (pane == null) return;
    pulled = true;
    held = drag = false;
    fade.to = 1;
    settle(true);
    begin();
  }

  private void prepare() {
    Rect b = g.getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();
    layout(Size.up(b.width()), Size.up(b.height()));
    run++;
    int id = run;
    since = SystemClock.uptimeMillis();
    shown = taken = false;
    back = null;
    open.set(0);
    pic.set(0);
    fade.set(1);
    over.set(0);
    word.set(0);
    mode = NONE;
    hit = slid = -1;
    stream = -1;
    touched = 0;
    way = g.sound.way;
    kind = g.sound.at.usual;
    sound.set(g.sound.at.level(kind));
    big.reset();
    arr.reset();
    spread(true);
    under = g.shut ? null : g.inFront();
    for (Tile t : tiles) {
      t.press.set(0);
      t.kick.set(0);
      t.until = 0;
    }
    for (int tries = 0; pane == null && tries < 2; tries++) {
      Pane p = new Pane();
      WindowManager.LayoutParams l = Gestures.params(W, H, Gravity.TOP | Gravity.LEFT);
      l.setTitle("GlassControl");
      l.preferredRefreshRate = 120;
      if (g.shut) {
        l.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        heard = SystemClock.uptimeMillis();
        g.ui.postDelayed(rest, REST);
      }
      try {
        g.getSystemService(WindowManager.class).addView(p, l);
        pane = p;
      } catch (RuntimeException e) {
        Log.w("HilariOS", "no control centre", e);
      }
    }
    if (pane == null) return;
    g.sound.watch(louder);
    g.stage.first();
    g.later(() -> {
      listen(true);
      read();
      arranged();
      has();
      Switches.ready(g);
    });
    Soft home = null;
    boolean calm = g.stage.idle(), there = Home.front && !g.shut && !wide;
    if (there) synchronized (Scene.class) {
        Soft s = Soft.now;
        if (s != null && (s.fits() || !calm)) home = s;
      }
    Bitmap[] dim = home != null && W == Scene.W && H == Scene.H ? home.dim() : null;
    if (dim != null) {
      taken = true;
      pic.set(1);
      put(dim);
      Log.i("HilariOS", "blur behind the panel was ready");
    } else if (home != null) {
      taken = true;
      make(id, null, home);
    } else if (g.shut || !calm && g.stage.mode != Stage.BACK) {
      taken = true;
      make(id, null, null);
    } else
      g.behind(s -> {
        if (id != run || pane == null) return;
        make(id, shown ? null : s, null);
        taken = true;
        begin();
      }); // too late: our own panel would be in it
  }

  /**
   * home = the home screen is behind it. Neither that nor a picture (a locked app, the lock screen, something is
   * flying, or Android does not want to): the wallpaper, blurred.
   */
  private void make(int id, Bitmap shot, Soft home) {
    int w = W, h = H;
    long asked = SystemClock.uptimeMillis();
    Library.hurry(true);
    Library.work.execute(() -> {
      if (id != run) {
        Library.hurry(false);
        return;
      }
      Library.hurry(true); /* what ran before may have put it back */
      long begun = SystemClock.uptimeMillis();
      Bitmap[] b = null;
      try {
        b = Soft.backdrop(shot != null || home != null ? shot
                : Glass.blurred != null
                ? Bitmap.wrapHardwareBuffer(Glass.blurred, ColorSpace.get(ColorSpace.Named.SRGB))
                : Glass.wall,
            home, w, h, () -> id == run);
      } catch (RuntimeException e) {
        Log.w("HilariOS", "nothing behind the control centre", e);
      } finally {
        Library.hurry(false);
      }
      Bitmap[] r = b;
      g.ui.post(() -> {
        if (id != run || pane == null || r == null) return;
        long now = SystemClock.uptimeMillis();
        Log.i("HilariOS",
            "blur behind the panel " + (now - since) + " ms after the touch (waited " + (begun - asked) + ", made in "
                + (now - begun) + ")");
        put(r);
        pic.to = 1;
        go();
      });
    });
  }

  private void put(Bitmap[] r) {
    back = r;
    behind = new BitmapShader(r[1], Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    behind.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
    mx.setScale(W / (float) r[1].getWidth(), H / (float) r[1].getHeight());
    behind.setLocalMatrix(mx);
    glass.setInputShader("bg", behind);
  }

  private void begin() {
    if (!pulled || shown || pane == null) return;
    if (!taken) {
      if (!g.ui.hasCallbacks(must)) g.ui.postDelayed(must, 170);
      return;
    }
    g.ui.removeCallbacks(must);
    shown = true;
    after = 0;
    g.volume.aside();
    home();
    pane.reach();
    Log.i("HilariOS", "control centre pulled");
    song();
    minute();
    go();
  }

  /** px = how far it has been pulled. Beyond the end it gives way less and less. */
  private void pull(float px) {
    float v = Math.max(0, px / tall), x = v - 1;
    open.tune(.09f, 1);
    open.to = v <= 1 ? v : 1 + .3f * x / (x + .8f);
    go();
  }

  /** The finger that pulled it down has let go. */
  private void land(boolean yes) {
    if (yes) g.tap(Buzz.TAP);
    settle(yes);
  }

  private void settle(boolean yes) {
    if (pane == null) return;
    drag = false;
    if (yes) open.tune(.42f, .78f);
    else open.tune(.34f, 1);
    open.to = yes ? 1 : 0;
    if (!yes) {
      let();
      if (arr.up()) {
        arr.cancel();
        arr.close();
      }
    }
    pane.reach();
    if (!yes) {
      Log.i("HilariOS", "control centre closes");
      single();
    }
    go();
  }

  void close() {
    if (pane == null) return;
    dead |= held;
    held = false;
    if (!shown) drop();
    else if (fade.to > 0) settle(false);
  }

  /** The pill has moved, and the gap for it goes along. */
  void follow() {
    if (pane != null && shown) pane.invalidate();
  }

  /** Something else opens: do not run away upwards, just make room. */
  void leave() {
    if (pane == null) return;
    single();
    dead |= held;
    held = false;
    if (!shown) {
      drop();
      return;
    }
    let();
    drag = false;
    open.to = Math.min(1, open.to);
    fade.to = 0;
    if (pane != null) pane.reach();
    go();
  }

  /** Nothing of ours is in the picture any more. */
  private void gone() {
    int a = after;
    drop();
    if (a != 0) g.later(() -> g.performGlobalAction(a));
  }

  void drop() {
    single();
    after = 0;
    for (Runnable r : new Runnable[] {must, tick, hold, again, check, mute, rest})
      g.ui.removeCallbacks(r);
    dead |= held;
    held = false;
    let();
    if (pane == null) return;
    Pane p = pane;
    pane = null;
    p.reach();
    run++;
    shown = pulled = drag = false;
    back = null;
    behind = null;
    glass.setInputShader("bg", nothing);
    artOf = null;
    art = null;
    open.set(0);
    fade.set(1);
    big.reset();
    arr.reset();
    Choreographer.getInstance().removeFrameCallback(this);
    running = false;
    try {
      g.getSystemService(WindowManager.class).removeViewImmediate(p);
    } catch (RuntimeException e) {
    }
    g.sound.deaf(louder);
    g.later(() -> listen(false));
    Log.i("HilariOS", "control centre gone");
  }

  void go() {
    if (pane == null || !shown) return;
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
    boolean more = false;
    for (Spring s : springs) {
      s.step(dt);
      more |= !s.rest(.0007f);
    }
    for (Tile t : tiles) {
      t.light.to = t.on.to;
      t.press.step(dt);
      t.on.step(dt);
      t.kick.step(dt);
      t.light.step(dt);
      more |= !t.press.rest(.002f) | !t.on.rest(.002f) | !t.kick.rest(.004f) | !t.light.rest(.004f);
    }
    more |= big.step(dt) | arr.step(dt);
    boolean moved = false;
    for (Grid.Place q : shown0) {
      moved |= tiles[q.m.n].step(dt);
      if (q.m.four != null)
        for (Module.Quick u : q.m.four) {
          Tile t = u.t;
          t.on.to = u.is != null && u.is.is(this) ? 1 : 0;
          t.press.step(dt);
          t.on.step(dt);
          t.kick.step(dt);
          more |= !t.press.rest(.002f) | !t.on.rest(.002f) | !t.kick.rest(.004f);
        }
    }
    if (moved) {
      links();
      more = true;
    }
    if (!drag && !held && open.to == 0 && open.x < .012f || fade.to == 0 && fade.x < .012f) {
      gone();
      return;
    }
    pane.invalidate();
    if (more) Choreographer.getInstance().postFrameCallback(this);
    else running = false;
  }

  /** The finger's speed over its last 80 ms, like in Gestures.Bar: most people stop for a moment before they lift. */
  static final class Pace {
    private final float[] y = new float[32];
    private final long[] t = new long[32];
    private int n;

    void start(float v, long at) {
      n = 0;
      mark(v, at);
    }

    void mark(float v, long at) {
      y[n & 31] = v;
      t[n++ & 31] = at;
    }

    float at(float v, long at) {
      float a = v;
      long b = at;
      for (int i = n - 1; i >= Math.max(0, n - 32); i--) {
        a = y[i & 31];
        b = t[i & 31];
        if (at - b >= 80) break;
      }
      return at > b ? (v - a) * 1000 / Math.max(80, at - b) : 0;
    }
  }

  private final Pace pace = new Pace();

  private final class Pane extends View {
    Pane() { super(g); }

    @Override
    protected void onAttachedToWindow() {
      super.onAttachedToWindow();
      reach();
    }

    /**
     * Takes all touches as soon as it can be seen, so a second finger never lands in the app below. On its way out
     * that app is usable at once.
     */
    void reach() {
      AttachedSurfaceControl s = getRootSurfaceControl();
      if (s != null)
        s.setTouchableRegion(
            pane == this && shown && fade.to > 0 && (open.to > 0 || drag) ? Size.region(0, 0, W, H) : new Region());
    }

    @Override
    protected void onConfigurationChanged(Configuration c) {
      super.onConfigurationChanged(c);
      Rect b = g.getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();
      if (Size.up(b.width()) != W && pane == this) g.ui.post(Control.this::drop);
    }

    @Override
    protected void onDraw(Canvas c) {
      if (!shown || pane != this) return;
      Size.on(c);
      Control.this.draw(c);
    }

    private boolean mine;

    @Override
    public boolean onTouchEvent(MotionEvent e) {
      if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
        finger = e.getPointerId(0);
        if (held && SystemClock.uptimeMillis() - heard > 1500) {
          Log.w("HilariOS", "that finger never left");
          held = drag = false;
        }
        mine = !held;
      }
      if (!mine || pane != this) return true;
      MotionEvent k = Gestures.lone(e, finger);
      if (k == null) return true;
      hand(k);
      if (k != e) k.recycle();
      return true;
    }
  }

  // ---- touch -------------------------------------------------------------------------------------------------------
  private static final int NONE = 0, PRESS = 1, SLIDE = 2, DRAG = 3, PAGE = 4, ARRANGE = 5;
  private int mode, hit = -1, finger, key = -1;
  private float level, high;
  private final Runnable hold = this::hold;

  /** Tiles are caught where they are right now, also while they are still sliding in. */
  private int find(float x, float y) {
    int top = -1;
    float near = 78;
    for (int i : TOPS) {
      if (i == PLUS && !pluses()) continue;
      RectF r = tiles[i].at;
      float d = (float) Math.hypot(x - r.centerX(), y - down(tiles[i]) - r.centerY());
      if (d < near) {
        near = d;
        top = i;
      }
    }
    if (top >= 0) return top;
    boolean l = grid.has(LINKS);
    if (l)
      for (int i = PLANE; i <= BLUE; i++)
        if (on(i, x, y, 14)) return i;
    for (Grid.Place p : shown0)
      if (on(p.m.n, x, y, GAP / 2)) return p.m.n;
    return -1;
  }

  /**
   * A longer touch that hit no button. A finger is not exact, so whatever is close by is meant, first of all what has
   * a menu to open: arranging (PLUS) only begins where nothing is near, inside the grid or below it. -1 = nothing at
   * all.
   */
  private int meant(float x, float y) {
    float near = 120;
    int n = -1;
    for (Grid.Place p : shown0) {
      Tile t = tiles[p.m.n];
      float v = y - down(t),
            d = (float) Math.hypot(Math.max(0, Math.max(t.at.left - x, x - t.at.right)),
                Math.max(0, Math.max(t.at.top - v, v - t.at.bottom)));
      if (d < 60 && (d += p.m.menu == 0 ? 60 : 0) < near) {
        near = d;
        n = p.m.n;
      }
    }
    return n >= 0 ? n : pluses() && x > X0 && x < W - X0 && y > Y0 ? PLUS : -1;
  }

  private static final int[] TOPS = {MORE, PLUS, POWER};

  private boolean on(int n, float x, float y, int m) {
    RectF r = tiles[n].at;
    float v = y - down(tiles[n]);
    return x >= r.left - m && x <= r.right + m && v >= r.top - m && v <= r.bottom + m;
  }

  /** Arranging needs the phone upright and open. */
  private boolean pluses() { return !wide && !g.shut; }

  /** The finger on the open panel. */
  private void hand(MotionEvent e) {
    float x = Size.x(e), y = Size.y(e), d = y - y0;
    long t = e.getEventTime();
    heard = SystemClock.uptimeMillis();
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        x0 = tx = x;
        y0 = ty = y;
        from = open.x;
        pace.start(y, t);
        hit = key = -1;
        mode = PRESS;
        if (arr.up() && open.x > .8f) {
          arr.down(x, y);
          mode = ARRANGE;
          go();
          break;
        }
        if (big.up() && open.x > .8f) {
          if (big.down(x, y)) {
            mode = PAGE;
            go();
            break;
          }
          hit = -3;
          break;
        }
        hit = open.x < .5f || big.leaving()
            ? -2
            : find(x, y); /* still far away: it can be caught, but no button is where it seems to be */
        if (hit == -1) g.ui.postDelayed(hold, meant(x, y) == PLUS ? 600 : 400);
        if (hit < 0) break;
        tiles[hit].press.to = 1;
        g.ui.postDelayed(hold, 400);
        if (hit == BLUE) big.soon(hit);
        if (hit == WIFI) g.ui.postDelayed(soonest, 170); /* a tap is shorter */
        float yt = y - down(tiles[hit]); /* it may still be sliding in */
        if (hit == MUSIC) key = keyAt(x, yt);
        if (four(hit)) {
          key = -1;
          RectF q = tiles[hit].at;
          for (int i = 0; i < 4; i++)
            if (Math.hypot(x - quickX(q, i), yt - quickY(q, i)) < 97) {
              key = FOUR + i;
              tiles[hit].press.to = 0;
              Module.ALL[hit].four[i].t.press.to = 1;
            }
        } else if (hit == MOON)
          key = tiles[MOON].at.width() < 1.5f * S || x < tiles[MOON].at.left + 170 && yt < tiles[MOON].at.top + S
              ? 1
              : -1; /* its round button switches, the rest shows for how long */
        if (opens(hit) && !g.shut) g.stage.warm(null);
        go();
        break;
      case MotionEvent.ACTION_MOVE:
        tx = x;
        ty = y;
        pace.mark(y, t);
        if (mode == ARRANGE) {
          arr.move(x, y);
          break;
        }
        if (mode == PAGE) {
          if (!big.move(x, y)) {
            mode = DRAG;
            drag = true;
            x0 = x;
            y0 = y;
            from = open.x;
          }
          break;
        }
        if (mode == PRESS && (bar(hit) ? Math.abs(d) > 8 || Math.abs(x - x0) > 40 : Math.hypot(x - x0, d) > 26)) {
          g.ui.removeCallbacks(hold);
          if (bar(hit) && Math.abs(d) > 8) {
            grab(hit, tiles[hit].at.height());
            y0 += Math.signum(d) * 8;
          } else {
            let();
            mode = DRAG;
            drag = true;
            from = open.x;
            y0 += d > 0 ? Math.min(d, 26) : Math.max(d, -26);
          }
          d = y - y0;
        }
        if (mode == SLIDE) slide(hit, level - d / high);
        else if (mode == DRAG) pull(from * tall + d);
        else if (hit >= 0) go();
        break;
      case MotionEvent.ACTION_UP:
        if (mode == ARRANGE) {
          arr.up(x, y);
          mode = NONE;
          break;
        }
        if (mode == PAGE) {
          big.up(x, y);
          mode = NONE;
          break;
        }
        if (mode == PRESS) {
          int n = hit, k = key;
          let();
          if (n == -3) big.shut();
          else if (n == -2) settle(true);
          else if (n < 0) settle(false);
          else if (!bar(n)) act(n, k);
        } else if (mode == SLIDE) {
          slide(hit, level - d / high);
          let();
        } else if (mode == DRAG) {
          float v = pace.at(y, t);
          boolean side = Math.abs(x - x0) > 96 && Math.abs(x - x0) > Math.abs(d) && (x0 < 60 || x0 > W - 60);
          if (side && big.up()) {
            settle(true);
            big.shut();
          } else settle(!(side || d < -90 && v < 400 || d < -24 && v < -600));
        }
        mode = NONE;
        break;
      case MotionEvent.ACTION_CANCEL:
        if (mode == ARRANGE) arr.cancel();
        if (mode == PAGE) big.cancel();
        if (mode == DRAG) settle(true);
        let();
    }
  }

  private static boolean bar(int n) { return n == LIGHT || n == SOUND; }

  /** Which button of the player: back, play, on; 3 = where the sound comes from. */
  private int keyAt(float x, float y) {
    RectF r = tiles[MUSIC].at;
    return y > r.top + 290                     ? Math.max(0, Math.min(2, (int) ((x - r.left) / (r.width() / 3))))
        : x > r.right - 150 && y < r.top + 150 ? 3
                                               : -1;
  }

  /** These open an app. */
  private static boolean opens(int n) { return n == CALC || n == CAMERA || n >= COUNT; }

  /** The finger has let go of the button, or moved away from it. */
  private final Runnable soonest = () -> net();

  private void net() { big.soon(WIFI); }

  private void let() {
    g.ui.removeCallbacks(hold);
    g.ui.removeCallbacks(soonest);
    big.off();
    if (mode == SLIDE && hit >= 0) free(hit);
    if (hit >= 0) {
      tiles[hit].press.to = 0;
      Module m = Module.ALL[hit];
      if (m != null && m.four != null)
        for (Module.Quick q : m.four)
          q.t.press.to = 0;
    }
    if (opens(hit) && fade.to > 0) g.stage.cool();
    hit = key = -1;
    mode = NONE;
    go();
  }

  /**
   * A longer touch: the bigger version of this button, or a small menu that belongs to it. A slider goes on following
   * the same finger.
   */
  private void hold() {
    int n = hit;
    if (mode != PRESS || n < -1) return;
    if (n == -1) {
      n = meant(x0, y0);
      hit = -3; /* whatever comes of it: letting go does not close the panel any more */
    } else if (n < MOST && Module.ALL[n] != null && Module.ALL[n].menu == 0
        && !tiles[n].at.contains(x0, y0 - down(tiles[n])))
      n = meant(x0, y0); /* between two */
    if (n < 0) return;
    if (n == PLUS) {
      let();
      arr.open();
      mode = ARRANGE;
      arr.carry();
      return;
    }
    Module m = Module.ALL[n];
    int p = m == null || n == MUSIC && key >= 0 && key < 3 ? 0 : m.menu;
    if (g.shut && p == Big.VPN) p = 0;
    if (g.shut && (p == Big.NETS || p == Big.BLUES))
      p = Big.NET; /* names of networks and devices are nobody else's business */
    if (p == 0) return;
    g.tap(Buzz.GRIP);
    let();
    big.show(p, n);
    mode = PAGE;
    big.carry(tx, ty);
  }

  // ---- what the buttons do
  // -------------------------------------------------------------------------------------------
  /** k = which part of it was touched. What each one does is in Module.java. */
  void act(int n, int k) {
    switch (n) {
      case MORE:
        g.tap(Buzz.TAP);
        unlocked(() -> {
          leave();
          g.xiaomi();
        });
        return;
      case POWER:
        g.tap(Buzz.TAP);
        big.show(Big.POWER, POWER);
        return;
      case PLUS:
        arr.open();
        return;
    }
    Module m = Module.ALL[n];
    if (m == null || m.press == null) return;
    if (four(n)) {
      if (k < FOUR) return;
      Module.Quick q = m.four[k - FOUR];
      g.tap(Buzz.TAP);
      q.t.kick();
      q.press.go(this, !q.t.on(), k);
      return;
    }
    if (n != MUSIC || k >= 0) g.tap(Buzz.TAP);
    m.press.go(this, !tiles[n].on(), k);
  }

  /** Mobile data goes through Android's own switch in Settings. Where there is none, its small sheet opens. */
  void data(boolean on) {
    int id = run, n = tiles[DATA].asked + 1;
    ask(DATA, on, 6000, () -> {
      if (!Switches.data(g, on))
        g.ui.post(() -> {
          if (id != run || n != tiles[DATA].asked) return;
          tiles[DATA].until = 0;
          page(INTERNET);
        });
    });
  }

  /** One way to have silence: is it this one, and begin or end it. */
  boolean way(int w) { return tiles[MOON].on() && (Quiet.way == w || w == Quiet.OPEN && Quiet.way == Quiet.NONE); }

  void way(int w, boolean on) {
    if (on) Quiet.way = w;
    quiet(on, w);
  }

  /** After how long the screen goes off by itself. */
  private int sleeps;

  boolean sleeps(int ms) { return sleeps == ms; }

  void sleep(int ms) {
    Tile t = tiles[SLEEP];
    int no = ++t.asked;
    sleeps = ms;
    t.state = Switches.span(ms);
    t.until = SystemClock.uptimeMillis() + 4000;
    go();
    g.later(() -> {
      try {
        put("screen_off_timeout", ms);
        t.done = no;
      } catch (RuntimeException e) {
        Log.w("HilariOS", "that time refused", e);
        refused(SLEEP, no);
      }
      read();
    });
  }

  /** A photo, a selfie, a film, a code. */
  void camera(int what) {
    switch (what) {
      case 0:
        app(CAMERA, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));
        break;
      case 1:
        app(CAMERA,
            new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                .putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
                .putExtra("android.intent.extras.CAMERA_FACING", 1)
                .putExtra("android.intent.extras.LENS_FACING_FRONT", 1),
            "CAPTURE");
        break;
      case 2:
        app(CAMERA, new Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA), "VIDEO");
        break;
      default:
        app(SCAN, new Intent(CODES));
    }
  }

  void play(int k) {
    if (k < 0) big.show(Big.MUSIC, MUSIC);
    else if (k == 3) output();
    else key(k);
  }

  /** The app that makes the tunnel; a list if there are several. */
  void vpn() {
    List<String[]> l = tunnels;
    if (g.shut && l.size() > 1)
      unlocked(() -> {
        show();
        g.ui.postDelayed(() -> {
          if (open() && !g.shut && !big.up()) vpn();
        }, 350);
      });
    else if (l.size() == 1) tunnel(l.get(0)[0]);
    else if (!l.isEmpty()) big.show(Big.VPN, VPN);
  }

  void tunnel(String pkg) {
    RectF r = new RectF(where(VPN));
    unlocked(() -> grow(pkg, r, null, null));
  }

  /** An app the owner has put on the panel. */
  void open(Module m) {
    RectF r = new RectF(tiles[m.n].at);
    unlocked(() -> grow(m.app, m.cn.getPackageName(), r, null, null));
  }

  /** Where a page grows out of: its button, or whatever has led to it if that one is not on the panel. */
  RectF where(int n) { return there(n) || n == POWER ? tiles[n].at : big.root >= 0 ? tiles[big.root].at : group; }

  /** Something Android does by itself, once nothing of ours is in the picture any more. */
  private int after;

  void then(int action) {
    after = action;
    leave();
  }

  /**
   * Flight mode and dark mode: Android lets no app switch them, whatever permission it has. So the page with that one
   * switch opens, and as soon as it has been used it closes by itself and the panel is back, as if one had never been
   * away. The page is a task of its own, or "back" would lead into whatever was open in Settings before.
   */
  void trip(String page, Uri watch) {
    trip(new Intent(page), used -> {
      ContentObserver o = new ContentObserver(g.ui) {
        @Override
        public void onChange(boolean self) {
          used.run();
        }
      };
      g.getContentResolver().registerContentObserver(watch, false, o);
      return () -> g.getContentResolver().unregisterContentObserver(o);
    });
  }

  /** listen: how to notice that the switch was used; gives back how to stop listening. */
  private void trip(Intent page, Function<Runnable, Runnable> listen) {
    boolean panel = pane != null;
    unlocked(() -> {
      leave();
      home();
      ours = panel;
      origin = g.inFront();
      int no = trips;
      trip = listen.apply(() -> g.ui.postDelayed(() -> back(no), 420));
      g.ui.postDelayed(() -> {
        if (no == trips) home();
      }, 60000);
      start(page.addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT | Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
    });
  }

  /**
   * "Modify system settings" is missing. HyperOS keeps a list of its own and writes it over Android's at every start;
   * what adb gives is not in there, so it was gone after a restart and the hotspot said no. Android's page for it is
   * the only one that tells that list. So it opens, once in the life of a phone.
   */
  void permit(int n, int no) {
    g.ui.post(() -> {
      if (no != tiles[n].asked) return;
      if (pane != null) {
        tiles[n].until = 0;
        ask();
      }
      Log.i("HilariOS", "asks for modify system settings");
      AppOpsManager m = g.getSystemService(AppOpsManager.class);
      trip(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + g.getPackageName())), used -> {
        AppOpsManager.OnOpChangedListener o = (op, app) -> {
          if (Settings.System.canWrite(g)) used.run();
        };
        m.startWatchingMode(AppOpsManager.OPSTR_WRITE_SETTINGS, g.getPackageName(), o);
        return () -> m.stopWatchingMode(o);
      });
    });
  }

  private /** stops listening */ Runnable trip;
  /** it began in the panel, not in the search */
  private boolean ours;
  /** what was in front before, null = the home screen */
  private String origin;
  private int trips;
  /** on the way back from it, and nothing else has been in front */
  private boolean coming;
  /** On that page, and nowhere else since. */
  private boolean visit;
  private static final String PAGES = "com.android.settings";

  /** The trip is over, whatever became of it. */
  void home() {
    if (trip != null) trip.run();
    trip = null;
    visit = coming = false;
    trips++;
  }

  /** Which app is in front now, null = the home screen. */
  void front(String app) {
    if (coming && !PAGES.equals(app) && !Objects.equals(app, origin)) coming = false;
    if (trip == null) return;
    if (PAGES.equals(app)) visit = true;
    else if (visit) home();
  }

  private void back(int no) {
    if (trip == null || no != trips) return;
    boolean there = visit && PAGES.equals(g.inFront());
    home();
    if (!there) return;
    g.later(() -> {
      if (PAGES.equals(g.inFront())) g.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
    });
    if (!ours) return;
    coming = true;
    again(12, trips);
  }

  /** Back to the panel as soon as that page has gone. When everything changes its colours, that takes a moment. */
  private void again(int tries, int no) {
    g.ui.postDelayed(
        ()
            -> {
          if (no != trips || !coming) return;
          String f = g.inFront();
          if (PAGES.equals(f) && !f.equals(origin)) {
            if (tries > 0) again(tries - 1, no);
          } else if (Objects.equals(f, origin)) show();
        },
        tries < 12                 ? 150
            : PAGES.equals(origin) ? 650 /* nothing tells the two pages apart */
                                   : 320);
  }

  static final String CODES = "miui.intent.action.scanbarcode", INTERNET = Settings.Panel.ACTION_INTERNET_CONNECTIVITY;

  /** How the phone is held, for the rotation lock. */
  int side() { return wide ? turned() : Surface.ROTATION_0; }

  @SuppressWarnings("deprecation")
  private int turned() {
    return g.getSystemService(WindowManager.class).getDefaultDisplay().getRotation();
  }

  /**
   * Do Not Disturb, with or without an end. Since Android 15 an app can only end the one it began itself; for any
   * other its page in Settings opens.
   */
  void quiet(boolean on, int how) {
    ask(MOON, on, () -> Quiet.set(g, on, how));
    int n = tiles[MOON].asked, id = run;
    if (!on)
      g.ui.postDelayed(()
                           -> g.later(() -> {
        if (global("zen_mode") != 0)
          g.ui.post(() -> {
            if (id != run || n != tiles[MOON].asked) return;
            tiles[MOON].until = 0;
            Log.i("HilariOS", "Do Not Disturb belongs to HyperOS");
            page(ZEN);
          });
      }),
          450);
  }

  /** Settings would only come forward as somebody left it, with quite another page on top. */
  private static int fresh(Intent i) {
    String s = i.getAction();
    boolean own = (i.getFlags() & Intent.FLAG_ACTIVITY_MULTIPLE_TASK) != 0;
    return !own && s != null && s.startsWith("android.settings.") ? Intent.FLAG_ACTIVITY_CLEAR_TASK : 0;
  }

  static final String ZEN = "android.settings.ZEN_MODE_SETTINGS";
  private long until;

  /** back, play or pause, on */
  void key(int k) {
    Island.Song s = g.island.song();
    boolean was = playing(s);
    if (k == 1 && s != null) {
      wants = !was;
      pressed = SystemClock.uptimeMillis() + 1500;
      go();
      g.ui.postDelayed(this::go, 1550);
    }
    if (s == null || s.keys == null) {
      if (k == 1) media();
    } else
      g.later(() -> {
        if (k == 0) s.keys.skipToPrevious();
        else if (k == 2) s.keys.skipToNext();
        else if (was) s.keys.pause();
        else s.keys.play();
      });
  }

  /**
   * What was pressed counts until the player answers, or the symbol would come late and a second tap would do the same
   * again.
   */
  private long pressed;
  private boolean wants;

  boolean playing(Island.Song s) { return s != null && (SystemClock.uptimeMillis() < pressed ? wants : s.playing); }

  /** Where the sound comes out: the devices the phone knows, and the phone itself. */
  void output() {
    if (g.shut)
      unlocked(() -> {
        show();
        g.ui.postDelayed(() -> {
          if (open() && !g.shut && !big.up()) big.out();
        }, 350);
      });
    else big.out();
  }

  /** Android is asked for the hotspot; whether it comes, it says later. */
  void hotspot(boolean on) {
    int no = tiles[HOT].asked + 1;
    ask(HOT, on, 9000, () -> Switches.hotspot(this, on, no));
  }

  /**
   * Shows the new state at once and asks Android for it. r = null: somebody else does, and says so (Tile.done). If
   * Android does not agree within some seconds, the button goes back.
   */
  void ask(int n, boolean on, Runnable r) { ask(n, on, 4000, r); }

  void ask(int n, boolean on, int wait, Runnable r) {
    Tile t = tiles[n];
    int id = ++t.asked;
    t.want = on;
    t.until = SystemClock.uptimeMillis() + wait;
    t.on.to = on ? 1 : 0;
    t.kick();
    if (there(n)) say(Module.ALL[n].name + (on ? ": On" : ": Off"));
    go();
    g.later(() -> {
      if (r != null) try {
          r.run();
          t.done = id;
        } catch (RuntimeException e) {
          Log.w("HilariOS", "button " + n + " refused", e);
          refused(n, id);
        }
      read();
    });
    g.ui.postDelayed(check, wait + 100);
  }

  /** Android has said no, but only later. */
  void refused(int n, int no) { refused(n, no, "Not Available"); }

  /** no = which tap it is about (Tile.asked): there may have been another one since. */
  void refused(int n, int no, String why) {
    g.ui.post(() -> {
      if (pane == null || no != tiles[n].asked || tiles[n].until == 0) return;
      tiles[n].until = 0;
      g.tap(Buzz.NO);
      say(Module.ALL[n].name + ": " + why);
      ask();
    });
  }

  /** What the phone does when it rings. There is a third way, without any vibration, that others can set. */
  int ringer = AudioManager.RINGER_MODE_NORMAL;

  void ring(int how) {
    ringer = how;
    ask(BELL, how != AudioManager.RINGER_MODE_NORMAL, () -> g.getSystemService(AudioManager.class).setRingerMode(how));
  }

  /** One line at the top for a moment, in place of network and battery. */
  void say(String s) {
    words = s;
    word.to = 1;
    g.ui.removeCallbacks(mute);
    g.ui.postDelayed(mute, 1500);
    go();
  }

  private final Runnable mute = () -> {
    word.to = 0;
    go();
  };
  static final ExecutorService air =
      Executors.newSingleThreadExecutor(r -> new Thread(r, "radio")); // one after the other, so the last tap wins

  /** The little helper may have to be started first, so nobody else should wait for it. */
  void radio(int n, String what, boolean on, String page) {
    int id = run;
    ask(n, on, null);
    int no = tiles[n].asked;
    air.execute(() -> {
      Bundle b = null;
      try {
        b = g.getContentResolver().call("io.github.mehdii000.hilarios.radio", what, on ? "on" : "off", null);
      } catch (RuntimeException e) {
      }
      tiles[n].done = no;
      if (b != null && b.getBoolean("ok")) {
        ask();
        return;
      }
      Log.w("HilariOS", "HilariOS Radio did not switch " + what);
      if (b != null) {
        refused(n, no,
            n == WIFI && Switches.hotspot(this) ? "Hotspot Is On" /* only Android itself may switch it then */
                                                : "Not Available");
        return;
      }
      g.ui.post(() -> {
        if (id != run || no != tiles[n].asked) return;
        tiles[n].until = 0;
        page(page);
      });
    });
  }

  /** Asks the helper something for the small menu. The answer comes on the motion thread, null = there was none. */
  void helper(String what, String of, Consumer<Bundle> to) {
    int id = run;
    air.execute(() -> {
      Bundle b = null;
      try {
        b = g.getContentResolver().call("io.github.mehdii000.hilarios.radio", what, of, null);
      } catch (RuntimeException e) {
        Log.w("HilariOS", "HilariOS Radio did not answer: " + what);
      }
      Bundle r = b;
      g.ui.post(() -> {
        if (id == run && pane != null) to.accept(r);
      });
    });
  }

  void page(String action) {
    unlocked(() -> {
      leave();
      start(new Intent(action));
    });
  }

  /** Asks the Clock for a timer, without opening it. The only thing the permission SET_ALARM is for. */
  void timer(int s) {
    say("Timer: " + Big.clock(s * 1000L));
    unlocked(() -> {
      sentBack = false;
      passing = SystemClock.uptimeMillis() + 2500;
      start(new Intent(AlarmClock.ACTION_SET_TIMER)
              .setPackage("com.android.deskclock")
              .putExtra(AlarmClock.EXTRA_LENGTH, s)
              .putExtra(AlarmClock.EXTRA_SKIP_UI, true));
    });
  }

  /**
   * Until then the Clock may come to the front for a moment. HyperOS's opens its page although it is asked not to: it
   * goes back at once, and under the panel nobody sees it.
   */
  volatile long passing;
  private boolean sentBack;

  void passed(String page) {
    if (page.contains("HandleSet") || sentBack || "com.android.deskclock".equals(under)) return;
    sentBack = true;
    g.ui.postDelayed(() -> {
      if (SystemClock.uptimeMillis() > passing) return;
      passing = SystemClock.uptimeMillis() + 400;
      Log.i("HilariOS", "timer runs, the Clock goes back");
      g.later(() -> g.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK));
    }, 90);
  }

  /** When Do Not Disturb ends, as text. */
  String ending = "";

  void start(Intent i) {
    g.later(() -> {
      try {
        g.startActivity(
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | fresh(i)), Ear.here(ActivityOptions.makeBasic()).toBundle());
      } catch (RuntimeException e) {
        Log.w("HilariOS", "no such page: " + i.getAction());
        g.ui.post(this::forget);
      }
    });
  }

  /** On the lock screen: first the PIN, then what was asked for. Without a lock at once. */
  private Runnable waiting;
  private long waited;
  private int order;

  void unlocked(Runnable r) {
    if (!g.shut) {
      r.run();
      return;
    }
    waiting = r;
    waited = SystemClock.uptimeMillis();
    leave();
    start(new Intent(g, Unlock.class)
            .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));
  }

  void unlocked() {
    Runnable r = waiting;
    int n = order;
    waiting = null;
    if (r != null && SystemClock.uptimeMillis() - waited < 60000)
      g.later(() -> {
        if (!g.getSystemService(KeyguardManager.class).isKeyguardLocked())
          g.ui.postDelayed(() -> {
            if (n != order) return;
            g.shut = false;
            r.run();
          }, 150);
      });
  }

  void forget() {
    waiting = null;
    order++;
    home();
  }

  /**
   * Which app answers to this. If several could and the user never chose one, Android only names its own page "open
   * with": then it is the one that came with the phone.
   */
  private ActivityInfo pick(Intent i) {
    PackageManager m = g.getPackageManager();
    ResolveInfo a = m.resolveActivity(i, 0);
    if (a != null && a.activityInfo != null && !a.activityInfo.name.endsWith("ResolverActivity")
        && !a.activityInfo.packageName.equals("android"))
      return a.activityInfo;
    ActivityInfo any = null;
    for (ResolveInfo x : m.queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY)) {
      if (x.activityInfo == null || !x.activityInfo.exported) continue;
      if ((x.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0) return x.activityInfo;
      if (any == null) any = x.activityInfo;
    }
    return any;
  }

  /** The app grows out of its button. */
  void app(int n, Intent i) { app(n, i, null); }

  /**
   * own = the name of a shortcut the app offers itself (the ones in the menu on its icon). Those start it anew in the
   * right mode; a general request reaches a camera that is still open, and it stays as it was.
   */
  void app(int n, Intent i, String own) {
    RectF r = new RectF(tiles[n].at);
    if (g.shut) {
      if (n == CAMERA && MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA.equals(i.getAction())) {
        leave();
        g.later(() -> {
          Intent s = new Intent(i).setAction(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE);
          ActivityInfo a = pick(s);
          if (a != null) start(s.setClassName(a.packageName, a.name));
        });
      } else unlocked(() -> app(n, i, own));
      return;
    }
    int id = run;
    boolean here = pane != null;
    g.later(() -> {
      ActivityInfo a = pick(i);
      if (a == null) {
        Log.w("HilariOS", "nothing for button " + n);
        return;
      }
      i.setClassName(a.packageName, a.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      PendingIntent o = null;
      if (own != null) try {
          o = g.getSystemService(LauncherApps.class)
                  .getShortcutIntent(a.packageName, own, null, Process.myUserHandle());
        } catch (RuntimeException e) {
          Log.w("HilariOS", "no such shortcut: " + own);
        }
      PendingIntent p = o != null
          ? o
          : PendingIntent.getActivity(g, n, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
      g.ui.post(() -> {
        if (!here || id == run) grow(a.packageName, r, n == CALC ? null : p, p);
      });
    });
  }

  /**
   * via = what to open instead of the front page of the app, or = without a motion of ours: sideways, while something
   * is still flying, or when the app has no icon here.
   */
  void grow(String pkg, RectF r, PendingIntent via, PendingIntent or) {
    Scene.Item i;
    synchronized (Scene.class) { i = Scene.any(pkg); }
    grow(i, pkg, r, via, or);
  }

  private void grow(Scene.Item i, String pkg, RectF r, PendingIntent via, PendingIntent or) {
    leave();
    boolean plain = wide || i == null || i.cn == null || !g.stage.idle() || pkg.equals(g.inFront());
    if (!plain) {
      g.stage.openFrom(i, r, via);
      return;
    }
    g.stage.cool();
    if (or != null) g.send(or);
    else if (!pkg.equals(g.inFront()))
      g.later(() -> {
        Intent l = i != null && i.cn != null ? Intent.makeMainActivity(i.cn)
                                             : g.getPackageManager().getLaunchIntentForPackage(pkg);
        if (l != null) start(l);
      });
  }

  /** Nothing is playing: the same as the button on a headphone. Android knows which app played last. */
  private void media() {
    g.later(() -> {
      AudioManager a = g.getSystemService(AudioManager.class);
      for (int d : new int[] {KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP})
        a.dispatchMediaKeyEvent(new KeyEvent(d, KeyEvent.KEYCODE_MEDIA_PLAY));
    });
  }

  // ---- brightness and volume
  // -----------------------------------------------------------------------------------------
  Spring slider(int n) { return n == LIGHT ? light : sound; }

  /**
   * stream = the kind of sound chosen on the page for the volume, -1 = whatever suits; kind = the one the slider
   * stands for now.
   */
  int stream = -1;
  private int kind = Sound.MUSIC;

  /** which device this height is about (Sound.way) */
  private int way;

  int kind() { return kind; }

  /** What Android is to be told next. A finger is faster than Android, so only the newest value counts. */
  private final AtomicInteger bright = new AtomicInteger(-1);
  private boolean telling;
  /** A moment after the finger has gone Android still reports old values. */
  private long touched;
  private int slid = -1;

  /** From here on the finger moves this slider; h = how long it is. */
  void grab(int n, float h) {
    mode = SLIDE;
    hit = n;
    level = slider(n).to;
    high = h;
    begin(n);
  }

  void begin(int n) {
    slid = n;
    over.tune(.06f, 1);
  }

  /** Past its end it stretches a little, and springs back when it is let go. */
  void slide(int n, float v) {
    Spring s = slider(n);
    float to = Scene.cl(v), past = v - to;
    over.to = Math.signum(past) * .22f * Math.abs(past) / (Math.abs(past) + .5f);
    if (to != s.to && (to == 0 || to == 1)) g.tap(Buzz.TICK);
    s.tune(.05f, 1);
    s.to = to;
    go();
    if (n == SOUND) {
      g.sound.set(kind, to);
      return;
    }
    touched = SystemClock.uptimeMillis();
    bright.set(byte255(to));
    if (!telling) {
      telling = true;
      g.later(this::tell);
    }
  }

  /** It has been let go. */
  void free(int n) {
    slid = -1;
    over.tune(.34f, .46f);
    over.to = 0;
    if (n == SOUND) {
      sound.tune(.18f, 1);
      sound.to = g.sound.step(kind, sound.to);
    }
    g.ui.postDelayed(check, 900);
    go();
  }

  /** Slow thread. */
  private void tell() {
    int b = bright.getAndSet(-1);
    try {
      if (b >= 0) Settings.System.putInt(g.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, b);
    } catch (RuntimeException e) {
      Log.w("HilariOS", "slider refused", e);
    }
    g.ui.post(() -> {
      if (bright.get() >= 0) g.later(this::tell);
      else telling = false;
    });
  }

  /**
   * It is different: other keys, another app, another device, a call. If something else plays now, the slider goes
   * there in one calm movement, and a finger that is on it goes on from there: it moves what is heard, never what was.
   */
  private final Runnable louder = this::louder;

  private void louder() {
    if (pane == null) return;
    int k = stream >= 0 ? stream : g.sound.at.usual;
    boolean other = k != kind || way != g.sound.way;
    if (!other && slid == SOUND) return;
    kind = k;
    way = g.sound.way;
    float v = g.sound.at.level(k);
    sound.tune(other ? .36f : .20f, 1);
    sound.to = v;
    if (!shown) sound.set(v);
    if (other) {
      if (slid == SOUND) {
        level = v;
        y0 = ty;
      }
      big.heard(v);
    }
    go();
  }

  /** The kind of sound the volume keys mean while a slider for it is to be seen here, else -1. */
  int loud() { return open() && shown && (big.loud() || !big.up() && there(SOUND) && !arr.up()) ? kind : -1; }

  /** Counts every opening and closing. */
  int visit() { return run; }

  /** A key: the slider itself shows how it went. */
  void keyed(int dir, boolean moved, boolean end) {
    if (moved && end) g.tap(Buzz.TICK);
    if (moved || slid >= 0) return;
    slidLast = SOUND;
    over.tune(.34f, .46f);
    over.v = dir * 3.4f;
    go();
  }

  /**
   * Eyes notice a step in the dark much more than one in bright light. The same curve Android uses for its own slider.
   */
  private static float lamp(float s) {
    return (float) (s <= .5f ? s * s * 4 : Math.exp((s - .55991073f) / .17883277f) + .28466892f) / 12;
  }

  private static int byte255(float s) { return Math.max(1, Math.round(lamp(s) * 255)); }

  private static float slide01(int b) {
    if (b <= 1) return 0;
    float n = b / 255f * 12;
    return n <= 1 ? (float) Math.sqrt(n) / 2 : (float) (.17883277f * Math.log(n - .28466892f) + .55991073f);
  }

  // ---- how things are
  // ------------------------------------------------------------------------------------------------
  volatile boolean listening;
  private final Runnable again = this::ask;

  /** the same, but nothing that changes meanwhile may push it away */
  private final Runnable check = this::ask;

  void ask() { g.later(this::read); }

  private ContentObserver eyes;
  private final BroadcastReceiver ears = new BroadcastReceiver() {
    public void onReceive(Context c, Intent i) { soon(); }
  };

  private void soon() {
    g.ui.removeCallbacks(again);
    g.ui.postDelayed(again, 30);
  }

  /**
   * Only while the panel is there. Slow thread. Each one on its own, so that one refusal does not make the others
   * blind.
   */
  private void listen(boolean yes) {
    if (yes == listening) return;
    listening = yes;
    ContentResolver r = g.getContentResolver();
    if (yes) Lamp.listen(g, again);
    else Lamp.deaf(again);
    try {
      Switches.listen(g, yes, () -> g.ui.post(this::soon));
    } catch (RuntimeException e) {
      Log.w("HilariOS", "hotspot not watched", e);
    }
    try {
      if (yes) {
        eyes = new ContentObserver(g.ui) {
          @Override
          public void onChange(boolean self) {
            soon();
          }
        };
        for (Module m : Module.ALL)
          if (m != null && m.n < COUNT && m.watch != null) {
            String s = m.watch.substring(2);
            r.registerContentObserver(m.watch.charAt(0) == 'g' ? Settings.Global.getUriFor(s)
                    : m.watch.charAt(0) == 's'                 ? Settings.Secure.getUriFor(s)
                                                               : Settings.System.getUriFor(s),
                false, eyes);
          }
      } else if (eyes != null) {
        r.unregisterContentObserver(eyes);
        eyes = null;
      }
    } catch (Exception e) {
      Log.w("HilariOS", "settings not watched", e);
    }
    try {
      if (yes) {
        IntentFilter f = new IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION);
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        f.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
        f.addAction("android.nfc.action.ADAPTER_STATE_CHANGED");
        g.registerReceiver(ears, f, null, g.ui, Context.RECEIVER_EXPORTED);
      } else g.unregisterReceiver(ears);
    } catch (Exception e) {
      Log.w("HilariOS", "phone not watched", e);
    }
  }

  /** What this phone has at all. Slow thread, after everything that somebody is waiting for. */
  void has() {
    Map<String, String[]> l = new LinkedHashMap<>();
    try {
      for (ResolveInfo i : g.getPackageManager().queryIntentServices(new Intent("android.net.VpnService"), 0))
        if (g.getPackageManager().getLaunchIntentForPackage(i.serviceInfo.packageName) != null)
          l.put(i.serviceInfo.packageName,
              new String[] {i.serviceInfo.packageName,
                  String.valueOf(i.serviceInfo.applicationInfo.loadLabel(g.getPackageManager()))});
    } catch (RuntimeException e) {
    }
    tunnels = new ArrayList<>(l.values());
    boolean[] x = new boolean[MOST];
    for (Module m : Module.ALL)
      if (m != null && m.n < COUNT) try {
          x[m.n] = m.has == null || m.has.is(this);
        } catch (RuntimeException e) {
        }
    exists = x;
  }

  int system(String s, int or) { return Settings.System.getInt(g.getContentResolver(), s, or); }

  int secure(String s) {
    try {
      return Settings.Secure.getInt(g.getContentResolver(), s, 0);
    } catch (RuntimeException e) {
      return 0;
    }
  }

  void put(String s, int v) {
    if (!Settings.System.putInt(g.getContentResolver(), s, v)) throw new IllegalStateException(s);
  }

  int global(String s) {
    try {
      return Settings.Global.getInt(g.getContentResolver(), s, 0);
    } catch (RuntimeException e) {
      return 0;
    }
  }

  private int sim(TelephonyManager t) {
    try {
      SignalStrength s = t.getSignalStrength();
      return s == null ? 0 : s.getLevel();
    } catch (RuntimeException e) {
      return 0;
    }
  }

  /** What Android expects, from how the phone has been used. */
  private String lasts(BatteryManager b, boolean plug, int full) {
    try {
      long m;
      if (plug) {
        if (full >= 100) return "Fully Charged";
        m = b.computeChargeTimeRemaining() / 60000;
      } else {
        Duration d = g.getSystemService(PowerManager.class).getBatteryDischargePrediction();
        m = d == null ? 0 : d.toMinutes();
      }
      if (m <= 0) return plug ? "Charging" : "";
      long h = Math.round(m / 60f);
      String t = m < 90 ? Math.max(5, Math.round(m / 5f) * 5) + " Minutes"
          : h < 48      ? h + " Hours"
                        : Math.round(h / 24f) + " Days";
      return plug ? "Full in About " + t : "About " + t + " Left";
    } catch (RuntimeException e) {
      return "";
    }
  }

  /** Slow thread. */
  private void read() {
    if (!listening) return;
    int id = run;
    boolean[] on = new boolean[COUNT], known = new boolean[COUNT];
    String[] said = new String[COUNT];
    int[] taps = new int[COUNT];
    boolean[] ran = new boolean[COUNT];
    for (int i = 0; i < COUNT; i++) {
      ran[i] = tiles[i].done == (taps[i] = tiles[i].asked);
    }
    long when = SystemClock.uptimeMillis();
    int dim = system("screen_off_timeout", 0);
    for (Module m : Module.ALL)
      if (m != null && m.n < COUNT) try {
          on[m.n] = m.is != null && m.is.is(this);
          said[m.n] = m.says == null ? "" : m.says.of(this);
          known[m.n] = true;
        } catch (RuntimeException e) {
          Log.w("HilariOS", "cannot read " + m.key, e);
        }
    int ring = g.getSystemService(AudioManager.class).getRingerMode(), lum = system("screen_brightness", 128);
    float l = slide01(lum);
    long end = on[MOON] ? Quiet.end(g) : 0;
    String ends = end == 0 ? "" : DateFormat.getTimeFormat(g).format(new Date(end));
    BatteryManager bm = g.getSystemService(BatteryManager.class);
    int full = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    boolean plug = bm.isCharging();
    TelephonyManager tm = g.getSystemService(TelephonyManager.class);
    boolean sim = tm.getSimState() == TelephonyManager.SIM_STATE_READY;
    String op = on[PLANE] ? "" : sim ? tm.getNetworkOperatorName() : "No SIM";
    int sig = !sim || on[PLANE] ? 0 : sim(tm);
    String left = lasts(bm, plug, full);
    g.ui.post(() -> {
      if (id != run) return;
      long t = SystemClock.uptimeMillis();
      for (int i = 0; i < COUNT; i++) {
        Tile x = tiles[i];
        if (!known[i] || taps[i] != x.asked) continue; /* from before the last tap */
        if (x.until > 0) {
          if (when < x.until && (!ran[i] || x.want != on[i])) continue;
          if (x.want == on[i]) {
            if (on[i] && Module.ALL[i].slow) g.tap(Buzz.DONE);
          } else g.tap(Buzz.NO); /* it goes back */
          x.until = 0;
        }
        x.on.to = on[i] ? 1 : 0;
        x.state = said[i];
        if (!shown) x.on.x = x.light.x = x.on.to;
        if (i == BELL) ringer = ring;
      }
      if (taps[SLEEP] == tiles[SLEEP].asked) sleeps = dim;
      filled = full / 100f;
      charge = full;
      lasts = left;
      plugged = charging = plug;
      big.battery();
      power = full + "%";
      saving = on[SAVER];
      net = op == null ? "" : op;
      bars = sig;
      until = end;
      ending = ends;
      if (t - touched > 700 && slid != LIGHT) {
        light.tune(.18f, 1);
        if (byte255(light.to) != lum) light.to = Scene.cl(l); /* the lowest places all mean 1 */
        if (!shown) light.set(light.to);
      }
      go();
    });
  }

  /** The slider for the volume is about another kind of sound from now on, -1 = about whatever suits. */
  void choose(int which) {
    stream = which;
    slid = -1;
    louder();
    g.sound.ask();
  }

  private final Runnable tick = this::minute;

  private void minute() {
    if (pane == null) return;
    time = DateFormat.getTimeFormat(g).format(new Date());
    g.ui.removeCallbacks(tick);
    g.ui.postDelayed(tick, 60010 - System.currentTimeMillis() % 60000);
    if (!listening) return;
    ask();
  }

  /** Another song, or it has been paused. */
  Bitmap artOf;
  BitmapShader art;
  private String title = "", artist = "";

  void song() {
    if (pane == null) return;
    Island.Song s = g.island.song();
    if (s != null && s.playing == wants) pressed = 0;
    font(Scene.semi, 37);
    title = s == null ? "Not Playing" : cut(s.title, WIDE - 74);
    font(Scene.med, 34);
    artist = s == null ? "" : cut(s.artist, WIDE - 74);
    Bitmap b = s == null ? null : s.art;
    if (b != artOf) {
      artOf = b;
      art = b == null ? null : new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
      if (art != null) art.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
    }
    big.song();
    go();
  }

  void font(Typeface f, float size) {
    tp.setTypeface(f);
    tp.setTextSize(size);
  }

  String cut(String s, float w) {
    return s == null ? "" : TextUtils.ellipsize(s, tp, w, TextUtils.TruncateAt.END).toString();
  }

  // ---- drawing
  // --------------------------------------------------------------------------------------------------------
  /**
   * One piece of clear glass. It shows the blurred picture behind it brighter and stronger in colour, bent towards the
   * rim, with light along the upper and lower edge and a thin shadow around it. Below "level" it is filled, which makes
   * the sliders. bg = that picture in pixels of the screen, at = where this piece is right now (size, shift), see = how
   * much of the picture has arrived already. The flat middle takes the short way out.
   */
  static final String SRC = "uniform shader bg; uniform float level; uniform float see; uniform float3 at; uniform "
      + "float4 fill; uniform float4 full;" + Glass.TONE
      + "half3 look(float2 p, float2 o) { return bg.eval((p - o) * at.x + at.yz).rgb * half(see); }"
      + ("half4 plate(float2 p) { return half4(mix(fill, full, clamp(p.y - level + .5, 0, 1))); } half plain(float2 p) "
          + "{ return plate(p).a; }")
      + ("half4 body(half3 v, float2 p) { half4 g = plate(p); return g + half4(toned(v), 1) * half(.3 + .7 * see) * (1 "
          + "- g.a); }")
      + Glass.CORE;
  private final Bitmap blank = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
  private final BitmapShader nothing = new BitmapShader(blank, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
  private BitmapShader behind;
  private float see, dx, dy, zoom = 1;
  private final RuntimeShader glass = new RuntimeShader(SRC);
  {
    glass.setInputShader("bg", nothing);
  }
  private final Paint gp = new Paint(), bp = new Paint(Paint.FILTER_BITMAP_FLAG);
  final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  {
    gp.setShader(glass);
  }
  final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
  private boolean even;
  private final Path holes = new Path();
  final Matrix mx = new Matrix();

  /**
   * Has the graphics chip translate the glass and the symbols made once in advance, some seconds after our own start.
   * Otherwise the first pull stutters. Any thread, waits.
   */
  static void warm() {
    try {
      Signs.ready();
      RuntimeShader g = new RuntimeShader(SRC);
      g.setInputShader("bg",
          new BitmapShader(
              Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
      Glass.shape(g, new RectF(8, 8, 56, 56), 24, Glass.REGULAR, 1, .1f, 1);
      g.setFloatUniform("level", 30);
      g.setFloatUniform("see", 1);
      g.setFloatUniform("at", 1, 0, 0);
      g.setFloatUniform("fill", .1f, .1f, .1f, .1f);
      g.setFloatUniform("full", 1, 1, 1, 1);
      Paint q = new Paint();
      q.setShader(g);
      RenderNode n = new RenderNode("first glass");
      n.setPosition(0, 0, 64, 64);
      Canvas c = n.beginRecording();
      c.drawRect(0, 0, 64, 64, q);
      n.endRecording();
      try (HardwareBuffer b = Chip.paint(n, 64, 64, 0)) {
      }
    } catch (Exception e) {
      Log.w("HilariOS", "glass not prepared", e);
    }
  }

  static int mix(int a, int b, float t) {
    t = Scene.cl(t);
    if (t == 0) return a;
    if (t == 1) return b;
    float x = Color.alpha(a) / 255f, y = Color.alpha(b) / 255f, z = Scene.mix(x, y, t);
    if (z <= 0) return 0;
    return Color.argb(z, Scene.mix(Color.red(a) * x, Color.red(b) * y, t) / z / 255,
        Scene.mix(Color.green(a) * x, Color.green(b) * y, t) / z / 255,
        Scene.mix(Color.blue(a) * x, Color.blue(b) * y, t) / z / 255);
  }

  private void colour(String to, int c) {
    float a = Color.alpha(c) / 255f;
    glass.setFloatUniform(to, Color.red(c) / 255f * a, Color.green(c) / 255f * a, Color.blue(c) / 255f * a, a);
  }

  void plate(Canvas c, RectF r, float rad, int col, float level, float a) {
    Glass.shape(glass, r, rad, Glass.REGULAR, a, .10f, a);
    glass.setFloatUniform("level", level);
    glass.setFloatUniform("see", see);
    glass.setFloatUniform("at", zoom, dx, dy);
    colour("fill", col);
    colour("full", LIT);
    c.drawRect(r.left - 14, r.top - 14, r.right + 14, r.bottom + 14, gp);
  }

  /** Where the finger is on the panel. */
  float tx, ty;
  private final Paint lp = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RadialGradient spot = new RadialGradient(
      0, 0, 1, new int[] {0xFFFFFFFF, 0x80FFFFFF, 0}, new float[] {0, .35f, 1}, Shader.TileMode.CLAMP);
  {
    lp.setShader(spot);
    lp.setBlendMode(BlendMode.PLUS);
  }

  /** Pressed glass lights up from inside, beginning under the finger. */
  void glow(Canvas c, RectF r, float rad, Spring press, float a) {
    float v = Scene.cl(press.x);
    if (v < .01f) return;
    float far = 120 + (150 + .35f * Math.max(r.width(), r.height())) * v;
    mx.setScale(far, far);
    mx.postTranslate(tx, ty);
    spot.setLocalMatrix(mx);
    lp.setAlpha(Math.round(82 * v * a));
    c.drawRoundRect(r.left + 3, r.top + 3, r.right - 3, r.bottom - 3, rad, rad, lp);
  }

  private void draw(Canvas c) {
    float v = Scene.cl(open.x), a = fade.x, seen = back == null ? 0 : pic.x, far = Soft.smooth((v - .22f) / .56f);
    see = far * seen;
    c.save();
    if (wide || g.shut) holes.rewind();
    else g.island.holes(holes);
    if (!holes.isEmpty()) c.clipOutPath(holes); // the pill stays on top, as on an iPhone
    if (seen < .996f) {
      p.setColor(0xFF000000);
      p.setAlpha(Math.round(130 * v * a * (1 - seen)));
      c.drawRect(screen, p);
    }
    if (seen > .004f) {
      if (far < .996f) {
        bp.setAlpha(Math.round(255 * Scene.cl(v / .24f) * seen * a));
        c.drawBitmap(back[0], null, screen, bp);
      }
      if (far > .004f) {
        int k = Math.round(255 * see * a);
        bp.setAlpha(k);
        if (k == 255) bp.setBlendMode(BlendMode.SRC); /* nothing shows through any more, so the chip need not mix */
        c.drawBitmap(back[1], null, screen, bp);
        bp.setBlendMode(BlendMode.SRC_OVER);
      }
    }
    c.restore();
    aside = big.covers();
    float e = Scene.cl(arr.on.x);
    status(c, Scene.cl(v * 2 - 1) * a * (big.line() ? 1 : 1 - aside) * (1 - e));
    if (aside < .46f) {
      if (e > .004f) arr.under(c, e * a);
      edge = 1 - e;
      round(c, MORE, Signs.MORE, WHITE, 46, 0);
      if (pluses()) round(c, PLUS, Signs.PLUS, WHITE, 46, 0);
      round(c, POWER, Signs.POWER, WHITE, 44, 0);
      edge = 1;
      Grid.Place top = null;
      for (Grid.Place q : shown0)
        if (q.m.n == arr.held()) top = q;
        else module(c, q, e);
      if (top != null) module(c, top, e);
    }
    if (e > .004f) arr.over(c, e * a * Scene.cl(v * 3 - 2));
    if (big.shown()) big.draw(c, v, a);
  }

  /** One of them, whatever it is. e = how far the panel is in being arranged. */
  private void module(Canvas c, Grid.Place q, float e) {
    Module m = q.m;
    int n = m.n;
    if (big.from(n)) return;
    Tile t = tiles[n];
    switch (m.kind) {
      case Module.LINKS:
        block(c);
        break;
      case Module.PLAYER:
        music(c);
        break;
      case Module.SLIDER: {
        float k = begin(c, t, .03f);
        if (k > .01f) {
          glowing = t.press;
          bar(c, t.at, n, 92, k);
        }
        c.restore();
        break;
      }
      default: {
        float w = t.at.width();
        if (w < 1.4f * S && t.at.height() < 1.4f * S) round(c, n, t.on() ? m.lit : m.sign, m.col, m.size, m.swing);
        else wide(c, m);
      }
    }
    if (e > .004f) {
      float k = begin(c, t, 0);
      arr.marks(c, q, t.at, k * e);
      c.restore();
    }
  }

  /** The first four, on one piece of glass. */
  private void block(Canvas c) {
    float in = begin(c, tiles[LINKS], group.centerX(), group.centerY(), .02f);
    if (in > .01f) {
      plate(c, group, ROUND, GLASS, 1e6f, in);
      glow(c, group, ROUND, tiles[LINKS].press, in);
      for (int n = PLANE; n <= BLUE; n++)
        glow(c, group, ROUND, tiles[n].press, in);
      for (int n = PLANE; n <= BLUE; n++)
        dot(c, n, Module.ALL[n].sign, Module.ALL[n].col, in);
    }
    c.restore();
  }

  /** The small ones at the top fade while the panel is being arranged. */
  private float edge = 1;

  /** 0..1: how far the panel has made room for a big. */
  private float aside;

  /**
   * How far above its place a tile still is. The ones further down and further left come a little later, and pulled
   * too far they drift apart.
   */
  private float down(Tile t) {
    float k = Soft.smooth(Scene.cl(open.x * 1.32f - t.late)), far = Math.max(0, open.x - 1);
    return -(1 - k) * (90 + t.row * 30) + far * (50 + t.row * 72);
  }

  /** Moves the canvas to where this one is on its way in, and says how visible it is. */
  private float begin(Canvas c, Tile t, float x, float y, float lift) {
    float in = Scene.cl(open.x * 1.32f - t.late),
          z = (.80f + .20f * Soft.smooth(in)) * (1 + lift * t.press.x) * (1 - .10f * aside) * (.5f + .5f * t.here.x)
        * arr.lift(t);
    shift(c, x, y, z, (W / 2f - x) * .10f * aside, down(t) + (H / 2f - y) * .10f * aside);
    return Scene.cl(in * 1.5f - .12f) * fade.x * (1 - Soft.smooth(aside * 2.2f)) * Scene.cl(t.here.x) * edge;
  }

  /**
   * Everything drawn from here on is z times as large around x, y and moved by u, v; the glass goes on showing what is
   * really behind it there.
   */
  void shift(Canvas c, float x, float y, float z, float u, float v) {
    c.save();
    c.translate(u, v);
    c.scale(z, z, x, y);
    zoom = z;
    dx = x - x * z + u;
    dy = y - y * z + v;
  }

  private float begin(Canvas c, Tile t, float lift) { return begin(c, t, t.at.centerX(), t.at.centerY(), lift); }

  private void dot(Canvas c, int n, int sign, int col, float a) {
    Tile t = tiles[n];
    round(c, t, sign, t.at.centerX(), t.at.centerY(), DOT / 2f, col, 80, a);
  }

  /** A round button that lies on glass. */
  void round(Canvas c, Tile t, int sign, float x, float y, float r, int col, float s, float a) {
    float z = 1 + .07f * t.press.x + .06f * t.kick.x;
    int f = mix(DIM, col, t.on.x);
    p.setColor(f);
    p.setAlpha(Math.round(Color.alpha(f) * a));
    c.drawCircle(x, y, r * z, p);
    if (sign >= 0) Signs.draw(c, sign, x, y, s * z, WHITE, a);
  }

  /** swing = by how many degrees its symbol turns when it is switched, 0 = it only grows a little. */
  private void round(Canvas c, int n, int sign, int col, float s, float swing) {
    Tile t = tiles[n];
    float a = begin(c, t, .07f);
    if (a > .01f) {
      float x = t.at.centerX(), y = t.at.centerY(), k = t.kick.x;
      plate(c, t.at, S, mix(GLASS, LIT, t.on.x), 1e6f, a);
      glow(c, t.at, S / 2f, t.press, a);
      if (swing != 0 && k != 0) {
        c.save();
        c.rotate(swing * k, x, n == BELL ? y - s * .34f : y);
      }
      if (n >= COUNT) icon(c, Module.ALL[n], x, y, 118, a);
      else Signs.draw(c, sign, x, y, s * (swing == 0 ? 1 + .12f * k : 1), mix(WHITE, col, t.on.x), a);
      if (swing != 0 && k != 0) c.restore();
    }
    c.restore();
  }

  /**
   * Two cells wide: a button and its name, white when it is on, as on an iPhone. Two high as well: a piece of glass
   * like the blocks at the top, with everything in one line on the left and at the same distance from the rounded
   * corner: the button around the corner's own middle, pictures and words further in (IN). The words have one size,
   * whatever it is. v = how much of the second it is already.
   */
  private void wide(Canvas c, Module m) {
    int n = m.n;
    Tile t = tiles[n];
    RectF r = t.at;
    float v = Scene.cl((r.height() - S) / STEP), a = begin(c, t, key >= FOUR ? 0 : .035f);
    if (a > .01f) {
      float lit = t.on.x * (1 - v), rad = Math.min(Scene.mix(r.height() / 2, ROUND, v), r.height() / 2),
            b = a * Scene.cl((r.width() - 1.3f * S) / (.6f * S)), one = b * Scene.cl(1 - 2 * v),
            two = b * Scene.cl(2 * v - 1);
      boolean app = n >= COUNT, four = m.four != null;
      int col = m.col == WHITE ? DIM : m.col == INK ? INDIGO : m.col;
      plate(c, r, rad, mix(GLASS, LIT, lit), 1e6f, a);
      float mid = Scene.mix(94,
                app ? IN + 66
                    : m.plain() ? 94
                                : ROUND,
                v),
            x = r.left + (m.plain() ? Scene.mix(94, IN + m.size * BARE * (.5f - Signs.blank(m.sign)), v) : mid),
            y = r.top + mid;
      if (m.is != null && !four) spill(c, m, col, r, rad, x, y, t.light.x, two);
      glow(c, r, rad, t.press, a);
      if (app) icon(c, m, x, y, Scene.mix(118, 132, v), a);
      else if (four && v > .5f)
        for (int i = 0; i < 4; i++)
          quick(c, m.four[i], r, i, m.col == WHITE ? SKY : col, i == 0 ? a : two);
      else button(c, m, x, y, v, col, a, two);
      if (one > .01f) name(c, m, r, y, one, mix(WHITE, INK, lit));
      if (two > .01f && !four) {
        String u = says(m);
        float low = r.bottom - 66;
        say(c, t.fit(this, m.name, 37, r.width() - 2 * IN), r.left + IN, u.isEmpty() ? low : low - 45, 37, Scene.semi,
            WHITE, two, Paint.Align.LEFT);
        if (!u.isEmpty()) say(c, u, r.left + IN, low, 37, Scene.med, WHITE, two * PALE * turning(m), Paint.Align.LEFT);
      }
    }
    c.restore();
  }

  /**
   * How large a symbol without a circle is, and how white the second line: it also has to be read over a bright spot.
   */
  private static final float BARE = 1.12f, PALE = .72f;

  /** Symbol and circle. What cannot be on has no circle when it is big, there is nothing it could show. */
  private void button(Canvas c, Module m, float x, float y, float v, int col, float a, float two) {
    Tile t = tiles[m.n];
    int sign = t.on() ? m.lit : m.sign;
    float k = m.swing * t.kick.x, r = Scene.mix(60, DOT / 2f, v),
          s = m.size * Scene.mix(.76f, m.plain() ? BARE : .92f, v);
    if (m.n == SAVER) {
      r = fuel(c, x, y, r, v, two);
      s *= 1 - .14f * v;
    }
    if (m.plain()) {
      p.setColor(DIM);
      p.setAlpha(Math.round(Color.alpha(DIM) * a * (1 - v)));
      c.drawCircle(x, y, r * (1 + .07f * t.press.x), p);
      Signs.draw(c, sign, x, y, s * (1 + .07f * t.press.x * (1 - v)), WHITE, a);
      return;
    }
    round(c, t, -1, x, y, r, col, s, a);
    if (k != 0) {
      c.save();
      c.rotate(k, x, m.n == BELL ? y - s * .34f : y);
    }
    Signs.draw(c, sign, x, y, s * (1 + .07f * t.press.x + (m.swing == 0 ? .10f * t.kick.x : 0)), WHITE, a);
    if (k != 0) c.restore();
  }

  /** The two lines beside the button of a wide one. */
  private void name(Canvas c, Module m, RectF r, float y, float a, int ink) {
    Tile t = tiles[m.n];
    boolean moon = m.n == MOON, ends = moon && t.on() && until > 0, state = m.two == null && !ends;
    String s = t.fit(this, ends ? "Until" : m.one, 37, r.width() - (moon ? 250 : 200)),
           u = ends ? ending
        : state     ? says(m)
                    : m.two;
    say(c, s, r.left + 176, y + (u.isEmpty() ? 13 : -9), 37, Scene.semi, ink, a, Paint.Align.LEFT);
    if (!u.isEmpty())
      say(c, u, r.left + 176, y + 35, 37, state ? Scene.med : Scene.semi, ink, state ? a * PALE * turning(m) : a,
          Paint.Align.LEFT);
    if (moon) Signs.draw(c, Signs.PICK, r.right - 58, y, 40, ink, a * .7f);
  }

  /** How it is, in a word or two. It changes half way through the switch, while it cannot be seen (turning). */
  private String says(Module m) {
    Tile t = tiles[m.n];
    if (!t.state.isEmpty()) return t.state;
    if (m.is == null) return "";
    if (m.slow && t.until > 0) return t.on() ? "Turning On\u2026" : "Turning Off\u2026";
    String s = t.on.x > .5f ? "On" : "Off";
    return m.n == SAVER ? s + " \u00b7 " + charge + "%" : s;
  }

  private float turning(Module m) {
    return m.is == null || !tiles[m.n].state.isEmpty() ? 1 : Math.abs(2 * Scene.cl(tiles[m.n].on.x) - 1);
  }

  /** The colour of a button that is on runs out into the glass around it. */
  private void spill(Canvas c, Module m, int col, RectF r, float rad, float x, float y, float on, float a) {
    if (on * a < .01f) return;
    float far = DOT / 2f + 290 * on;
    mx.setScale(far, far);
    mx.postTranslate(x, y);
    spot.setLocalMatrix(mx);
    if (m.light == null) {
      m.light = new PorterDuffColorFilter(col, PorterDuff.Mode.SRC_IN);
      m.shine = Math.min(1, (float) Math.pow(.27f / Math.max(.05f, Color.luminance(col)), .45f));
    }
    lp.setColorFilter(m.light);
    lp.setAlpha(Math.round(96 * m.shine * Scene.cl(on * 1.4f) * a));
    c.drawRoundRect(r.left + 3, r.top + 3, r.right - 3, r.bottom - 3, rad - 3, rad - 3, lp);
    lp.setColorFilter(null);
  }

  /** Parts of a big module are counted from here (key). */
  private static final int FOUR = 10;

  private boolean four(int n) {
    Module m = n < 0 ? null : Module.ALL[n];
    return m != null && m.four != null && tiles[n].at.height() > 1.5f * S;
  }

  /** Where its four buttons are, the same places as in the block with the connections. */
  private static float quickX(RectF r, int i) {
    return i % 2 == 0 ? r.left + PAD + DOT / 2f : r.right - PAD - DOT / 2f;
  }

  private static float quickY(RectF r, int i) {
    return i / 2 == 0 ? r.top + PAD + DOT / 2f : r.bottom - PAD - DOT / 2f;
  }

  private void quick(Canvas c, Module.Quick q, RectF r, int i, int col, float a) {
    float x = quickX(r, i), y = quickY(r, i), z = 1 + .07f * q.t.press.x;
    if (q.word == null) {
      round(c, q.t, q.sign, x, y, DOT / 2f, col, 80, a);
      return;
    }
    int f = mix(DIM, col, q.t.on.x);
    p.setColor(f);
    p.setAlpha(Math.round(Color.alpha(f) * a));
    c.drawCircle(x, y, DOT / 2f * z, p);
    say(c, q.word, x, y + 5 * z, 58 * z, Scene.semi, WHITE, a, Paint.Align.CENTER);
    say(c, "min", x, y + 38 * z, 30 * z, Scene.semi, WHITE, a * .7f, Paint.Align.CENTER);
  }

  /** The battery, in the line at the top as well as around its button. */
  private int fuel() { return saving ? SUN : charging ? GREEN : filled <= .2f ? RED : WHITE; }

  /** How full the battery is, as a ring around its button. */
  private float fuel(Canvas c, float x, float y, float z, float v, float a) {
    if (a > .01f) {
      float o = z - 4;
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(8);
      p.setStrokeCap(Paint.Cap.ROUND);
      p.setColor(WHITE);
      p.setAlpha(Math.round(36 * a));
      c.drawCircle(x, y, o, p);
      p.setColor(fuel());
      p.setAlpha(Math.round(255 * a));
      c.drawArc(x - o, y - o, x + o, y + o, -90, 360 * filled, false, p);
      p.setStyle(Paint.Style.FILL);
      p.setStrokeCap(Paint.Cap.BUTT);
    }
    return z - 20 * v;
  }

  /** The icon of an app, in the corners it has on the home screen. */
  private final RectF ir = new RectF();

  void icon(Canvas c, Module m, float x, float y, float s, float a) {
    Bitmap b = m.app == null ? null : m.app.icon;
    if (b == null) return;
    ir.set(x - s / 2, y - s / 2, x + s / 2, y + s / 2);
    p.setColor(WHITE);
    p.setAlpha(Math.round(255 * a));
    Style.icon(c, b, ir, p, 0);
  }

  /** What lights up when the next slider is pressed. */
  Spring glowing;
  private final RectF br = new RectF();

  /**
   * A slider: white on the empty part, in its own colour on the filled one. s = size of its symbol, 0 = without.
   * Pushed past an end it gets longer and thinner.
   */
  void bar(Canvas c, RectF r, int n, float s, float a) {
    float v = Scene.cl(slider(n).x), o = slid == n || slid < 0 && slidLast == n ? over.x : 0;
    if (slid >= 0) slidLast = slid;
    br.set(r);
    if (o != 0) {
      float in = r.width() * .28f * Math.abs(o);
      br.inset(in, 0);
      if (o > 0) br.top -= r.height() * o;
      else br.bottom -= r.height() * o;
    }
    float edge = br.bottom - v * br.height(), x = br.centerX(), y = br.bottom - 92;
    int col = n == LIGHT ? SUN : SEA, sign = n == LIGHT ? v < .30f ? Signs.LOW : Signs.SUN : g.sound.sign(kind, v);
    plate(c, br, S, GLASS, v <= 0 ? 1e6f : edge, a);
    glow(c, br, br.width() / 2, glowing, a);
    if (s <= 0) return;
    if (n == LIGHT) s *= .90f + .16f * v;
    if (edge > y - 50) {
      c.save();
      c.clipRect(br.left, br.top, br.right, edge);
      Signs.draw(c, sign, x, y, s, WHITE, a);
      c.restore();
    }
    if (edge < y + 50) {
      c.save();
      c.clipRect(br.left, edge, br.right, br.bottom);
      Signs.draw(c, sign, x, y, s, col, a);
      c.restore();
    }
  }

  private int slidLast = -1;

  private void music(Canvas c) {
    Tile t = tiles[MUSIC];
    float a = begin(c, t, key >= 0 ? 0 : .02f);
    if (a > .01f) {
      plate(c, t.at, ROUND, GLASS, 1e6f, a);
      if (key < 0) glow(c, t.at, ROUND, t.press, a);
      player(c, t.at, a);
    }
    c.restore();
  }

  /** What is on the small player. */
  void player(Canvas c, RectF r, float a) {
    float l = r.left + IN, y = r.top;
    Island.Song s = g.island.song();
    cover(c, l, y + IN, 132, 34, a);
    say(c, title, l, y + (artist.isEmpty() ? 264 : 236), 37, Scene.semi, WHITE, a, Paint.Align.LEFT);
    if (!artist.isEmpty()) say(c, artist, l, y + 279, 34, Scene.med, 0xA6FFFFFF, a, Paint.Align.LEFT);
    float q = key == 3 ? 1 + .08f * tiles[MUSIC].press.x : 1;
    p.setColor(DIM);
    p.setAlpha(Math.round(43 * a));
    c.drawCircle(r.right - IN - 46, y + IN + 46, 46 * q, p);
    Signs.draw(c, Signs.OUT, r.right - IN - 46, y + IN + 46, 58 * q, WHITE, a);
    for (int i = 0; i < 3; i++) {
      float k = key == i ? 1 - .16f * tiles[MUSIC].press.x : 1;
      Signs.draw(c,
          i == 0           ? Signs.BACK
              : i == 2     ? Signs.NEXT
              : playing(s) ? Signs.PAUSE
                           : Signs.PLAY,
          r.centerX() + (i - 1) * 124, y + 348, (i == 1 ? 82 : 74) * k, WHITE, a * (s == null && i != 1 ? .4f : 1));
    }
  }

  /** The picture of the album, or a note. */
  void cover(Canvas c, float x, float y, float s, float rad, float a) {
    p.setColor(WHITE);
    if (art != null) {
      mx.setScale(s / artOf.getWidth(), s / artOf.getHeight());
      mx.postTranslate(x, y);
      art.setLocalMatrix(mx);
      p.setShader(art);
      p.setAlpha(Math.round(255 * a));
      c.drawRoundRect(x, y, x + s, y + s, rad, rad, p);
      p.setShader(null);
    } else {
      p.setAlpha(Math.round(34 * a));
      c.drawRoundRect(x, y, x + s, y + s, rad, rad, p);
      Signs.draw(c, Signs.NOTE, x + s * .485f, y + s / 2, s * .55f, WHITE, a * .6f);
    }
  }

  /**
   * Network and battery in a line right above the tiles, as on an iPhone. For a moment after a switch it says what
   * that one is now.
   */
  private void status(Canvas c, float a) {
    if (a < .01f) return;
    float y = Y0 - 79, r = (wide ? W - X0 : X0 + 4 * S + 3 * GAP) - 8, l = r - 70, x = X0 + 8, w = Scene.cl(word.x),
          b = a * (1 - w);
    if (w > .01f) say(c, words, W / 2f, y + 13 + 14 * (1 - w), 38, Scene.semi, WHITE, a * w, Paint.Align.CENTER);
    if (b < .01f) return;
    if (tiles[PLANE].on()) {
      Signs.draw(c, Signs.PLANE, x + 20, y, 44, WHITE, b);
      x += 56;
    } else {
      p.setColor(WHITE);
      for (int i = 0; i < 4; i++) {
        p.setAlpha(Math.round((i < bars ? 255 : 90) * b));
        float h = 11 + i * 6;
        c.drawRoundRect(x + i * 11, y + 14 - h, x + i * 11 + 7.4f, y + 14, 2.4f, 2.4f, p);
      }
      x += 58;
      if (!net.isEmpty()) {
        say(c, net, x, y + 13, 38, Scene.semi, WHITE, b, Paint.Align.LEFT);
        x += tp.measureText(net) + 14;
      }
    }
    if (tiles[WIFI].on.x > .01f) Signs.draw(c, Signs.WIFI, x + 21, y - 1, 46, WHITE, b * tiles[WIFI].on.x);
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(3);
    p.setColor(WHITE);
    p.setAlpha(Math.round(130 * b));
    c.drawRoundRect(l, y - 16, r - 7, y + 15, 10, 10, p);
    p.setStyle(Paint.Style.FILL);
    c.drawRoundRect(r - 4, y - 6, r, y + 5, 2, 2, p);
    p.setColor(fuel());
    p.setAlpha(Math.round(255 * b));
    c.drawRoundRect(l + 5, y - 11, l + 5 + Math.max(8, 53 * filled), y + 10, 5.5f, 5.5f, p);
    if (charging) Signs.draw(c, Signs.BOLT, l + 31, y, 27, WHITE, b);
    say(c, power, l - 13, y + 13, 37, Scene.semi, WHITE, b, Paint.Align.RIGHT);
  }

  void say(Canvas c, String s, float x, float y, float size, Typeface f, int col, float a, Paint.Align at) {
    font(f, size);
    int n = s.length();
    boolean e = n > 0 && (Character.isDigit(s.charAt(0)) || Character.isDigit(s.charAt(n - 1)));
    if (e != even) {
      even = e;
      tp.setFontFeatureSettings(e ? "tnum" : null);
    } /* figures of the same width, so a running clock does not shake; for words it tears the hyphen apart */
    tp.setTextAlign(at);
    tp.setColor(col);
    tp.setAlpha(Math.round(Color.alpha(col) * a));
    c.drawText(s, x, y, tp);
  }
}

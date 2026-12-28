package io.github.mehdii000.hilarios;

import android.accessibilityservice.AccessibilityService;
import android.app.PendingIntent;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.media.session.MediaController;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.*;

/**
 * The black pill around the camera: music, a running timer, and for a few seconds every new message, which opens up
 * when pulled down or held. Calls and alarms stay until someone reacts. There is no window for it while there is
 * nothing to show. Charging is missing on purpose: HyperOS always shows its own black strip for that in the same place,
 * and there is no switch for it. Small, it lies below the status bar and the notification shade, so both work as
 * always; touches reach it through the one-pixel window in Gestures. Opened up, it moves to a second window above
 * everything. Everything here belongs to the motion thread.
 */
final class Island implements Choreographer.FrameCallback {
  static final class Song {
    String pkg, title, artist;
    Bitmap art;
    int tint;
    boolean playing, off;
    long at, when, length, paused;
    float speed;
    MediaController.TransportControls keys;
  }

  static final class Timer {
    String key, pkg;
    /** left = paused with this much to go */
    long end, left, total;

    long rest() { return left > 0 ? left : end - System.currentTimeMillis(); }

    PendingIntent[] acts;
    volatile boolean off;
  }

  private static final int NONE = 0, SONG = 1, TIMER = 2, NOTE = 3, ORANGE = 0xFFFF9F0A;

  /** Sizes in pixels of this screen; the camera sits at 540, 51. */
  static final int TOP = Size.BAR > 114 ? Math.min(60, Size.BAR / 2 - 38) : 13, THIN = 76, LOW = TOP + 81, SMALL = 400,
                   BIG = 1024;

  /** where the window of the small pill begins */
  static final int LEFT = 300;
  private static final float MID = 540;
  private final Gestures g;
  private Pane low, high;
  private Song song;
  private Timer timer;

  /**
   * What the pill shows, what it showed before, what is in the circle next to it, and what goes into the pill when
   * there are two.
   */
  private int kind, was, side, first = SONG;
  private boolean big, running, up;
  private long last;
  private final Spring cx = new Spring(.36f, .80f), w = new Spring(.36f, .78f), h = new Spring(.36f, .80f),
                       here = new Spring(.30f, .82f), split = new Spring(.38f, .74f), swap = new Spring(.26f, 1),
                       press = new Spring(.20f, .8f), dusk = new Spring(.30f, 1);
  private final Spring[] springs = {cx, w, h, here, split, swap, press, dusk};

  Island(Gestures g) {
    this.g = g;
    cx.set(MID);
    w.set(THIN);
    h.set(THIN);
    swap.set(1);
  }

  // ---- what there is to show -------------------------------------------------------------------------------------
  /** The screen went off and on again so quickly that nobody noticed: it was taken away then. */
  void back() {
    if (!up) attach();
  }

  void attach() {
    up = true;
    Notices.again();
    check();
  }

  void detach() {
    if (!up) return;
    up = false;
    big = false;
    if (pulls) {
      pulls = false;
      g.control.close();
    }
    done = true;
    key = -1;
    press.set(0);
    g.ui.removeCallbacks(hold);
    g.ui.removeCallbacks(check);
    g.ui.removeCallbacks(tick);
    g.ui.removeCallbacks(shut);
    g.ui.removeCallbacks(over);
    g.ui.removeCallbacks(pull);
    note = next = null;
    clear();
  }

  void song(Song s) {
    if (s != null) {
      boolean same = song != null && song.pkg.equals(s.pkg);
      s.paused = s.playing ? 0 : same && song.paused > 0 ? song.paused : same ? SystemClock.uptimeMillis() : 1;
      s.off = same && song.off && song.title.equals(s.title) && !(s.playing && !song.playing);
    }
    song = s;
    check();
    redraw();
    g.control.song();
  }

  /** What plays or has just been paused. */
  Song song() { return song; }

  /** Where the pill is now. The control centre leaves this free, so that the pill stays in front of it. */
  void holes(Path o) {
    o.rewind();
    if (low == null && high == null || here.x < .02f) return;
    pill(r);
    o.addRoundRect(r, Math.min(r.height() / 2, 112), Math.min(r.height() / 2, 112), Path.Direction.CW);
    if (split.x > .02f) {
      float x = Scene.mix(cx.x + w.x / 2 - 38, 730, split.x);
      o.addCircle(x, TOP + 38, 38, Path.Direction.CW);
    }
  }

  void timer(Timer t) {
    timer = t;
    check();
    redraw();
  }

  /** The message on show, and the one before it while they change places or the pill closes. */
  private Note note, old;

  /** came while the other one was being read */
  private Note next;
  private static final int STAY = 5000, READ = 30000;
  private final Runnable over = () -> over(false);

  /** update = it says something else now, but does not ring again. */
  void note(Note n, boolean update) {
    if (!up || update && !shows(n.key) || note != null && note.full && !n.full && !shows(n.key))
      return; /* locked: the lock screen shows it. And nothing pushes a ringing call aside. */
    boolean seen = note != null && note.shown;
    if (update && note.full && !n.full) {
      over(false);
      return;
    } /* answered */
    if (note != null && note.more) {
      if (shows(n.key)) n.expand();
      else if (!n.full) {
        next = n;
        return;
      }
    }
    g.ui.removeCallbacks(pull);
    if (note != null) old = note;
    note = n;
    key = -1;
    done = true;
    if (seen) {
      was = NOTE;
      swap.set(0);
      swap.to = 1;
      n.shown = true;
      if (!update || n.full) stay();
    }
    check();
    redraw();
  }

  boolean shows(String key) { return note != null && note.key.equals(key); }

  /** Read or answered somewhere else. */
  void gone(String key) {
    if (next != null && next.key.equals(key)) next = null;
    if (shows(key)) over(false);
  }

  private void stay() {
    g.ui.removeCallbacks(over);
    if (note != null) g.ui.postDelayed(over, note.full ? 120000 : note.more ? READ : STAY);
  }

  /** Pulled down or held: the whole text, the last messages and the buttons. */
  private final Runnable pull = this::pull;

  private boolean pull() {
    Note n = note;
    if (n == null || !n.expand()) return false;
    g.ui.removeCallbacks(pull);
    done = true;
    key = -1;
    g.stage.cool();
    g.tap(Buzz.GRIP);
    stay();
    check();
    redraw();
    return true;
  }

  boolean ringing() { return note != null && note.full; }

  /** Notifications cannot be seen any more, so nobody would say when this one is over. */
  void hush() {
    next = null;
    over(false);
  }

  private void over(boolean now) {
    g.ui.removeCallbacks(over);
    g.ui.removeCallbacks(pull);
    if (note == null) return;
    Note n = next;
    next = null;
    if (n != null && !now) {
      note.more = false;
      n.born = SystemClock.uptimeMillis();
      note(n, false);
      return;
    }
    old = note;
    note = null;
    key = -1;
    done = true;
    if (now) {
      big = false;
      clear();
    } else check();
  }

  /** A picture of the screen without the message that lies over it: nobody should find it in the app switcher later. */
  Bitmap without(Bitmap b) {
    Note big = note != null ? note : old;
    if (big != null && big.height > 430) return null; // it covers too much: better no picture than half of one
    if (kind != NOTE || here.to == 0 && here.x < .02f || b == null || !Size.whole(b)) return b;
    int t = Size.px(TOP + Math.max(Math.max(h.x, h.to), big != null && big.more ? big.height : 0) + 6);
    RenderNode n = new RenderNode("without");
    n.setPosition(0, 0, b.getWidth(), b.getHeight());
    Canvas c = n.beginRecording();
    c.drawBitmap(b, 0, 0, null);
    c.drawBitmap(b, new Rect(0, t, b.getWidth(), t + 1), new Rect(0, 0, b.getWidth(), t), null);
    n.endRecording();
    return Glass.shoot(n, b.getWidth(), b.getHeight(), b.getColorSpace());
  }

  private boolean wide() {
    DisplayMetrics m = g.getResources().getDisplayMetrics();
    return m.widthPixels > m.heightPixels;
  }

  private final Runnable check = this::check, tick = this::tick, shut = () -> {
    big = false;
    check();
  };

  /**
   * Up to Android 13 a call or an alarm opens on the whole screen by itself when HyperOS's pop-ups are off. Then it
   * must not lie under the pill as well: wait a moment for that screen, and stay away as long as it is in front.
   * Leaving it brings the pill back. A chat with the same app that was open before does not count, there the call would
   * be invisible. Android 14 and newer leave everything to the pill.
   */
  private String own;

  private boolean aside(Note n, long t) {
    if (Build.VERSION.SDK_INT >= 34 || !n.full) return false;
    if (n.pkg.equals(g.inFront())) {
      if (g.came >= n.born - 1000 && !n.key.equals(own)) {
        own = n.key;
        g.ui.removeCallbacks(over);
        g.ui.postDelayed(over, 120000);
      }
      if (n.key.equals(own)) return true;
    } else own = null;
    if (n.shown || t - n.born >= 900) return false;
    g.ui.postDelayed(check, 910 - (t - n.born));
    return true;
  }

  /** Decides what belongs on the pill now. Called whenever something has changed, or when a time is up. */
  void check() {
    g.ui.removeCallbacks(check);
    if (!up) return;
    long t = SystemClock.uptimeMillis();
    if (note != null && !note.shown && !note.full && t - note.born > 4000) note = null; /* too late to be news */
    boolean n = note != null && !aside(note, t),
            now = n ? note.full || note.shown || g.stage.open() : kind == NOTE && here.to != 0;
    if (!now && (!Scene.ready || !g.stage.idle()))
      return; /* asked again as soon as nothing flies any more. A call does not wait. */
    long next = Long.MAX_VALUE;
    String front = g.inFront();
    boolean no = wide();
    boolean s = !no && song != null && !song.off && !song.pkg.equals(front)
        && (song.playing || song.paused > 1 && t - song.paused < 6000 || big && kind == SONG),
            c = !no && timer != null && !timer.off && timer.rest() > 0 && !timer.pkg.equals(front);
    if (s && !song.playing && !(big && kind == SONG)) next = Math.min(next, song.paused + 6000 - t);
    if (c && timer.left == 0) next = Math.min(next, timer.rest());
    if (next != Long.MAX_VALUE) g.ui.postDelayed(check, Math.max(20, next + 10));
    int k = n ? NOTE : s && c ? first : s ? SONG : c ? TIMER : NONE, d = !n && s && c ? SONG + TIMER - first : NONE;
    if (n) {
      big = true;
      g.ui.removeCallbacks(shut);
      if (!note.shown) {
        note.shown = true;
        stay();
      }
    } else if (k == NONE || big && k != kind) big = false;
    if (k != kind) {
      if (k != NONE) {
        was = here.to == 0 ? NONE : kind;
        swap.set(was == NONE ? 1 : 0);
        swap.to = 1;
      }
      kind = k == NONE ? kind : k;
    }
    if (d != NONE) side = d;
    if (k != NONE && here.to == 0) {
      if (here.x == 0) {
        cx.set(MID);
        w.set(THIN);
        h.set(THIN);
        split.set(0);
        Log.i("HilariOS", "island shown");
        if (n) here.set(1); /* a message comes out of the camera, black from the first moment */
      }
      here.to = 1;
    }
    if (k == NONE) here.to = 0;
    split.to = d != NONE && !big ? 1 : 0;
    w.to = k == NONE ? THIN : big ? BIG : d != NONE ? 340 : SMALL;
    cx.to = d != NONE && !big ? 510 : MID;
    h.to = !big || k == NONE ? THIN : k == NOTE ? note.height : k == SONG ? 430 : 230;
    if (k != NONE) {
      if (big || high == null) pane(big);
      else feel(); /* closing: the big window stays until the shape fits into the small one, see doFrame */
      if (big && high == null) {
        if (n) {
          over(true);
          return;
        }
        big = false;
        check();
        return;
      }
    } else if (high != null) feel();
    if (low == null && high == null) {
      if (here.to != 0) clear();
      return;
    }
    run();
    g.isle(areas());
  }

  /** Where the small pill takes touches. Opened up, its own window does that. */
  private Rect[] areas() {
    if (here.to == 0 || big) return new Rect[0];
    Rect a = new Rect(Math.round(cx.to - w.to / 2) - 6, 0, Math.round(cx.to + w.to / 2) + 6, LOW);
    return split.to == 0 ? new Rect[] {a} : new Rect[] {a, new Rect(a.right, 0, a.right + THIN + 14, LOW)};
  }

  // ---- windows -----------------------------------------------------------------------------------------------------
  private final class Pane extends View {
    final boolean top;
    boolean drawn;

    Pane(boolean top) {
      super(g);
      this.top = top;
    }

    @Override
    protected void onDraw(Canvas c) {
      Size.on(c);
      if (!top) c.translate(-LEFT, 0);
      Island.this.draw(c);
      drawn = true;
    }

    /**
     * Touches go straight through the small one. It must not say so with the usual flag: Android then makes it
     * see-through.
     */
    @Override
    protected void onAttachedToWindow() {
      super.onAttachedToWindow();
      AttachedSurfaceControl s = getRootSurfaceControl();
      if (!top && s != null) s.setTouchableRegion(new Region());
      if (top) reach();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
      if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
        if (big && kind != NOTE) shut.run();
        else if (kind == NOTE && note != null && note.more) over(false);
        return true;
      }
      if (pulls && e.getActionMasked() != MotionEvent.ACTION_DOWN) {
        g.control.touch(e);
        if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
          pulls = false;
          run();
        }
        return true;
      }
      if (kind == NOTE) read(e);
      else open(e);
      return true;
    }
  }

  private void pane(boolean above) {
    Pane have = above ? high : low;
    if (have != null) {
      if (above) {
        feel();
        remove(low);
      } else remove(high);
      return;
    }
    boolean below = Settings.canDrawOverlays(g);
    Pane p = new Pane(above);
    WindowManager.LayoutParams l =
        Gestures.params(above ? Scene.W : Scene.W - 2 * LEFT, above ? room() : LOW, Gravity.TOP | Gravity.LEFT);
    l.setTitle("GlassIsland");
    l.x = above ? aside() : Size.px(LEFT);
    if (above) l.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
    if (!above && below) l.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
    if (above) {
      l.flags |= WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
      if (big) l.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
    }
    p.setTag(l);
    try {
      wm(p).addView(p, l);
    } catch (RuntimeException e) {
      Log.w("HilariOS", "no island", e);
      return;
    }
    if (above) high = p;
    else low = p;
    // The old window goes once the new one is on screen, so there is no gap.
    Pane old = above ? low : high;
    if (old != null)
      p.getViewTreeObserver().registerFrameCommitCallback(() -> g.ui.postDelayed(() -> {
        if ((above ? high : low) == p && (above == big || !above && !big) && (above ? low : high) == old) remove(old);
      }, 30));
  }

  private WindowManager wm(Pane p) {
    WindowManager.LayoutParams l = (WindowManager.LayoutParams) p.getTag();
    return (l.type == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY ? Gestures.real(g) : g)
        .getSystemService(WindowManager.class);
  }

  /** Where the small pill is, for whatever grows out of it. false = there is none. */
  boolean where(RectF r) {
    if (low == null && high == null || kind == NONE) return false;
    r.set(cx.x - w.x / 2, TOP, cx.x + w.x / 2, TOP + THIN);
    return true;
  }

  /** How tall the window has to be, so that it does not have to grow while the pill does. */
  private int room() { return TOP + Math.max(430, kind == NOTE && note != null ? note.tall : 0) + 40; }

  private void feel() {
    WindowManager.LayoutParams l = (WindowManager.LayoutParams) high.getTag();
    int f = big ? l.flags & ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                : l.flags | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
        x = aside(), r = Math.max(l.height, Size.px(room()));
    if (f != l.flags || x != l.x || r != l.height) {
      l.flags = f;
      l.x = x;
      l.height = r;
      wm(high).updateViewLayout(high, l);
    }
    reach();
  }

  /** A phone on its side: the message comes from the middle of the upper edge. */
  private int aside() {
    return wide()
        ? (g.getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds().width() - Size.px(Scene.W)) / 2
        : 0;
  }

  /** A message lets touches next to it through to the app. */
  private void reach() {
    AttachedSurfaceControl s = high == null ? null : high.getRootSurfaceControl();
    if (s != null)
      s.setTouchableRegion(
          kind == NOTE && note != null ? Size.region(MID - BIG / 2, 0, MID + BIG / 2, TOP + note.height + 12) : null);
  }

  private void remove(Pane p) {
    if (p == null) return;
    if (p == low) {
      low = null;
      if (reel != null) {
        reel.release();
        reel = null;
      }
      rolling = false;
    }
    if (p == high) high = null;
    try {
      wm(p).removeViewImmediate(p);
    } catch (RuntimeException e) {
    }
  }

  private void clear() {
    if (low != null || high != null) Log.i("HilariOS", "island gone");
    remove(low);
    remove(high);
    old = null;
    here.set(0);
    split.set(0);
    kind = was = NONE;
    Choreographer.getInstance().removeFrameCallback(this);
    running = false;
    g.isle(new Rect[0]);
  }

  /** The sheet for moving apps has just been put on screen again and would cover the pill. */
  void raise() {
    if (low != null) {
      remove(low);
      check();
    }
  }

  // ---- touch -------------------------------------------------------------------------------------------------------
  private float x0, y0;
  private boolean circle, done;
  private int key = -1, downKind;
  private PendingIntent aimed;
  private final Runnable hold = this::hold;

  private void hold() {
    done = true;
    g.stage.cool();
    g.tap(Buzz.GRIP);
    if (circle) {
      first = side;
      was = kind;
      kind = side;
      swap.set(0);
      swap.to = 1;
    }
    grow(true);
  }

  private void grow(boolean b) {
    if (b && here.to == 0) return;
    big = b;
    press.to = 0;
    g.ui.removeCallbacks(shut);
    if (b) g.ui.postDelayed(shut, 10000);
    check();
  }

  /** A touch on the small pill: tap opens the app, hold opens the pill, down pulls the shade, sideways puts it away. */
  void touch(MotionEvent e) {
    float x = Size.x(e), y = Size.y(e);
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        x0 = x;
        y0 = y;
        done = false;
        circle = split.to > 0 && x > cx.to + w.to / 2 + 6;
        press.to = 1;
        run();
        warm(circle ? side : kind);
        g.ui.postDelayed(hold, 330);
        break;
      case MotionEvent.ACTION_MOVE:
        if (done) break;
        if (y - y0 > (x0 < 540 ? 44 : 20) && y - y0 > Math.abs(x - x0)) {
          let();
          g.stage.cool();
          if (x0 < 540) g.act(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS);
          else g.adopt(x0, y0, e);
        } else if (Math.abs(x - x0) > 70) {
          let();
          away(circle ? side : kind);
        }
        break;
      case MotionEvent.ACTION_UP:
        if (!done && x0 >= 540 && y - y0 > 60) {
          let();
          g.stage.cool();
          g.adopt(x0, y0, e);
        } /* so quick that nothing came in between */ else if (!done) {
          let();
          go(circle ? side : kind);
        } else let();
        break;
      case MotionEvent.ACTION_CANCEL:
        let();
        g.stage.cool();
    }
  }

  private void let() {
    done = true;
    g.ui.removeCallbacks(hold);
    press.to = 0;
    run();
  }

  /** Not wanted any more. The next song or timer shows again. */
  private void away(int k) {
    g.stage.cool();
    if (k == SONG && song != null) song.off = true;
    if (k == TIMER && timer != null) timer.off = true;
    g.tap(Buzz.TAP);
    big = false;
    check();
  }

  private Scene.Item app(int k) {
    String p = k == SONG && song != null ? song.pkg
        : k == TIMER && timer != null    ? timer.pkg
        : k == NOTE && note != null      ? note.pkg
                                         : null;
    synchronized (Scene.class) { return p == null ? null : Scene.any(p); }
  }

  /** A finger is down: whatever it will be, an app that opens has its drawing surface ready. */
  private void warm(int k) {
    Scene.Item i = app(k);
    if (i != null && i.cn != null) g.stage.warm(Home.front ? i : null);
  }

  /** The app grows out of the pill. */
  private void go(int k) {
    Scene.Item i = app(k);
    if (i == null || i.cn == null || !g.stage.idle()) {
      g.stage.cool();
      big = false;
      check();
      return;
    }
    RectF r = new RectF();
    pill(r);
    if (circle && !big) r.set(730 - 38, TOP, 730 + 38, TOP + THIN);
    g.stage.openFrom(i, r, null);
    big = false;
    clear();
  }

  /**
   * A touch on a message: a tap opens the app, up puts it away, down or holding shows all of it, down once more pulls
   * the shade. The pill gives way to the finger.
   */
  private void read(MotionEvent e) {
    float x = Size.in(e.getX()) - (MID - BIG / 2f), y = Size.in(e.getY()), d = Size.y(e) - y0;
    Note n = note;
    if (n == null) return;
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        x0 = Size.x(e);
        y0 = Size.y(e);
        done = false;
        key = n.hit(x, y - TOP);
        g.ui.removeCallbacks(over);
        if (key < 0) {
          g.ui.postDelayed(pull, 330);
          if (lands(n)) warm(NOTE);
        }
        redraw();
        return;
      case MotionEvent.ACTION_MOVE:
        if (done) return;
        if (Math.hypot(Size.x(e) - x0, d) > 24) {
          g.ui.removeCallbacks(pull);
          if (key >= 0) {
            key = -1;
            redraw();
          }
        }
        if (d > 60 && pull()) return;
        h.to = d < 0 ? Math.max(THIN, n.height + d) : n.height + 40 * d / (d + 90);
        run();
        if (d > 90) {
          done = true;
          g.stage.cool();
          g.act(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS);
          over(false);
        }
        return;
      case MotionEvent.ACTION_UP:
        g.ui.removeCallbacks(pull);
        if (done) {
          lifted();
          return;
        }
        done = true;
        int k = key;
        key = -1;
        if (d < -40) {
          g.stage.cool();
          over(false);
        } else if (k >= 0) {
          g.tap(Buzz.TAP);
          g.send(n.acts[k]);
          over(false);
        } else if (Math.hypot(Size.x(e) - x0, d) < 30 && n.open != null) follow(n);
        else {
          g.stage.cool();
          h.to = n.height;
          stay();
          redraw();
          run();
        }
        return;
      case MotionEvent.ACTION_POINTER_DOWN:
      case MotionEvent.ACTION_CANCEL:
        g.ui.removeCallbacks(pull);
        if (done) {
          lifted();
          return;
        }
        done = true;
        key = -1;
        g.stage.cool();
        h.to = n.height;
        stay();
        redraw();
        run();
    }
  }

  /** The finger has gone, but the message changed under it: it still has to leave by itself some time. */
  private void lifted() {
    if (note != null && !g.ui.hasCallbacks(over)) stay();
  }

  /** Whether the app can grow out of the message: it is not there already, and the phone stands upright. */
  private boolean lands(Note n) {
    Scene.Item i = app(NOTE);
    return i != null && i.cn != null && !wide() && n.open != null && n.open.isActivity() && g.stage.idle()
        && !n.pkg.equals(g.inFront());
  }

  private void follow(Note n) {
    if (n.done) Notices.done(n.key);
    if (!lands(n)) {
      g.stage.cool();
      g.send(n.open);
      over(false);
      return;
    }
    Scene.Item i = app(NOTE);
    RectF r = new RectF();
    pill(r);
    g.stage.openFrom(i, r, n.open);
    over(true);
  }

  /** A touch on the opened pill. Next to it, in the corner, it may become a pull at the control centre. */
  private boolean pulls;

  private void open(MotionEvent e) {
    pulls = false;
    float x = Size.in(e.getX()), y = Size.in(e.getY());
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        x0 = x;
        y0 = y;
        done = false;
        circle = false;
        key = -1;
        aimed = null;
        downKind = kind;
        if (y > TOP + h.to || Math.abs(x - MID) > BIG / 2f) {
          done = true;
          shut.run();
          if (y < LOW && x > MID) {
            pulls = true;
            g.control.touch(e);
          }
          return;
        }
        int n = kind == SONG ? 3 : timer == null ? 0 : Math.min(2, timer.acts.length);
        for (int j = 0; j < n; j++)
          if (Math.hypot(x - keyX(j), y - keyY()) < 84) {
            key = j;
            if (kind == TIMER) aimed = timer.acts[j];
          }
        if (key < 0) warm(kind);
        g.ui.removeCallbacks(shut);
        g.ui.postDelayed(shut, 10000);
        redraw();
        return;
      case MotionEvent.ACTION_MOVE:
        if (!done && y - y0 < -44) {
          done = true;
          key = -1;
          shut.run();
        } else if (!done && x0 > MID && y0 < LOW && y - y0 > 30 && y - y0 > Math.abs(x - x0)) {
          done = pulls = true;
          key = -1;
          g.stage.cool();
          shut.run();
          g.control.adopt(x0, y0, e);
        }
        return;
      case MotionEvent.ACTION_POINTER_DOWN:
      case MotionEvent.ACTION_CANCEL:
        done = true;
        key = -1;
        redraw();
        return;
      case MotionEvent.ACTION_UP:
        int k = key;
        key = -1;
        redraw();
        PendingIntent act = aimed;
        if (done || kind != downKind) return; /* it changed under the finger */
        if (k >= 0) {
          g.tap(Buzz.TAP);
          Song s = song;
          if (kind == SONG && s != null)
            g.later(() -> {
              if (k == 0) s.keys.skipToPrevious();
              else if (k == 2) s.keys.skipToNext();
              else if (s.playing) s.keys.pause();
              else s.keys.play();
            });
          else if (act != null)
            g.later(() -> {
              try {
                act.send();
              } catch (PendingIntent.CanceledException x1) {
              }
            });
        } else if (kind == SONG && song != null && song.length > 0 && Math.abs(y - (TOP + 264)) < 40
            && Math.abs(x - MID) < 358) {
          Song s = song;
          long at = (long) (Scene.cl((x - (MID - 348)) / 696) * s.length);
          g.later(() -> s.keys.seekTo(at));
        } else if (Math.hypot(x - x0, y - y0) < 40) go(kind);
    }
  }

  private float keyX(int n) { return kind == SONG ? MID + (n - 1) * 210 : 28 + 50 + 62 + n * 148; }

  private float keyY() { return TOP + (kind == SONG ? 354 : 115); }

  // ---- motion
  // --------------------------------------------------------------------------------------------------------
  private void run() {
    if (!running) {
      running = true;
      last = 0;
      Choreographer.getInstance().postFrameCallback(this);
    }
  }

  private void redraw() {
    unroll();
    paint();
  }

  private void paint() {
    float home = Home.front ? 1 : 0;
    if (SHADE != null && dusk.to != home) {
      if (here.x < .02f) dusk.set(home);
      dusk.to = home;
      run();
    }
    // Opening: from the first picture of the large window on, the small one behind it stands still. That picture can
    // come late, and a small one that has grown further meanwhile would look out at both sides.
    if (low != null && !(big && high != null && high.drawn)) low.invalidate();
    if (high != null) high.invalidate();
  }

  @Override
  public void doFrame(long t) {
    running = false;
    float dt = last == 0 ? 1 / 120f : Math.min(.034f, (t - last) / 1e9f);
    last = t;
    boolean moving = false;
    for (Spring s : springs) {
      if (s == here && here.to == 0 && w.x > 240 && high != null) {
        moving = true;
        continue;
      } /* first back into the camera, then gone */
      s.step(dt);
      moving |= !s.rest(s == w || s == h || s == cx ? .3f : .004f);
    }
    if (here.to == 0 && here.x <= .02f && !pulls) {
      clear();
      return;
    }
    redraw();
    g.control.follow();
    if (moving || running) {
      if (!running) Choreographer.getInstance().postFrameCallback(this);
      running = true;
      return;
    }
    if (note == null) old = null;
    if (high != null && !big && !pulls) pane(false); /* the finger in the corner came through this window */
    g.ui.removeCallbacks(tick);
    tick();
  }

  /**
   * What goes on by itself while nothing else moves: the bars of the music and the seconds. Both rest while an app is
   * flying.
   */
  private void tick() {
    g.ui.removeCallbacks(tick);
    if (here.to == 0 || low == null && high == null) return;
    boolean quiet = !g.stage.idle(), bars = kind == SONG && song != null && song.playing,
            secs = shows(TIMER) && timer != null && timer.left == 0;
    if (!quiet && !running) {
      boolean film = bars && !big && high == null && roll();
      if (bars && !film || secs && left() != shown) {
        shown = secs ? left() : 0;
        paint();
      }
    }
    long wait = bars ? 1000 / FPS : Long.MAX_VALUE;
    if (secs) wait = Math.min(wait, Math.floorMod(timer.rest(), 1000L) + 8);
    if (wait != Long.MAX_VALUE) g.ui.postDelayed(tick, quiet ? 200 : wait);
  }

  private long shown;

  /**
   * The dancing bars of the small pill are a short film, made once for each colour. Showing the next picture is one
   * message to Android's screen composer; drawing them would wake three threads every time, for as long as the music
   * plays.
   */
  private static final int FPS = 12, LOOP = 24, FW = 52, FH = 44;
  private HardwareBuffer[] film;
  private int filmTint, step;
  private SurfaceControl reel;
  private boolean rolling, making;

  private boolean roll() {
    if (film == null || filmTint != song.tint) {
      if (!making) {
        making = true;
        int c = song.tint;
        g.later(() -> {
          HardwareBuffer[] f = make(c);
          g.ui.post(() -> {
            making = false;
            film = f;
            filmTint = c;
          });
        });
      }
      return false;
    }
    AttachedSurfaceControl root = low.getRootSurfaceControl();
    if (root == null) return false;
    SurfaceControl.Transaction t;
    if (reel == null) {
      reel = new SurfaceControl.Builder()
                 .setName("GlassBars")
                 .setBufferSize(FW, FH)
                 .setFormat(PixelFormat.RGBA_8888)
                 .build();
      t = root.buildReparentTransaction(reel);
      if (t == null) {
        reel.release();
        reel = null;
        return false;
      }
      t.setLayer(reel, 1);
    } else t = new SurfaceControl.Transaction();
    t.setBuffer(reel, film[step = (int) (SystemClock.uptimeMillis() * FPS / 1000 % LOOP)]);
    if (rolling) {
      t.apply();
      return true;
    }
    rolling = true;
    t.setPosition(reel, (cx.x + w.x / 2 - 44 - FW / 2f - LEFT) * Size.K, (TOP + (THIN - FH) / 2f) * Size.K)
        .setScale(reel, Size.K, Size.K)
        .setVisibility(reel, true);
    if (!root.applyTransactionOnDraw(t)) t.apply();
    low.invalidate();
    return true;
  }

  private void unroll() {
    if (!rolling) return;
    rolling = false;
    SurfaceControl.Transaction t = new SurfaceControl.Transaction().setVisibility(reel, false);
    AttachedSurfaceControl root = low == null ? null : low.getRootSurfaceControl();
    if (root == null || !root.applyTransactionOnDraw(t)) t.apply();
  }

  private static HardwareBuffer[] make(int tint) {
    HardwareBuffer[] f = new HardwareBuffer[LOOP];
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    p.setColor(tint);
    for (int i = 0; i < LOOP; i++) {
      Bitmap b = Bitmap.createBitmap(FW, FH, Bitmap.Config.ARGB_8888);
      bars(new Canvas(b), p, FW / 2f, FH / 2f, 1, i / (float) LOOP);
      f[i] = b.copy(Bitmap.Config.HARDWARE, false).getHardwareBuffer();
    }
    return f;
  }

  private boolean shows(int k) { return kind == k || split.to > 0 && side == k; }

  // ---- drawing
  // --------------------------------------------------------------------------------------------------------
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
  private final RectF r = new RectF(), q = new RectF();
  private final Path path = new Path();
  {
    tp.setFontFeatureSettings("tnum");
  }

  private void pill(RectF o) {
    float s = 1 + .035f * press.x * (big ? 0 : 1), a = w.x * s / 2, b = h.x * s;
    o.set(cx.x - a, TOP + (h.x - b) / 2, cx.x + a, TOP + (h.x + b) / 2);
  }

  private void draw(Canvas c) {
    float a = Scene.cl(here.x);
    if (a < .01f) return;
    pill(r);
    float rad = Math.min(r.height() / 2, 112);
    if (split.x > .02f) {
      float x = Scene.mix(cx.x + w.x / 2 - 38, 730, split.x);
      q.set(x - 38, TOP, x + 38, TOP + THIN);
      round(c, q, 38, a);
      face(c, side, q, a * Scene.cl(split.x * 2 - 1));
    }
    round(c, r, rad, a);
    float m = Scene.cl(swap.x), grown = Scene.cl((w.x - SMALL) / (BIG - SMALL)), in = Scene.cl((w.x - 200) / 140) * a;
    c.save();
    path.rewind();
    path.addRoundRect(r, rad, rad, Path.Direction.CW);
    c.clipPath(path);
    if (m < .5f && was != NONE) face(c, was == NOTE && kind == NOTE ? -NOTE : was, r, grown, in * (1 - 2 * m));
    else face(c, kind, r, grown, in * (was == NONE ? 1 : 2 * m - 1));
    c.restore();
  }

  /**
   * Small, it ends in half circles like the camera. Opened up, it gets the soft corners of an iPhone. Plain arcs would
   * also leave bits of the clock and the battery in sight.
   */
  private void round(Canvas c, RectF o, float rad, float a) {
    float n = 2 + .5f * Scene.cl((o.height() / 2 - 60) / 40);
    boolean soft = n > 2.01f;
    p.setShader(null);
    p.setStyle(Paint.Style.FILL);
    p.setColor(0xFF000000);
    p.setAlpha(Math.round(255 * a));
    if (soft) {
      if (SHADE != null) {
        SHADE.setAlpha(Math.round(Scene.mix(90, 255, Scene.cl(dusk.x)) * a * Scene.cl((n - 2) * 2)));
        c.drawRoundRect(o.left - 8, o.top - Scene.mix(6, 30, dusk.x), o.right + 8, o.bottom, 40, 40, SHADE);
        p.setAlpha(Math.round(255 * a));
      }
      Scene.soften(edge, o, rad, n);
      c.drawPath(edge, p);
    } else c.drawRoundRect(o, rad, rad, p);
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(2);
    p.setColor(0xFFFFFFFF);
    p.setAlpha(Math.round(26 * a));
    in.set(o.left + 1, o.top + 1, o.right - 1, o.bottom - 1);
    if (soft) {
      Scene.soften(edge, in, rad - 1, n);
      c.drawPath(edge, p);
    } else c.drawRoundRect(in, rad - 1, rad - 1, p);
    p.setStyle(Paint.Style.FILL);
  }

  /**
   * Plain Android puts the clock and the battery further out than HyperOS: a bit of each would look out at the upper
   * corners. There the opened island throws a shadow, dark around those corners and gone further down. Over an app only
   * a light one: on white the dark one is a smudge, and worse than what it hides.
   */
  private static final Paint SHADE = Setup.xiaomi() ? null : new Paint(Paint.ANTI_ALIAS_FLAG);
  static {
    if (SHADE != null) {
      SHADE.setMaskFilter(new BlurMaskFilter(24, BlurMaskFilter.Blur.NORMAL));
      SHADE.setShader(new LinearGradient(0, TOP + 40, 0, TOP + 150, 0xFF000000, 0x30000000, Shader.TileMode.CLAMP));
    }
  }

  private final Path edge = new Path();
  private final RectF in = new RectF();

  private void face(Canvas c, int k, RectF o, float g, float a) {
    if (a < .01f && Math.abs(k) != NOTE) return;
    if (k == SONG && song != null) song(c, o, g, a);
    else if (k == TIMER && timer != null) timer(c, o, g, a);
    else if (k == NOTE || k == -NOTE) {
      Note n = k == NOTE && note != null ? note : old;
      if (n != null) words(c, n, o, a * Scene.cl(g * 2.5f - 1.5f));
    }
  }

  /** Inside the little circle. */
  private void face(Canvas c, int k, RectF o, float a) {
    if (a < .01f) return;
    if (k == TIMER && timer != null) ring(c, o.centerX(), o.centerY(), a, true);
    else if (k == SONG && song != null) cover(c, o.centerX() - 24, o.centerY() - 24, 48, 24, a);
  }

  private void text(Canvas c, String t, float size, int col, float a, Typeface f, Paint.Align at, float x, float y) {
    tp.setTypeface(f);
    tp.setTextSize(size);
    tp.setTextAlign(at);
    tp.setColor(col);
    tp.setAlpha(Math.round(Color.alpha(col) * a));
    c.drawText(t, x, y, tp);
  }

  private final Matrix mx = new Matrix();
  private Bitmap artOf;
  private BitmapShader art;

  private void cover(Canvas c, float x, float y, float s, float rad, float a) {
    Bitmap b = song.art;
    if (b == null) {
      p.setColor(0xFF3A3A3C);
      p.setAlpha(Math.round(255 * a));
      c.drawRoundRect(x, y, x + s, y + s, rad, rad, p);
      text(c, "\u266A", s * .6f, 0xFFFFFFFF, a, Scene.med, Paint.Align.CENTER, x + s / 2, y + s * .7f);
      return;
    }
    if (artOf != b) {
      artOf = b;
      art = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    }
    mx.setScale(s / b.getWidth(), s / b.getHeight());
    mx.postTranslate(x, y);
    art.setLocalMatrix(mx);
    p.setShader(art);
    p.setAlpha(Math.round(255 * a));
    c.drawRoundRect(x, y, x + s, y + s, rad, rad, p);
    p.setShader(null);
  }

  /**
   * Five bars that dance while the music plays. They do not listen to it. at = 0..1 through a loop of two seconds, -1
   * = the music has paused.
   */
  private static void bars(Canvas c, Paint p, float x, float y, float s, float at) {
    double t = at * 2 * Math.PI;
    for (int i = 0; i < 5; i++) {
      double v = at < 0 ? .12 : .5 + .28 * Math.sin(t * (2 + i % 3) + i * 2.1) + .22 * Math.sin(t * (5 - i % 3) + i);
      float b = (float) (5 + 30 * Math.max(.05, v) * (i == 0 || i == 4 ? .7 : 1)) * s / 2, z = x + (i - 2) * 9 * s;
      c.drawRoundRect(z - 2.8f * s, y - b, z + 2.8f * s, y + b, 2.8f * s, 2.8f * s, p);
    }
  }

  private void song(Canvas c, RectF o, float g, float a) {
    float s = Scene.mix(58, 150, g);
    cover(c, o.left + Scene.mix(12, 50, g), o.top + Scene.mix((THIN - 58) / 2f, 48, g), s, Scene.mix(13, 30, g), a);
    if (!rolling) {
      p.setColor(song.tint);
      p.setAlpha(Math.round(255 * a));
      bars(c, p, o.right - Scene.mix(44, 98, g), o.top + Scene.mix(THIN / 2f, 122, g), Scene.mix(1, 1.6f, g),
          song.playing ? SystemClock.uptimeMillis() % 2000 / 2000f : -1);
    }
    float b = a * Scene.cl(g * 2.5f - 1.5f);
    if (b < .01f) return;
    c.save();
    c.translate(o.centerX(), o.top);
    float z = o.width() / BIG;
    c.scale(z, z);
    float l = -BIG / 2f + 236;
    tp.setTypeface(Scene.semi);
    tp.setTextSize(45);
    text(c, cut(song.title, 580), 45, 0xFFFFFFFF, b, Scene.semi, Paint.Align.LEFT, l, 110);
    tp.setTypeface(Scene.med);
    tp.setTextSize(42);
    text(c, cut(song.artist, 580), 42, 0x99FFFFFF, b, Scene.med, Paint.Align.LEFT, l, 168);
    if (song.length > 0) {
      long at = Math.max(0,
          Math.min(song.length,
              song.at + (song.playing ? (long) ((SystemClock.elapsedRealtime() - song.when) * song.speed) : 0)));
      p.setColor(0xFFFFFFFF);
      p.setAlpha(Math.round(64 * b));
      c.drawRoundRect(-348, 257, 348, 271, 7, 7, p);
      p.setAlpha(Math.round(200 * b));
      c.save();
      c.clipRect(-348, 250, -348 + 696f * at / song.length, 280);
      c.drawRoundRect(-348, 257, 348, 271, 7, 7, p);
      c.restore();
      text(c, clock(at / 1000), 32, 0x99FFFFFF, b, Scene.med, Paint.Align.LEFT, -BIG / 2f + 50, 275);
      text(c, "\u2212" + clock((song.length - at) / 1000), 32, 0x99FFFFFF, b, Scene.med, Paint.Align.RIGHT,
          BIG / 2f - 50, 275);
    }
    for (int n = 0; n < 3; n++) {
      float k = key == n ? .86f : 1;
      c.save();
      c.translate((n - 1) * 210, 341);
      c.scale(k, k);
      p.setColor(0xFFFFFFFF);
      p.setAlpha(Math.round((key == n ? 150 : 255) * b));
      if (n == 1) {
        if (song.playing) {
          c.drawRoundRect(-25, -32, -8, 32, 6, 6, p);
          c.drawRoundRect(8, -32, 25, 32, 6, 6, p);
        } else play(c, -4, 34, 1);
      } else {
        int d = n == 0 ? -1 : 1;
        play(c, -16 * d, 25, d);
        play(c, 18 * d, 25, d);
      }
      c.restore();
    }
    c.restore();
  }

  private void words(Canvas c, Note n, RectF o, float a) {
    boolean same = note != null && old != null && was == NOTE && kind == NOTE && old.key.equals(note.key);
    if (a < .01f && !same) return;
    c.save();
    c.translate(o.left, o.top);
    float z = o.width() / BIG;
    c.scale(z, z);
    n.draw(c, a, same ? Scene.cl(here.x) : a, n == note ? key : -1, o.height() / z);
    c.restore();
  }

  private void play(Canvas c, float x, float s, int d) {
    path.rewind();
    path.moveTo(x - s * .72f * d, -s);
    path.lineTo(x + s * .86f * d, 0);
    path.lineTo(x - s * .72f * d, s);
    path.close();
    p.setStyle(Paint.Style.FILL_AND_STROKE);
    p.setStrokeWidth(6);
    p.setStrokeJoin(Paint.Join.ROUND);
    c.drawPath(path, p);
    p.setStyle(Paint.Style.FILL);
  }

  private String cut(String t, float room) {
    return TextUtils.ellipsize(t, tp, room, TextUtils.TruncateAt.END).toString();
  }

  private long left() { return Math.max(0, (timer.rest() + 999) / 1000); }

  private static String clock(long s) {
    return s >= 3600 ? s / 3600 + ":" + two(s / 60 % 60) + ":" + two(s % 60) : s / 60 + ":" + two(s % 60);
  }

  private static String two(long n) { return n < 10 ? "0" + n : "" + n; }

  private void ring(Canvas c, float x, float y, float a, boolean hand) {
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(6.5f);
    p.setStrokeCap(Paint.Cap.ROUND);
    p.setColor(ORANGE);
    p.setAlpha(Math.round(80 * a));
    c.drawCircle(x, y, 21, p);
    p.setAlpha(Math.round(255 * a));
    float f = timer.total <= 0 ? 1 : Scene.cl(timer.rest() / (float) timer.total);
    c.drawArc(x - 21, y - 21, x + 21, y + 21, -90, -360 * f, false, p);
    if (hand) {
      double d = Math.toRadians(-90 - 360 * f);
      p.setStrokeWidth(5);
      c.drawLine(x, y, x + 11 * (float) Math.cos(d), y + 11 * (float) Math.sin(d), p);
    }
    p.setStrokeCap(Paint.Cap.BUTT);
    p.setStyle(Paint.Style.FILL);
  }

  private void timer(Canvas c, RectF o, float g, float a) {
    String t = clock(left());
    float s = Scene.mix(40, 108, g), y = o.top + Scene.mix(THIN / 2f, 115, g) + s * .36f,
          x = o.right - Scene.mix(24, 54, g);
    ring(c, o.left + 40, o.top + THIN / 2f, a * Scene.cl(1 - g * 3), false);
    text(c, t, s, ORANGE, a, Scene.med, Paint.Align.RIGHT, x, y);
    float b = a * Scene.cl(g * 2.5f - 1.5f);
    if (b < .01f) return;
    float n = tp.measureText(t);
    text(c, "Timer", 42, ORANGE, b, Scene.med, Paint.Align.RIGHT, x - n - 22, y);
    for (int k = 0; k < Math.min(2, timer.acts.length); k++) {
      boolean stop = k == timer.acts.length - 1;
      float u = o.left + 50 + 62 + k * 148, v = o.top + 115;
      p.setColor(stop ? 0xFF4A4A4D : 0xFF5A3A08);
      p.setAlpha(Math.round((key == k ? 150 : 255) * b));
      c.drawCircle(u, v, 62, p);
      p.setColor(stop ? 0xFFFFFFFF : ORANGE);
      p.setAlpha(Math.round(255 * b));
      if (stop) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(8);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(u - 19, v - 19, u + 19, v + 19, p);
        c.drawLine(u + 19, v - 19, u - 19, v + 19, p);
        p.setStyle(Paint.Style.FILL);
      } else if (timer.left > 0) {
        c.save();
        c.translate(u, v);
        play(c, -3, 25, 1);
        c.restore();
      } else {
        c.drawRoundRect(u - 20, v - 24, u - 6, v + 24, 5, 5, p);
        c.drawRoundRect(u + 6, v - 24, u + 20, v + 24, 5, 5, p);
      }
    }
  }
}

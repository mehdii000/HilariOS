package io.github.mehdii000.hilarios;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.*;
import android.app.role.RoleManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.hardware.camera2.CameraManager;
import android.hardware.display.DisplayManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.os.Build;
import android.os.Process;
import android.provider.Settings;
import android.util.Log;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Swipe up = home, swipe up and hold = recent apps, swipe in from an edge = back. Only active while HilariOS is the
 * default home app and the phone is unlocked.
 */
public final class Gestures extends AccessibilityService {
  static volatile Gestures self;
  /**
   * Our strips swallow every tap, so they must stay out of the way of the apps. Along the bottom: on the home screen,
   * in an app (apps leave 44 free themselves), with the keyboard open. At the sides: EDGE, never next to the keyboard.
   */
  static final int BAR = 94, APP = 60, KEYS = 44, EDGE = 40, SLIM = 30;

  /** what always stays ours of that: where a pull begins, but no button of an app is */
  static final int LIP = 12;
  Stage stage;
  Island island;
  Control control;
  /** how loud it is */
  Sound sound;
  /** the bar beside the keys */
  Volume volume;
  private Ear ear;
  volatile boolean on;
  private WindowManager wm;
  private Touch touch;
  private volatile Gate sill;
  private final Bar bar = new Bar();
  private final Edge left = new Edge(false), right = new Edge(true);
  private volatile String app;
  private Bitmap shot;
  /** The app that picture shows. */
  private String shotOf;
  private long shotAt;
  /** Every swipe has a number, so a picture that arrives late can never end up in the next one. */
  private int swipe;
  private boolean pending;

  /**
   * The motion has its own thread, so it keeps moving while Android is busy starting or resuming screens on the main
   * one. Slow calls into the system go to a third.
   */
  Handler ui;
  private HandlerThread motion;
  final ExecutorService slow = Executors.newSingleThreadExecutor();
  private final BroadcastReceiver screen = new BroadcastReceiver() {
    public void onReceive(Context c, Intent i) {
      if (!Intent.ACTION_USER_PRESENT.equals(i.getAction())) dark = Intent.ACTION_SCREEN_OFF.equals(i.getAction());
      if (Intent.ACTION_SCREEN_OFF.equals(i.getAction()))
        ui.post(() -> {
          awake(false);
          interrupted();
          control.forget();
          control.drop();
          volume.drop();
          stage.drop();
          stage.forget();
          island.detach();
        });
      else {
        if (ear != null) {
          ear.hold();
          if (Intent.ACTION_USER_PRESENT.equals(i.getAction())) ear.feel();
        }
        if (Intent.ACTION_USER_PRESENT.equals(i.getAction())) {
          later(() -> Quiet.check(Gestures.this));
          ui.post(control::unlocked);
        }
      }
      ui.postDelayed(Gestures.this::sync, 60);
    }
  };
  private final BroadcastReceiver removed = new BroadcastReceiver() {
    public void onReceive(Context c, Intent i) {
      if (i.getData() != null && !i.getBooleanExtra(Intent.EXTRA_REPLACING, false)) {
        String p = i.getData().getSchemeSpecificPart();
        if (Intent.ACTION_PACKAGE_RESTARTED.equals(i.getAction())) {
          if (!p.equals(ending) || SystemClock.uptimeMillis() - endingAt > 120000) return;
          ending = null;
          Log.i("HilariOS", "ended by its owner");
        } else afresh.remove(p);
        ui.post(() -> {
          stage.forget(p);
          stage.deck.gone(p);
        });
      }
    }
  };

  /** A window of ours, this large on the sheet. Its place (l.x, l.y) is in real pixels: Size.px. */
  static WindowManager.LayoutParams params(int w, int h, int grav) {
    WindowManager.LayoutParams l = new WindowManager.LayoutParams(Size.px(w), Size.px(h),
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT);
    l.gravity = grav;
    l.setFitInsetsTypes(0);
    l.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
    return l;
  }

  /**
   * Keeps full-screen gestures on. HyperOS shows its three buttons whenever it notices that the home screen is not its
   * own: at a start of the phone, up to a minute after unlocking and several times, and each time a default app changes
   * (PhoneStateMonitorController.onDefaultHomeChanged in its system UI). So we watch the setting and do not guess a
   * moment. To have the buttons: switch this service off.
   */
  private void bar() {
    if (self != this || !proven || Rescue.on || !Setup.xiaomi()) return;
    if (checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") != PackageManager.PERMISSION_GRANTED) return;
    ResolveInfo h = getPackageManager().resolveActivity(
        new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
    if (h == null || h.activityInfo == null || !h.activityInfo.packageName.equals(getPackageName())) return;
    buttons(this, false);
  }

  /**
   * HyperOS drops its own grey card for every message. While the island shows them it is off; it comes back whenever
   * nobody listens here, because with it off HyperOS shows no calls and alarms either. The second and last setting we
   * write.
   */
  static void popups(Context c, boolean on) {
    if (c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") != PackageManager.PERMISSION_GRANTED) return;
    try {
      if (Settings.Global.getInt(c.getContentResolver(), CARDS, 1) == (on ? 1 : 0)) return;
      Settings.Global.putInt(c.getContentResolver(), CARDS, on ? 1 : 0);
      Log.i("HilariOS", on ? "HyperOS shows messages again" : "the island shows messages");
    } catch (RuntimeException e) {
      Log.w("HilariOS", "pop-ups not switched", e);
    }
  }

  /**
   * HyperOS's three buttons. Nobody may be left without a way home: they go only when our swipes are really there, and
   * come back when these are gone.
   */
  static void buttons(Context c, boolean on) {
    if (!Setup.xiaomi()
        || c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") != PackageManager.PERMISSION_GRANTED)
      return;
    try {
      if (Settings.Global.getInt(c.getContentResolver(), BUTTONS, 0) == (on ? 0 : 1)) return;
      Settings.Global.putInt(c.getContentResolver(), BUTTONS, on ? 0 : 1);
      Log.i("HilariOS", on ? "the three buttons are back" : "gestures switched on again");
    } catch (RuntimeException e) {
      Log.w("HilariOS", "buttons not switched", e);
    }
  }

  /** Our strips have been on the screen since this app started, and they did not fail several times in a row since. */
  private static volatile boolean proven;

  /** How often in a row they could not be put up. Motion thread. Once is normal: Android restarts this service. */
  private int refused;

  /** Something is badly wrong (Rescue): no strips, no island, nothing that could be in the way. */
  void rest() {
    ui.post(() -> {
      syncs++;
      gate(false);
      turn(false);
      later(this::giveBack);
    });
  }

  /** On the slow thread, behind whatever was still on its way there: nothing of the phone stays switched off. */
  private void giveBack() {
    popups(this, true);
    buttons(this, true);
  }

  /** Another home screen is in use, and it has got the buttons and the pop-ups back. Slow thread. */
  private boolean given;

  private static final String CARDS = "heads_up_notifications_enabled";
  private static Context real;

  /**
   * The app's own context, tied to the real screen. During a call a page of ours is on a second, simulated one (see
   * Ear), and Android then counts the whole app as being there, even after that screen is gone: no window could be
   * added any more, and all gestures were dead after the next unlock.
   */
  static Context real(Context c) {
    Context r = real;
    if (r == null) {
      Context a = c.getApplicationContext();
      real = r = a.createDisplayContext(a.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY));
    }
    return r;
  }

  @SuppressWarnings("deprecation")
  private static int screenOf(Context c) {
    return c.getSystemService(WindowManager.class).getDefaultDisplay().getDisplayId();
  }

  private static final String BUTTONS = "force_fsg_nav_bar";
  private ContentObserver buttons;

  @Override
  public void onConfigurationChanged(Configuration c) {
    super.onConfigurationChanged(c);
    Style.phone(this, c);
  }

  @Override
  protected void onServiceConnected() {
    Rescue.guard(this);
    if (Rescue.bad(this)) return;
    Library.context(this);
    Buzz.init(this);
    Handler m = new Handler(getMainLooper());
    Runnable again = this::bar;
    if (buttons != null) getContentResolver().unregisterContentObserver(buttons);
    buttons = new ContentObserver(m) {
      @Override
      public void onChange(boolean self) {
        m.removeCallbacks(again);
        m.postDelayed(again, 400);
      }
    };
    getContentResolver().registerContentObserver(Settings.Global.getUriFor(BUTTONS), false, buttons);
    m.post(again);
    for (Map.Entry<String, ?> l : getSharedPreferences("locked", 0).getAll().entrySet())
      if (l.getValue() instanceof Long) locked.put(l.getKey(), (Long) l.getValue());
    wm = getSystemService(WindowManager.class);
    motion = new HandlerThread("motion", Process.THREAD_PRIORITY_DISPLAY);
    motion.start();
    ui = new Handler(motion.getLooper());
    sound = new Sound(this);
    volume = new Volume(this);
    control = new Control(this);
    Quiet.listen(this);
    later(() -> Quiet.check(this));
    stage = new Stage(this);
    island = new Island(this);
    self = this;
    if (ear != null) ear.close();
    ear = new Ear(this);
    IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
    f.addAction(Intent.ACTION_USER_PRESENT);
    f.addAction(Intent.ACTION_SCREEN_ON);
    registerReceiver(screen, f);
    dark = !getSystemService(PowerManager.class).isInteractive();
    if (!Scene.ready)
      new Thread(() -> {
        try {
          Scene.load(real(this));
          later(this::cards);
        } catch (Exception e) {
          Log.e("HilariOS", "load", e);
        }
      }).start();
    else later(this::cards);
    IntentFilter r = new IntentFilter(Intent.ACTION_PACKAGE_REMOVED);
    r.addAction(Intent.ACTION_PACKAGE_RESTARTED);
    r.addDataScheme("package");
    registerReceiver(removed, r);
    sync();
    keys(true);
  }

  @Override
  public boolean onUnbind(Intent i) {
    if (self == this) self = null;
    popups(this, true);
    buttons(this, true);
    if (ear != null) {
      ear.close();
      Ear.tidy(this);
      ear = null;
    }
    if (ui == null) return super.onUnbind(i); // Android can take it back before it was ever connected
    if (buttons != null) {
      getContentResolver().unregisterContentObserver(buttons);
      buttons = null;
    }
    try {
      unregisterReceiver(screen);
      unregisterReceiver(removed);
      Quiet.deaf(this);
    } catch (Exception e) {
    }
    keys(false);
    ui.post(() -> {
      volume.drop();
      gate(false);
      turn(false);
      later(this::giveBack);
      slow.shutdown();
      motion.quitSafely();
    }); /* in this order: closing the control centre still has something to do on the slow one */
    return super.onUnbind(i);
  }

  private void cards() {
    stage.deck.load();
    Library.work.schedule(Control::warm, 4, TimeUnit.SECONDS);
    ui.post(() -> {
      if (on) island.check();
    });
  }

  @Override
  public void onInterrupt() {}

  /**
   * For the volume bar Android hands every key to us first. Only the two volume keys mean anything here; all others go
   * on at once, untouched, and nothing about any of them is kept or written down.
   */
  private final Set<Integer> pressed = new HashSet<>();
  /** the screen is off: then the keys do what they always did, without anything to see */
  private boolean dark;
  private volatile boolean house;
  private final Set<String> cameras = new HashSet<>();
  /** a camera is open */
  volatile boolean shooting;
  private CameraManager.AvailabilityCallback lens;

  private void keys(boolean want) {
    try {
      AccessibilityServiceInfo i = getServiceInfo();
      int f = AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
      if (i != null && (i.flags & f) != 0 != want) {
        i.flags ^= f;
        setServiceInfo(i);
      }
      CameraManager m = getSystemService(CameraManager.class);
      if (want == (lens != null)) return;
      if (!want) {
        m.unregisterAvailabilityCallback(lens);
        lens = null;
        cameras.clear();
        shooting = false;
        return;
      }
      lens = new CameraManager.AvailabilityCallback() {
        public void onCameraUnavailable(String id) {
          cameras.add(id);
          shooting = true;
        }
        public void onCameraAvailable(String id) {
          cameras.remove(id);
          shooting = !cameras.isEmpty();
        }
      };
      m.registerAvailabilityCallback(
          lens, new Handler(getMainLooper())); // it only says whether a camera is in use, not by whom
    } catch (RuntimeException e) {
      Log.w("HilariOS", "volume keys", e);
    }
  }

  /**
   * Main thread. A key that was ours when it went down stays ours until it comes up, whatever happens meanwhile, and
   * the other way round. Each keyboard counts for itself.
   */
  @Override
  protected boolean onKeyEvent(KeyEvent e) {
    int k = e.getKeyCode(), dir = k == KeyEvent.KEYCODE_VOLUME_UP ? 1 : k == KeyEvent.KEYCODE_VOLUME_DOWN ? -1 : 0;
    if (dir == 0) return false;
    Integer key = e.getDeviceId() * 2 + (dir > 0 ? 1 : 0);
    if (e.getAction() == KeyEvent.ACTION_DOWN) {
      if (e.getRepeatCount() > 0) return pressed.contains(key);
      if (self != this || !house || dark || !sound.mine(shooting)) {
        pressed.remove(key);
        return false;
      }
      pressed.add(key);
      ui.post(() -> volume.down(dir));
      return true;
    }
    boolean was = pressed.remove(key);
    if (was && pressed.stream().noneMatch(p -> (p & 1) == (key & 1) && InputDevice.getDevice(p >> 1) != null))
      ui.post(() -> volume.up(dir));
    return was; // the same key of another keyboard may still be held
  }

  /**
   * Shows or hides the touch strips to match what is on screen. Only the newest answer counts: the phone can be locked
   * and opened again while Android is still being asked.
   */
  private int syncs;
  /** The lock screen is there. Whatever opens something has to wait until the phone is unlocked. */
  volatile boolean shut;

  void sync() {
    if (self != this || Rescue.on) return;
    ui.post(() -> {
      int n = ++syncs;
      later(() -> {
        boolean ours = getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_HOME),
                key = getSystemService(KeyguardManager.class).isKeyguardLocked(),
                away = key || !getSystemService(PowerManager.class).isInteractive();
        house = ours;
        if (self == this && !Rescue.on && (ours || !given)) popups(this, !(ours && Notices.listening()));
        // Another home screen has been chosen: once more what is the phone's, and from now on both are its own
        if (!ours && !given) buttons(this, true);
        given = !ours;
        ui.post(() -> {
          if (self != this || n != syncs || Rescue.on) return;
          if (key && !shut) control.drop();
          shut = key;
          turn(ours && !away);
          gate(ours && away);
          if (on) try {
              island.back();
              stage.recheck();
              edges();
            } catch (RuntimeException e) {
              turn(false);
              ui.postDelayed(this::sync, 700);
            }
        });
      });
    });
  }

  /** The back strips are off on the home screen. They change only when nothing moves. */
  void edges() {
    if (on && stage.idle()) {
      touch.area(strips());
      island.check();
    }
  }

  /** The app in front, null on the home screen. */
  String inFront() { return Home.front ? null : app; }

  /** Where the island takes touches. */
  void isle(Rect[] r) {
    if (touch != null) touch.isle(r);
  }

  /**
   * Which side strips for the back gesture are on: 0 none, 1 both, 2 only the left one, because the letters of the app
   * list are at the right.
   */
  private static int strips() { return !Home.front ? 1 : Library.listing ? 2 : Home.modal ? 1 : 0; }

  void sides(boolean s) {
    if (touch != null) touch.area(s ? 1 : 0);
  }

  /** The finger pulls at the right half of the pill: from here on it pulls the control centre. */
  void adopt(float x, float y, MotionEvent e) {
    if (touch == null) return;
    control.adopt(x, y, e);
    touch.to = control::touch;
  }

  /**
   * That was a tap and no pull. While icons are being arranged there is a button up there. In a film or a game there
   * may be one too: the next tap goes to the app. Anywhere else it stays ours: handing it on made HyperOS's own panel
   * open every now and then.
   */
  private static boolean arranging() { return Home.front && (Edit.on || Gallery.up()); }

  void through(float x, float y) {
    if (arranging()) {
      Home h = Home.self;
      if (h != null) h.runOnUiThread(() -> h.corner(x, y));
    } else if (touch != null && !touch.top) touch.open(4);
    peek();
  }

  void act(int a) {
    later(() -> {
      if (on) performGlobalAction(a);
    });
  }

  /**
   * Brings up the home screen behind our sheet. That is heavy work for Android, so the card gets to fly first; the
   * sheet hides the difference. Started directly, because the home button route plays Android's own closing motion for
   * longer.
   */
  private final Runnable homeStart = this::homeStart;

  private void homeStart() {
    int n = nav;
    later(() -> {
      if (n != nav) return;
      Log.i("HilariOS", "asking for the home screen");
      try {
        startActivity(new Intent(Intent.ACTION_MAIN)
                          .addCategory(Intent.CATEGORY_HOME)
                          .setClass(this, Home.class)
                          .putExtra("ours", true)
                          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION),
            Ear.here(ActivityOptions.makeCustomAnimation(this, R.anim.none, R.anim.none)).toBundle());
      } catch (Exception e) {
        performGlobalAction(GLOBAL_ACTION_HOME);
      }
    });
  }

  /**
   * Every trip to another screen has a number. When something else comes first (a call, the screen going off), the
   * number changes and a trip that has not started yet is off.
   */
  volatile int nav;

  /** Something else came to the front: forget the swipe and any trip that has not started. Motion thread. */
  void interrupted() {
    forgetSide();
    skipHome();
    quiet();
    lift(0);
  }

  private void goHome() {
    ui.removeCallbacks(homeStart);
    ui.postDelayed(homeStart, 200);
  }

  /** The next app was tapped before the home screen even started: go straight from one app to the other. */
  void skipHome() {
    nav++;
    ui.removeCallbacks(homeStart);
  }

  /** This app is about to be in front, even though Android has not said so yet. */
  void expect(String p) {
    hopedAt = SystemClock.uptimeMillis();
    if (p.equals(app)) {
      if (Home.front) hoped = p;
      return;
    }
    had = app;
    app = p;
    hoped = p;
  }

  /**
   * Expected, but it has not shown itself yet: what is on the screen may still be another app, or the lock before it.
   */
  private volatile String hoped;
  private volatile long hopedAt;

  boolean sure(String p) { return p == null || !p.equals(hoped); }

  /** When an app last showed a new screen of its own. */
  volatile long came;

  /** The app before the one we expect. */
  private volatile String had;

  /** The expected app did not come after all, so the one before it is still there. */
  /**
   * Apps you have locked: nothing sharp of them is kept, the switcher shows them behind glass (Frost). Known from
   * Xiaomi's lock screen appearing before them.
   */
  private final Map<String, Long> locked = new ConcurrentHashMap<>();
  private volatile boolean gate;
  private volatile String counted;

  boolean secret(String p) { return gate || guarded(p); }

  /** One of those. While Xiaomi's lock screen itself is in front (gate), a picture would show that and not the app. */
  boolean guarded(String p) { return p != null && (locked.containsKey(p) || stage.deck.locked(p)); }

  boolean gate() { return gate; }

  private void learned(String p) {
    mark(p);
    gate = false;
  }

  private void mark(String p) {
    locked.put(p, System.currentTimeMillis());
    getSharedPreferences("locked", 0).edit().putLong(p, System.currentTimeMillis()).apply();
    ui.post(() -> stage.secret(p));
  }

  void home() {
    gate = false;
    counted = null;
    if (ear != null) ear.home();
  }

  /**
   * The way into it is over, but it has never announced itself. If it still has not a moment later, somebody else is
   * in front: no picture may pass for its own.
   */
  void missing(String p) {
    ui.postDelayed(() -> {
      if (!p.equals(app) || p.equals(counted) || Home.front) return;
      if (!stage.idle()) {
        missing(p);
        return;
      }
      Log.i("HilariOS", "that app never came");
      unexpect(p);
      stage.forget(p);
      stage.deck.here(null);
    }, 1500);
  }

  private void unexpect(String p) {
    ui.post(() -> {
      if (!p.equals(hoped)) return; /* it came after all */
      hoped = null;
      if (p.equals(app) && had != null) app = had;
    });
  }

  /** The home screen has been asked for but Android has not started it yet. */
  boolean leaving() { return ui.hasCallbacks(homeStart); }

  /** The last trip that really started. */
  volatile int launched = -1;

  /**
   * Apps whose card was thrown away. They cannot be closed from here, but they begin afresh the next time they are
   * opened, as if they had been. Not during a call: its screen may belong to one of them.
   */
  final Set<String> afresh = ConcurrentHashMap.newKeySet();

  int how(String p) {
    boolean anew = afresh.remove(p) && getSystemService(AudioManager.class).getMode() == AudioManager.MODE_NORMAL;
    if (anew) Log.i("HilariOS", "begins afresh");
    return anew ? Intent.FLAG_ACTIVITY_CLEAR_TASK : Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED;
  }

  /** Its page in Settings, where only the owner can stop it. Once they have, its card goes (removed). */
  private volatile String ending;
  private volatile long endingAt;
  private volatile int asked;

  /** null = no longer wanted: a call came, or it took too long. */
  void end(String p) {
    int n = ++asked;
    if (p == null) return;
    later(() -> {
      if (n != asked) return;
      ending = p;
      endingAt = SystemClock.uptimeMillis();
      try {
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", p, null))
                          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                              | Intent.FLAG_ACTIVITY_NO_ANIMATION),
            Ear.here(ActivityOptions.makeCustomAnimation(this, R.anim.none, R.anim.none)).toBundle());
      } catch (RuntimeException e) {
        Log.w("HilariOS", "no page for that app");
        ending = null;
        Buzz.play(Buzz.NO);
      }
    });
  }

  /**
   * The finger went along the home bar to another app. The row keeps its order until somebody touches that app, or
   * stays in it for half a minute. Android only tells that there was a touch, not where.
   */
  void passing() {
    watch(true);
    ui.removeCallbacks(settle);
    ui.postDelayed(settle, 30000);
  }

  private final Runnable settle = this::settle;

  void settle() {
    ui.removeCallbacks(settle);
    watch(false);
    stage.deck.settled();
  }

  private void watch(boolean want) {
    if (touch == null) return;
    WindowManager.LayoutParams l = (WindowManager.LayoutParams) touch.getLayoutParams();
    int f = WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH, n = want ? l.flags | f : l.flags & ~f;
    if (n == l.flags) return;
    l.flags = n;
    wm.updateViewLayout(touch, l);
  }

  /** Opens an app without Android's own motion; the Stage shows ours. */
  void launch(Scene.Item i, int n) { launch(i, n, null); }

  /** via = what a notification wants to open, instead of the front page of the app. */
  void launch(Scene.Item i, int n, PendingIntent via) {
    later(() -> {
      if (n != nav) {
        unexpect(i.cn.getPackageName());
        return;
      }
      launched = n;
      if (via != null) try {
          via.send(this, 0, null, null, null, null,
              sending(ActivityOptions.makeCustomAnimation(this, R.anim.none, R.anim.none)));
          return;
        } catch (PendingIntent.CanceledException e) {
          Log.w("HilariOS", "that notification leads nowhere, opening the app");
        }
      try {
        startActivity(new Intent(Intent.ACTION_MAIN)
                          .addCategory(Intent.CATEGORY_LAUNCHER)
                          .setComponent(i.cn)
                          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | how(i.cn.getPackageName())
                              | Intent.FLAG_ACTIVITY_NO_ANIMATION),
            Ear.here(ActivityOptions.makeCustomAnimation(this, R.anim.none, R.anim.none)).toBundle());
      } catch (Exception e) {
        Log.e("HilariOS", "launch", e);
        unexpect(i.cn.getPackageName());
        ui.post(() -> {
          if (n == nav) stage.drop();
          stage.deck.gone(i.cn.getPackageName());
        });
      }
    });
  }

  private static Bundle sending(ActivityOptions o) {
    if (Build.VERSION.SDK_INT >= 34)
      o.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
    return Ear.here(o).toBundle();
  }

  /** Does what a button or a notification stands for, with Android's own motion if that opens something. */
  void send(PendingIntent p) {
    later(() -> {
      try {
        p.send(this, 0, null, null, null, null, sending(ActivityOptions.makeBasic()));
      } catch (PendingIntent.CanceledException e) {
        Log.w("HilariOS", "nothing behind that button any more");
      }
    });
  }

  /** The screen stays on until somebody ends that, or switches it off by hand ("Stay Awake"). Motion thread. */
  volatile boolean awake;

  void awake(boolean on) {
    awake = on;
    if (touch != null) touch.setKeepScreenOn(on);
  }

  void homeIfNeeded() {
    if (!Home.front) goHome();
  }

  void later(Runnable r) {
    try {
      slow.execute(r);
    } catch (RejectedExecutionException e) {
    }
  } // the service is shutting down

  /** Forgets everything about the swipe in progress. */
  private void quiet() {
    swipe++;
    pending = false;
    shot = null;
    bar.reset();
  }

  private void turn(boolean want) {
    if (!want) {
      forgetSide();
      if (sill == null) control.drop();
    }
    if (want == on) return;
    on = want;
    quiet();
    try {
      if (want) {
        int a = screenOf(getApplicationContext()), b = screenOf(this);
        if (a != 0 || b != 0) Log.i("HilariOS", "Android thinks the app is on screen " + a + ", the service on " + b);
        stage.attach();
        touch = new Touch();
        touch.setKeepScreenOn(awake);
        WindowManager.LayoutParams l = params(1, 1, Gravity.TOP | Gravity.LEFT);
        l.setTitle("GlassTouch");
        wm.addView(touch, l);
        island.attach();
        board(); /* it may be open already */
        peek();
        refused = 0;
        if (!proven) {
          proven = true;
          Home.main.post(this::bar);
        }
      } else {
        island.detach();
        Touch t = touch;
        touch = null;
        if (t != null) wm.removeViewImmediate(t);
        stage.detach();
      }
    } catch (RuntimeException e) { // Android has just taken the permission for our windows back, for example while it
                                   // restarts this service: do without, and look again shortly
      Log.w("HilariOS", want ? "could not add the touch strips" : "touch strips were gone already", e);
      Touch t = touch;
      touch = null;
      on = false;
      island.detach();
      try {
        if (t != null && t.isAttachedToWindow()) wm.removeViewImmediate(t);
      } catch (RuntimeException x) {
      }
      try {
        stage.detach();
      } catch (RuntimeException x) {
      }
      if (want && ++refused == 3) {
        proven = false;
        later(() -> buttons(this, true));
      }
      if (want && self == this) ui.postDelayed(this::sync, 700);
    }
  }

  @Override
  public void onAccessibilityEvent(AccessibilityEvent e) {
    if (self != this) return;
    if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null) return;
    String p = e.getPackageName().toString(), k = String.valueOf(e.getClassName());
    if (p.equals("com.android.deskclock") && SystemClock.uptimeMillis() < control.passing) {
      control.passed(k);
      return;
    }
    if (k.startsWith("android.inputmethodservice")) board();
    peek();
    if (p.equals("com.android.systemui")) {
      if (k.equals("android.widget.FrameLayout")) {
        if (theirs(e)) ui.post(this::theirs);
        else shade = SystemClock.uptimeMillis();
      }
    } else if (SystemClock.uptimeMillis() - askedFor > 900) askedFor = 0;
    if (p.equals("com.miui.home")) sync();
    if (p.equals(getPackageName()) || p.equals("com.android.systemui") || p.equals("com.miui.home")
        || p.contains("inputmethod") || k.startsWith("android.widget.") || k.contains("AdbInstall")
        || k.startsWith("android.inputmethodservice"))
      return;
    if (k.contains("ConfirmAccessControl")) {
      gate = true;
      String w = hoped;
      if (w != null && SystemClock.uptimeMillis() - hopedAt < 5000)
        mark(w); /* that app is locked, whether somebody opens the lock now or not */
      return;
    }
    if (gate && Scene.any(p) != null) learned(p);
    if (ear != null) ear.front(p, k);
    if (!p.equals(counted)) {
      counted = p;
      if (!p.equals("com.miui.securitycenter")) Library.used(p);
    }
    boolean strange = !p.equals(app) && !p.equals(had);
    app = p;
    if (p.equals(hoped)) hoped = null;
    came = e.getEventTime();
    stage.appWindow(p, strange);
    ui.post(() -> {
      control.front(p);
      if (strange) control.passing = 0;
      if (strange || !p.equals(control.under)) control.close();
      if (on) island.check();
    });
  }

  /**
   * HyperOS's own control centre. Its line between messages and switches runs exactly through the middle of the screen
   * (ControlCenterEventHandlerImpl), so our strip covers all of the right half and no pull gets there. Some ways in are
   * left that no strip can cover: a swipe sideways in the shade, a mouse, a shortcut. So whenever it opens without our
   * button having asked for it, it is told to close, and ours comes instead. The broadcast turns it over: it may only
   * be sent while that panel is really there, and once.
   */
  private volatile long askedFor;
  /** From here on: motion thread. */
  private long sent, first, shutAt;
  private int often, vain;
  /** The panel is really there, and not only our button woken up by an update: something else has said so too. */
  private boolean proof;

  /**
   * Our button. It counts until something else is in front, the home screen has the focus again or ours is pulled
   * down; and for 20 seconds at most after that panel last showed itself.
   */
  void xiaomi() {
    askedFor = SystemClock.uptimeMillis();
    if (ONE) {
      if (!Door.open) flip();
      return;
    } /* there Android's own word opens the messages */
    later(() -> {
      askedFor = SystemClock.uptimeMillis();
      performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);
    });
  }

  /**
   * Plain Android takes a swipe from the very top away from whoever has it, after some 60 pixels, and gives it to its
   * own status bar (DisplayPolicy.requestTransientBars). HyperOS does not. The home screen is spared, because it says
   * that its bars come by a swipe. Over any other app the finger is lost there: it meant our panel all the same.
   */
  boolean robbed(float from) { return !Setup.xiaomi() && !Home.front && !shut && from < Island.LOW; }

  /** So Android's shade follows that finger now, behind our panel, where nobody sees it. It has to go again. */
  void behind() {
    int n = ++stolen;
    for (int ms : new int[] {250, 600, 1200, 2500})
      ui.postDelayed(() -> {
        if (n == stolen) away(n);
      }, ms);
  }

  /** Which of those pulls counts. A word that is still on its way must not close a shade somebody has opened since. */
  private volatile int stolen;

  private void away(int n) {
    later(() -> {
      if (n == stolen) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
    });
  }

  /** The panel goes: one last word, and no more after it. */
  void behindNoMore() {
    stolen++;
    away(stolen);
  }

  /** HyperOS's panel has gone again. */
  void forget() {
    ui.removeCallbacks(early);
    shade = 0;
    vain = 0;
    shutAt = 0;
    if (SystemClock.uptimeMillis() - askedFor > 900) askedFor = 0;
  }

  /**
   * Known by the four short texts at its top: network, date, and the battery twice. The shade with the messages has
   * others. Nothing of it is kept.
   */
  private boolean theirs(AccessibilityEvent e) {
    List<CharSequence> t = e.getText();
    if (t.size() != 4 || t.get(2) == null || t.get(3) == null) return false;
    String a = t.get(2).toString(), b = t.get(3).toString();
    return a.equals(b) && a.length() < 5 && a.matches("[0-9]+ ?%?");
  }

  /**
   * The shade with the messages (or another small window of HyperOS) came to the front, and the home screen has not
   * been back since.
   */
  private volatile long shade;

  /**
   * HyperOS's panel opens, says our button in it. Without the shade before it that can be a false alarm (a restart, an
   * update), and closing something that is not open would open it.
   */
  void sideways() {
    Log.i("HilariOS", "HyperOS's panel opens, shade " + (shade > 0));
    proof = false;
    proven();
    if (shade > 0) theirs();
    else sure(0);
  }

  private boolean proven() {
    return proof |=
        shade > 0 || askedFor > 0 && SystemClock.uptimeMillis() - askedFor < 20000 || Home.front && !Home.focused;
  }

  /**
   * HyperOS does not always announce it. Over the home screen there is a second proof: it has lost the focus although
   * nothing of ours is open.
   */
  private void sure(int n) {
    if (!Door.open || !Home.front || control.open()) return;
    if (!Home.focused) theirs();
    else if (n < 5) ui.postDelayed(() -> sure(n + 1), 50);
  }

  /**
   * Opens HyperOS's panel if it is closed, and closes it if it is open: there is no word for only one of them. It
   * needs up to 0.6 seconds, and a second word within that time would open it again.
   */
  private boolean flip() {
    long t = SystemClock.uptimeMillis();
    if (t - sent < 700) return false;
    sent = t;
    sendBroadcast(new Intent("action_panels_operation")
            .setPackage("com.android.systemui")
            .putExtra("operation", "reverse_quick_settings_panel"));
    return true;
  }

  /**
   * HyperOS 1 (and MIUI before it): there the messages lie under the panel, and once it has gone they are left over
   * underneath ours. Android's own word closes them, and only them, so it comes second.
   */
  private static final boolean ONE = one();

  private static boolean one() {
    if (!Setup.xiaomi()) return false; /* no version there means no HyperOS, not an old one */
    try {
      String v = (String) Class.forName("android.os.SystemProperties")
                     .getMethod("get", String.class)
                     .invoke(null, "ro.mi.os.version.name");
      return v.isEmpty() || v.startsWith("OS1");
    } catch (ReflectiveOperationException e) {
      return Build.VERSION.SDK_INT < 34;
    }
  }

  /** HyperOS's panel has gone, says our button in it. */
  void gone() {
    ui.removeCallbacks(early);
    vain = 0;
    shutAt = 0;
    proof = false;
    Log.i("HilariOS", "HyperOS's panel has gone");
    if (ONE && sent > 0 && SystemClock.uptimeMillis() - sent < 3000)
      later(() -> performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE));
  }

  /**
   * HyperOS's panel, a small menu in it, or the messages over the home screen: a swipe up is meant for them. Our strip
   * lies above all of that, so they never get to see it. After two tries in vain the next swipe counts as usual, so a
   * mistake here can never hold anybody up.
   */
  private boolean covered() {
    return vain < 2
        && (Door.open ? proven() && !(Home.front && Home.focused) : Home.front && !Home.focused && shade > 0)
        && !control.open();
  }

  /**
   * Android's own word for closing the shade does nothing to HyperOS's panel, so that one is turned over. From its
   * small menus it goes the same way, in half a second.
   */
  private void uncover() {
    long t = SystemClock.uptimeMillis();
    if (t - shutAt < 700) return; /* on its way */
    if (Door.open && !flip()) {
      ui.removeCallbacks(early);
      ui.postDelayed(early, sent + 710 - t);
      return;
    }
    shutAt = t;
    vain++;
    Log.i("HilariOS", "swipe up over HyperOS's " + (Door.open ? "panel" : "messages") + ": close it");
    if (!Door.open) act(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
  }

  /** Swiped away while it was still opening: a word that early would be lost (flip), so it goes as soon as it can. */
  private final Runnable early = () -> {
    if (Door.open && covered()) uncover();
  };

  /**
   * It goes within 0.6 seconds. If its button says it is still there, for example because a finger was moving it just
   * then, it is told once more.
   */
  private final Runnable still = () -> {
    if (!Door.open || askedFor > 0) return;
    Log.w("HilariOS", "HyperOS's panel is still there: once more");
    flip();
  };

  /** Our button in there. */
  void ours() {
    askedFor = 0;
    often = 0;
    theirs();
  }

  private void theirs() {
    if (!on && sill == null) return;
    long t = SystemClock.uptimeMillis();
    if (askedFor > 0 && t - askedFor < 20000) {
      askedFor = t;
      return;
    }
    askedFor = 0;
    if (t - sent < 700) return; /* it says so twice within 50 ms */
    if (t - first > 6000) {
      first = t;
      often = 0;
    }
    if (++often > 3) return; /* never a tug of war */
    Log.i("HilariOS", "HyperOS's panel came by itself: ours instead");
    flip();
    ui.removeCallbacks(still);
    ui.postDelayed(still, 900);
    ui.postDelayed(() -> {
      if (self == this && (on || sill != null)) control.show();
    }, 120);
  }

  /** On the lock screen there is only this: one pixel whose touches are the right half of the top edge. */
  private final class Gate extends View {
    private int finger;

    Gate() { super(Gestures.this); }

    @Override
    protected void onAttachedToWindow() {
      super.onAttachedToWindow();
      area();
    }

    @Override
    protected void onConfigurationChanged(Configuration c) {
      super.onConfigurationChanged(c);
      area();
    }

    private void area() {
      Rect b = wm.getMaximumWindowMetrics().getBounds();
      AttachedSurfaceControl r = getRootSurfaceControl();
      if (r != null) r.setTouchableRegion(new Region(b.width() / 2, 0, b.width(), Size.px(Island.LOW)));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
      if (e.getActionMasked() == MotionEvent.ACTION_DOWN) finger = e.getPointerId(0);
      MotionEvent k = lone(e, finger);
      if (k == null) return true;
      control.touch(k);
      if (k != e) k.recycle();
      return true;
    }
  }

  /** It stays from the moment the screen goes off until the phone is open and the real strips are there. */
  private void gate(boolean want) {
    if (want == (sill != null)) return;
    try {
      if (want) {
        Gate v = new Gate();
        WindowManager.LayoutParams l = params(1, 1, Gravity.TOP | Gravity.LEFT);
        l.setTitle("GlassGate");
        wm.addView(v, l);
        sill = v;
      } else {
        Gate v = sill;
        sill = null;
        control.close();
        wm.removeViewImmediate(v);
      }
    } catch (RuntimeException e) {
      Log.w("HilariOS", "corner of the lock screen", e);
      if (want) ui.postDelayed(this::sync, 700);
    }
  }

  private void picture() { picture(0); }

  /**
   * The picture the volume bar or the control centre has just asked for. Android gives none for a third of a second
   * after that, so a swipe that begins then takes this one.
   */
  private Bitmap spare;
  private String spareOf;
  /** Was the app in the picture certain when it was taken? What becomes known later does not count. */
  private boolean known, spareKnown, sideKnown;
  /** where our own bar is in it */
  private Rect spareBar;
  private final Runnable stale = () -> spare = null;

  /** wait = our own sheet has to be off the screen first. */
  private void picture(int wait) {
    shot = null;
    pending = false;
    shotOf = app;
    int id = ++swipe;
    if (wait == 0 && spare != null && SystemClock.uptimeMillis() - shotAt < 340 && Objects.equals(spareOf, app)) {
      Bitmap b = spare;
      Rect hole = spareBar;
      known = spareKnown;
      pending = true;
      ui.post(() -> {
        if (id != swipe || !on) return;
        pending = false;
        if (!bar.busy()) return;
        shot = island.without(Volume.without(b, hole));
        bar.ready();
      });
      return;
    }
    if (SystemClock.uptimeMillis() + wait - shotAt < 340) return;
    pending = true; /* Android allows about three a second */
    if (wait == 0) shoot(id);
    else
      ui.postDelayed(() -> {
        if (id == swipe && on) shoot(id);
      }, wait);
  }

  private void shoot(int id) {
    long t0 = shotAt = SystemClock.uptimeMillis();
    known = sure(shotOf);
    Rect hole = volume.hole();
    takeScreenshot(Display.DEFAULT_DISPLAY, ui::post, new TakeScreenshotCallback() {
      public void onSuccess(ScreenshotResult s) {
        try (HardwareBuffer b = s.getHardwareBuffer()) {
          if (id != swipe || !on) return;
          pending = false;
          if (!bar.busy()) return;
          shot = island.without(Volume.without(Bitmap.wrapHardwareBuffer(b, s.getColorSpace()), hole));
        }
        Log.i("HilariOS", "picture after " + (SystemClock.uptimeMillis() - t0) + " ms");
        bar.ready();
      }
      public void onFailure(int c) {
        Log.w("HilariOS", "no picture, code " + c);
        if (id == swipe) {
          pending = false;
          bar.plain();
        }
      }
    });
  }

  /**
   * For the control centre: what is on screen now, so that it can be shown out of focus. Null for locked apps, and
   * when Android has no picture to give. Never kept.
   */
  void behind(Consumer<Bitmap> to) { behind((b, hole) -> to.accept(Volume.without(b, hole))); }

  /** The same as it is, and where our volume bar is in it (or null). */
  void behind(BiConsumer<Bitmap, Rect> to) {
    long t0 = SystemClock.uptimeMillis();
    if (shut || !Home.front && secret(app) || t0 - shotAt < 340) {
      to.accept(null, null);
      return;
    }
    shotAt = t0;
    Rect hole = volume.hole();
    boolean home = Home.front, sure = sure(app);
    String of = app;
    takeScreenshot(Display.DEFAULT_DISPLAY, ui::post, new TakeScreenshotCallback() {
      public void onSuccess(ScreenshotResult s) {
        try (HardwareBuffer b = s.getHardwareBuffer()) {
          if (shut || !Home.front && secret(app) || home != Home.front
              || !home
                  && !Objects.equals(
                      of, app)) { /* also when somebody else is in front by now: it would pass for their picture */
            to.accept(null, null);
            return;
          }
          Bitmap p = Bitmap.wrapHardwareBuffer(b, s.getColorSpace());
          if (!Home.front) {
            spare = p;
            spareOf = app;
            spareKnown = sure;
            spareBar = hole;
            ui.removeCallbacks(stale);
            ui.postDelayed(stale, 340);
          }
          to.accept(p, hole);
        }
      }
      public void onFailure(int c) { to.accept(null, null); }
    });
  }

  private void grab() {
    stage.grab(shot, shotOf, known);
    shot = null;
  }

  /**
   * The app as it looked when a finger came in from the side. If going back ends on the home screen, this flies into
   * its icon, exactly like after a swipe up.
   */
  private Bitmap side;
  private String sideOf;
  private int sides;
  private long backAt;

  private void snap() {
    forgetSide();
    if (Home.front || !stage.idle() || app == null
        || getResources().getDisplayMetrics().widthPixels > getResources().getDisplayMetrics().heightPixels)
      return;
    long t0 = SystemClock.uptimeMillis();
    if (t0 - shotAt < 340) return;
    shotAt = t0;
    int id = sides;
    sideOf = app;
    sideKnown = sure(app);
    Rect hole = volume.hole();
    takeScreenshot(Display.DEFAULT_DISPLAY, ui::post, new TakeScreenshotCallback() {
      public void onSuccess(ScreenshotResult s) {
        try (HardwareBuffer b = s.getHardwareBuffer()) {
          if (id == sides && on) {
            side = island.without(Volume.without(Bitmap.wrapHardwareBuffer(b, s.getColorSpace()), hole));
          }
        }
      }
      public void onFailure(int c) {}
    });
  }

  private void forgetSide() {
    ui.removeCallbacks(late);
    sides++;
    side = null;
    sideOf = null;
    backAt = 0;
  }

  private final Runnable late = () -> forgetSide();

  private void back() {
    act(GLOBAL_ACTION_BACK);
    if (Home.front) {
      forgetSide();
      return;
    }
    backAt = SystemClock.uptimeMillis();
    ui.removeCallbacks(late);
    ui.postDelayed(late, 900);
  }

  /** The arrow has gone and we wait to see where the app leads. */
  boolean leftBack() { return backAt > 0 && side != null; }

  /** The home screen is in front. Motion thread. */
  void cameBack() {
    if (!leftBack() || !on || !stage.idle() && stage.mode != Stage.BACK) {
      forgetSide();
      return;
    }
    Bitmap b = side;
    String of = sideOf;
    forgetSide();
    Log.i("HilariOS", "back led home");
    stage.grab(b, of, sideKnown);
    stage.home(0, 0, 0);
  }

  /**
   * Another app came to the front during a swipe: it was not meant for that one, and the picture may show the wrong
   * app.
   */
  void stale(String p) {
    if (sideOf != null && !p.equals(sideOf)) forgetSide();
    if (bar.busy() && !p.equals(shotOf)) {
      Log.i("HilariOS", "swipe dropped, another app came to the front");
      interrupted();
      if (stage.mode == Stage.DRAG) stage.drop(); /* nobody holds that card any more */
    }
  }

  /**
   * One window of a single pixel that catches touches along the bottom and the sides. As three real strips, Android
   * had to put three more layers on screen for every frame, although there is nothing to see.
   */
  private final class Touch extends View {
    private int sides, w, h, finger, low;

    /** height of the keyboard */
    private int keys;

    /**
     * 1 = the left strip is open for a moment, 2 = the right one, 4 = the narrow one along the top, in an app without
     * a status bar, 8 = the upper part of the bottom strip, over an app
     */
    private int open;
    private Rect[] isle = {};

    void isle(Rect[] r) {
      if (Arrays.equals(r, isle)) return;
      isle = r;
      again();
    }

    private Consumer<MotionEvent> to;

    /** The status bar is on screen. Without it, buttons of an app may be up there (a film, a game). */
    private boolean top = true;

    void top(boolean t) {
      if (t == top) return;
      top = t;
      again();
    }

    /**
     * How far down the right half of the top edge is ours: as tall as the status bar, or a narrow strip where an app
     * has hidden it.
     */
    private int corner;

    private void again() {
      int s = sides;
      sides = -1;
      area(s < 0 ? strips() : s);
    }

    void keys(int k) {
      if (k == keys) return;
      keys = k;
      again();
    }

    /**
     * That was a tap or a scroll and not a swipe back, and the app never got it. The next one on this side goes
     * through.
     */
    private final Runnable shut = () -> {
      open = 0;
      again();
    };

    void open(int side) {
      open |= side;
      again();
      ui.removeCallbacks(shut);
      ui.postDelayed(shut, 1500);
    }

    Touch() { super(Gestures.this); }

    @Override
    protected void onAttachedToWindow() {
      super.onAttachedToWindow();
      w = 0;
      area(strips());
    }

    @Override
    protected void onConfigurationChanged(Configuration c) {
      super.onConfigurationChanged(c);
      int was = w;
      area(sides);
      island.check();
      if (was != 0 && was != w && (stage.turned() | bar.busy())) interrupted();
    }

    /** Comes whenever a bar of the system appears or goes, also when an app does that without opening a window. */
    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets i) {
      peek();
      return super.onApplyWindowInsets(i);
    }

    void area(int s) {
      Rect b = wm.getMaximumWindowMetrics().getBounds();
      int across = Size.up(b.width()), down = Size.up(b.height());
      int f = Home.front && keys == 0 ? BAR : keys > 0 || (open & 8) != 0 ? KEYS : APP;
      int k = Home.front || top ? Island.LOW : (open & 4) == 0 ? SLIM : LIP;
      boolean a = arranging();
      if (a) k = Island.LOW;
      if (s == sides && f == low && k == corner && a == wide && across == w && down == h) return;
      AttachedSurfaceControl root = getRootSurfaceControl();
      if (root == null) return;
      sides = s;
      low = f;
      corner = k;
      wide = a;
      w = across;
      h = down;
      Region r = Size.region(0, h - f, w, h);
      int t = h - BAR - Math.round(h * .73f), e = h - Math.max(f, keys);
      if (s > 0 && e > t) {
        if ((open & 1) == 0) r.op(Size.px(0, t, EDGE, e), Region.Op.UNION);
        if (s == 1 && (open & 2) == 0) r.op(Size.px(w - EDGE, t, w, e), Region.Op.UNION);
      }
      if (w < h)
        for (Rect i : isle)
          r.op(Size.px(i), Region.Op.UNION);
      if (k > 0) r.op(Size.px(a ? 0 : w / 2, 0, w, k), Region.Op.UNION);
      root.setTouchableRegion(r);
    }

    /**
     * Arranging or choosing a wallpaper, along the whole top: the status bar needs a second to slide away and would
     * keep every tap on "Edit" until then.
     */
    private boolean wide;
    private float tx, ty;

    private void tap(MotionEvent e) {
      int a = e.getActionMasked();
      if (a == MotionEvent.ACTION_DOWN) {
        tx = Size.x(e);
        ty = Size.y(e);
      } else if (a == MotionEvent.ACTION_UP && Math.hypot(Size.x(e) - tx, Size.y(e) - ty) < 40) through(tx, ty);
    }

    private boolean onIsle(float x) {
      for (Rect i : isle)
        if (x >= i.left && x < i.right) return true;
      return false;
    }

    private boolean pill(float x) {
      if (w > h) return false;
      for (Rect i : isle)
        if (x >= i.left && x < i.right) return true;
      return x < w / 2f;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
      if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
        settle();
        return true;
      }
      if (e.getActionMasked() == MotionEvent.ACTION_DOWN) finger = e.getPointerId(0);
      float x = Size.x(e), y = Size.y(e);
      if (e.getActionMasked() == MotionEvent.ACTION_DOWN)
        to = y >= h - low                                                 ? bar::touch
            : wide && w < h && y < Island.LOW && !onIsle(x) && x < w / 2f ? this::tap
            : y < Island.LOW && (w < h || x >= w / 2f)                    ? pill(x) ? island::touch : control::touch
            : x < w / 2f                                                  ? left::touch
                                                                          : right::touch;
      if (to == null) return true;
      MotionEvent k = lone(e, finger);
      if (k == null) return true;
      to.accept(k);
      if (k != e) {
        if (k.getActionMasked() != MotionEvent.ACTION_MOVE) to = null;
        k.recycle();
      }
      return true;
    }
  }

  /**
   * The keyboard says when it opens, but not how tall it is and not when it closes. So we ask Android a moment after
   * that, and twice a second as long as it is open. Any thread.
   */
  private void board() {
    ui.post(() -> {
      tries = 20;
      ask(40);
    });
  } // 1.6 seconds: a keyboard that has to start first says so long before it is there

  /** There is only ever one question on its way: an older answer does not count. */
  private int asks;

  private void ask(int ms) {
    asks++;
    ui.removeCallbacks(ask);
    ui.postDelayed(ask, ms);
  }

  private int tries;
  private final Runnable ask = this::ask;

  private void ask() {
    int n = asks;
    later(() -> {
      if (!on) {
        ui.post(() -> tries = 0);
        return;
      }
      WindowInsets i = wm.getCurrentWindowMetrics().getWindowInsets();
      int k = i.isVisible(WindowInsets.Type.ime()) ? i.getInsets(WindowInsets.Type.ime()).bottom : 0;
      ui.post(() -> {
        if (n == asks) asked(k);
      });
    });
  }

  private void asked(int k) {
    if (touch == null) {
      tries = 0;
      return;
    }
    touch.keys(Size.up(k));
    if (k > 0) tries = 0;
    else if (tries > 0) tries--;
    if (k > 0 || tries > 0) ask(k > 0 ? 500 : 80);
  }

  /** Whether the status bar is on screen, asked once a window has opened and settled. Any thread. */
  private final Runnable peek = () -> later(() -> {
    if (!on) return;
    boolean t = wm.getCurrentWindowMetrics().getWindowInsets().isVisible(WindowInsets.Type.statusBars());
    ui.post(() -> {
      if (touch != null) touch.top(t);
    });
  });

  private void peek() {
    ui.removeCallbacks(peek);
    ui.postDelayed(peek, 120);
  }

  /**
   * Only the first finger counts. With one finger down this is the same event; with more, a new one with just that
   * finger. Null = nothing about it.
   */
  static MotionEvent lone(MotionEvent e, int id) {
    int a = e.getActionMasked();
    if (e.getPointerCount() < 2) return e.getPointerId(0) == id ? e : null;
    int i = e.findPointerIndex(id);
    if (i < 0) return null;
    if (a != MotionEvent.ACTION_CANCEL)
      a = a == MotionEvent.ACTION_POINTER_UP && e.getActionIndex() == i
          ? (e.getFlags() & MotionEvent.FLAG_CANCELED) != 0 ? MotionEvent.ACTION_CANCEL : MotionEvent.ACTION_UP
          : MotionEvent.ACTION_MOVE; // cancelled = the palm of a hand
    return MotionEvent.obtain(e.getDownTime(), e.getEventTime(), a, e.getRawX(i), e.getRawY(i), 0);
  }

  /** On the home screen itself there is no app to carry away, so the icons follow the finger a little instead. */
  private static void lift(float up) {
    Home h = Home.self;
    if (h != null) h.lift(up);
  }

  void tap(int kind) { Buzz.play(kind); }

  /** Along the bottom. HyperOS keeps drawing its own home bar there, so this only handles touches. */
  private final class Bar {
    private float x0, y0, dx, up;

    /** the furthest it has been to one side */
    private float far;
    private boolean active, held, upright, inDeck, wasHome;

    /** it moves along the bar, from app to app */
    private boolean glide;

    /** an app was still opening when the finger came down; caught = the finger has it now */
    private boolean flying, caught;

    /** HyperOS's panel lies above everything */
    private boolean over;

    private boolean front() { return Home.front && !flying; }

    private long slow;
    private VelocityTracker vt;
    /** The finger slowed down on its way up: show the other apps, before it lifts. */
    private final Runnable hold = this::hold;

    private void hold() {
      if (active && up > 150 && !held && !inDeck && !(glide && front()) && deal()) {
        held = true;
        tap(Buzz.GRIP);
      }
    }

    /** Our sheet needs this long to be off the screen, in ms. */
    private static final int GONE_IN = 28;

    /** The finger takes hold of an app that is still opening, or finds that it has arrived meanwhile. */
    private void seize() {
      if (!flying || caught) return;
      if (stage.arrived() || stage.idle()) {
        flying = false;
        picture(GONE_IN);
      } else caught = stage.seize(x0, dx, up - 18);
    }

    private boolean deal() {
      if (!upright) return true;
      if (flying && !caught && (stage.mode == Stage.OPEN || stage.mode == Stage.CANCEL)) {
        if (!(caught = stage.seize(x0, dx, up - 18))) {
          ui.removeCallbacks(hold);
          ui.postDelayed(hold, 16);
          return false;
        }
        stage.follow(x0, dx, up - 18);
      } /* too early a moment ago: the finger may rest by now and not ask again */
      wasHome = front();
      if (wasHome) {
        boolean yes = stage.dealHome(Math.min(1, (up - 18) / 900));
        return yes;
      }
      if (stage.mode != Stage.DRAG) {
        if (!stage.idle() || shotOf == null) return false;
        pending = false;
        grab();
        stage.follow(x0, dx, up - 18);
      }
      return stage.deal();
    }

    /**
     * Along the bar: the apps lie side by side and go with the finger. While Android has no picture of this one yet,
     * nothing moves.
     */
    private boolean along() {
      if (front()) {
        if (!stage.along() && (dx <= 0 || !stage.slideHome())) return false;
      } else {
        seize();
        if (stage.mode != Stage.DRAG) {
          if (!stage.idle() || shot == null && pending || shotOf == null) return false;
          pending = false;
          grab();
        }
        if (!stage.slide()) return false;
      }
      stage.follow(x0, dx, up - 18);
      return true;
    }

    /**
     * A quick flick can end before the picture is there: then the flight home, or to the next app, starts as soon as
     * it arrives.
     */
    private float[] flick;
    private boolean aside;
    private final Runnable plain = this::plain;

    void plain() {
      ui.removeCallbacks(plain);
      if (flick == null) return;
      if (aside) {
        pending = false;
        aside();
        return;
      }
      flick = null;
      stage.cool();
      Log.i("HilariOS", "asking for the home screen, without a flight");
      act(GLOBAL_ACTION_HOME);
    }

    private void aside() {
      float vx = flick[0];
      flick = null;
      aside = false;
      ui.removeCallbacks(plain);
      if (along()) stage.land(vx);
      else stage.cool();
    }

    /**
     * The finger's speed over its last 80 ms. Most people stop for a moment before they lift, and Android's own
     * tracker then reports no speed, or a small jump backwards.
     */
    private final float[] ty = new float[32], tx = new float[32];
    private final long[] tt = new long[32];
    private int tn;

    private void mark(float x, float y, long t) {
      tx[tn & 31] = x;
      ty[tn & 31] = y;
      tt[tn++ & 31] = t;
    }

    private float pace(float[] a, float z, long t, int ms) {
      float z1 = z;
      long t1 = t;
      for (int i = tn - 1; i >= Math.max(0, tn - 32); i--) {
        z1 = a[i & 31];
        t1 = tt[i & 31];
        if (t - t1 >= ms) break;
      }
      return t > t1 ? (z - z1) * 1000 / Math.max(ms, t - t1) : 0;
    }

    void reset() {
      far = 0;
      active = held = inDeck = flying = caught = over = glide = aside = false;
      slow = 0;
      flick = null;
      ui.removeCallbacks(plain);
      ui.removeCallbacks(hold);
    }

    boolean busy() { return active || flick != null; }

    void ready() {
      if (shot == null) return;
      if (flick != null && aside) {
        aside();
        return;
      }
      if (glide) {
        if (active && !held) along();
        return;
      }
      if (flick != null) {
        float[] f = flick;
        flick = null;
        ui.removeCallbacks(plain);
        grab();
        stage.home(f[0], f[1], f[2]);
        goHome();
      } else if (active && up > 18 && upright && stage.idle() && !Home.front) {
        grab();
        stage.follow(x0, dx, up - 18);
      }
    }

    void touch(MotionEvent e) {
      float x = Size.x(e), y = Size.y(e);
      MotionEvent raw = Size.copy(e);
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          plain();
          reset();
          swipe++;
          pending = false;
          shot = null;
          shotOf = app;
          if (stage.mode == Stage.HOME) break;
          x0 = x;
          y0 = y;
          dx = up = 0;
          active = true;
          inDeck = stage.open();
          if (vt != null) vt.recycle();
          vt = VelocityTracker.obtain();
          vt.addMovement(raw);
          tn = 0;
          mark(x, y, e.getEventTime());
          upright = getResources().getDisplayMetrics().widthPixels < getResources().getDisplayMetrics().heightPixels;
          stage.hold();
          boolean there = stage.arrived();
          flying = stage.mode == Stage.OPEN || stage.mode == Stage.CANCEL;
          forgetSide();
          over = !inDeck && !flying && covered();
          if (!upright || inDeck || flying || over) break;
          if (!Home.front) picture(there ? GONE_IN : 0);
          stage.warm(null);
          break;
        case MotionEvent.ACTION_MOVE:
          if (!active) break;
          long t = e.getEventTime();
          vt.addMovement(raw);
          mark(x, y, t);
          dx = x - x0;
          up = y0 - y;
          if (Math.abs(dx) > Math.abs(far)) far = dx;
          if (over) {
            if (up > 110) {
              reset();
              uncover();
            }
            break;
          }
          if (inDeck) {
            stage.rise(up - 18);
            break;
          }
          if (held && wasHome) break;
          if (!glide && !held && upright && Math.abs(dx) > 26 && Math.abs(dx) > 1.7f * Math.max(0, up)
              && (!front() || dx > 0) && (flying || front() || stage.idle())) {
            glide = true;
            lift(0);
          }
          if (glide && !held) along();
          else if (front()) lift(up - 18);
          else if (up > 18) {
            seize();
            ready();
            stage.follow(x0, dx, up - 18);
          }
          if (!held) {
            boolean calm = Math.abs(pace(ty, y, t, 42)) < 600 && Math.abs(pace(tx, x, t, 42)) < 600;
            if (!calm) slow = 0;
            else if (slow == 0) slow = t;
            ui.removeCallbacks(hold);
            if (up > 150) {
              float px = pace(tx, x, t, 42), py = pace(ty, y, t, 42);
              if (!glide && Math.abs(dx) > 110 && Math.abs(px) > 420 && Math.abs(px) > 2.2f * Math.abs(py))
                hold(); /* up and round the corner: that is the way to the cards without waiting */
              else ui.postDelayed(hold, calm ? Math.max(0, 100 - (t - slow)) : 135);
            }
          }
          break;
        case MotionEvent.ACTION_CANCEL:
          boolean stay = held && wasHome || inDeck, row = glide && !held && stage.along();
          reset();
          lift(0);
          if (row) stage.land(0, true);
          else if (stay) {
            stage.rise(0);
            stage.present();
          } else {
            stage.cancel();
            stage.cool();
          }
          break;
        case MotionEvent.ACTION_UP:
          if (!active) break;
          active = false;
          dx = x - x0;
          up = y0 - y;
          ui.removeCallbacks(hold);
          vt.addMovement(raw);
          vt.computeCurrentVelocity(1000, 9000);
          float vx = vt.getXVelocity(), vy = vt.getYVelocity(), pace = pace(ty, y, e.getEventTime(), 80);
          if (vy > 0 && pace < 0) vy = pace;
          lift(0);
          // A quick flick, or any clear move up (7 mm) that is not on its way back down.
          boolean go = up > 40 && Math.min(vy, pace) < -350 || up > 110 && pace < 400;
          Log.i("HilariOS",
              "let go: began " + Math.round(touch == null ? 0 : touch.h - y0) + " from the edge, up " + Math.round(up)
                  + ", side " + Math.round(dx) + ", speed " + Math.round(vy) + "/" + Math.round(pace)
                  + (inDeck       ? ", from the cards"
                          : held  ? ", cards"
                          : glide ? ", along " + Math.round(vx)
                          : go    ? ", home"
                                  : ", stay"));
          if (over) {
            if (go) uncover();
            break;
          }
          // Real fingers rest for a moment before they lift: then the whole push counts, as long as it was a quick one
          // and had not turned back.
          if (glide && Math.abs(vx) < 380) {
            long now = e.getEventTime(), all = now - e.getDownTime();
            float late = pace(tx, x, now, 120);
            if (Math.abs(late) > 380) vx = late;
            else if (all < 380 && Math.abs(dx) > 110 && dx / far > .85f) vx = dx * 1000 / Math.max(60, all);
          }
          if (glide && !held) {
            glide = false;
            if (go && up > 110 && Math.min(vy, pace) < -900 && Math.abs(vy) > 1.3f * Math.abs(vx) && !front()
                && stage.along()) {
              stage.home(vx, vy, up - 18);
              goHome();
            } else if (stage.along() || front()) {
              if (stage.along()) stage.land(vx);
            } else {
              flick = new float[] {vx};
              aside = true;
              if (shot != null || !pending) aside();
              else ui.postDelayed(plain, 160);
            }
            break;
          }
          if (go && !inDeck && !held) seize(); // a flick can come without a single step in between
          if (inDeck) {
            if (go) {
              stage.leaveDeck();
              homeIfNeeded();
            } else stage.rise(0);
          } else if (held && !upright) act(GLOBAL_ACTION_RECENTS);
          else if (held && wasHome) {
            if (pace < -900) stage.leaveDeck();
            else stage.present();
          } else if (held) {
            if (Math.min(vy, pace) < -700 && pace < -350) {
              stage.home(vx, vy, up - 18);
              goHome();
            } else if (pace > 600 || up < 130) stage.cancel();
            else stage.settle();
          } // still on its way up = home, on its way down = back into the app
          else if (go) {
            if (front()) {
              if (Home.self != null) Home.self.again();
            } else if (stage.mode == Stage.DRAG) {
              stage.home(vx, vy, up - 18);
              goHome();
            } else {
              flick = new float[] {vx, vy, up - 18};
              if (shot != null) ready();
              else if (pending) ui.postDelayed(plain, 160);
              else plain();
            }
          } else {
            stage.cancel();
            stage.cool();
            if (Math.abs(up) < 30 && Math.abs(dx) < 30 && !Home.front && touch != null) touch.open(8);
          }
          break;
      }
      raw.recycle();
      if (!active && flick == null) shot = null; // nothing waits for this picture any more
    }
  }

  private final class Edge {
    final boolean r;
    private float x0, y0, far;
    private boolean armed;

    Edge(boolean r) { this.r = r; }

    void touch(MotionEvent e) {
      float x = Size.x(e), y = Size.y(e), d = r ? x0 - x : x - x0;
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          x0 = x;
          y0 = y;
          far = 0;
          armed = false;
          snap();
          break;
        case MotionEvent.ACTION_MOVE:
          far = Math.max(far, d);
          if (Home.front) {
            if (d > 96 && !armed) tap(Buzz.TICK);
            armed = d > 96;
            break;
          } // an iPhone shows no arrow on its home screen, and two moving layers cost smoothness
          if (d <= 12) {
            armed = false;
            if (stage.mode == Stage.BACK) stage.back(r, y0, 0);
          } else {
            boolean a = d > 96;
            if (a != armed) {
              armed = a;
              if (a) tap(Buzz.TICK);
            }
            stage.back(r, y0, Math.min(1.12f, a ? 1 + (d - 96) / 900 : d / 96 * .9f));
          }
          break;
        case MotionEvent.ACTION_UP:
          if (d > 96) back();
          else {
            forgetSide();
            if (far < 30 && touch != null) touch.open(r ? 2 : 1);
          }
          Log.i("HilariOS",
              "side: began " + Math.round(r ? touch == null ? 0 : touch.w - x0 : x0) + " from the edge, "
                  + (d > 96          ? "back"
                          : far < 30 ? "no swipe, open for a moment"
                                     : "stopped"));
          stage.backEnd();
          break;
        case MotionEvent.ACTION_CANCEL:
          forgetSide();
          stage.backEnd();
      }
    }
  }
}

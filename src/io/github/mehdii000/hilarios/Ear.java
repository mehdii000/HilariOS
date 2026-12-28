package io.github.mehdii000.hilarios;

import android.accessibilityservice.AccessibilityService;
import android.app.*;
import android.content.*;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.display.DisplayManager;
import android.media.AudioManager;
import android.os.*;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.util.Log;
import android.view.*;
import java.io.File;
import java.io.IOException;

/**
 * For a phone whose ear sensor is broken and always says "near", so the screen goes dark in every call. Finds that out
 * by itself (feel()); the button in the Control Centre overrules it, either way.
 *
 * Nobody but Android itself can switch that sensor off. But HyperOS drops an app's wish to go dark at the ear as soon
 * as another app is in front (PowerManagerServiceImpl.setProximityWakeLockDisabledStateLocked), and "in front" counts
 * over all screens. So during a call we let Android simulate a second screen, 100 pixels wide, and keep an empty page
 * of ours in front there. The call itself is not covered and gets every touch. Each touch on the call brings the call
 * to the front again; the sensor needs about 120 ms to answer, and we are back after 15 to 30.
 */
final class Ear implements AudioManager.OnModeChangedListener, DisplayManager.DisplayListener {
  private static final String SCREENS = "overlay_display_devices", OURS = "100x100/160,own_content_only";
  private static final int SIZE = 100;
  private static volatile Ear self;
  private final Gestures g;
  private final Handler m = new Handler(Looper.getMainLooper());
  private final AudioManager audio;
  private final DisplayManager screens;
  /** call = a call is on or about to be; talking = it has been answered, or we are the ones calling */
  private volatile boolean call;
  private boolean talking;
  private int id = -1;
  private Page page;
  private View patch;

  /** A call screen is in front. Kept when Android restarts the service in the middle of a call. */
  private static boolean face;

  /** The app in front, and the app that went dark on a page that is no call screen, see onDisplayChanged(). */
  private String last, stuck;

  /** When we last took the front back. */
  private final long[] took = new long[40];
  private int n;

  Ear(Gestures g) {
    this.g = g;
    self = this;
    audio = g.getSystemService(AudioManager.class);
    screens = g.getSystemService(DisplayManager.class);
    screens.registerDisplayListener(this, m);
    audio.addOnModeChangedListener(m::post, this);
    tidy(g);
    m.post(this::look);
  }

  void close() {
    if (feeling != null) g.getSystemService(SensorManager.class).unregisterListener(feeling);
    feeling = null;
    audio.removeOnModeChangedListener(this);
    screens.unregisterDisplayListener(this);
    call = false;
    release();
    m.removeCallbacks(gone);
    gone();
    if (self == this) self = null;
  }

  /**
   * Decided by hand: the file "ear" says stay on, "ear.off" says as Android wants it. Neither: the sensor itself
   * decides.
   */
  private static File file(Context c, boolean on) {
    return new File(c.getExternalFilesDir(null), on ? "ear" : "ear.off");
  }

  static boolean on(Context c) { return file(c, true).exists() || !file(c, false).exists() && broken(c); }

  static void set(Context c, boolean on) {
    try {
      file(c, on).createNewFile();
      file(c, !on).delete();
    } catch (IOException e) {
      Log.w("HilariOS", "ear sensor not switched", e);
    }
    Ear e = self;
    if (e != null) e.m.post(e::look);
  }

  // ---- is the sensor broken?
  // -----------------------------------------------------------------------------------------
  /**
   * So many unlocks in a row at which it said "near" and nothing else. Nobody unlocks a phone at their ear, let alone
   * so often. One single "far", and it is healthy again.
   */
  private static final int NEVER = 5;

  /** How long it is listened to after an unlock. */
  private static final int LISTEN = 2500;

  private static SharedPreferences kept(Context c) { return c.getSharedPreferences("ear", 0); }

  static boolean broken(Context c) { return kept(c).getInt("near", 0) >= NEVER; }

  private SensorEventListener feeling;

  /** After an unlock: does it ever say "far"? Main thread. */
  void feel() {
    SensorManager s = g.getSystemService(SensorManager.class);
    Sensor near = s.getDefaultSensor(Sensor.TYPE_PROXIMITY);
    // somebody who is on the phone may well have it at the ear
    if (near == null || feeling != null || call || talking || audio.getMode() != AudioManager.MODE_NORMAL) return;
    boolean[] said = new boolean[2]; // near, far
    feeling = new SensorEventListener() {
      @Override
      public void onSensorChanged(SensorEvent e) {
        said[e.values[0] < near.getMaximumRange() && e.values[0] < 5 ? 0 : 1] = true;
        if (said[1]) heard(s, this, said);
      }
      @Override
      public void onAccuracyChanged(Sensor x, int a) {}
    };
    if (!s.registerListener(feeling, near, SensorManager.SENSOR_DELAY_NORMAL)) {
      feeling = null;
      return;
    }
    SensorEventListener mine = feeling;
    m.postDelayed(() -> heard(s, mine, said), LISTEN);
  }

  private void heard(SensorManager s, SensorEventListener who, boolean[] said) {
    if (feeling != who || who == null) return; // an answer to an earlier unlock
    s.unregisterListener(feeling);
    feeling = null;
    if (!said[0] && !said[1]) return; // it said nothing at all: nothing learnt
    if (!said[1] && audio.getMode() != AudioManager.MODE_NORMAL) return; // a call has come meanwhile
    int was = kept(g).getInt("near", 0), now = said[1] ? 0 : Math.min(NEVER, was + 1);
    if (now == was) return;
    kept(g).edit().putInt("near", now).apply();
    if (now == NEVER || was == NEVER)
      Log.i("HilariOS",
          now == NEVER ? "the ear sensor always says near: calls keep the screen on" : "the ear sensor works again");
  }

  @Override
  public void onModeChanged(int mode) {
    look();
  }

  /**
   * Is there a call, or will there be one? Android says so for the phone and for WhatsApp and others alike, from the
   * first ring on. A call screen in front counts as well: then our page is there before the call is.
   */
  private void look() {
    int a = audio.getMode();
    boolean talk = a == AudioManager.MODE_IN_CALL || a == AudioManager.MODE_IN_COMMUNICATION,
            c = (talk || face || a == AudioManager.MODE_RINGTONE) && self == this && on(g);
    if (talk && !talking && c) {
      face = true;
      until = SystemClock.uptimeMillis() + NUDGING;
      ticks = 0;
      m.removeCallbacks(nudge);
      m.post(nudge);
    } // the call screen is probably just opening; if not, the first touch tells us
    if (talking && !talk) {
      over = SystemClock.uptimeMillis();
      m.removeCallbacks(leave);
      stuck = null;
      face = false;
      release();
      c = a == AudioManager.MODE_RINGTONE && self == this && on(g);
    } // over, even if the call screen stays: it did, and all this went on until the next unlock
    m.removeCallbacks(idle);
    if (c && !talk && a != AudioManager.MODE_RINGTONE) m.postDelayed(idle, 10000);
    talking = talk;
    if (c == call) {
      if (c && page == null) hold();
      return;
    }
    call = c;
    if (c) begin();
    else end();
  }

  /** A call screen, but no call for ten seconds. If one comes after all, look() starts again. */
  private final Runnable idle = this::idle;

  private void idle() {
    Log.i("HilariOS", "a call screen without a call");
    leave();
  }

  private void begin() {
    if (g.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") != PackageManager.PERMISSION_GRANTED) {
      Log.w("HilariOS", "no permission to keep the screen on in calls");
      return;
    }
    m.removeCallbacks(gone);
    String s = Settings.Global.getString(g.getContentResolver(), SCREENS);
    if (s != null && !s.isEmpty() && !s.equals(OURS)) {
      Log.w("HilariOS", "the developer options already simulate a screen, leaving it alone");
      return;
    }
    try {
      Settings.Global.putString(g.getContentResolver(), SCREENS, OURS);
      Log.i("HilariOS", "call: ignoring the ear sensor");
    } catch (RuntimeException e) {
      Log.w("HilariOS", "no second screen", e);
      return;
    }
    if (patch == null) try {
        WindowManager.LayoutParams l = Gestures.params(1, 1, Gravity.TOP | Gravity.LEFT);
        l.width = l.height = SIZE / 2; /* real pixels, like that screen */
        l.flags |=
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        l.setTitle("GlassEar");
        View v = new View(g);
        v.setBackgroundColor(0xff000000);
        v.setOnTouchListener((x, e) -> {
          if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE && nudging()) {
            until = 0;
            m.removeCallbacks(nudge);
            m.postDelayed(touched, 10);
          }
          return false;
        });
        g.getSystemService(WindowManager.class).addView(v, l);
        patch = v;
      } catch (RuntimeException e) {
        Log.w("HilariOS", "no patch", e);
      } // Android shows the simulated screen with a title at half its size in this corner: plain black looks like part
        // of the frame
    find();
  }

  private void end() {
    release();
    id = -1;
    m.removeCallbacks(gone);
    m.postDelayed(gone, 300);
  }

  /** The page has to be gone before its screen, or Android moves it to the real one. */
  private final Runnable gone = this::gone;

  private void gone() {
    if (call) return;
    tidy(g);
    if (patch != null) {
      try {
        g.getSystemService(WindowManager.class).removeViewImmediate(patch);
      } catch (RuntimeException e) {
      }
      patch = null;
    }
  }

  /** Takes the second screen away if it is ours. */
  static void tidy(Context c) {
    try {
      if (OURS.equals(Settings.Global.getString(c.getContentResolver(), SCREENS))) {
        Settings.Global.putString(c.getContentResolver(), SCREENS, null);
        Log.i("HilariOS", "second screen gone");
      }
    } catch (RuntimeException e) {
      Log.w("HilariOS", "second screen not taken away", e);
    }
  }

  private void find() {
    if (!call) return;
    for (Display d : screens.getDisplays())
      if (d.getDisplayId() != Display.DEFAULT_DISPLAY && d.getMode().getPhysicalWidth() == SIZE
          && d.getMode().getPhysicalHeight() == SIZE) {
        id = d.getDisplayId();
        Log.i("HilariOS", "second screen there");
        hold();
        return;
      }
  }

  @Override
  public void onDisplayAdded(int d) {
    find();
  }

  @Override
  public void onDisplayRemoved(int d) {
    if (d == id) {
      id = -1;
      page = null;
    }
  }

  /**
   * The phone is awake but its screen is off: that is the ear sensor. On a page that is no call screen we let go, so
   * that you can type. If it goes dark there and stays dark, the app wants the sensor on its other pages too: then we
   * stay for the rest of the call, a lit screen without a keyboard is better than a dark one. Most apps let go a moment
   * after the page has changed, so wait for that first.
   */
  @Override
  public void onDisplayChanged(int d) {
    if (d != Display.DEFAULT_DISPLAY || !call || !face && last == null) return;
    if (!dark()) return;
    if (!face) {
      m.removeCallbacks(still);
      m.postDelayed(still, 600);
      return;
    }
    Log.i("HilariOS", "dark at the ear, asking again");
    hold();
  }

  private boolean dark() {
    Display s = screens.getDisplay(Display.DEFAULT_DISPLAY);
    return s != null && s.getState() == Display.STATE_OFF && awake();
  }

  private final Runnable still = this::still;

  private void still() {
    if (!call || face || last == null || !dark()) return;
    Log.i("HilariOS", "still dark on another page, staying in front there");
    stuck = last;
    face = true;
    hold();
  }

  private boolean awake() { return g.getSystemService(PowerManager.class).isInteractive(); }

  /**
   * HyperOS only looks at who is in front when a page opens or closes, not when a call asks for the sensor, and
   * WhatsApp asks 0.2 seconds after answering. So for a moment we keep opening and closing an empty page behind the
   * scenes, or the screen would flash dark at every answer.
   */
  private static final int NUDGING = 1500;
  private long until, sent;
  private int ticks;
  private final Runnable nudge = this::nudge;

  private boolean nudging() { return until > 0; }

  private void nudge() {
    long t = SystemClock.uptimeMillis();
    if (!call || !face || t > until) {
      until = 0;
      Log.i("HilariOS", ticks + " nudges");
      if (page != null && !page.top) hold();
      return;
    }
    m.postDelayed(nudge, 12);
    Page p = page;
    if (p == null) return;
    if (p.top) {
      ticks++;
      sent = t;
      try {
        p.startActivity(new Intent(p, Tick.class).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION));
        p.top = false;
      } catch (RuntimeException e) {
        until = 1;
        Log.w("HilariOS", "no nudge", e);
      }
    } else if (t - sent > 120) {
      sent = t;
      hold();
    }
  }

  /**
   * Android tells the black patch about every touch elsewhere, without saying where. The first one ends the nudging: a
   * touch makes HyperOS look again anyway, and the pages would only be in the way of taking the front back (a third of
   * quick touches got lost).
   */
  private final Runnable touched = this::touched;

  private void touched() {
    hold();
    m.removeCallbacks(sure);
    m.postDelayed(sure, 80);
  }

  /**
   * Another window has come to the front. Only a call screen gets our help: anywhere else you may want to type, and
   * the keyboard goes with the front.
   */
  void front(String p, String k) {
    boolean f = calls(k) && (talking || SystemClock.uptimeMillis() - over > 10000) || call && p.equals(stuck);
    if (!f && call && !screen(p, k)) return;
    boolean same = p.equals(last);
    last = p;
    if (!f && face && talking && same) {
      if (!m.hasCallbacks(leave)) m.postDelayed(leave, 900);
      return;
    } // from the call to a chat of the same app: it lets go of the sensor a moment later, until then the screen would
      // be dark
    m.removeCallbacks(leave);
    if (f == face) {
      if (f && page == null) hold();
      return;
    }
    face = f;
    if (!f) release();
    look();
  }

  private final Runnable leave = this::leave;

  private void leave() {
    if (!face) return;
    face = false;
    release();
    look();
  }

  void home() {
    m.post(() -> {
      last = null;
      m.removeCallbacks(leave);
      if (!face) return;
      face = false;
      release();
      look();
    });
  }

  private static boolean calls(String k) {
    String s = k.substring(k.lastIndexOf('.') + 1);
    return s.contains("InCall") || s.contains("Voip") || s.contains("CallActivity");
  }

  /** Dialogs and menus also report themselves, but they belong to the screen below. */
  private boolean screen(String p, String k) {
    try {
      g.getPackageManager().getActivityInfo(new ComponentName(p, k), 0);
      return true;
    } catch (PackageManager.NameNotFoundException e) {
      return false;
    }
  }

  private long held;

  /** when the last call ended: its screen may report itself once more, that is no new call */
  private long over = -10000;

  void hold() {
    if (!call || !face || id < 0 || !awake() || SystemClock.uptimeMillis() < quiet) return;
    held = SystemClock.uptimeMillis();
    try {
      g.startActivity(new Intent(g, Page.class)
                          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION
                              | Intent.FLAG_ACTIVITY_NO_USER_ACTION),
          ActivityOptions.makeBasic().setLaunchDisplayId(id).toBundle());
    } catch (RuntimeException e) {
      Log.w("HilariOS", "the page did not open", e);
    }
  }

  void release() {
    Page p = page;
    page = null;
    if (p != null) p.finishAndRemoveTask();
  }

  /**
   * A touch has brought the call back to the front. If that happens all the time, something else wants to be there:
   * give way.
   */
  private void lost() {
    if (!call || !face) return;
    long t = SystemClock.uptimeMillis();
    if (t - held < 60) {
      m.removeCallbacks(sure);
      m.postDelayed(sure, 60);
      return;
    } // being fetched to the front makes the page report this once itself
    if (took[n % took.length] > t - 5000) {
      Log.w("HilariOS", "giving way, something else wants the front");
      face = false;
      release();
      return;
    }
    took[n++ % took.length] = t;
    hold();
  }

  /**
   * Step aside, pass "back" on as soon as the call has the front, and return. Until it has arrived nothing may bring
   * our page back, or it would come round to us again. This takes longer than the sensor, so the screen flashes once.
   */
  private long backed, quiet;
  private boolean passing;
  private final Runnable pass = this::pass, again = () -> {
    quiet = 0;
    if (page == null) hold();
  };

  private void back() {
    long t = SystemClock.uptimeMillis();
    if (t - backed < 400) return;
    backed = t;
    quiet = t + 700;
    passing = true;
    until = 0;
    m.removeCallbacks(nudge);
    m.removeCallbacks(sure);
    release();
    m.postDelayed(pass, 400);
  }

  private void pass() {
    if (!passing) return;
    passing = false;
    m.removeCallbacks(pass);
    Log.i("HilariOS", "back passed on after " + (SystemClock.uptimeMillis() - backed) + " ms");
    g.act(AccessibilityService.GLOBAL_ACTION_BACK);
    m.removeCallbacks(again);
    m.postDelayed(again, 150);
  }

  private final Runnable sure = this::sure;

  private void sure() {
    if (page != null && !page.top && !nudging()) lost();
  }

  /** What we open during a call belongs on the real screen, not next to our page. */
  static ActivityOptions here(ActivityOptions o) {
    Ear e = self;
    if (e != null && e.call) o.setLaunchDisplayId(Display.DEFAULT_DISPLAY);
    return o;
  }

  /** The empty page on the second screen. */
  public static final class Page extends Activity {
    boolean top;

    @Override
    protected void onCreate(Bundle b) {
      super.onCreate(b);
      Ear e = self;
      if (e == null || !e.call || !e.face || getDisplay() == null
          || getDisplay().getDisplayId() == Display.DEFAULT_DISPLAY) {
        finishAndRemoveTask();
        return;
      }
      e.page = this;
      setVolumeControlStream(AudioManager.STREAM_VOICE_CALL);
    }

    @Override
    public void onTopResumedActivityChanged(boolean top) {
      this.top = top;
      Ear e = self;
      if (!top && e != null && e.page == this && !isFinishing() && !e.nudging()) e.lost();
    }

    @Override
    public void onWindowFocusChanged(boolean on) {
      if (!on) aside();
    }

    @Override
    protected void onStop() {
      super.onStop();
      aside();
    }

    private void aside() {
      Ear e = self;
      if (e != null && e.passing) e.m.postDelayed(e.pass, 10);
    }

    /** Android sends "back" to whoever is in front, but it was meant for the call. */
    @Override
    public void onBackPressed() {
      Ear e = self;
      if (e != null && e.page == this) e.back();
    }

    @Override
    protected void onDestroy() {
      super.onDestroy();
      aside();
      Ear e = self;
      if (e != null && e.page == this) e.page = null;
    }
  }

  /** Opens and is gone again, see nudge(). */
  public static final class Tick extends Activity {
    @Override
    protected void onCreate(Bundle b) {
      super.onCreate(b);
      finish();
    }
  }

  /** The button in the control centre. */
  public static final class Button extends TileService {
    @Override
    public void onStartListening() {
      show();
    }

    @Override
    public void onClick() {
      set(this, !on(this));
      show();
    }

    private void show() {
      Tile t = getQsTile();
      if (t == null) return;
      boolean o = on(this);
      t.setState(o ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
      t.setSubtitle(o ? "Ear sensor ignored" : "Ear sensor in use");
      t.updateTile();
    }
  }
}

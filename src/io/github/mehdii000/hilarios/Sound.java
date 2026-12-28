package io.github.mehdii000.hilarios;

import android.content.*;
import android.media.*;
import android.media.session.MediaController;
import android.os.*;
import android.util.Log;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * The only one here who knows how loud it is and where it plays. The bar beside the keys (Volume.java) and the Control
 * Centre both show what is in here and both bring their wishes here. Android keeps a volume of its own for every way
 * out: speaker, wired, Bluetooth. So a step means nothing without the device it was meant for. Every wish carries it,
 * and is thrown away if something else plays by then: what was right for the loudspeaker must never go into the
 * headphones that have just been connected. Android does not announce such a change as a change of the volume; there is
 * a word of its own for it (DEVICES), which only the system sends. Nothing is watched unless somebody shows it. What is
 * known belongs to the motion thread. Android is asked on a thread of its own, so that no key waits behind an app that
 * is just starting; it goes away again after some seconds.
 */
final class Sound {
  /** What there is to be loud: Android's numbers, and what plays on another device in the network (Cast). */
  static final int CALL = AudioManager.STREAM_VOICE_CALL, RING = AudioManager.STREAM_RING,
                   MUSIC = AudioManager.STREAM_MUSIC, ALARM = AudioManager.STREAM_ALARM, FAR = 7, KINDS = 8;
  private static final int[] OURS = {CALL, RING, MUSIC, ALARM};
  /** a call over a Bluetooth headset has a volume of its own, without a name in the SDK */
  private static final int HEADSET = 6;
  private static final String CHANGED = "android.media.VOLUME_CHANGED_ACTION",
                              DEVICES = "android.media.STREAM_DEVICES_CHANGED_ACTION";
  private static final AudioAttributes
      PLAY = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build(),
      TALK = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).build();

  /** How it is at one moment. */
  static final class State {
    final int[] now = new int[KINDS], most = new int[KINDS], low = new int[KINDS];
    /** what the keys mean */
    int usual = MUSIC;
    /** what it comes out of */
    int type = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, id;
    /** and media: in a call that can be something else than the call */
    int play;
    String name = "";
    MediaController far;
    private int wish;
    {
      Arrays.fill(most, 15);
    }

    float level(int k) { return Scene.cl(now[k] / (float) most[k]); }

    /** Of the phone itself. */
    boolean inside() {
      return type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER || type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE
          || type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE;
    }

    boolean air() { return Sound.air(type) >= 0; }

    private boolean same(State o) {
      return id == o.id && play == o.play && type == o.type && usual == o.usual && one(far, o.far);
    }

    /** The device this kind of sound comes out of. */
    private int from(int k) { return k == CALL ? id : play; }
  }

  /** The same device in the network? Android hands out a new controller for it every now and then. */
  private static boolean one(MediaController a, MediaController b) {
    return a == b || a != null && b != null && a.getSessionToken().equals(b.getSessionToken());
  }

  private static final class Wish {
    int no, kind, step, id, type;
    MediaController far;

    boolean fits(State s) { return kind == FAR ? one(far, s.far) : s.from(kind) == id; }
  }

  private final Gestures g;
  private final AudioManager a;
  private final ThreadPoolExecutor line =
      new ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> new Thread(r, "sound"));
  {
    line.allowCoreThreadTimeOut(true);
  }

  /** Motion thread. way = counts every change of what plays and where. */
  State at = new State();
  int way;
  private final List<Runnable> ears = new ArrayList<>();

  /**
   * Motion thread: where the newest wish waits, and the last one there was. A key takes a new place, so that
   * everything happens in the order it was meant.
   */
  private AtomicReference<Wish> next = new AtomicReference<>();
  private Wish last;
  private final AtomicBoolean asked = new AtomicBoolean();
  /** Every wish has a number. An answer that does not know the last one yet is old. */
  private int wishes;
  /** sound thread: the last one that was carried out, and what the last key was about */
  private int done, meant;
  private MediaController meantFar;

  Sound(Gestures g) {
    this.g = g;
    a = g.getSystemService(AudioManager.class);
  }

  private void run(Runnable r) {
    line.execute(() -> {
      try {
        r.run();
      } catch (RuntimeException e) {
        Log.w("HilariOS", "volume", e);
      }
    });
  }

  // ---- who wants to know
  // ---------------------------------------------------------------------------------------------
  /** r is called on the motion thread whenever something is different, for as long as it is on screen. */
  void watch(Runnable r) {
    if (!ears.contains(r)) ears.add(r);
    if (ears.size() == 1) run(() -> listen(true));
    ask();
  }

  void deaf(Runnable r) {
    if (ears.remove(r) && ears.isEmpty()) {
      g.ui.removeCallbacks(again);
      run(() -> listen(false));
    }
  }

  /** Any thread. */
  void ask() {
    if (asked.compareAndSet(false, true))
      run(() -> {
        asked.set(false);
        State s = look();
        g.ui.post(() -> take(s));
      });
  }

  /** Something else is played now, or no longer. Motion thread. */
  void changed() {
    if (!ears.isEmpty()) ask();
  }

  private final Runnable again = this::ask;
  private boolean listening;
  private final BroadcastReceiver said = new BroadcastReceiver() {
    public void onReceive(Context c, Intent i) {
      ask();
      if (DEVICES.equals(i.getAction())) late();
    }
  };

  /**
   * A device has come or gone. Android sorts out where things play now, and a Bluetooth headset says a moment later
   * how loud it is.
   */
  private final AudioDeviceCallback plugs = new AudioDeviceCallback() {
    public void onAudioDevicesAdded(AudioDeviceInfo[] d) {
      ask();
      late();
    }
    public void onAudioDevicesRemoved(AudioDeviceInfo[] d) {
      ask();
      late();
    }
  };

  private void late() {
    g.ui.removeCallbacks(again);
    if (ears.isEmpty()) return;
    g.ui.postDelayed(again, 300);
    g.ui.postDelayed(again, 1000);
  }

  private final AudioManager.OnModeChangedListener calls = m -> ask();
  private final AudioManager.OnCommunicationDeviceChangedListener talks = d -> ask();

  private void listen(boolean yes) {
    if (yes == listening) return;
    listening = yes;
    if (yes) {
      IntentFilter f = new IntentFilter(CHANGED);
      f.addAction(DEVICES);
      f.addAction(AudioManager.RINGER_MODE_CHANGED_ACTION);
      g.registerReceiver(said, f, null, g.ui, Context.RECEIVER_EXPORTED);
      a.registerAudioDeviceCallback(plugs, g.ui);
      a.addOnModeChangedListener(g.ui::post, calls);
      a.addOnCommunicationDeviceChangedListener(g.ui::post, talks);
      return;
    }
    try {
      g.unregisterReceiver(said);
    } catch (RuntimeException e) {
    }
    a.unregisterAudioDeviceCallback(plugs);
    a.removeOnModeChangedListener(calls);
    a.removeOnCommunicationDeviceChangedListener(talks);
  }

  void take(State s) {
    if (s == null) {
      late();
      return;
    }
    boolean other = !s.same(at);
    if (s.wish != wishes) {
      if (!other) return;
      if (last != null && last.fits(s))
        s.now[last.kind] = last.step; /* on its way, and still meant for what plays there */
    }
    boolean news = other || !Arrays.equals(s.now, at.now) || !Arrays.equals(s.most, at.most);
    if (other) {
      way++;
      if (s.type != at.type) Log.i("HilariOS", "volume: plays on " + s.type);
    }
    at = s;
    if (s.air() && !looks.containsKey(s.name)) shape(s.name);
    if (news)
      for (Runnable r : new ArrayList<>(ears))
        r.run();
  }

  // ---- asking Android
  // ------------------------------------------------------------------------------------------------
  private boolean call() {
    int m = a.getMode();
    return m == AudioManager.MODE_IN_CALL || m == AudioManager.MODE_IN_COMMUNICATION;
  }

  /** Where it plays, or would play. Of several the one outside: messages also come out of the phone itself then. */
  private AudioDeviceInfo out(boolean call) {
    AudioDeviceInfo in = null;
    for (AudioDeviceInfo d : a.getAudioDevicesForAttributes(call ? TALK : PLAY)) {
      State s = new State();
      s.type = d.getType();
      if (!s.inside()) return d;
      if (in == null) in = d;
    }
    return in != null ? in : hidden(call);
  }

  /**
   * Android said "nowhere", and means Bluetooth: it looks for the address of the headphones in a second list, but
   * hides it from apps without the Bluetooth permission in one of the two, so they never match
   * (AudioManager.getAudioDevicesForAttributes, seen on Android 15). Only the headphones in use are among the devices,
   * so they can be found by their kind.
   */
  private AudioDeviceInfo hidden(boolean call) {
    AudioDeviceInfo best = null, own = null;
    int far = AIR.length;
    if (call) {
      AudioDeviceInfo d = a.getCommunicationDevice();
      if (d != null && air(d.getType()) >= 0) return d;
    }
    for (AudioDeviceInfo d : a.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
      int t = d.getType(), n = air(t);
      if (t == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) own = d;
      if (n < 0 || t == (call ? AudioDeviceInfo.TYPE_BLUETOOTH_A2DP : AudioDeviceInfo.TYPE_BLUETOOTH_SCO) || n >= far)
        continue;
      best = d;
      far = n;
    }
    return best != null ? best : own;
  }

  /** What Bluetooth can be, the likeliest first. */
  private static final int[] AIR = {AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
      AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_HEARING_AID, AudioDeviceInfo.TYPE_BLE_SPEAKER,
      AudioDeviceInfo.TYPE_BLE_BROADCAST};

  private static int air(int type) {
    for (int i = 0; i < AIR.length; i++)
      if (AIR[i] == type) return i;
    return -1;
  }

  private static int stream(int kind, int type) {
    return kind == CALL && type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ? HEADSET : kind;
  }

  private int id(boolean call) {
    AudioDeviceInfo d = out(call);
    return d == null ? 0 : d.getId();
  }

  /**
   * The devices are asked again at the end: what was read while they changed belongs to none of them. Null = they do
   * not stop changing, so nobody knows.
   */
  private State look() {
    for (int n = 0; n < 4; n++) {
      State s = once();
      boolean c = call();
      if (id(c) == s.id && (!c || id(false) == s.play)) return s;
    }
    return null;
  }

  private State once() {
    State s = new State();
    s.wish = done;
    boolean call = call();
    MediaController f = call ? null : Notices.far;
    MediaController.PlaybackInfo i = f == null ? null : f.getPlaybackInfo();
    if (i != null && i.getMaxVolume() > 0) {
      s.far = f;
      s.usual = FAR;
      s.now[FAR] = i.getCurrentVolume();
      s.most[FAR] = i.getMaxVolume();
    } else if (call) s.usual = CALL;
    AudioDeviceInfo d = out(call);
    if (d != null) {
      s.type = d.getType();
      s.id = d.getId();
      if (s.air()) s.name = String.valueOf(d.getProductName());
    }
    s.play = call ? id(false) : s.id;
    for (int k : OURS) {
      int n = stream(k, s.type);
      s.low[k] = a.getStreamMinVolume(n);
      s.most[k] = Math.max(1, a.getStreamMaxVolume(n));
      s.now[k] = a.getStreamVolume(n);
    }
    return s;
  }

  // ---- wishes
  // --------------------------------------------------------------------------------------------------------
  /** The nearest step there is. An alarm, for example, cannot be made silent. */
  float step(int k, float v) { return Math.max(at.low[k], Math.round(Scene.cl(v) * at.most[k])) / (float) at.most[k]; }

  /** A finger is on a slider. It is faster than Android, so only the newest wish counts. Motion thread. */
  void set(int k, float v) {
    if (k == FAR && at.far == null) return;
    int step = Math.max(at.low[k], Math.round(Scene.cl(v) * at.most[k]));
    if (step == at.now[k]) return;
    at.now[k] = step;
    Wish w = new Wish();
    w.no = ++wishes;
    w.kind = k;
    w.step = step;
    w.id = at.from(k);
    w.type = at.type;
    w.far = at.far;
    last = w;
    AtomicReference<Wish> here = next;
    if (here.getAndSet(w) == null) run(() -> tell(here.getAndSet(null)));
  }

  /** Whatever happens to it, it counts as answered then, or the slider would believe nothing any more. */
  private void tell(Wish w) {
    if (w == null) return;
    try {
      MediaController f = Notices.far;
      if (w.kind == FAR ? !one(f, w.far) : id(w.kind == CALL && call()) != w.id)
        Log.i("HilariOS", "volume: something else plays by now, left alone");
      else put(w.kind, w.step, w.type, f);
    } catch (RuntimeException e) {
      Log.w("HilariOS", "volume", e);
    }
    done = w.no;
    State s = look();
    if (w.kind == FAR) g.ui.postDelayed(again, SURE);
    g.ui.post(() -> take(s));
  }

  /**
   * What plays elsewhere answers late. For a second Android itself says what was asked for, after that what is true.
   */
  private static final int SURE = 1200;

  private void put(int k, int step, int type, MediaController far) {
    if (k == FAR) {
      far.setVolumeTo(step, 0);
      return;
    }
    int n = stream(k, type);
    if (a.getStreamVolume(n) != step) a.setStreamVolume(n, step, 0);
  }

  /**
   * Motion thread. first = what it is about and where it goes, before Android has done it (that takes up to 20 ms);
   * done = and how it really went: moved = it did make a difference.
   */
  interface Pressed {
    void first(int kind, State at, float to);
    void done(int kind, boolean moved);
  }

  /**
   * One press of a key: a sixteenth, like on an iPhone, but at least one step. kind = -1: whatever suits. Counted from
   * how it really is, so it can never be a leap. again = the key is still held: that ends as soon as something rings or
   * somebody else is to be heard than at first; then done says -1. It always says something.
   */
  void press(int kind, int dir, boolean again, Pressed then) {
    next = new AtomicReference<>();
    run(() -> {
      State is = null;
      int k = -1, was = 0;
      boolean blind = false;
      try {
        State s = look();
        if (s == null) return;
        int q = kind < 0 || kind == FAR && s.far == null ? s.usual : kind;
        MediaController f = q == FAR ? s.far : null;
        if (again && (!mine(g.shooting) || q != meant || !one(f, meantFar))) return;
        meant = q;
        meantFar = f;
        k = q;
        was = s.now[k];
        int to = Math.max(s.low[k], Math.min(s.most[k], was + dir * Math.max(1, Math.round(s.most[k] / 16f))));
        float v = to / (float) s.most[k];
        g.ui.post(() -> then.first(q, s, v));
        if (to == was) {
          is = s;
          return;
        }
        if ((k == MUSIC || k == CALL) && Math.abs(to - was) == 1 && s.most[k] <= 25)
          a.adjustStreamVolume(stream(k, s.type), dir > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER,
              0); // "one up": if other headphones have come in this very moment, it is one up there, never a leap
        else if (f != null && f.getPlaybackInfo().getVolumeControl() == VolumeProvider.VOLUME_CONTROL_RELATIVE) {
          f.adjustVolume(dir, 0);
          blind = true;
        } /* it only knows louder and quieter */ else
          put(k, to, s.type, f);
        is = look();
        if (f != null) g.ui.postDelayed(this.again, SURE);
      } finally {
        State n = is;
        int q = k;
        boolean moved = blind || n != null && n.now[q] != was;
        g.ui.post(() -> {
          if (n != null) take(n);
          then.done(q, moved);
        });
      }
    });
  }

  /**
   * May the volume keys be ours right now? Not while something rings (they silence it) or an alarm sounds (they are
   * its snooze), and not while a camera is open, unless there is a call: then they are its shutter. Main thread, asks
   * Android directly, as the key waits for the answer.
   */
  boolean mine(boolean camera) {
    int m = a.getMode();
    if (m == AudioManager.MODE_RINGTONE || a.isVolumeFixed() || camera && m == AudioManager.MODE_NORMAL) return false;
    for (AudioPlaybackConfiguration c : a.getActivePlaybackConfigurations()) {
      int u = c.getAudioAttributes().getUsage();
      if (u == AudioAttributes.USAGE_ALARM || u == AudioAttributes.USAGE_NOTIFICATION_RINGTONE) return false;
    }
    return true;
  }

  // ---- how it looks
  // --------------------------------------------------------------------------------------------------
  /** The symbol for this kind of sound at this height: what it comes out of, and for the phone itself how loud. */
  int sign(int k, float v) {
    if (k == RING) return v <= 0 ? Signs.SILENT : Signs.BELL;
    if (k == ALARM) return Signs.ALARM;
    if (k == FAR) return Signs.OUT;
    if (at.inside()) return k == CALL ? Signs.CALL : Signs.SOUND + (v < .02f ? 0 : v < .34f ? 1 : v < .67f ? 2 : 3);
    switch (at.type) {
      case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
      case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
      case AudioDeviceInfo.TYPE_BLE_HEADSET:
        return looks.getOrDefault(at.name, Signs.HEAD);
      case AudioDeviceInfo.TYPE_BLE_SPEAKER:
      case AudioDeviceInfo.TYPE_USB_DEVICE:
      case AudioDeviceInfo.TYPE_LINE_ANALOG:
      case AudioDeviceInfo.TYPE_LINE_DIGITAL:
      case AudioDeviceInfo.TYPE_AUX_LINE:
      case AudioDeviceInfo.TYPE_DOCK:
      case AudioDeviceInfo.TYPE_DOCK_ANALOG:
        return Signs.BOX;
      case AudioDeviceInfo.TYPE_BUS:
        return Signs.CAR;
      case AudioDeviceInfo.TYPE_HDMI:
      case AudioDeviceInfo.TYPE_HDMI_ARC:
      case AudioDeviceInfo.TYPE_HDMI_EARC:
      case AudioDeviceInfo.TYPE_REMOTE_SUBMIX:
      case AudioDeviceInfo.TYPE_IP:
        return Signs.OUT;
      default:
        return Signs.HEAD;
    }
  }

  /**
   * Headphones, a loudspeaker or a car? Android only says "Bluetooth", the helper knows. Kept in memory only, and
   * asked once for each. Until it answers they are headphones.
   */
  private final Map<String, Integer> looks = new HashMap<>();

  private void shape(String name) {
    looks.put(name, Signs.HEAD);
    Control.air.execute(() -> {
      Bundle b = null;
      try {
        b = g.getContentResolver().call("io.github.mehdii000.hilarios.radio", "devices", null, null);
      } catch (RuntimeException e) {
      }
      String[] n = b == null ? null : b.getStringArray("name");
      int[] kind = b == null ? null : b.getIntArray("kind"), on = b == null ? null : b.getIntArray("state");
      boolean[] able = b == null ? null : b.getBooleanArray("able");
      if (n == null || kind == null || on == null || able == null) return;
      int is = -1, only = -1, all = 0;
      for (int i = 0; i < n.length; i++)
        if (on[i] == 2 && able[i]) {
          if (name.equals(n[i])) is = kind[i];
          only = kind[i];
          all++;
        }
      int k = is >= 0 ? is : all == 1 ? only : -1;
      if (k < 0) return;
      int s = Big.sign(k);
      g.ui.post(() -> {
        if (s == Signs.HEAD || s == Signs.BLUE) return;
        looks.put(name, s);
        way++;
        for (Runnable r : new ArrayList<>(ears))
          r.run();
      });
    });
  }
}

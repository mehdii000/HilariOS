package io.github.mehdii000.hilarios;

import android.accessibilityservice.AccessibilityService;
import android.app.UiModeManager;
import android.content.*;
import android.graphics.ColorFilter;
import android.media.AudioManager;
import android.nfc.NfcAdapter;
import android.os.SystemClock;
import android.provider.Settings;
import java.util.*;

/**
 * Everything the control centre can hold, one entry each. Something new needs: a number in Control, an entry here, and
 * a symbol in Signs. It then shows up by itself under "Add a Control", in all sizes, and in the readings. is, says,
 * does and has run on the slow thread unless noted; press and what it calls on the motion thread.
 */
final class Module {
  /** A symbol, in three sizes. The others look like nothing else and have one size. */
  static final int BUTTON = 0, LINKS = 1, PLAYER = 2, SLIDER = 3;
  interface Ask {
    boolean is(Control c);
  }
  interface Say {
    String of(Control c);
  }
  /** on = what it is to be from now on, part = which part of it was touched (Control.act) */
  interface Press {
    void go(Control c, boolean on, int part);
  }

  /**
   * Made big, some have four round buttons, like the block with the connections: the first is the module itself. word
   * = a few letters instead of a symbol.
   */
  static final class Quick {
    final int sign;
    final String word;
    final Ask is;
    final Press press;
    final Control.Tile t = new Control.Tile();

    Quick(int sign, String word, Ask is, Press press) {
      this.sign = sign;
      this.word = word;
      this.is = is;
      this.press = press;
    }
  }

  Quick[] four;

  private Module four(Quick... q) {
    four = q;
    return this;
  }

  private static Quick quick(int sign, Ask is, Press p) { return new Quick(sign, null, is, p); }

  private static Quick quick(String word, Ask is, Press p) { return new Quick(-1, word, is, p); }

  /** Takes a second or two, and says so meanwhile. */
  boolean slow;

  private Module slow() {
    slow = true;
    return this;
  }

  /** Cannot be on or off and has no menu: a plain button (and no app). */
  boolean plain() { return cn == null && is == null && says == null && menu == 0; }

  /** its colour, for the light in the glass (Control.spill) */
  ColorFilter light;
  float shine;
  final int n;
  final String key;
  String name;
  int kind = BUTTON, w = 1, h = 1, sign;

  /** its symbol and the colour of it when it is on */
  int lit, col = Control.WHITE;
  float size = 92;

  /** by how many degrees the symbol turns when it is switched, 0 = it only grows a little */
  float swing;

  /** On two lines when it is wide. two = null: how it is right now. */
  String one, two;
  /** Is it on? */
  Ask is;
  /** what it says instead of On and Off */
  Say says;
  Press press;
  /** what a longer touch opens (Big) */
  int menu;
  /** the setting to watch while the panel is open: "g", "s" or "u" for global, secure, system, and its name */
  String watch;
  /** not every phone has it */
  Ask has;
  Scene.Item app;

  private Module(int n, String key, String name, int sign) {
    this.n = n;
    this.key = key;
    this.name = one = name;
    this.sign = lit = sign;
  }

  private Module look(int col, float size, float swing) {
    this.col = col;
    this.size = size;
    this.swing = swing;
    return this;
  }

  private Module kind(int k, int w, int h) {
    kind = k;
    this.w = w;
    this.h = h;
    return this;
  }

  private Module wide(String one, String two) {
    this.one = one;
    this.two = two;
    return this;
  }

  private Module is(String watch, Ask a) {
    this.watch = watch;
    is = a;
    return this;
  }

  private Module press(Press p) {
    press = p;
    return this;
  }

  private Module lit(int s) {
    lit = s;
    return this;
  }

  private Module menu(int page) {
    menu = page;
    return this;
  }

  private Module says(Say s) {
    says = s;
    return this;
  }

  private Module has(Ask a) {
    has = a;
    return this;
  }

  boolean fits(int w, int h) {
    return kind == BUTTON ? w == 1 && h == 1 || w == 2 && h <= 2 && h > 0 : w == this.w && h == this.h;
  }

  /** By number. The last ones are free for apps. */
  static final Module[] ALL = new Module[Control.MOST];

  private static Quick way(int sign, int way) { return quick(sign, c -> c.way(way), (c, on, k) -> c.way(way, on)); }

  private static Quick span(String word, int ms) { return quick(word, c -> c.sleeps(ms), (c, on, k) -> c.sleep(ms)); }

  private static Module add(int n, String key, String name, int sign) {
    return ALL[n] = new Module(n, key, name, sign);
  }

  static {
    add(Control.LINKS, "links", "Connections", Signs.HOT)
        .kind(LINKS, 2, 2)
        .press((c, on, k) -> c.big.show(Big.NET, Control.LINKS))
        .menu(Big.NET); /* the glass between its four buttons: all of it gets bigger */
    add(Control.PLANE, "plane", "Airplane Mode", Signs.PLANE)
        .look(Control.ORANGE, 92, 0)
        .wide("Airplane", "Mode")
        .is("g airplane_mode_on", c -> c.global("airplane_mode_on") != 0)
        .press(
            (c, on, k) -> c.trip(Settings.ACTION_AIRPLANE_MODE_SETTINGS, Settings.Global.getUriFor("airplane_mode_on")))
        .menu(Big.NET);
    add(Control.DATA, "data", "Cellular Data", Signs.DATA)
        .look(Control.GREEN, 92, 0)
        .wide("Cellular", null)
        .is("g mobile_data", c -> c.global("mobile_data") != 0 && c.global("airplane_mode_on") == 0)
        .press((c, on, k) -> c.data(on))
        .menu(Big.NET);
    add(Control.WIFI, "wifi", "Wi-Fi", Signs.WIFI)
        .look(Control.SKY, 98, 0)
        .is("g wifi_on",
            c -> {
              int w = c.global("wifi_on");
              return w == 1 || w == 2;
            })
        .press((c, on, k) -> c.radio(Control.WIFI, "wifi", on, Settings.ACTION_WIFI_SETTINGS))
        .menu(Big.NETS);
    add(Control.BLUE, "blue", "Bluetooth", Signs.BLUE)
        .look(Control.SKY, 92, 0)
        .is("g bluetooth_on",
            c -> {
              int b = c.global("bluetooth_on");
              return b == 1 || b == 2;
            })
        .press((c, on, k) -> c.radio(Control.BLUE, "bluetooth", on, Settings.ACTION_BLUETOOTH_SETTINGS))
        .menu(Big.BLUES);
    add(Control.HOT, "hot", "Personal Hotspot", Signs.HOT)
        .look(Control.GREEN, 102, 0)
        .wide("Personal", "Hotspot")
        .is(null, Switches::hotspot)
        .press((c, on, k) -> c.hotspot(on))
        .slow();
    add(Control.VPN, "vpn", "VPN", Signs.VPN).press((c, on, k) -> c.vpn()).menu(Big.VPN).has(c -> !c.tunnels.isEmpty());
    add(Control.MUSIC, "music", "Now Playing", Signs.NOTE)
        .kind(PLAYER, 2, 2)
        .press((c, on, k) -> c.play(k))
        .menu(Big.MUSIC);
    add(Control.TURN, "turn", "Rotation Lock", Signs.TURN)
        .look(Control.RED, 110, -46)
        .lit(Signs.LOCKED)
        .wide("Rotation", "Lock")
        .is("u accelerometer_rotation", c -> c.system("accelerometer_rotation", 1) == 0)
        .press((c, on, k) -> {
          int side = c.side();
          c.ask(Control.TURN, on, () -> {
            if (on) c.put("user_rotation", side);
            c.put("accelerometer_rotation", on ? 0 : 1);
          });
        });
    add(Control.BELL, "bell", "Silent Mode", Signs.BELL)
        .look(Control.RED, 96, 24)
        .lit(Signs.SILENT)
        .wide("Silent", "Mode")
        .is(null, c -> c.g.getSystemService(AudioManager.class).getRingerMode() != AudioManager.RINGER_MODE_NORMAL)
        .press((c, on, k) -> c.ring(on ? AudioManager.RINGER_MODE_VIBRATE : AudioManager.RINGER_MODE_NORMAL))
        .menu(Big.RING);
    add(Control.MOON, "moon", "Do Not Disturb", Signs.MOON)
        .kind(BUTTON, 2, 1)
        .look(Control.INDIGO, 92, 0)
        .wide("Do Not", "Disturb")
        .is("g zen_mode", c -> c.global("zen_mode") != 0)
        .press((c, on, k) -> {
          if (k == 1) c.quiet(on, Quiet.OPEN);
          else c.big.show(Big.QUIET, Control.MOON);
        })
        .menu(Big.QUIET)
        .four(way(Signs.MOON, Quiet.OPEN), way(Signs.HOUR, Quiet.HOUR), way(Signs.EVENING, Quiet.EVENING),
            way(Signs.MORNING, Quiet.MORNING));
    add(Control.LIGHT, "light", "Brightness", Signs.SUN)
        .kind(SLIDER, 1, 2)
        .is("u screen_brightness", c -> false)
        .menu(Big.LIGHT);
    add(Control.SOUND, "sound", "Volume", Signs.SOUND + 3).kind(SLIDER, 1, 2).menu(Big.SOUND);
    add(Control.TORCH, "torch", "Flashlight", Signs.TORCH)
        .look(Control.SKY, 98, 0)
        .is(null, c -> Lamp.on)
        .press((c, on, k) -> c.ask(Control.TORCH, on, () -> Lamp.set(c.g, on)));
    add(Control.TIMER, "timer", "Timer", Signs.TIMER)
        .look(Control.WHITE, 104, 0)
        .press((c, on, k) -> c.big.dial(30))
        .menu(Big.CLOCK)
        .four(quick(Signs.TIMER, null, (c, on, k) -> c.big.dial(30)), quick("1", null, (c, on, k) -> c.big.dial(4)),
            quick("5", null, (c, on, k) -> c.big.dial(20)), quick("15", null, (c, on, k) -> c.big.dial(30)));
    add(Control.CALC, "calc", "Calculator", Signs.CALC)
        .press(
            (c, on,
                k) -> c.app(Control.CALC, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR)));
    add(Control.CAMERA, "camera", "Camera", Signs.CAMERA)
        .press((c, on, k) -> c.camera(0))
        .menu(Big.CAMERA)
        .four(quick(Signs.CAMERA, null, (c, on, k) -> c.camera(0)),
            quick(Signs.SELFIE, null, (c, on, k) -> c.camera(1)), quick(Signs.VIDEO, null, (c, on, k) -> c.camera(2)),
            quick(Signs.SCAN, null, (c, on, k) -> c.camera(3)));
    add(Control.SCAN, "scan", "Scan Code", Signs.SCAN).press((c, on, k) -> c.camera(3));
    add(Control.CALLS, "calls", "Screen On in Calls", Signs.CALLS)
        .kind(BUTTON, 2, 1)
        .look(Control.GREEN, 92, 0)
        .wide("Screen On", "in Calls")
        .is(null, c -> Ear.on(c.g))
        .press((c, on, k) -> c.ask(Control.CALLS, on, () -> Ear.set(c.g, on)));
    add(Control.SAVER, "saver", "Low Power Mode", Signs.SAVER)
        .look(0xFFE0A800, 98, 0)
        .wide("Low Power", "Mode")
        .is("g low_power", c -> c.global("low_power") != 0)
        .press((c, on, k)
                   -> c.ask(Control.SAVER, on,
                       () -> Settings.Global.putInt(c.g.getContentResolver(), "low_power", on ? 1 : 0)))
        .menu(Big.SAVE);
    add(Control.DARK, "dark", "Dark Mode", Signs.DARK)
        .look(Control.INK, 92, 180)
        .is(null, c -> c.g.getSystemService(UiModeManager.class).getNightMode() == UiModeManager.MODE_NIGHT_YES)
        .press((c, on, k)
                   -> c.trip(Settings.ACTION_DISPLAY_SETTINGS /* its two pictures are the first thing there; the page
                                                                 called "dark theme" has the timetable on HyperOS */
                       ,
                       Settings.Secure.getUriFor("ui_night_mode")));
    add(Control.NIGHT, "night", "Night Shift", Signs.NIGHT)
        .look(Control.ORANGE, 98, 45)
        .is("s night_display_activated", c -> c.secure("night_display_activated") == 1)
        .press((c, on, k)
                   -> c.ask(Control.NIGHT, on,
                       () -> Settings.Secure.putInt(c.g.getContentResolver(), "night_display_activated", on ? 1 : 0)));
    add(Control.AUTO, "auto", "Auto-Brightness", Signs.AUTO)
        .look(Control.SKY, 98, 0)
        .wide("Auto-", "Brightness")
        .is("u screen_brightness_mode", c -> c.system("screen_brightness_mode", 0) == 1)
        .press((c, on, k) -> c.ask(Control.AUTO, on, () -> c.put("screen_brightness_mode", on ? 1 : 0)));
    add(Control.PLACE, "place", "Location", Signs.PLACE)
        .look(Control.SKY, 92, 0)
        .is("s location_mode", c -> c.secure("location_mode") != 0)
        .press((c, on, k) -> c.ask(Control.PLACE, on, () -> Switches.location(c.g, on)));
    add(Control.NFC, "nfc", "NFC", Signs.NFC)
        .look(Control.SKY, 92, 0)
        .is("g nfc_on", c -> Switches.nfc(c.g))
        .press((c, on, k) -> c.ask(Control.NFC, on, () -> Switches.nfc(c.g, on)))
        .has(c -> NfcAdapter.getDefaultAdapter(c.g) != null);
    add(Control.AWAKE, "awake", "Stay Awake", Signs.AWAKE)
        .look(Control.ORANGE, 92, 0)
        .wide("Stay", "Awake")
        .is(null, c -> c.g.awake)
        .press((c, on, k) -> {
          c.g.awake(on);
          c.ask(Control.AWAKE, on, () -> {});
        });
    add(Control.SLEEP, "sleep", "Auto-Lock", Signs.SLEEP)
        .look(Control.WHITE, 92, 0)
        .is("u screen_off_timeout", c -> false)
        .says(c -> Switches.span(c.system("screen_off_timeout", 60000)))
        .press((c, on, k) -> c.big.show(Big.SLEEP, Control.SLEEP))
        .menu(Big.SLEEP)
        .four(quick(Signs.SLEEP, null, (c, on, k) -> c.big.show(Big.SLEEP, Control.SLEEP)), span("1", 60000),
            span("5", 300000), span("10", 600000));
    add(Control.LOCK, "lock", "Lock Screen", Signs.LOCK)
        .wide("Lock", "Screen")
        .press((c, on, k) -> c.then(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN));
    add(Control.SHOT, "shot", "Screenshot", Signs.SHOT)
        .press((c, on, k) -> c.then(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT));
  }

  /**
   * An app the owner has put there: which one, what it is called and looks like (as soon as the app library is there),
   * and since when it is missing.
   */
  ComponentName cn;
  long lost;

  /** There are only so many places for apps. Motion thread. */
  private static Module app(String key) {
    ComponentName cn = ComponentName.unflattenFromString(key.substring(4));
    if (cn == null) return null;
    for (int n = Control.COUNT; n < ALL.length; n++)
      if (ALL[n] == null) {
        Module m = new Module(n, key, "", 0);
        m.cn = cn;
        m.press = (c, on, k) -> c.open(m);
        return ALL[n] = m;
      }
    return null;
  }

  static Module app(Scene.Item i) {
    Module m = of("app:" + i.cn.flattenToShortString());
    if (m != null) m.is(i);
    return m;
  }

  void is(Scene.Item i) {
    app = i;
    name = one = i.label == null ? "" : i.label;
    lost = 0;
  }

  /** Gives the places of apps back that are not in this arrangement. */
  static void tidy(String s) {
    for (int n = Control.COUNT; n < ALL.length; n++)
      if (ALL[n] != null && !s.contains(ALL[n].key + " ")) ALL[n] = null;
  }

  static void tidy(List<Grid.Place> l) {
    for (int n = Control.COUNT; n < ALL.length; n++) {
      Module m = ALL[n];
      if (m != null && l.stream().noneMatch(p -> p.m == m)) ALL[n] = null;
    }
  }

  static Module of(String key) {
    for (Module m : ALL)
      if (m != null && m.key.equals(key)) return m;
    return key.startsWith("app:") ? app(key) : null;
  }
}

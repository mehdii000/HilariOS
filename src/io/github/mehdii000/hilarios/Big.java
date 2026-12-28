package io.github.mehdii000.hilarios;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.*;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.*;
import java.util.*;
import java.util.Calendar;
import java.util.function.BooleanSupplier;

/**
 * What a longer touch on a button of the control centre opens: a big slider with three switches under it, all
 * connections, Wi-Fi networks, Bluetooth devices, the player, lists, and the dial for a timer. It grows out of its
 * button while the others make room, and a touch next to it sends it back. The same finger may go on at once: on a
 * slider it keeps sliding, over a list it chooses. Everything on the motion thread, like Control, which owns the
 * window, the glass and the switches.
 */
final class Big {
  static final int NET = 1, LIGHT = 2, SOUND = 3, MUSIC = 4, QUIET = 5, CAMERA = 6, DIAL = 7, CLOCK = 8, BLUES = 9,
                   RING = 10, SAVE = 11, NETS = 12, POWER = 13, SLEEP = 14, VPN = 15;

  /** where the sound comes out */
  static final int OUTS = 16;

  private static final int ROW = 0, CELL = 1, DOT = 2, BAR = 3, SEEK = 4, LOUD = 5, KEY = 6, PILL = 7, START = 8,
                           RULER = 9, SWITCH = 10, DEVICE = 11, FOOT = 12, WHITE = 0xFFFFFFFF, SOFT = 0xA6FFFFFF,
                           AMBER = 0xFFF89742;

  /**
   * One thing that can be touched. of = the switch it shows, at = where it is, from = where it comes from, more = what
   * a longer touch or a touch beside its round button does.
   */
  private static final class Part {
    int kind, sign, col = WHITE;
    Control.Tile of;
    String name = "", state = "";
    final RectF at = new RectF(), from = new RectF();
    Runnable tap, more;
    boolean own;
    BooleanSupplier on;
    final Spring press = new Spring(.24f, .60f);
  }

  private final Control c;
  private final Gestures g;
  private final List<Part> parts = new ArrayList<>();
  private int kind, source = -1;
  /** the last button this came out of that is really on the panel */
  int root = -1;
  /** 0 = still the button, 1 = all there */
  private final Spring t = new Spring(.40f, .80f);

  Big(Control c) {
    this.c = c;
    g = c.g;
  }

  boolean up() { return kind != 0 && t.to > .5f; }

  boolean shown() { return kind != 0; }

  /** On its way back, but still to be seen: nothing under it can be meant yet. */
  boolean leaving() { return kind != 0 && t.to < .5f && t.x > .15f; }

  /** How far the panel has made room. The dial leaves everything where it is, or brings it back after a list. */
  float covers() { return kind == 0 ? 0 : Scene.cl(kind == DIAL ? room.x : Math.max(room.x, t.x)); }

  private final Spring room = new Spring(.34f, 1);

  /** the cover is a little smaller while the music rests */
  private final Spring still = new Spring(.36f, .80f);

  /** This button has turned into the page, so the panel must not draw it as well. */
  boolean from(int n) {
    return n == source && (kind == LIGHT || kind == SOUND || kind == MUSIC)
        && (n == Control.LIGHT || n == Control.SOUND || n == Control.MUSIC);
  }

  /** One of the lists on one piece of glass. */
  private boolean list() { return kind == BLUES || kind == NETS || kind == OUTS; }

  /** Network and battery stay above these. */
  boolean line() { return kind == NET || list() || kind == SAVE || kind == MUSIC && !c.wide || kind == DIAL; }

  void reset() {
    off();
    g.ui.removeCallbacks(play);
    kind = 0;
    source = root = -1;
    parts.clear();
    t.set(0);
    room.set(0);
    was.clear();
    rolling = still0 = false;
    load(0);
  }

  void layout() {
    if (kind != 0) build();
  }

  void show(int p, int n) { show(p, n, c.where(n)); }

  /** The timer, already set. Where the ruler stands is counted in steps, see seconds(). */
  void dial(int step) {
    show(DIAL, Control.TIMER);
    if (kind == DIAL) {
      pos.set(step);
      mark = step;
      c.go();
    }
  }

  /** out = what it grows out of. From one page to the next the panel stays out of the way. */
  private final RectF out = new RectF();
  /** The page before this one fades instead of vanishing. */
  private final List<Part> was = new ArrayList<>();
  private int wasKind;
  private final Spring gone = new Spring(.24f, 1);

  private void show(int p, int n, RectF from) {
    if (g.shut && (p == BLUES || p == NETS || p == OUTS || p == VPN))
      return; /* on the lock screen: names are nobody else's business */
    off();
    float far = covers();
    was.clear();
    if (far > .5f && kind != DIAL) {
      was.addAll(parts);
      wasKind = kind;
      gone.set(1);
      gone.to = 0;
    }
    out.set(from);
    room.set(far);
    room.to = p == DIAL || far < .5f ? 0 : 1;
    still.set(c.playing(g.island.song()) ? 0 : 1);
    kind = p;
    source = n;
    if (c.there(n) || n == Control.POWER) root = n;
    if (list()) load(p);
    t.set(0);
    t.tune(.40f, p == DIAL ? .76f : .80f);
    t.to = 1;
    if (p == DIAL) {
      pos.set(30);
      mark = 30;
    }
    build();
    Log.i("HilariOS", "control centre: page " + p);
    if (list()) {
      spot();
      high.set(high.to);
      sc.to(0);
      peep.run();
    }
    if (p == SOUND) c.ask();
    if (p == MUSIC) {
      song();
      play.run();
    }
    g.stage.cool();
    c.go();
  }

  void shut() {
    if (kind == 0) return;
    off();
    t.tune(.34f, 1);
    t.to = room.to = 0;
    if (t.x > .9f && source >= 0)
      out.set(c.where(source)); /* back into its button, also if it came out of another page */
    g.ui.removeCallbacks(peep);
    watch(false);
    if (kind == SOUND && c.stream >= 0) c.choose(-1);
    c.go();
  }

  /** The finger has gone, or counts no longer. */
  void off() {
    g.ui.removeCallbacks(hold);
    if (hit != null) {
      if (hit.kind == BAR || hit.kind == LOUD) c.free(bar(hit));
      if (hit.of != null) hit.of.press.to = 0;
      hit.press.to = 0;
      hit = null;
    }
    roam = false;
  }

  boolean step(float dt) {
    if (kind == 0) return false;
    t.step(dt);
    boolean more = !t.rest(.0008f);
    if (kind != DIAL) {
      room.step(dt);
      more |= !room.rest(.002f);
    }
    if (!was.isEmpty()) {
      gone.step(dt);
      if (gone.rest(.01f)) was.clear();
      else more = true;
    }
    if (list()) {
      more |= sc.step(dt);
      high.step(dt);
      spot();
      more |= !high.rest(.3f);
    }
    for (Part p : parts) {
      p.press.step(dt);
      more |= !p.press.rest(.002f);
      if (p.own) {
        p.of.press.step(dt);
        p.of.on.step(dt);
        p.of.kick.step(dt);
        more |= !p.of.press.rest(.002f) | !p.of.on.rest(.002f) | !p.of.kick.rest(.004f);
      }
    }
    if (kind == DIAL) {
      pos.step(dt);
      room.step(dt);
      more |= !pos.rest(.002f) | !room.rest(.002f);
      tick();
    }
    if (kind == MUSIC) {
      still.to = c.playing(g.island.song()) ? 0 : 1;
      still.step(dt);
      more |= !still.rest(.002f);
    }
    if (t.to == 0 && t.x < .006f) {
      boolean back = kind == CLOCK;
      reset();
      if (back) c.go();
    }
    return more;
  }

  // ---- what there is ----------------------------------------------------------------------------------------------
  private Part add(int kind, int sign, Control.Tile of, String name, float l, float t, float r, float b) {
    Part p = new Part();
    p.kind = kind;
    p.sign = sign;
    p.name = name;
    p.of = of;
    if (of == null) {
      p.of = new Control.Tile();
      p.own = true;
    }
    p.at.set(l, t, r, b);
    p.from.set(source >= 0 ? out : p.at);
    parts.add(p);
    return p;
  }

  private void build() {
    parts.clear();
    float w = c.W, h = c.H, mid = w / 2;
    boolean wide = c.wide;
    switch (kind) {
      case NET: {
        cell(Control.PLANE, "Airplane Mode", 0, 0, 4, 1, false, 0);
        cell(Control.WIFI, "Wi-Fi", 0, 1, 2, 2, false, NETS);
        cell(Control.BLUE, "Bluetooth", 2, 1, 2, 2, false, BLUES);
        cell(Control.DATA, "Cellular Data", 0, wide ? 1 : 3, 2, 2, true, 0);
        cell(Control.HOT, "Hotspot", 2, wide ? 1 : 3, 2, 2, true, 0);
        List<String[]> l = c.tunnels;
        if (!l.isEmpty() && !g.shut)
          cell(Control.VPN, "VPN", 0, wide ? 0 : 5, 4, 1, true, 0).state =
              l.size() == 1 ? l.get(0)[1] : l.size() + " Apps";
        break;
      }
      case LIGHT:
      case SOUND: {
        boolean l = kind == LIGHT;
        float bw = wide ? 300 : 376, bt = wide ? 150 : 600, bb = wide ? h - 110 : 1600;
        add(BAR, 0, null, "", mid - bw / 2, bt, mid + bw / 2, bb);
        if (l) {
          dot(0, Signs.DARK, Control.INK, c.tiles[Control.DARK], "Dark Mode").tap = () -> c.act(Control.DARK, -1);
          Part n = dot(1, Signs.NIGHT, Control.ORANGE, c.tiles[Control.NIGHT], "Night Shift"),
               o = dot(2, Signs.AUTO, Control.SKY, c.tiles[Control.AUTO], "Auto-Brightness");
          n.tap = () -> c.act(Control.NIGHT, -1);
          o.tap = () -> c.act(Control.AUTO, -1);
        } else {
          boolean call = c.kind() == AudioManager.STREAM_VOICE_CALL;
          of(dot(0, call ? Signs.CALLS : Signs.NOTE, Control.SEA, null, call ? "Call" : "Media"),
              call ? AudioManager.STREAM_VOICE_CALL : AudioManager.STREAM_MUSIC);
          of(dot(1, Signs.BELL, Control.SEA, null, "Ringtone"), AudioManager.STREAM_RING);
          of(dot(2, Signs.ALARM, Control.SEA, null, "Alarm"), AudioManager.STREAM_ALARM);
        }
        break;
      }
      case MUSIC: {
        float l = wide ? mid - 780 : c.X0, t = wide ? 160 : 430,
              r = wide ? mid + 780 : l + 4 * Control.S + 3 * Control.GAP;
        card.set(l, t, r, wide ? t + 760 : t + 1548);
        float a = l + (wide ? 760 : 72), b = r - 72, y = t + (wide ? 0 : 740), m = (a + b) / 2;
        add(SEEK, 0, null, "", a, y + 300 - 46, b, y + 300 + 46);
        for (int i = 0; i < 3; i++) {
          int k = i;
          float x = m + (i - 1) * 210;
          Part p = add(KEY, i, null, "", x - 90, y + 462 - 80, x + 90, y + 462 + 80);
          p.tap = () -> c.key(k);
        }
        add(LOUD, 0, null, "", a + 66, y + 592 - 44, b - 66, y + 592 + 44);
        Part o = add(PILL, Signs.OUT, null, "Play On…", m - 190, y + 690 - 46, m + 190, y + 690 + 46);
        o.tap = c::output;
        break;
      }
      case QUIET: {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        how(row(Signs.MOON, "Do Not Disturb", 0, 4, null), Quiet.OPEN);
        how(row(Signs.HOUR, "For 1 Hour", 1, 4, null), Quiet.HOUR);
        int m = hour >= Quiet.EVE || hour < Quiet.MORN ? 2 : 3; /* whichever comes first */
        how(row(Signs.EVENING, hour < Quiet.EVE ? "Until This Evening" : "Until Tomorrow Evening", 5 - m, 4, null),
            Quiet.EVENING);
        how(row(Signs.MORNING, hour < Quiet.MORN ? "Until This Morning" : "Until Tomorrow Morning", m, 4, null),
            Quiet.MORNING);
        break;
      }
      case CAMERA: {
        int[] sign = {Signs.CAMERA, Signs.SELFIE, Signs.VIDEO, Signs.SCAN};
        String[] name = {"Take Photo", "Take Selfie", "Record Video", "Scan Code"};
        for (int i = 0; i < 4; i++) {
          int what = i;
          row(sign[i], name[i], i, 4, () -> c.camera(what));
        }
        break;
      }
      case BLUES:
      case NETS:
      case OUTS: {
        float top = wide ? 130 : 560;
        card.set(mid - 442, top, mid + 442, top);
        flip = null;
        if (kind != OUTS) {
          int n = kind == NETS ? Control.WIFI : Control.BLUE;
          flip = add(SWITCH, 0, c.tiles[n], "", card.right - 270, top, card.right, top + HEAD);
          flip.tap = () -> c.act(n, -1);
        }
        foot = add(FOOT, 0, null,
            kind == NETS        ? "Wi-Fi Settings…"
                : kind == BLUES ? "Bluetooth Settings…"
                                : "Bluetooth…",
            card.left, top, card.right, top);
        foot.tap = kind == NETS ? ()
            -> c.page(Settings.ACTION_WIFI_SETTINGS)
            : kind == BLUES
            ? ()
                  -> c.page(Settings.ACTION_BLUETOOTH_SETTINGS)
            : () -> show(BLUES, Control.BLUE, new RectF(foot.at));
        for (Dev d : devs)
          mine(d);
        break;
      }
      case RING: {
        Part a = row(Signs.BELL, "Ring", 0, 4, null), b = row(Signs.SHAKE, "Vibrate", 1, 4, null);
        for (Part p : new Part[] {a, b}) {
          int how = p == b ? AudioManager.RINGER_MODE_VIBRATE : AudioManager.RINGER_MODE_NORMAL;
          p.col = p == b ? Control.RED : Control.SKY;
          p.on = () -> c.ringer == how;
          p.of.on.set(p.on.getAsBoolean() ? 1 : 0);
          p.tap = () -> {
            g.tap(Buzz.TAP);
            if (!p.on.getAsBoolean()) c.ring(how);
          };
        }
        row(Signs.SOUND + 2, "Ringtone Volume", 2, 4, () -> {
          show(SOUND, Control.SOUND);
          c.choose(AudioManager.STREAM_RING);
        });
        Part f = row(Signs.TOUCH, "Haptics", 3, 4, null);
        f.state = Buzz.says();
        f.tap = () -> {
          Buzz.next();
          f.state = Buzz.says();
          g.tap(Buzz.GRIP); /* so the finger learns at once what it has chosen */
        };
        break;
      }
      case SAVE: {
        Part a = row(Signs.SAVER, "Low Power Mode", 0, 2, null);
        a.col = 0xFFE0A800;
        a.on = () -> c.tiles[Control.SAVER].on();
        a.of.on.set(a.on.getAsBoolean() ? 1 : 0);
        a.tap = () -> c.act(Control.SAVER, -1);
        power = row(Signs.CELL, "", 1, 2, null);
        battery();
        break;
      }
      case POWER: {
        int i = 0, all = g.shut ? 2 : 3;
        if (!g.shut)
          row(Signs.LOCK, "Lock Screen", i++, all, () -> c.then(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN));
        row(Signs.SHOT, "Screenshot", i++, all, () -> c.then(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT));
        row(Signs.POWER, "Restart or Power Off…", i, all,
            () -> c.then(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG));
        break;
      } /* only Android itself may switch the phone off, so the last one is its own question */
      case SLEEP:
        for (int i = 0; i < Switches.SPANS.length; i++) {
          int ms = Switches.SPANS[i];
          String name = Switches.span(ms);
          Part a = row(Signs.SLEEP, name, i, Switches.SPANS.length, null);
          a.on = () -> c.sleeps(ms);
          a.of.on.set(a.on.getAsBoolean() ? 1 : 0);
          a.tap = () -> {
            g.tap(Buzz.TAP);
            c.sleep(ms);
          };
        }
        break;
      case VPN: {
        List<String[]> l = c.tunnels;
        int n = Math.min(5, l.size());
        for (int i = 0; i < n; i++) {
          String[] v = l.get(i);
          row(Signs.VPN, v[1], i, n, () -> c.tunnel(v[0]));
        }
        break;
      }
      case CLOCK:
        row(Signs.TIMER, "Start Timer", 0, 2, () -> show(DIAL, Control.TIMER));
        row(Signs.ALARM, "Open Clock", 1, 2,
            () -> c.unlocked(() -> c.grow("com.android.deskclock", new RectF(c.where(Control.TIMER)), null, null)));
        break;
      case DIAL: {
        panel.set(mid - 512, Island.TOP, mid + 512, Island.TOP + 440);
        add(RULER, 0, null, "", panel.left, panel.top, panel.right, panel.top + 268);
        Part s = add(START, 0, null, "Start Timer", panel.left + 64, panel.top + 296, panel.left + 64 + 330,
            panel.top + 296 + 104);
        s.tap = this::begin;
        break;
      }
    }
  }

  /** page = what a longer touch, or one beside the round button, opens. 0 = nothing more, all of it is the switch. */
  private Part cell(int n, String name, int x, int y, int w, int h, boolean right, int page) {
    RectF o = new RectF();
    c.place(o, x, y, w, h);
    if (c.wide && right) o.offset(4 * Control.STEP + Control.GAP, 0);
    Module m = Module.ALL[n];
    Part p = add(CELL, m.sign, c.tiles[n], name, o.left, o.top, o.right, o.bottom);
    p.col = m.col == WHITE ? Control.SKY : m.col;
    p.from.set(c.where(n));
    p.tap = () -> c.act(n, -1);
    p.more = page == 0 || g.shut ? null : () -> {
      g.tap(Buzz.GRIP);
      show(page, n, new RectF(p.at));
    };
    return p;
  }

  private Part power;

  /** Under the switch for the battery saver: how much there is, and for how long. */
  void battery() {
    if (kind != SAVE || power == null) return;
    power.name = c.charge + "%";
    power.sign = c.plugged ? Signs.BOLT : Signs.CELL;
    power.state = c.lasts;
  }

  private Part dot(int i, int sign, int col, Control.Tile of, String name) {
    float x = c.wide ? c.W / 2f + 420 : c.W / 2f + (i - 1) * 290, y = c.wide ? 270 + i * 270 : 1838, r = 82;
    Part p = add(DOT, sign, of, name, x - r, y - r, x + r, y + r);
    p.col = col;
    return p;
  }

  private void of(Part p, int stream) {
    p.on = () -> c.kind() == stream;
    p.of.on.set(p.on.getAsBoolean() ? 1 : 0);
    p.tap = () -> {
      g.tap(Buzz.TAP);
      c.choose(stream);
    };
  }

  private Part row(int sign, String name, int i, int all, Runnable tap) {
    float h = c.wide ? 150 : Control.S, d = h + (c.wide ? 28 : 36),
          y = c.H * (c.wide ? .5f : .44f) - (all * d - d + h) / 2 + i * d, w = 442;
    Part p = add(ROW, sign, null, name, c.W / 2f - w, y, c.W / 2f + w, y + h);
    p.col = Control.INDIGO;
    p.tap = tap == null ? null : () -> {
      g.tap(Buzz.TAP);
      tap.run();
    };
    return p;
  }

  /** One way to have silence. Pressed again it ends. */
  private void how(Part p, int way) {
    p.on = () -> c.way(way);
    p.of.on.set(p.on.getAsBoolean() ? 1 : 0);
    p.tap = () -> {
      g.tap(Buzz.TAP);
      c.way(way, !p.on.getAsBoolean());
    };
  }

  // ---- Bluetooth
  // --------------------------------------------------------------------------------------------------------
  /**
   * One piece of glass: a switch on top, the paired devices, and the way to Settings. Android tells only the little
   * helper about them (radio/), so it is asked while this is open, and only then. On the lock screen it does not open:
   * the names are nobody else's business.
   */
  private static final int HEAD = 164, LINE = 146, END = 138;

  /**
   * state as in Radio.java: 1 = connecting, 2 = connected, 3 = disconnecting. until = a tap counts until then,
   * whatever the helper still reports. able = Android lets us connect it.
   */
  private static final class Dev {
    String id, name = "", label = "";
    int sign, state, battery;
    boolean able, tried, lost;
    Switches.Net net;
    long until;
    /** counts the taps: only the answer to the last one matters */
    int taps;
    Part part;
  }

  private final List<Dev> devs = new ArrayList<>();
  private boolean known, rolling;

  /** the finger that opened it is still down: it must not switch anything by accident */
  private boolean still0;
  private long looked;
  private boolean looking;
  private int asks;
  private float ly;
  private Part foot, flip;
  private final Spring high = new Spring(.36f, 1);
  private final Scroll sc = new Scroll();

  /** Which list these belong to. A new one starts empty. */
  private int listed;
  private Dev phone;

  private void load(int l) {
    if (l != NETS) watch(false);
    else watch(true);
    if (l == listed) return;
    listed = l;
    devs.clear();
    known = looking = false;
    asks++;
    g.ui.removeCallbacks(peep);
    phone = null;
    if (l == OUTS) {
      phone = new Dev();
      phone.id = "";
      phone.name = phone.label = "This Phone";
      phone.sign = Signs.PHONE;
      plugged();
      phone.state = g.sound.at.air() ? 0 : 2;
      phone.able = true;
      devs.add(phone);
    }
  }

  /** Settings looks for networks only as long as somebody watches. */
  private boolean watching;

  private void watch(boolean yes) {
    if (yes == watching) return;
    watching = yes;
    g.later(() -> Switches.watch(g, yes));
  }

  private final Runnable peep = this::peep;

  private void peep() {
    if (!list() || t.to == 0) return;
    look();
    g.ui.removeCallbacks(peep);
    g.ui.postDelayed(peep, 700);
  }

  /**
   * A finger has come down on the button: the helper or Settings may have to be started first, so they are asked
   * before the menu opens.
   */
  void soon(int n) {
    if (g.shut || kind != 0 && kind != NET || SystemClock.uptimeMillis() - looked < 400) return;
    load(n == Control.WIFI ? NETS : BLUES);
    look();
    g.ui.postDelayed(() -> {
      if (!list()) load(0);
    }, 1600);
  }

  /** One question at a time: whoever takes long must not find a queue of them, or a switch would wait behind it. */
  private void look() {
    if (looking) return;
    looking = true;
    looked = SystemClock.uptimeMillis();
    int n = ++asks;
    if (listed == NETS)
      g.later(() -> {
        List<Switches.Net> l = null;
        try {
          l = Switches.nets(g);
        } catch (RuntimeException e) {
          Log.w("HilariOS", "no networks", e);
        }
        List<Switches.Net> got = l;
        g.ui.post(() -> {
          if (n != asks) return;
          looking = false;
          if (got != null && !g.shut) nets(got);
        });
      });
    else
      c.helper("devices", null, b -> {
        if (n != asks) return;
        looking = false;
        if (b != null && !g.shut) heard(b);
      });
  }

  /** What Settings says. The order stays while the list is open, or a network could slip away under the finger. */
  private void nets(List<Switches.Net> l) {
    known |= !l.isEmpty();
    long now = SystemClock.uptimeMillis();
    Set<String> there = new HashSet<>();
    for (Switches.Net n : l)
      there.add(n.name);
    for (Dev d : devs)
      if (!there.contains(d.id)) parts.remove(d.part);
    devs.removeIf(d -> !there.contains(d.id));
    there.clear();
    for (Switches.Net n : l) {
      if (!there.add(n.name)) continue;
      Dev d = null;
      for (Dev o : devs)
        if (o.id.equals(n.name)) d = o;
      if (d == null) {
        d = new Dev();
        d.id = d.name = n.name;
        d.able = true;
        d.sign = Signs.WIFI;
        c.font(Scene.semi, 39);
        d.label = c.cut(n.name, 560);
        d.state = n.on ? 2 : 0;
        if (n.on) devs.add(0, d);
        else devs.add(d);
        if (kind == listed) mine(d);
      }
      d.net = n;
      d.sign = n.strength == 3 ? Signs.WIFI : n.strength == 2 ? Signs.WIFI2 : Signs.WIFI1;
      int s = n.on ? 2 : n.busy ? 1 : 0;
      if (now < d.until && s != 2) continue;
      if (d.tried && s != 1) ended(d, s != 0);
      if (s != 0) d.lost = false;
      d.until = 0;
      d.state = s;
    }
    c.go();
  }

  private void mine(Dev d) {
    if (d.part == null) {
      d.part = new Part();
      d.part.kind = DEVICE;
      d.part.of = new Control.Tile();
      d.part.own = true;
      d.part.col = Control.SKY;
      d.part.tap = () -> choose(d);
      d.part.of.on.set(d.state == 2 ? 1 : 0);
    }
    parts.add(d.part);
  }

  private void heard(Bundle b) {
    String[] id = b.getStringArray("id"), name = b.getStringArray("name");
    int[] type = b.getIntArray("kind"), state = b.getIntArray("state"), power = b.getIntArray("battery");
    boolean[] able = b.getBooleanArray("able");
    long now = SystemClock.uptimeMillis();
    known = b.getBoolean("bluetooth");
    if (id == null) {
      if (!c.tiles[Control.BLUE].on()) forget();
      playing();
      c.go();
      return;
    }
    Map<String, Dev> old = new HashMap<>();
    for (Dev d : devs)
      old.put(d.id, d);
    Set<String> there = new HashSet<>(Arrays.asList(id));
    there.add("");
    for (Dev d : devs)
      if (!there.contains(d.id)) parts.remove(d.part);
    devs.removeIf(d
        -> !there.contains(d.id)); /* the order stays while it is open, or a device could slip away under the finger */
    for (int i = 0; i < id.length; i++) {
      if (listed == OUTS && (type[i] & 0x1F00) != 0x400) continue;
      Dev d = old.get(id[i]);
      if (d == null) {
        d = new Dev();
        d.id = id[i];
        d.state = state[i];
        devs.add(d);
        if (kind == listed) mine(d);
      }
      String s = name[i] == null || name[i].isBlank() ? "Unnamed Device" : name[i];
      if (!s.equals(d.name)) {
        d.name = s;
        c.font(Scene.semi, 39);
        d.label = c.cut(s, 640);
      }
      d.sign = sign(type[i]);
      d.battery = power[i];
      d.able = able[i];
      if (now < d.until && state[i] != (d.state == 1 ? 2 : 0)) continue;
      if (d.tried && state[i] != 1 && state[i] != 3) ended(d, state[i] == 2);
      if (state[i] != 0) d.lost = false;
      d.until = 0;
      if (hit != null && hit == d.part && idle(d.state) != idle(state[i]))
        off(); /* the tap would now do the opposite */
      d.state = state[i];
    }
    playing();
    c.go();
  }

  /** The way there took a while, so the finger hears how it ended. */
  private void ended(Dev d, boolean well) {
    d.tried = false;
    d.lost = !well;
    g.tap(well ? Buzz.DONE : Buzz.NO);
  }

  private static boolean idle(int state) { return state == 0 || state == 3; }

  private void forget() {
    for (Dev d : devs)
      if (d != phone) parts.remove(d.part);
    devs.removeIf(d -> d != phone);
  }

  /** The phone itself plays when nothing else does. */
  private void playing() {
    if (phone == null) return;
    boolean other = false;
    for (Dev d : devs)
      other |= d != phone && !idle(d.state);
    phone.state = other ? 0 : 2;
  }

  /** What Android calls the class of a device. */
  static int sign(int k) {
    switch (k) {
      case 0x404:
      case 0x408:
      case 0x418:
        return Signs.HEAD;
      case 0x414:
      case 0x41C:
      case 0x428:
      case 0x43C:
        return Signs.BOX;
      case 0x420:
        return Signs.CAR;
    }
    switch (k & 0x1F00) {
      case 0x100:
        return Signs.LAPTOP;
      case 0x200:
        return Signs.PHONE;
      case 0x500:
        return Signs.KEYS;
      case 0x700:
        return Signs.WATCH;
      default:
        return Signs.BLUE;
    }
  }

  private void choose(Dev d) {
    if (d == phone) {
      g.tap(Buzz.TAP);
      for (Dev o : new ArrayList<>(devs))
        if (o != phone && !idle(o.state)) turn(o);
      playing();
      return;
    }
    if (listed == OUTS && !idle(d.state)) return; /* it plays there already */
    if (d.net != null) {
      if (d.state != 0) return;
      g.tap(Buzz.TAP);
      d.state = 1;
      d.tried = true;
      d.lost = false;
      d.until = SystemClock.uptimeMillis() + 9000;
      asks++;
      looking = false;
      g.send(d.net.tap);
      return;
    }
    if (!d.able) {
      d.lost = true;
      g.tap(Buzz.NO);
      return;
    }
    g.tap(Buzz.TAP);
    turn(d);
  }

  private void turn(Dev d) {
    boolean on = idle(d.state);
    int tap = ++d.taps;
    d.state = on ? 1 : 3;
    d.tried = on;
    d.lost = false;
    d.until = SystemClock.uptimeMillis() + 2500;
    asks++;
    looking = false; /* an answer from before the tap does not count */
    playing();
    c.helper(on ? "connect" : "disconnect", d.id, b -> {
      if (tap != d.taps || !devs.contains(d) || b != null && b.getBoolean("ok")) return;
      d.until = 0;
      d.state = on ? 0 : 2;
      if (on) ended(d, false);
      else g.tap(Buzz.NO);
      playing();
      c.go();
    });
  }

  private int rows() { return flip == null || flip.of.on() ? devs.size() : 0; }

  /** Where the list begins and ends. */
  private float from() { return card.top + HEAD; }

  private float to() { return card.bottom - END; }

  /** Puts everything in its place. More devices than fit are scrolled. */
  private void spot() {
    int n = rows();
    float v = n == 0 ? LINE : Math.min(n, c.wide ? 4.5f : 6.5f) * LINE;
    sc.max = Math.max(0, n * LINE - v);
    if (sc.max == 0 && !sc.moving() && !rolling) sc.y = 0;
    card.bottom = card.top + HEAD + v + END;
    high.to = card.height();
    float y = from() - sc.y;
    for (Dev d : devs) {
      d.part.at.set(card.left, y, card.right, y + LINE);
      d.part.of.on.to = d.state == 2 ? 1 : 0;
      y += LINE;
    }
    foot.at.set(card.left, card.top + high.x - END, card.right,
        card.top + high.x); /* where it is seen while the card still grows */
  }

  /** The finger moves the list. */
  private boolean roll(float x, float y) {
    if (!rolling) {
      float dx = x - x0, dy = y - y0;
      if (!list() || sc.max <= 0 || y0 < from() || y0 > to() || Math.abs(dy) < 20 || Math.abs(dy) < Math.abs(dx))
        return false;
      off();
      rolling = true;
      sc.grab();
      ly = y;
      pace.start(y, SystemClock.uptimeMillis());
    }
    pace.mark(y, SystemClock.uptimeMillis());
    sc.drag(y - ly);
    ly = y;
    c.go();
    return true;
  }

  private void menu(Canvas q) {
    float s = Scene.cl(k), b = Scene.cl(k * 1.9f - .75f) * all;
    r.set(Scene.mix(out.left, card.left, k), Scene.mix(out.top, card.top, k), Scene.mix(out.right, card.right, k),
        Scene.mix(out.bottom, card.top + high.x, k));
    open(q, 0, 0, 1);
    c.plate(q, r, Math.min(Math.min(r.width(), r.height()) / 2, Scene.mix(76, 112, s)), Control.GLASS, 1e6f,
        all * (out.width() < 200 ? Scene.cl(k * 5) : 1));
    if (b < .01f) {
      q.restore();
      return;
    }
    float l = r.left + 58, e = r.right - 58, top = r.top + HEAD, end = r.bottom - END,
          on = flip == null ? 1 : Scene.cl(flip.of.on.x), y;
    q.clipRect(r);
    c.say(q,
        kind == NETS        ? "Wi-Fi"
            : kind == BLUES ? "Bluetooth"
                            : "Play On",
        l, r.top + HEAD / 2f + 18, 48, Scene.semi, WHITE, b, Paint.Align.LEFT);
    if (flip != null) toggle(q, e - 172, r.top + HEAD / 2f, flip, b);
    thin(q, l, top, e, b);
    thin(q, l, end, e, b);
    lit(q, foot, r.left, end, r.right, r.bottom, b);
    c.say(q, foot.name, l, end + END / 2f + 11, 39, Scene.med, WHITE, b, Paint.Align.LEFT);
    q.save();
    q.clipRect(r.left, top + 1, r.right, end - 1);
    int n = 0;
    for (Dev d : devs) {
      y = top - sc.y + n++ * LINE;
      if (y > end) break;
      if (y + LINE < top) continue;
      float a = b * on, m = y + LINE / 2f;
      if (a < .01f) break;
      lit(q, d.part, r.left, y, r.right, y + LINE, a);
      c.round(q, d.part.of, d.sign, l + 50, m, 50, d.part.col, 58, a);
      if (d.net != null && d.net.shut) Signs.draw(q, Signs.LOCK, e - 26, m, 44, SOFT, a);
      String st = d == phone  ? d.state == 2 ? "Playing Here" : "Disconnect and Play Here"
          : d.net != null     ? d.state == 1 ? "Connecting…"
              : d.lost                   ? "Could Not Connect"
              : d.net.state == null      ? ""
                                         : d.net.state
          : d.lost && !d.able ? "Connect from That Device"
          : d.state == 1      ? "Connecting…"
          : d.state == 3      ? "Disconnecting…"
          : d.state == 2      ? d.battery >= 0 ? "Connected · " + d.battery + "%" : "Connected"
          : d.lost            ? "Could Not Connect"
                              : "Not Connected";
      c.say(q, d.label, l + 132, st.isEmpty() ? m + 13 : m - 6, 39, Scene.semi, WHITE, a, Paint.Align.LEFT);
      if (!st.isEmpty()) c.say(q, st, l + 132, m + 40, 34, Scene.med, SOFT, a, Paint.Align.LEFT);
    }
    if (devs.isEmpty() || on < .99f)
      c.say(q,
          on < .5f           ? kind == NETS ? "Wi-Fi is off" : "Bluetooth is off"
              : kind == NETS ? "Looking for Networks…"
              : known        ? "No Paired Devices"
                             : "",
          l, top + LINE / 2f + 13, 39, Scene.med, SOFT, b * (devs.isEmpty() ? 1 : 1 - on), Paint.Align.LEFT);
    q.restore();
    q.restore();
  }

  private void thin(Canvas q, float l, float y, float e, float a) {
    c.p.setColor(WHITE);
    c.p.setAlpha(Math.round(30 * a));
    q.drawRect(l, y - 1, e, y + 1, c.p);
  }

  /** A line that is touched gets a little lighter. */
  private void lit(Canvas q, Part p, float l, float t, float e, float b, float a) {
    float v = Scene.cl(p.press.x);
    if (v < .01f) return;
    c.p.setColor(WHITE);
    c.p.setAlpha(Math.round(34 * v * a));
    q.drawRoundRect(l + 20, t + 8, e - 20, b - (p == foot ? 18 : 8), p == foot ? 92 : 56, p == foot ? 92 : 56, c.p);
  }

  /** A switch as on the latest iPhones: wide, with a long white knob. */
  private void toggle(Canvas q, float x, float y, Part p, float a) {
    float v = Scene.cl(p.of.on.x), w = 104 + 12 * Scene.cl(p.press.x), l = x + 6 + (160 - w) * v;
    Paint n = c.p;
    int f = Control.mix(0x38FFFFFF, Control.GREEN, v);
    n.setColor(f);
    n.setAlpha(Math.round(Color.alpha(f) * a));
    q.drawRoundRect(x, y - 39, x + 172, y + 39, 39, 39, n);
    n.setColor(WHITE);
    n.setAlpha(Math.round(255 * a));
    q.drawRoundRect(l, y - 33, l + w, y + 33, 33, 33, n);
  }

  /** Out of the player, or out of its small button on the panel. */
  void out() {
    RectF o = new RectF();
    Part p = null;
    if (kind == MUSIC)
      for (Part q : parts)
        if (q.kind == PILL) p = q;
    if (p != null) o.set(p.at);
    else {
      RectF m = c.where(Control.MUSIC);
      o.set(m.right - Control.IN - 92, m.top + Control.IN, m.right - Control.IN, m.top + Control.IN + 92);
    }
    show(OUTS, Control.MUSIC, o);
  }

  // ---- touch
  // ----------------------------------------------------------------------------------------------------------
  private Part hit;
  private boolean round, roam, moved;
  private float x0, y0, level;
  private final Control.Pace pace = new Control.Pace();
  private final Runnable hold = this::hold;

  private static int bar(int kind) { return kind == LIGHT ? Control.LIGHT : Control.SOUND; }

  private int bar(Part p) { return p.kind == LOUD ? Control.SOUND : bar(kind); }

  private Part find(float x, float y) {
    for (Part p : parts) {
      if (p.kind == ROW && p.tap == null
          || p.kind == DEVICE && (rows() == 0 || y < from() || y > Math.min(to(), foot.at.top)))
        continue;
      float m = p.kind >= SWITCH ? 0
          : p.kind == DOT        ? 40
          : p.kind == RULER      ? 0
          : p.kind == ROW        ? c.wide ? 14 : 18
                                 : 12,
            side = p.kind == DOT && c.wide ? 230 : m;
      if (x >= p.at.left - m && x <= p.at.right + side && y >= p.at.top - m
          && y <= p.at.bottom + (p.kind == DOT ? 100 : m))
        return p;
    }
    return null;
  }

  /** false: there is nothing here, so this finger closes the page or pulls the whole panel. */
  boolean down(float x, float y) {
    off();
    x0 = lx = x;
    y0 = ly0 = y;
    moved = still0 = false;
    if (t.x < .93f) return true;
    if (list() && sc.moving() && x >= card.left && x <= card.right && y >= from() && y <= to()) {
      rolling = true;
      sc.grab();
      ly = y;
      pace.start(y, SystemClock.uptimeMillis());
      return true;
    } /* the second tap of two quick ones must not choose what has only just appeared under it */
    Part p = find(x, y);
    if (p == null) {
      boolean on =
          (kind == MUSIC || list()) && card.contains(x, y) || silent(x, y) || kind == DIAL && panel.contains(x, y);
      if (on) hit = null;
      return on;
    }
    float was = at();
    if (p.kind == SEEK) sought = was;
    else if (SystemClock.uptimeMillis() >= wait) sought = -1;
    hold(p, x, y);
    if (p.kind == BAR || p.kind == LOUD) {
      level = c.slider(bar(p)).to;
      c.begin(bar(p));
    } else if (p.kind == RULER) {
      pace.start(x, SystemClock.uptimeMillis());
      level = pos.x;
      pos.tune(.06f, 1);
      pos.to = pos.x;
    } else if (p.kind == SEEK) {
      Island.Song s = g.island.song();
      of = id(s);
      level = was;
    } else if (p.more != null) {
      g.ui.postDelayed(hold, 400);
      if (kind == NET) soon(p.sign == Signs.WIFI ? Control.WIFI : Control.BLUE);
    }
    return true;
  }

  /** A row that only says something. */
  private boolean silent(float x, float y) {
    for (Part p : parts)
      if (p.kind == ROW && p.tap == null && p.at.contains(x, y)) return true;
    return false;
  }

  /** On the round button of a cell, not beside it. */
  private boolean on(Part p, float x, float y) {
    return p.kind == CELL && Math.hypot(x - knob(p, true), y - knob(p, false)) < 96;
  }

  private void hold(Part p, float x, float y) {
    hit = p;
    round = on(p, x, y);
    if (round) p.of.press.to = 1;
    else p.press.to = 1;
  }

  /** A longer touch on the page itself. */
  private void hold() {
    Part p = hit;
    if (p == null || p.more == null) return;
    g.tap(Buzz.GRIP);
    off();
    p.more.run();
  }

  /** The finger that opened the page is still down. */
  void carry(float x, float y) {
    x0 = lx = x;
    y0 = ly0 = y;
    moved = false;
    if (list()) {
      still0 = true;
      return;
    }
    roam = true;
    if (kind == LIGHT || kind == SOUND) {
      roam = false;
      hit = parts.get(0);
      hit.press.set(1);
      level = c.slider(bar(kind)).to;
      c.begin(bar(kind));
    }
  }

  /** Is a slider for the volume to be seen here? */
  boolean loud() { return t.to > 0 && (kind == SOUND || kind == MUSIC); }

  /**
   * Something else plays now, this loud: the finger on the slider goes on from there. And a call has begun or ended:
   * the first button is about that one.
   */
  void heard(float v) {
    if (hit != null && (hit.kind == BAR && kind == SOUND || hit.kind == LOUD)) {
      level = v;
      x0 = lx;
      y0 = ly0;
    }
    plugged();
    if (kind == SOUND && parts.size() > 1 && c.stream < 0) {
      boolean call = c.kind() == Sound.CALL;
      Part p = parts.get(1);
      p.sign = call ? Signs.CALLS : Signs.NOTE;
      p.name = call ? "Call" : "Media";
      of(p, call ? Sound.CALL : Sound.MUSIC);
    }
  }

  /**
   * What hangs on the phone by a wire has no line of its own in the list: it is the phone, and Android offers no way
   * around it.
   */
  private void plugged() {
    if (phone == null) return;
    Sound.State s = g.sound.at;
    boolean wire = !s.inside() && !s.air() && s.usual != Sound.FAR;
    phone.name = phone.label =
        wire ? g.sound.sign(Sound.MUSIC, 1) == Signs.HEAD ? "Headphones" : "Connected Device" : "This Phone";
    phone.sign = wire ? g.sound.sign(Sound.MUSIC, 1) : Signs.PHONE;
  }

  /** false: the finger has left its button, so it may pull the panel from here on. */
  private float lx, ly0;

  boolean move(float x, float y) {
    lx = x;
    ly0 = y;
    if (still0 || roll(x, y)) return true;
    float dx = x - x0, dy = y - y0;
    if (roam) {
      moved |= Math.hypot(dx, dy) > 46;
      if (!moved) return true;
      Part p = find(x, y);
      if (p != null && p.kind != ROW && p.kind != CELL && p.kind != DOT && p.kind != PILL) p = null;
      if (p != null && p == hit && p.kind == CELL && round != on(p, x, y)) {
        hit.press.to = hit.of.press.to = 0;
        hold(p, x, y);
        c.go();
      }
      if (p != hit) {
        if (hit != null) {
          hit.press.to = 0;
          hit.of.press.to = 0;
        }
        hit = null;
        if (p != null) {
          hold(p, x, y);
          g.tap(Buzz.TICK);
        }
        c.go();
      }
      return true;
    }
    if (hit == null) return Math.hypot(dx, dy) < 30;
    switch (hit.kind) {
      case BAR:
        c.slide(bar(hit), level - dy / hit.at.height());
        return true;
      case LOUD:
        c.slide(Control.SOUND, level + dx / hit.at.width());
        return true;
      case SEEK:
        moved |= Math.abs(dx) > 6;
        if (moved) {
          float was = sought;
          sought = Scene.cl(level + dx / hit.at.width());
          if (was > 0 && was < 1 && (sought == 0 || sought == 1)) g.tap(Buzz.TICK);
          c.go();
        }
        return true;
      case RULER: {
        pace.mark(x, SystemClock.uptimeMillis());
        float v = level - dx / PITCH;
        pos.to = v < 1 ? 1 - .35f * (1 - v) : v > LAST ? LAST + .35f * (v - LAST) : v;
        c.go();
        return true;
      }
      default:
        if (Math.hypot(dx, dy) < 34) return true;
        off();
        c.go();
        return false;
    }
  }

  void up(float x, float y) {
    if (rolling) {
      rolling = false;
      sc.fling(pace.at(y, SystemClock.uptimeMillis()));
      c.go();
      return;
    }
    still0 = false;
    if (roam) move(x, y);
    Part p = hit;
    boolean r = round;
    g.ui.removeCallbacks(hold);
    if (p != null && p.kind == DEVICE && (rows() == 0 || !parts.contains(p))) p = null; /* it has gone meanwhile */
    if (p == null) {
      off();
      c.go();
      return;
    }
    switch (p.kind) {
      case SEEK: {
        Island.Song s = g.island.song();
        if (moved && s != null && s.keys != null && s.length > 0 && id(s).equals(of)) {
          long to = (long) (sought * s.length);
          g.later(() -> s.keys.seekTo(to));
          asked = s.when;
          wait = SystemClock.uptimeMillis() + 4000;
        } else sought = -1;
        break;
      }
      case RULER: {
        float v = -pace.at(x, SystemClock.uptimeMillis()) / PITCH,
              to = Math.max(1, Math.min(LAST, Math.round(pos.x + v * .16f)));
        pos.tune(.44f, 1);
        pos.v = Math.abs((to - pos.x) / .16f) < Math.abs(v) ? (to - pos.x) / .16f : v;
        pos.to = to;
        break;
      }
      case KEY:
        g.tap(Buzz.TAP);
    }
    if (p.kind == PILL || p.kind == FOOT || p.kind == CELL && !r && p.more != null) g.tap(Buzz.TAP);
    off();
    if (p.kind == CELL && !r && p.more != null) p.more.run();
    else if (p.tap != null) p.tap.run();
    c.go();
  }

  void cancel() {
    if (rolling) {
      rolling = false;
      sc.fling(0);
    }
    still0 = false;
    if (hit != null && hit.kind == RULER) {
      pos.tune(.3f, 1);
      pos.to = Math.max(1, Math.min(LAST, Math.round(pos.x)));
    }
    sought = -1;
    off();
    c.go();
  }

  // ---- the player
  // -------------------------------------------------------------------------------------------------------
  private final RectF card = new RectF();
  private float sought = -1;
  private long wait, asked;
  /** the song the finger is on */
  private String of;
  private String title = "", artist = "";
  private final Runnable play = this::play;

  private void play() {
    if (kind != MUSIC || t.to == 0) return;
    Island.Song s = g.island.song();
    if (s != null && s.playing) c.go();
    g.ui.removeCallbacks(play);
    g.ui.postDelayed(play, 250);
  }

  void song() {
    if (kind != MUSIC) return;
    Island.Song s = g.island.song();
    float w = (c.wide ? 728 : card.width() - 144);
    c.font(Scene.semi, 48);
    title = s == null ? "Not Playing" : c.cut(s.title, w);
    c.font(Scene.med, 42);
    artist = s == null ? "" : c.cut(s.artist, w);
  }

  /** Where the song is now, 0..1. The player only says so when something changes. */
  private float at() {
    Island.Song s = g.island.song();
    if (s == null || s.length <= 0) return 0;
    if (sought >= 0 && (hit != null && hit.kind == SEEK || SystemClock.uptimeMillis() < wait && s.when == asked))
      return sought;
    float v = s.at;
    if (s.playing && s.when > 0) v += (SystemClock.elapsedRealtime() - s.when) * s.speed;
    return Scene.cl(v / s.length);
  }

  private static String id(Island.Song s) {
    return s == null ? null : s.pkg + "\n" + s.title + "\n" + s.artist + "\n" + s.length;
  }

  /** Without String.format: it is drawn anew for every frame while something moves. */
  static String clock(long ms) {
    long s = Math.max(0, ms / 1000), h = s / 3600, m = s / 60 % 60;
    s %= 60;
    return (h > 0 ? h + (m < 10 ? ":0" : ":") : "") + m + (s < 10 ? ":0" : ":") + s;
  }

  // ---- the dial
  // ---------------------------------------------------------------------------------------------------------
  /**
   * Up to five minutes in steps of 15 seconds, up to an hour in minutes, then in steps of five minutes. Where the
   * ruler stands is counted in steps.
   */
  private static final float PITCH = 23, LAST = 99;
  private final Spring pos = new Spring(.44f, 1);
  private int mark = 30;
  private long ticked;
  private final RectF panel = new RectF();

  private static int seconds(int i) { return i <= 20 ? i * 15 : i <= 75 ? (i - 15) * 60 : (60 + (i - 75) * 5) * 60; }

  /** One small knock for each line that passes, but never more than the motor can do. */
  private void tick() {
    int n = Math.round(pos.x);
    if (n == mark) return;
    mark = n;
    long t = SystemClock.uptimeMillis();
    if (t - ticked < 24 || n < 1 || n > LAST) return;
    ticked = t;
    g.tap(Buzz.TICK);
  }

  private void begin() {
    int n = Math.max(1, Math.min((int) LAST, Math.round(pos.x))), s = seconds(n);
    pos.set(n);
    g.tap(Buzz.DONE);
    shut();
    c.timer(s);
  }

  // ---- drawing
  // ------------------------------------------------------------------------------------------------------------
  private final RectF r = new RectF();
  private float lift, all, k;

  /** Between the button and its place on the page. */
  private RectF grown(Part p, float v) {
    r.set(Scene.mix(p.from.left, p.at.left, v), Scene.mix(p.from.top, p.at.top, v),
        Scene.mix(p.from.right, p.at.right, v), Scene.mix(p.from.bottom, p.at.bottom, v));
    return r;
  }

  /** The middle of the round button in a cell. */
  private float knob(Part p, boolean x) {
    boolean flat = p.at.height() < 1.2f * Control.S;
    return x ? p.at.left + (flat ? 94 : 100) : flat ? p.at.centerY() : p.at.top + 100;
  }

  private void open(Canvas q, float x, float y, float z) { c.shift(q, x, y, z, 0, lift); }

  /** In the player: bars and button travel with the card they lie on, or they wait below it while it grows. */
  private void with(Canvas q, Part p, float z) {
    float x = p.at.centerX(), y = p.at.centerY();
    if (kind != MUSIC) {
      open(q, x, y, z);
      return;
    }
    RectF o = c.tiles[Control.MUSIC].at;
    float w = Scene.mix(o.width(), card.width(), k) / card.width(), top = Scene.mix(o.top, card.top, k),
          h = Scene.mix(o.height(), card.height(), k) / card.height();
    c.shift(q, x, y, z * w, Scene.mix(o.centerX(), card.centerX(), k) + (x - card.centerX()) * w - x,
        top + (y - card.top) * h - y + lift);
  }

  void draw(Canvas q, float v, float a) {
    k = t.x;
    float in = Soft.smooth(v);
    lift = -(1 - in) * 240 + Math.max(0, c.open.x - 1) * 260;
    all = a * Scene.cl(v * 2.2f - 1);
    if (all < .01f) return;
    if (!was.isEmpty()) before(q);
    if (kind == DIAL) {
      dial(q);
      return;
    }
    if (kind == MUSIC) card(q);
    if (list()) {
      menu(q);
      return;
    }
    if (kind == LIGHT || kind == SOUND) sign(q);
    for (int i = 0; i < parts.size(); i++) {
      Part p = parts.get(i);
      if (p.on != null) p.of.on.to = p.on.getAsBoolean() ? 1 : 0;
      float b = Scene.cl(k * 1.9f - .75f) * all;
      switch (p.kind) {
        case BAR: {
          open(q, 0, 0, 1);
          c.glowing = p.press;
          c.bar(q, grown(p, k), bar(kind), Math.max(0, 92 * (1 - 1.6f * k)), all);
          q.restore();
          break;
        }
        case CELL:
          cell(q, p, b);
          break;
        case ROW:
          row(q, p, i, b);
          break;
        case DOT: {
          float x = p.at.centerX(), y = p.at.centerY(), s = .7f + .3f * Scene.cl(k);
          open(q, x, y, s * (1 + .07f * p.press.x));
          c.plate(q, p.at, Control.S, Control.mix(Control.GLASS, Control.LIT, p.of.on.x), 1e6f, b);
          c.glow(q, p.at, 82, p.press, b);
          Signs.draw(q, p.sign, x, y, 92 * (1 + .12f * p.of.kick.x), Control.mix(WHITE, p.col, p.of.on.x), b);
          q.restore();
          open(q, x, y, 1);
          String st = kind == SOUND ? "" : p.of.on() ? "On" : "Off";
          if (c.wide) {
            c.say(q, p.name, x + 112, y + (st.isEmpty() ? 13 : -5), 36, Scene.semi, WHITE, b, Paint.Align.LEFT);
            c.say(q, st, x + 112, y + 39, 33, Scene.med, SOFT, b, Paint.Align.LEFT);
          } else {
            c.say(q, p.name, x, y + 138, 34, Scene.semi, WHITE, b, Paint.Align.CENTER);
            c.say(q, st, x, y + 180, 32, Scene.med, SOFT, b, Paint.Align.CENTER);
          }
          q.restore();
          break;
        }
        case SEEK: {
          Island.Song s = g.island.song();
          if (s == null || s.length <= 0) break;
          with(q, p, 1);
          float e = at();
          line(q, p, e, b);
          long ms = (long) (e * s.length);
          c.say(q, clock(ms), p.at.left, p.at.centerY() + 56, 30, Scene.med, SOFT, b, Paint.Align.LEFT);
          c.say(q, "-" + clock(s.length - ms), p.at.right, p.at.centerY() + 56, 30, Scene.med, SOFT, b,
              Paint.Align.RIGHT);
          q.restore();
          break;
        }
        case LOUD: {
          with(q, p, 1);
          line(q, p, Scene.cl(c.sound.x), b);
          Signs.draw(q, Signs.QUIET, p.at.left - 44, p.at.centerY(), 50, SOFT, b);
          Signs.draw(q, Signs.SOUND + 3, p.at.right + 48, p.at.centerY(), 50, SOFT, b);
          q.restore();
          break;
        }
        case KEY: {
          Island.Song s = g.island.song();
          RectF o = c.tiles[Control.MUSIC].at;
          float x = Scene.mix(o.centerX() + (p.sign - 1) * 124, p.at.centerX(), k),
                y = Scene.mix(o.top + 348, p.at.centerY(), k),
                z = Scene.mix(p.sign == 1 ? 82 : 74, p.sign == 1 ? 124 : 108, k);
          open(q, x, y, 1 - .16f * p.press.x);
          Signs.draw(q,
              p.sign == 0        ? Signs.BACK
                  : p.sign == 2  ? Signs.NEXT
                  : c.playing(s) ? Signs.PAUSE
                                 : Signs.PLAY,
              x, y, z, WHITE, all * (s == null && p.sign != 1 ? .4f : 1));
          q.restore();
          break;
        }
        case PILL: {
          float y = p.at.centerY();
          with(q, p, 1 + .05f * p.press.x);
          c.p.setColor(Control.DIM);
          c.p.setAlpha(Math.round((43 + 40 * Scene.cl(p.press.x)) * b));
          q.drawRoundRect(p.at, 46, 46, c.p);
          Signs.draw(q, p.sign, p.at.left + 98, y, 52, WHITE, b);
          c.say(q, p.name, p.at.left + 140, y + 13, 37, Scene.semi, WHITE, b, Paint.Align.LEFT);
          q.restore();
          break;
        }
      }
    }
  }

  private void before(Canvas q) {
    float k0 = k, a0 = all;
    int now = kind;
    k = 1;
    all *= Scene.cl(gone.x);
    kind = wasKind;
    for (int i = 0; i < was.size(); i++) {
      Part p = was.get(i);
      if (p.kind == ROW) row(q, p, i, all);
      else if (p.kind == CELL && !(now == BLUES && p.sign == Signs.BLUE || now == NETS && p.sign == Signs.WIFI))
        cell(q, p, all);
    }
    k = k0;
    all = a0;
    kind = now;
  }

  /** Under a big slider's button the symbol has moved above it. */
  private void sign(Canvas q) {
    float v = Scene.cl(c.slider(bar(kind)).x), x = c.wide ? c.W / 2f - 330 : c.W / 2f,
          y = c.wide ? c.H / 2f : 478 - Math.max(0, c.over.x) * 1000, b = Scene.cl(k * 2 - 1) * all;
    open(q, x, y, .8f + .2f * k);
    Signs.draw(q, kind == LIGHT ? v < .30f ? Signs.LOW : Signs.SUN : g.sound.sign(c.kind(), v), x, y, 112, WHITE, b);
    q.restore();
  }

  private void cell(Canvas q, Part p, float b) {
    float s = Scene.cl(k);
    RectF o = grown(p, k);
    float rad = Math.min(Math.min(o.width(), o.height()) / 2,
              Scene.mix(76, p.at.height() < 1.2f * Control.S ? Control.S : 112, s)),
          a = Scene.cl(k * 1.9f - .5f) * all;
    open(q, o.centerX(), o.centerY(), 1 + .03f * p.press.x);
    c.plate(q, o, rad, Control.GLASS, 1e6f, a);
    c.glow(q, o, rad, p.press, a);
    boolean flat = p.at.height() < 1.2f * Control.S;
    float x = Scene.mix(p.from.centerX(), knob(p, true), k), y = Scene.mix(p.from.centerY(), knob(p, false), k);
    c.round(q, p.of, p.sign, x, y, Scene.mix(76, 62, s), p.col, Scene.mix(80, 70, s), p.own ? b : a);
    String st = p.state.isEmpty() ? p.of.on() ? "On" : "Off" : p.state;
    float l = flat ? o.left + 182 : o.left + Control.IN, m = flat ? o.centerY() - 6 : o.bottom - 104;
    c.say(q, p.name, l, m, 38, Scene.semi, WHITE, b, Paint.Align.LEFT);
    c.say(q, st, l, m + 44, 35, Scene.med, SOFT, b, Paint.Align.LEFT);
    if (p.more != null) Signs.draw(q, Signs.PICK, o.right - 62, flat ? o.centerY() : o.top + 100, 40, WHITE, b * .55f);
    q.restore();
  }

  /** The rows come out of the button one after the other. */
  private void row(Canvas q, Part p, int i, float b) {
    float v = Scene.cl(k * 1.15f - i * .035f) + Math.max(0, k - 1);
    RectF o = grown(p, v);
    float in = Scene.cl(v * 1.7f - .3f) * all, x = o.centerX(), y = o.centerY(), rad = o.height() / 2;
    int ink = Control.mix(WHITE, Control.INK, p.of.on.x);
    open(q, x, y, 1 + .025f * p.press.x);
    c.plate(q, o, rad, Control.mix(Control.GLASS, Control.LIT, p.of.on.x), 1e6f, in);
    c.glow(q, o, rad, p.press, in);
    Signs.draw(q, p.sign, o.left + 100, y, 76, Control.mix(WHITE, p.col, p.of.on.x), b);
    String st = !p.state.isEmpty()                      ? p.state
        : p.on == null || kind != SAVE && kind != QUIET ? ""
        : kind == SAVE                                  ? p.on.getAsBoolean() ? "On" : "Off"
        : p.on.getAsBoolean()                           ? i == 0 ? "On"
            : c.ending.isEmpty()       ? ""
                                       : "Until " + c.ending
        : i == 0                                        ? "Off"
                                                        : "";
    c.say(q, p.name, x, y + (st.isEmpty() ? 13 : -5), 39, Scene.semi, ink, b, Paint.Align.CENTER);
    if (!st.isEmpty()) c.say(q, st, x, y + 39, 32, Scene.med, ink, b * .65f, Paint.Align.CENTER);
    if (p.on != null && p.of.on.x > .01f) Signs.draw(q, Signs.CHECK, o.right - 96, y, 56, p.col, b * p.of.on.x);
    q.restore();
  }

  /** A line to pull, thicker while a finger is on it. */
  private void line(Canvas q, Part p, float v, float a) {
    float h = 8 + 6 * p.press.x, y = p.at.centerY(), l = p.at.left, w = p.at.width();
    Paint n = c.p;
    n.setColor(WHITE);
    n.setAlpha(Math.round(64 * a));
    q.drawRoundRect(l, y - h, l + w, y + h, h, h, n);
    n.setAlpha(Math.round((205 + 50 * Scene.cl(p.press.x)) * a));
    if (v > 0) {
      q.save();
      q.clipRect(l, y - h, l + w * v, y + h);
      q.drawRoundRect(l, y - h, l + w, y + h, h, h, n);
      q.restore();
    }
  }

  private void card(Canvas q) {
    RectF o = c.tiles[Control.MUSIC].at;
    r.set(Scene.mix(o.left, card.left, k), Scene.mix(o.top, card.top, k), Scene.mix(o.right, card.right, k),
        Scene.mix(o.bottom, card.bottom, k));
    open(q, 0, 0, 1);
    c.plate(q, r, 112, Control.GLASS, 1e6f, all);
    boolean w = c.wide;
    float s = Scene.mix(132, w ? 616 : card.width() - 144, k), x = Scene.mix(o.left + Control.IN, card.left + 72, k),
          y = Scene.mix(o.top + Control.IN, card.top + 72, k);
    float rest = 1 - .05f * still.x * Scene.cl(k);
    c.cover(q, x + s * (1 - rest) / 2, y + s * (1 - rest) / 2, s * rest, Scene.mix(34, 44, k), all);
    float tx = Scene.mix(o.left + Control.IN, w ? card.left + 760 : card.left + 72, k),
          ty = Scene.mix(o.top + (artist.isEmpty() ? 264 : 236), card.top + (w ? 150 : 890), k);
    float gone = all * Scene.cl(1 - 3 * k);
    if (gone > .01f) {
      c.p.setColor(Control.DIM);
      c.p.setAlpha(Math.round(43 * gone));
      q.drawCircle(o.right - Control.IN - 46, o.top + Control.IN + 46, 46, c.p);
      Signs.draw(q, Signs.OUT, o.right - Control.IN - 46, o.top + Control.IN + 46, 58, WHITE, gone);
    }
    q.clipRect(r.left, r.top, r.right - 30, r.bottom);
    c.say(q, title, tx, ty, Scene.mix(37, 48, k), Scene.semi, WHITE, all, Paint.Align.LEFT);
    c.say(q, artist, tx, ty + Scene.mix(43, 58, k), Scene.mix(34, 42, k), Scene.med, SOFT, all, Paint.Align.LEFT);
    q.restore();
  }

  private final Path tri = new Path();

  private void dial(Canvas q) {
    RectF o = out;
    float v = k, s = Scene.cl(v), m = c.W / 2f;
    if (c.wide)
      r.set(Scene.mix(o.left, panel.left, v), Scene.mix(o.top, panel.top, v), Scene.mix(o.right, panel.right, v),
          Scene.mix(o.bottom, panel.bottom, v));
    else {
      if (!g.island.where(r)) r.set(m - 90, panel.top, m + 90, panel.top + Island.THIN);
      r.set(Scene.mix(r.left, panel.left, v), Scene.mix(r.top, panel.top, v), Scene.mix(r.right, panel.right, v),
          Scene.mix(r.bottom, panel.bottom, v));
    }
    Paint n = c.p;
    open(q, 0, 0, 1);
    n.setColor(0xFF000000);
    n.setAlpha(Math.round(255 * Scene.cl(v * 6) * all));
    float rad = Scene.mix(r.height() / 2, 128, s);
    q.drawRoundRect(r, rad, rad, n);
    float a = Scene.cl(v * 2.4f - 1.4f) * all;
    if (a < .01f) {
      q.restore();
      return;
    }
    tri.rewind();
    tri.addRoundRect(r, rad, rad, Path.Direction.CW);
    q.clipPath(tri);
    float top = panel.top - (1 - s) * 60, half = 430, p = pos.x;
    int i0 = Math.max(0, (int) Math.floor(p - half / PITCH)),
        i1 = Math.min((int) LAST, (int) Math.ceil(p + half / PITCH));
    for (int i = i0; i <= i1; i++) {
      float x = m + (i - p) * PITCH, e = Scene.cl((half - Math.abs(x - m)) / 150) * a;
      boolean on = i <= Math.round(p);
      int min = seconds(i) / 60;
      boolean name = i == 0 || i < 20 && i % 4 == 0 && i != 4 * 3 && i != 4 || i >= 20 && i <= 75 && min % 5 == 0
          || i > 75 && min % 30 == 0;
      n.setColor(AMBER);
      n.setAlpha(Math.round((on ? 255 : 92) * e));
      q.drawRoundRect(x - 2.6f, top + 146, x + 2.6f, top + 224, 2.6f, 2.6f, n);
      if (name) c.say(q, "" + min, x, top + 124, 38, Scene.semi, AMBER, e * (on ? 1 : .42f), Paint.Align.CENTER);
    }
    n.setColor(AMBER);
    n.setAlpha(Math.round(255 * a));
    tri.rewind();
    tri.moveTo(m, top + 240);
    tri.lineTo(m + 15, top + 264);
    tri.lineTo(m - 15, top + 264);
    tri.close();
    q.drawPath(tri, n);
    Part b = parts.get(1);
    float z = 6 * b.press.x;
    n.setAlpha(Math.round((46 + 50 * Scene.cl(b.press.x)) * a));
    float dy = top - panel.top;
    q.drawRoundRect(b.at.left + z, b.at.top + dy + z / 2, b.at.right - z, b.at.bottom + dy - z / 2, 52, 52, n);
    c.say(q, b.name, b.at.centerX(), b.at.centerY() + dy + 14, 42, Scene.semi, AMBER, a, Paint.Align.CENTER);
    c.say(q, clock(seconds(Math.max(1, Math.min((int) LAST, Math.round(p)))) * 1000L), panel.right - 74,
        b.at.centerY() + dy + 35, 100, thin, AMBER, a, Paint.Align.RIGHT);
    q.restore();
  }

  private static final Typeface thin = Typeface.create("sans-serif-light", Typeface.NORMAL);
}

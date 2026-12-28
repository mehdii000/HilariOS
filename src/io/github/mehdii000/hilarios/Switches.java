package io.github.mehdii000.hilarios;

import android.app.PendingIntent;
import android.app.slice.*;
import android.content.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.net.ConnectivityManager;
import android.net.TetheringInterface;
import android.net.TetheringManager;
import android.net.Uri;
import android.nfc.NfcAdapter;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import java.util.*;

/**
 * What only Android itself may switch, asked for in the ways Android has for that. Slow thread, everything here; what
 * does not work throws or says so, and the button goes back. Mobile data and the Wi-Fi networks come from Android's
 * Settings app as "slices": pieces of its pages that other apps may show. The home app may use them without asking each
 * time (SliceManagerService: the default home and the assistant).
 */
final class Switches {
  // ---- hotspot, location, NFC: only ever when somebody presses the button ----
  private static volatile boolean shared;
  private static TetheringManager.TetheringEventCallback ear;

  static boolean hotspot(Control c) { return shared; }

  /** While the panel is open Android tells us whether the hotspot is on, right away and whenever that changes. */
  static void listen(Context c, boolean yes, Runnable changed) {
    TetheringManager m = c.getSystemService(TetheringManager.class);
    if (m == null || yes == (ear != null)) return;
    if (!yes) {
      TetheringManager.TetheringEventCallback e = ear;
      ear = null;
      m.unregisterTetheringEventCallback(e);
      return;
    }
    ear = new TetheringManager.TetheringEventCallback() {
      @Override
      public void onTetheredInterfacesChanged(Set<TetheringInterface> s) {
        boolean on = false;
        for (TetheringInterface i : s)
          on |= i.getType() == TetheringManager.TETHERING_WIFI;
        if (on != shared) {
          shared = on;
          changed.run();
        }
      }
    };
    m.registerTetheringEventCallback(Runnable::run, ear);
  }

  /**
   * Needs only "modify system settings", as long as the network asks for no permission of its own to share the
   * connection.
   */
  static void hotspot(Control c, boolean on, int no) {
    if (!Settings.System.canWrite(c.g)) {
      c.permit(Control.HOT, no);
      return;
    }
    TetheringManager m = c.g.getSystemService(TetheringManager.class);
    if (m == null) throw new IllegalStateException("no hotspot here");
    int wifi = TetheringManager.TETHERING_WIFI;
    if (on)
      m.startTethering(new TetheringManager.TetheringRequest.Builder(wifi).build(), Runnable::run,
          new TetheringManager.StartTetheringCallback() {
            @Override
            public void onTetheringFailed(int why) {
              Log.w("HilariOS", "hotspot refused: " + why);
              c.refused(Control.HOT, no);
            }
          });
    else try {
        ConnectivityManager o = c.g.getSystemService(ConnectivityManager.class);
        o.getClass().getMethod("stopTethering", int.class).invoke(o, wifi);
      } catch (ReflectiveOperationException e) {
        throw new IllegalStateException(e);
      } /* the official way to stop came later than the one to start */
  }

  static void location(Context c, boolean on) {
    Settings.Secure.putInt(c.getContentResolver(), "location_mode", on ? 3 : 0);
  }

  static boolean nfc(Context c) {
    NfcAdapter a = NfcAdapter.getDefaultAdapter(c);
    return a != null && a.isEnabled();
  }

  static void nfc(Context c, boolean on) {
    NfcAdapter a = NfcAdapter.getDefaultAdapter(c);
    try {
      if (!Boolean.TRUE.equals(a.getClass().getMethod(on ? "enable" : "disable").invoke(a)))
        throw new IllegalStateException("NFC says no");
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException(e);
    }
  }

  /** The times Android's own page offers. */
  static final int[] SPANS = {30000, 60000, 120000, 300000, 600000};

  static String span(int ms) {
    return ms <= 0 || ms > 86400000 ? "Never"
        : ms < 60000                ? ms / 1000 + " Seconds"
        : ms < 120000               ? "1 Minute"
                                    : ms / 60000 + " Minutes";
  }

  // ---- from Settings ----
  private static final Uri DATA = Uri.parse("content://com.android.settings.slices/action/mobile_data"),
                           NETS = Uri.parse("content://com.android.settings.slices/action/provider_model");
  private static final Set<SliceSpec> SPECS =
      Set.of(new SliceSpec("androidx.slice.LIST", 1), new SliceSpec("androidx.slice.BASIC", 1),
          new SliceSpec("androidx.app.slice.LIST", 1), new SliceSpec("androidx.app.slice.BASIC", 1));

  private static Slice slice(Context c, Uri u) { return c.getSystemService(SliceManager.class).bindSlice(u, SPECS); }

  /** The first switch in it. */
  private static SliceItem toggle(Slice s) {
    if (s != null)
      for (SliceItem i : s.getItems()) {
        if (SliceItem.FORMAT_ACTION.equals(i.getFormat()) && "toggle".equals(i.getSubType())) return i;
        if (SliceItem.FORMAT_SLICE.equals(i.getFormat()) || SliceItem.FORMAT_ACTION.equals(i.getFormat())) {
          SliceItem t = toggle(i.getSlice());
          if (t != null) return t;
        }
      }
    return null;
  }

  private static PendingIntent data;

  /** While the panel opens: Settings may have to be started for this, so that a tap need not wait. */
  static void ready(Context c) {
    try {
      SliceItem t = toggle(slice(c, DATA));
      if (t != null) data = t.getAction();
    } catch (RuntimeException e) {
      Log.w("HilariOS", "no switch for mobile data", e);
    }
  }

  /** false: there is no such switch here (no SIM, or another Settings app). */
  static boolean data(Context c, boolean on) {
    for (int n = 0; n < 3; n++) {
      if (data == null) ready(c);
      if (data != null) try {
          data.send(c, 0, new Intent().putExtra("android.app.slice.extra.TOGGLE_STATE", on));
          return true;
        } catch (PendingIntent.CanceledException e) {
          data = null;
        }
      SystemClock.sleep(150);
    }
    return false;
  }

  /** One Wi-Fi network, as Settings shows it. */
  static final class Net {
    String name, state;
    Icon icon;
    /** asks for a password */
    boolean shut;
    int strength = 3;
    /** the phone is in it, or on its way */
    boolean on, busy;
    PendingIntent tap;
  }

  private static boolean pinned;

  /** As long as somebody holds on to it, Settings looks for networks and keeps the list fresh. */
  static void watch(Context c, boolean yes) {
    if (yes == pinned) return;
    SliceManager m = c.getSystemService(SliceManager.class);
    try {
      if (yes) m.pinSlice(NETS, SPECS);
      else m.unpinSlice(NETS);
      pinned = yes;
    } catch (RuntimeException e) {
      Log.w("HilariOS", "networks not watched", e);
    }
  }

  /**
   * The strongest ones, the connected one first. Names stay in memory while the menu is open, and nowhere else. null =
   * Settings did not answer.
   */
  static List<Net> nets(Context c) {
    Slice s = slice(c, NETS);
    if (s == null) return null;
    List<Net> l = new ArrayList<>();
    for (SliceItem i : s.getItems()) {
      if (!SliceItem.FORMAT_SLICE.equals(i.getFormat()) || !i.hasHint(Slice.HINT_LIST_ITEM)) continue;
      Net n = new Net();
      boolean toggle = toggle(i.getSlice()) != null;
      row(i.getSlice(), n);
      if (toggle) continue; /* the switches of the SIM card and of Wi-Fi itself */
      if (n.name == null || n.name.isBlank() || n.tap == null || n.state == null)
        continue; /* the last line leads to all networks and says nothing about itself */
      n.on = n.tap.isActivity(); /* tapped, it shows its details; the others get connected */
      n.busy = n.state.endsWith("…") || n.state.endsWith("...");
      n.strength = strength(c, n.icon);
      l.add(n);
    }
    return l;
  }

  /**
   * Settings only gives a picture: a fan that is filled from below. So the filled part of its middle line tells how
   * strong the network is, 1 to 3.
   */
  private static int strength(Context c, Icon i) {
    Drawable d = i == null ? null : i.loadDrawable(c);
    if (d == null) return 3;
    int s = 48, on = 0, all = 0;
    Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
    d.setBounds(0, 0, s, s);
    d.draw(new Canvas(b));
    int top = 0, end = s - 1;
    while (top < s && b.getPixel(s / 2, top) >>> 24 < 40)
      top++;
    while (end > top && b.getPixel(s / 2, end) >>> 24 < 40)
      end--;
    for (int y = top; y <= end; y++) {
      all++;
      if (b.getPixel(s / 2, y) >>> 24 > 150) on++;
    }
    b.recycle();
    float v = all == 0 ? 1 : on / (float) all;
    return v > .82f ? 3 : v > .5f ? 2 : 1;
  }

  private static void row(Slice s, Net n) {
    for (SliceItem i : s.getItems())
      switch (i.getFormat()) {
        case SliceItem.FORMAT_TEXT: {
          String t = String.valueOf(i.getText());
          if (i.hasHint(Slice.HINT_TITLE)) {
            if (n.name == null) n.name = t;
          } else if (n.state == null) n.state = t;
          break;
        }
        case SliceItem.FORMAT_IMAGE:
          if (n.icon == null) n.icon = i.getIcon();
          else n.shut = true;
          break;
        case SliceItem.FORMAT_ACTION:
          if (n.tap == null) n.tap = i.getAction();
          if (n.icon == null) row(i.getSlice(), n);
          break;
        case SliceItem.FORMAT_SLICE:
          row(i.getSlice(), n);
          break;
      }
  }

  private Switches() {}
}

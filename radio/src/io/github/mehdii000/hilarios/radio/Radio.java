package io.github.mehdii000.hilarios.radio;

import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.*;
import android.os.Process;
import java.util.*;

/**
 * Switches Wi-Fi and Bluetooth for the Control Centre of HilariOS, and lists the paired Bluetooth devices for its small
 * menu. The answers go to HilariOS and nowhere else; nothing is kept or logged. call("wifi" or "bluetooth", "on" or
 * "off"): "ok" and the state of both. call("devices"): the paired ones, connected first, then as they were last used.
 * call("connect" or "disconnect", address): "ok".
 */
public final class Radio extends ContentProvider {
  @Override
  public Bundle call(String method, String arg, Bundle extras) {
    int who = Binder.getCallingUid();
    if (who != Process.SHELL_UID && who != Process.ROOT_UID
        && getContext().getPackageManager().checkSignatures(who, Process.myUid()) != PackageManager.SIGNATURE_MATCH)
      throw new SecurityException("only for HilariOS");
    long id = Binder.clearCallingIdentity();
    try {
      return "devices".equals(method)                               ? devices()
          : "connect".equals(method) || "disconnect".equals(method) ? link(arg, "connect".equals(method))
                                                                      : act(method, "on".equals(arg));
    } finally {
      Binder.restoreCallingIdentity(id);
    }
  }

  @SuppressWarnings({"deprecation", "MissingPermission"})
  private Bundle act(String what, boolean on) {
    Bundle b = new Bundle();
    WifiManager w = getContext().getSystemService(WifiManager.class);
    BluetoothManager m = getContext().getSystemService(BluetoothManager.class);
    BluetoothAdapter a = m == null ? null : m.getAdapter();
    try {
      if ("wifi".equals(what)) b.putBoolean("ok", w.setWifiEnabled(on));
      else if ("bluetooth".equals(what)) b.putBoolean("ok", a != null && (on ? a.enable() : a.disable()));
    } catch (RuntimeException e) {
      b.putBoolean("ok", false);
      b.putString("why", String.valueOf(e.getMessage()));
    }
    b.putBoolean("wifi", w.isWifiEnabled());
    b.putBoolean("bluetooth", a != null && a.isEnabled());
    return b;
  }

  /**
   * The two kinds of connection sound needs: music and calls. Android lets an app as old as this one open and close
   * them; keyboards and the like only from its own Settings.
   */
  private static final Line[] LINES = {new Line(BluetoothProfile.A2DP), new Line(BluetoothProfile.HEADSET)};

  /**
   * One of them. Asked for once: when Bluetooth goes off and on again, Android itself brings it back to the same
   * listener.
   */
  private static final class Line implements BluetoothProfile.ServiceListener {
    final int kind;
    private BluetoothProfile is;
    private long asked;
    private BluetoothAdapter by;

    Line(int k) { kind = k; }

    synchronized BluetoothProfile get() { return is; }

    @Override
    public synchronized void onServiceConnected(int p, BluetoothProfile v) {
      BluetoothProfile old = is;
      is = v;
      if (old != null && old != v) by.closeProfileProxy(kind, old);
      notifyAll();
    }

    @Override
    public synchronized void onServiceDisconnected(int p) {
      is = null;
    }

    synchronized void ask(BluetoothAdapter a, Context c) {
      long t = SystemClock.uptimeMillis();
      if (is != null || asked != 0 && t - asked < 10000) return;
      by = a;
      asked = a.getProfileProxy(c, this, kind) ? t : t - 1200;
    }

    /**
     * Waits only for the first 1.2 seconds. What does not come by then is left out, or every answer would take that
     * long.
     */
    synchronized void await() {
      try {
        for (long d; is == null && (d = asked + 1200 - SystemClock.uptimeMillis()) > 0;)
          wait(d);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
  }

  private BluetoothAdapter radio() {
    BluetoothManager m = getContext().getSystemService(BluetoothManager.class);
    return m == null ? null : m.getAdapter();
  }

  private void ready(BluetoothAdapter a) {
    for (Line l : LINES)
      l.ask(a, getContext());
    for (Line l : LINES)
      l.await();
  }

  /** 0 = not connected, 1 = connecting, 2 = connected, 3 = disconnecting. */
  @SuppressWarnings("MissingPermission")
  private int state(BluetoothDevice d) {
    int x = 0;
    for (Line l : LINES) {
      BluetoothProfile p = l.get();
      if (p == null) continue;
      int s = p.getConnectionState(d);
      if (s == BluetoothProfile.STATE_CONNECTED) return 2;
      if (s != 0) x = s;
    }
    return x == 0 && Boolean.TRUE.equals(ask(d, "isConnected")) ? 2 : x;
  }

  /** These are not in the SDK. */
  private static Object ask(Object o, String what) {
    try {
      return o.getClass().getMethod(what).invoke(o);
    } catch (ReflectiveOperationException | RuntimeException e) {
      return null;
    }
  }

  @SuppressWarnings("MissingPermission")
  private static boolean sound(BluetoothDevice d) {
    ParcelUuid[] u = d.getUuids();
    if (u != null)
      for (ParcelUuid x : u) {
        String s = x.toString();
        if (s.startsWith("0000110b") || s.startsWith("0000111e") || s.startsWith("00001108")) return true;
      }
    return false;
  }

  @SuppressWarnings("MissingPermission")
  private Bundle devices() {
    Bundle b = new Bundle();
    BluetoothAdapter a = radio();
    boolean on = a != null && a.isEnabled();
    b.putBoolean("bluetooth", on);
    if (!on) return b;
    ready(a);
    List<BluetoothDevice> all = new ArrayList<>(a.getBondedDevices());
    Object last = ask(a, "getMostRecentlyConnectedDevices");
    List<?> order = last instanceof List ? (List<?>) last : List.of();
    Map<BluetoothDevice, Integer> st = new HashMap<>();
    for (BluetoothDevice d : all)
      st.put(d, state(d));
    all.sort(Comparator.<BluetoothDevice>comparingInt(d -> st.get(d) == 2 ? 0 : 1).thenComparingInt(d -> {
      int i = order.indexOf(d);
      return i < 0 ? 999 : i;
    }));
    int n = all.size();
    String[] id = new String[n], name = new String[n];
    int[] kind = new int[n], state = new int[n], battery = new int[n];
    boolean[] able = new boolean[n];
    for (int i = 0; i < n; i++) {
      BluetoothDevice d = all.get(i);
      id[i] = d.getAddress();
      String s = d.getAlias();
      name[i] = s == null || s.isBlank() ? d.getName() : s;
      BluetoothClass c = d.getBluetoothClass();
      kind[i] = c == null ? 0 : c.getDeviceClass();
      state[i] = st.get(d);
      Object v = ask(d, "getBatteryLevel");
      battery[i] = v instanceof Integer ? (Integer) v : -1;
      able[i] = sound(d);
    }
    b.putStringArray("id", id);
    b.putStringArray("name", name);
    b.putIntArray("kind", kind);
    b.putIntArray("state", state);
    b.putIntArray("battery", battery);
    b.putBooleanArray("able", able);
    return b;
  }

  private Bundle link(String id, boolean on) {
    Bundle b = new Bundle();
    boolean ok = false;
    BluetoothAdapter a = radio();
    if (a != null && a.isEnabled() && BluetoothAdapter.checkBluetoothAddress(id)) {
      ready(a);
      BluetoothDevice d = a.getRemoteDevice(id);
      for (Line l : LINES) {
        BluetoothProfile p = l.get();
        if (p != null) try {
            ok |= Boolean.TRUE.equals(
                p.getClass().getMethod(on ? "connect" : "disconnect", BluetoothDevice.class).invoke(p, d));
          } catch (ReflectiveOperationException | RuntimeException e) {
          }
      }
    }
    b.putBoolean("ok", ok);
    return b;
  }

  @Override
  public boolean onCreate() {
    return true;
  }

  @Override
  public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
    return null;
  }

  @Override
  public String getType(Uri u) {
    return null;
  }

  @Override
  public Uri insert(Uri u, ContentValues v) {
    return null;
  }

  @Override
  public int delete(Uri u, String s, String[] a) {
    return 0;
  }

  @Override
  public int update(Uri u, ContentValues v, String s, String[] a) {
    return 0;
  }
}

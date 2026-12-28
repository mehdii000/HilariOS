package io.github.mehdii000.hilarios;

import android.content.Context;
import android.hardware.camera2.*;
import android.os.*;
import android.util.Log;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The torch, for everything of ours that shows or switches it. On a thread of its own, because the camera service of
 * some phones locks up for good when the torch goes on and off every 0.3 seconds (Redmi Note 12 Pro): whoever asks it
 * anything then waits forever, no app gets the camera, and only a restart helps. So one order at a time, a rest before
 * the next, and only the newest wish counts. If it hangs all the same, nothing but this thread does.
 */
final class Lamp {
  /** Milliseconds between two orders. */
  private static final int REST = 700;

  /** How it really is, whoever switched it. */
  static volatile boolean on;
  private static volatile boolean want;
  private static long last = -REST;
  private static String id;
  private static Handler h;
  private static CameraManager m;
  private static final List<Runnable> eyes = new CopyOnWriteArrayList<>();

  /** r runs on this thread whenever the torch changes, and once now. It must be quick. */
  static void listen(Context c, Runnable r) {
    eyes.add(r);
    begin(c);
    h.post(r);
  }

  static void deaf(Runnable r) { eyes.remove(r); }

  /** Any thread, returns at once. */
  static void set(Context c, boolean yes) {
    begin(c);
    h.post(() -> wish(yes));
  }

  /** The other way round, counted from the last wish if that is still on its way. */
  static void flip(Context c) {
    begin(c);
    h.post(() -> wish(!(h.hasCallbacks(order) ? want : on)));
  }

  private static void wish(boolean yes) {
    want = yes;
    h.removeCallbacks(order);
    h.postDelayed(order, Math.max(0, last + REST - SystemClock.uptimeMillis()));
  }

  private static final Runnable order = Lamp::order;

  private static void order() {
    if (id == null || want == on) return;
    try {
      m.setTorchMode(id, want);
    } catch (Exception e) {
      Log.w("HilariOS", "torch refused", e);
      tell();
    }
    last = SystemClock.uptimeMillis();
  } // refused: another app has the camera

  private static void tell() {
    for (Runnable r : eyes)
      r.run();
  }

  private static void now(boolean yes) {
    if (yes == on) return;
    on = yes;
    tell();
  }

  private static synchronized void begin(Context c) {
    if (h != null) return;
    HandlerThread t = new HandlerThread("torch");
    t.start();
    h = new Handler(t.getLooper());
    Context a = c.getApplicationContext();
    h.post(() -> {
      try {
        m = a.getSystemService(CameraManager.class);
        for (String s : m.getCameraIdList())
          if (Boolean.TRUE.equals(m.getCameraCharacteristics(s).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) {
            id = s;
            break;
          }
        m.registerTorchCallback(new CameraManager.TorchCallback() {
          @Override
          public void onTorchModeChanged(String s, boolean yes) {
            if (s.equals(id)) now(yes);
          }
          @Override
          public void onTorchModeUnavailable(String s) {
            if (s.equals(id)) now(false);
          }
        }, h);
      } catch (Exception e) {
        Log.w("HilariOS", "torch not watched", e);
      }
    });
  }
}

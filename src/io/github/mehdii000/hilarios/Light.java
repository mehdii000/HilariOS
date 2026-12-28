package io.github.mehdii000.hilarios;

import android.content.Context;
import android.hardware.*;
import android.os.*;
import android.view.View;

/**
 * Glass only looks like glass when the light on it moves. The bright line at its edge follows the way the phone is
 * held, and what lies behind shifts a little, as if there were some depth. Only while the home screen is in front and
 * nothing flies over it. Nothing is painted while the phone lies still or a hand only trembles; after two quiet seconds
 * the sensor is only read five times a second. Painting the whole home screen for it 60 times a second took 88 % of a
 * core together with Android's share. So: 30 times, and after 20 seconds without a touch not at all until the next one.
 */
final class Light implements SensorEventListener {
  private static final int FAST = 33000, SLOW = 200000;
  private final Home.Pad pad;
  private final View v;
  private final SensorManager sm;
  private final Sensor s;
  private final PowerManager pm;
  private boolean on, quick;
  private float x, y;
  private long moved, touched;

  Light(Home.Pad v) {
    pad = v;
    this.v = v;
    Context c = v.getContext();
    sm = c.getSystemService(SensorManager.class);
    pm = c.getSystemService(PowerManager.class);
    s = sm.getDefaultSensor(Sensor.TYPE_GRAVITY);
  }

  private final Runnable start = this::start;

  private void start() {
    if (on || s == null || !Home.front || !Home.focused || pm.isPowerSaveMode()) return;
    on = true;
    moved = SystemClock.uptimeMillis();
    x = Glass.swayX / (DEEP * 1.3f);
    y = Glass.swayY / DEEP;
    quick = true;
    sm.registerListener(this, s, FAST);
  }

  /** A finger is on the home screen. */
  void touch() {
    touched = SystemClock.uptimeMillis();
    if (!on && Home.front && Home.focused) {
      v.removeCallbacks(start);
      v.postDelayed(start, 300);
    }
  }

  /** Waits a moment, so an app that is still flying home has the graphics chip for itself. */
  void on() {
    touched = SystemClock.uptimeMillis();
    v.removeCallbacks(start);
    v.postDelayed(start, 800);
  }

  void off() {
    v.removeCallbacks(start);
    if (!on) return;
    on = false;
    sm.unregisterListener(this);
  }

  private void pace(boolean fast) {
    if (quick == fast) return;
    quick = fast;
    sm.unregisterListener(this);
    sm.registerListener(this, s, fast ? FAST : SLOW);
  }

  private static final float DEEP = 24;

  @Override
  public void onSensorChanged(SensorEvent e) {
    if (!on || pad.moving()) return;
    float gx = e.values[0] / 9.81f, gy = e.values[1] / 9.81f, k = quick ? .32f : 1;
    long t = SystemClock.uptimeMillis();
    if (t - touched > 20000) {
      off();
      return;
    }
    if (!quick) {
      if (Math.abs(gx - x) > .02f || Math.abs(gy - y) > .02f) {
        moved = t;
        pace(true);
      }
      return;
    }
    x += (gx - x) * k;
    y += (gy - y) * k;
    float sx = Math.max(-.92f, Math.min(.92f, -x * 1.5f)), wx = x * DEEP * 1.3f, wy = y * DEEP;
    if (Math.abs(sx) < .03f && Math.abs(wy) < .5f) sx = wx = wy = 0; // lying flat: exactly the finished pictures
    if (Math.abs(sx - Glass.sunX) > .02f || Math.abs(wx - Glass.swayX) > .3f || Math.abs(wy - Glass.swayY) > .3f
        || sx == 0 && wx == 0 && wy == 0 && !Glass.flat()) {
      moved = t;
      Glass.light(sx, wx, wy);
      v.invalidate();
    } else if (t - moved > 2000) pace(false);
  }

  @Override
  public void onAccuracyChanged(Sensor s, int a) {}
}

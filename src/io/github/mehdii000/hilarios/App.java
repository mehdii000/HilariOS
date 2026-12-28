package io.github.mehdii000.hilarios;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.os.Process;
import android.util.Log;
import android.view.*;

/** Measures the screen before anything else is there. Everything that draws takes its places from that (Size). */
public final class App extends Application {
  /** the whole screen, held upright, and the height of its status bar: real pixels */
  static Point screen;
  static int bar;

  private static Point measure(Context c) {
    Display d = c.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
    Point p = new Point();
    if (d != null) d.getRealSize(p); /* also right when somebody has chosen a lower resolution than the panel has */
    return p.x <= 0 || p.y <= 0 ? null : new Point(Math.min(p.x, p.y), Math.max(p.x, p.y));
  }

  @Override
  protected void attachBaseContext(Context c) {
    super.attachBaseContext(c);
    screen = measure(this);
    try {
      WindowMetrics m = getSystemService(WindowManager.class).getMaximumWindowMetrics();
      bar = m.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top;
      if (m.getBounds().width() > m.getBounds().height()) { /* on its side it can be lower: ask for the upright one */
        int id = getResources().getIdentifier("status_bar_height_portrait", "dimen", "android");
        if (id == 0) id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (id != 0) bar = Math.max(bar, getResources().getDimensionPixelSize(id));
      }
    } catch (RuntimeException e) {
      Log.w("HilariOS", "height of the status bar unknown", e);
    }
  }

  /**
   * Another resolution was chosen in the settings. Every picture and place we have is for the old one, so we begin
   * again: Android starts the home screen and the service by itself.
   */
  @Override
  public void onConfigurationChanged(Configuration c) {
    super.onConfigurationChanged(c);
    Point p = measure(this);
    if (p == null || screen == null || p.equals(screen) || p.x < 320) return; /* so small: not the screen (Ear) */
    Log.i("HilariOS", "another screen size: starting again");
    Process.killProcess(Process.myPid());
  }
}

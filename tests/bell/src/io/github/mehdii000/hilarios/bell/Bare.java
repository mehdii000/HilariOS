package io.github.mehdii000.hilarios.bell;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.*;

/**
 * Shows nothing but the wallpaper of the phone, without bars and icons, so a picture of it can be taken: HilariOS
 * needs the same picture for its glass.
 */
public class Bare extends Activity {
  @Override
  protected void onCreate(Bundle s) {
    super.onCreate(s);
    Window w = getWindow();
    w.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
    w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
    w.setDecorFitsSystemWindows(false);
    WindowManager.LayoutParams p = w.getAttributes();
    p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
    w.setAttributes(p);
    setContentView(new View(this));
  }

  @Override
  public void onWindowFocusChanged(boolean f) {
    if (!f) return;
    WindowInsetsController c = getWindow().getInsetsController();
    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    c.hide(WindowInsets.Type.systemBars());
  }
}

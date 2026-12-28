package io.github.mehdii000.hilarios;

import android.app.*;
import android.os.Bundle;

/**
 * An empty page behind the lock screen that asks for the PIN. Never over it (setShowWhenLocked): HyperOS then puts its
 * PIN pad away again at once. What was pressed happens after that (Control.unlocked). Only a page may ask Android for
 * this.
 */
public final class Unlock extends Activity {
  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    getSystemService(KeyguardManager.class).requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
      @Override
      public void onDismissSucceeded() {
        finish();
      }
      @Override
      public void onDismissCancelled() {
        forget();
      }
      @Override
      public void onDismissError() {
        forget();
      }
    });
  }

  private void forget() {
    Gestures g = Gestures.self;
    if (g != null) g.ui.post(g.control::forget);
    finish();
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (!getSystemService(KeyguardManager.class).isKeyguardLocked()) finish();
  }

  @Override
  @SuppressWarnings("deprecation")
  public void finish() {
    super.finish();
    overridePendingTransition(0, 0);
  }
}

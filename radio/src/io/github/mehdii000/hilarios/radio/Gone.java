package io.github.mehdii000.hilarios.radio;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.util.Log;

/**
 * HilariOS has been removed from the phone. While its island showed the messages, Android's own pop-ups were off, and
 * nobody else would switch them on again: calls and alarms would show nowhere. This is the only setting this app ever
 * writes, and the only moment it does.
 */
public final class Gone extends BroadcastReceiver {
  private static final String HOME = "io.github.mehdii000.hilarios", CARDS = "heads_up_notifications_enabled";

  @Override
  public void onReceive(Context c, Intent i) {
    if (!Intent.ACTION_PACKAGE_FULLY_REMOVED.equals(i.getAction()) || i.getData() == null
        || !HOME.equals(i.getData().getSchemeSpecificPart()))
      return;
    try {
      boolean done = Settings.Global.putInt(c.getContentResolver(), CARDS, 1);
      Log.i("HilariOSRadio", "HilariOS is gone, Android shows messages again: " + done);
    } catch (SecurityException e) {
      Log.w("HilariOSRadio", "not allowed to switch the pop-ups on again");
    }
  }
}

package io.github.mehdii000.hilarios;

import android.app.*;
import android.content.*;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Log;
import java.util.Calendar;

/**
 * Do Not Disturb with an end: for an hour, until the evening, until the morning. Android is asked to wake us at that
 * time, also while the phone sleeps; some minutes late is possible then. The end is kept, so it outlives a restart.
 * Whoever switches the silence off meanwhile, by whatever way, takes the end with it: it must never end something begun
 * later.
 */
public final class Quiet extends BroadcastReceiver {
  /** The ways, and the hours of the day they end at. */
  static final int NONE = 0, OPEN = 1, HOUR = 2, EVENING = 3, MORNING = 4, EVE = 19, MORN = 7;
  /** The one that is on; NONE also when somebody else began it. */
  static volatile int way;

  private static SharedPreferences kept(Context c) { return c.getSharedPreferences("quiet", 0); }

  /** 0 = no end. */
  static long end(Context c) { return kept(c).getLong("end", 0); }

  /** The time has come. Listed in the manifest, so it arrives even when nothing of ours is running. */
  @Override
  public void onReceive(Context c, Intent i) {
    PendingResult r = goAsync();
    new Thread(() -> {
      try {
        check(c);
      } finally {
        r.finish();
      }
    }, "silence").start();
  }

  private static final BroadcastReceiver changed = new BroadcastReceiver() {
    public void onReceive(Context c, Intent i) {
      Gestures g = Gestures.self;
      if (g != null) g.later(() -> check(g));
    }
  };

  static void listen(Context c) {
    c.registerReceiver(
        changed, new IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED), Context.RECEIVER_EXPORTED);
  }

  static void deaf(Context c) {
    try {
      c.unregisterReceiver(changed);
    } catch (IllegalArgumentException e) {
    }
  }

  private static PendingIntent wake(Context c) {
    return PendingIntent.getBroadcast(
        c, 0, new Intent(c, Quiet.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
  }

  private static boolean silent(Context c) {
    return c.getSystemService(NotificationManager.class).getCurrentInterruptionFilter()
        != NotificationManager.INTERRUPTION_FILTER_ALL;
  }

  /** Slow thread, like everything here. */
  static synchronized void set(Context c, boolean on, int how) {
    long end = !on       ? 0
        : how == HOUR    ? System.currentTimeMillis() + 3600000
        : how == EVENING ? at(EVE)
        : how == MORNING ? at(MORN)
                         : 0;
    began = SystemClock.elapsedRealtime();
    keep(c, on ? how : NONE, end);
    try {
      c.getSystemService(NotificationManager.class)
          .setInterruptionFilter(
              on ? NotificationManager.INTERRUPTION_FILTER_PRIORITY : NotificationManager.INTERRUPTION_FILTER_ALL);
    } catch (RuntimeException e) {
      keep(c, NONE, 0);
      throw e;
    }
  }

  private static long began;

  private static void keep(Context c, int how, long end) {
    way = how;
    kept(c).edit().putLong("end", end).putInt("way", how).apply();
    alarm(c, end);
  }

  private static void alarm(Context c, long end) {
    AlarmManager a = c.getSystemService(AlarmManager.class);
    if (end > 0) a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, wake(c));
    else a.cancel(wake(c));
  }

  /**
   * Is it time, or has somebody else ended it already? Also asked when our service starts and when the phone is
   * unlocked.
   */
  static synchronized void check(Context c) {
    int w = kept(c).getInt("way", NONE);
    long e = end(c);
    way = w;
    if (w == NONE) return;
    boolean fresh =
        began > 0 && SystemClock.elapsedRealtime() - began < 2500; /* Android has not quite switched it on yet */
    try {
      if (!silent(c)) {
        if (!fresh) keep(c, NONE, 0);
        else {
          Gestures g = Gestures.self;
          if (g != null) g.ui.postDelayed(() -> g.later(() -> check(g)), 2600);
        }
        return;
      }
      if (e == 0) return;
      if (System.currentTimeMillis() < e - 500) {
        alarm(c, e);
        return;
      }
      keep(c, NONE, 0);
      c.getSystemService(NotificationManager.class).setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
      Log.i("HilariOS", "Do Not Disturb is over");
    } catch (RuntimeException x) {
      keep(c, NONE, 0);
      Log.w("HilariOS", "silence not ended", x);
    } // the owner has taken the access back
  }

  /** The next time it is this hour. */
  private static long at(int hour) {
    Calendar c = Calendar.getInstance();
    c.set(Calendar.HOUR_OF_DAY, hour);
    c.set(Calendar.MINUTE, 0);
    c.set(Calendar.SECOND, 0);
    c.set(Calendar.MILLISECOND, 0);
    if (c.getTimeInMillis() <= System.currentTimeMillis()) c.add(Calendar.DAY_OF_MONTH, 1);
    return c.getTimeInMillis();
  }
}

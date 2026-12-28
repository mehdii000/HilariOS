package io.github.mehdii000.hilarios.bell;

import android.app.*;
import android.content.*;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.nio.file.Files;

/**
 * HilariOS Bell: one button for each kind of made-up notification. They ring after a few seconds, so there is time to
 * go to the home screen or into another app.
 */
public final class Bell extends Activity {
  static final String[][] KINDS = {{"message", "Message"}, {"chat", "Three messages in a row"},
      {"group", "Three people at once"}, {"long", "Long text"}, {"thread", "Chat with a button (pull it down)"},
      {"talkmore", "The same in a group"}, {"news", "Long news (pull it down)"},
      {"mail", "Mail (quiet kind, no pop-up)"}, {"silent", "Silent (must not show)"},
      {"private", "Marked as secret (shows all the same)"}, {"update", "Same one changes silently"},
      {"timer", "Timer, one minute"}, {"progress", "Download (must not show)"}, {"call", "Incoming call"},
      {"alarm", "Alarm"}, {"incall", "Running call (screen must stay on)"}, {"clear", "Clear all"}};

  @Override
  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    Log.i("HilariOSBell", "opened from " + i.getStringExtra("from"));
  }

  /**
   * For tests/quick.sh: a file "slow" with a number of milliseconds in this app's folder makes it as slow to start as
   * a heavy app, and orange, so it cannot be missed.
   */
  private int slow() {
    try {
      return Integer.parseInt(
          new String(Files.readAllBytes(new File(getExternalFilesDir(null), "slow").toPath())).trim());
    } catch (Exception e) {
      return 0;
    }
  }

  /** Busy when it comes back as well: Android then waits up to half a second until it lets go of the screen. */
  @Override
  protected void onResume() {
    super.onResume();
    int slow = slow();
    if (slow > 0) new Handler(Looper.getMainLooper()).post(() -> SystemClock.sleep(slow));
  }

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    int slow = slow();
    if (slow > 0) {
      SystemClock.sleep(slow);
      View o = new View(this);
      o.setBackgroundColor(0xFFFF9500);
      setContentView(o);
      return;
    }
    Log.i("HilariOSBell", "opened from " + getIntent().getStringExtra("from"));
    LinearLayout v = new LinearLayout(this);
    v.setOrientation(LinearLayout.VERTICAL);
    int p = Math.round(20 * getResources().getDisplayMetrics().density);
    v.setPadding(p, p, p, p);
    TextView t = new TextView(this);
    t.setText("Rings 4 seconds after the tap. Go wherever you want to see it.");
    t.setPadding(0, 0, 0, p);
    v.addView(t);
    for (String[] k : KINDS) {
      Button x = new Button(this);
      x.setText(k[1]);
      x.setAllCaps(false);
      x.setOnClickListener(w -> {
        if (k[0].equals("incall")) {
          startActivity(new Intent(this, InCall.class));
          return;
        }
        Context c = getApplicationContext();
        new Handler(Looper.getMainLooper()).postDelayed(() -> Ring.ring(c, k[0]), k[0].equals("clear") ? 0 : 4000);
      });
      v.addView(x);
    }
    ScrollView s = new ScrollView(this);
    s.setFitsSystemWindows(true);
    s.addView(v);
    setContentView(s);
    if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
      requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 1);
  }
}

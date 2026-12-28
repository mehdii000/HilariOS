package io.github.mehdii000.hilarios.bell;

import android.app.*;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.*;

/** The whole-screen side of the made-up call and alarm. Closes by itself. */
public final class Full extends Activity {
  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    Log.i("HilariOSBell", "call or alarm opened");
    TextView t = new TextView(this);
    t.setText("Made-up call or alarm\n\nTap to close");
    t.setTextSize(26);
    t.setGravity(Gravity.CENTER);
    t.setOnClickListener(v -> end());
    setContentView(t);
    h.postDelayed(end, 5000);
  }

  private final Handler h = new Handler(Looper.getMainLooper());
  private final Runnable end = this::end;

  /** Someone left it: it must not clear what rings later. */
  @Override
  protected void onStop() {
    super.onStop();
    h.removeCallbacks(end);
    finish();
  }

  private void end() {
    Ring.ring(getApplicationContext(), "clear");
    finish();
  }
}

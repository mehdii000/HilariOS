package io.github.mehdii000.hilarios.bell;

import android.app.*;
import android.os.*;
import android.util.Log;
import android.widget.*;

/** Another page of the same app during the made-up call: here the keyboard has to work. */
public final class Write extends Activity {
  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    EditText e = new EditText(this);
    e.setHint("Tap here, the keyboard should come");
    FrameLayout f = new FrameLayout(this);
    FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, 200);
    p.topMargin = 700;
    f.addView(e, p);
    setContentView(f);
    e.setOnFocusChangeListener((v, on) -> Log.i("HilariOSBell", "text field " + on));
  }

  @Override
  public void onWindowFocusChanged(boolean on) {
    Log.i("HilariOSBell", "write page in front " + on);
  }
}

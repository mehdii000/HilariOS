package io.github.mehdii000.hilarios.bell;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.media.*;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.*;

/**
 * A made-up running call: speaks in the call mode (silence), asks for the ear sensor like a real one, counts touches.
 * With "rings" it is answered after 1.5 seconds, like an incoming one. With "lets" it wants the sensor only while this
 * screen is in front, without it on every page of the app. The ring "callover" ends the call but leaves this screen, as
 * WhatsApp does. Hangs up by itself after 25 seconds. Named like the call screen of Google's Phone app, because
 * HilariOS goes by the name.
 */
public final class InCall extends Activity {
  private static InCall self;

  static void hangUp(Context c) {
    for (ActivityManager.AppTask t : c.getSystemService(ActivityManager.class).getAppTasks())
      t.finishAndRemoveTask();
  }

  static void end() {
    if (self != null) self.over();
  }

  private void over() {
    h.removeCallbacksAndMessages(null);
    if (near.isHeld()) near.release();
    getSystemService(AudioManager.class).setMode(AudioManager.MODE_NORMAL);
    Log.i("HilariOSBell", "made-up call over, its screen stays");
  }

  private final Handler h = new Handler(Looper.getMainLooper());
  private PowerManager.WakeLock near;
  private AudioTrack line;
  private int n;

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    self = this;
    setShowWhenLocked(true);
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setGravity(Gravity.CENTER);
    l.setBackgroundColor(Color.rgb(24, 62, 58));
    setContentView(l);
    TextView t = new TextView(this);
    t.setText("Made-up call\n\nThe screen should stay on");
    t.setTextColor(Color.WHITE);
    t.setTextSize(24);
    t.setGravity(Gravity.CENTER);
    l.addView(t, -1, 700);
    add(l, "Count a touch", v -> {
      ((Button) v).setText("Touches: " + ++n);
      Log.i("HilariOSBell", "touch " + n);
    });
    add(l, "Write something", v -> startActivity(new Intent(this, Write.class)));
    add(l, "Hang up", v -> finish());
    AudioManager a = getSystemService(AudioManager.class);
    boolean rings = getIntent().getBooleanExtra("rings", false);
    a.setMode(rings ? AudioManager.MODE_RINGTONE : AudioManager.MODE_IN_COMMUNICATION);
    int s = AudioTrack.getMinBufferSize(16000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
    line = new AudioTrack.Builder()
               .setAudioAttributes(
                   new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).build())
               .setAudioFormat(new AudioFormat.Builder()
                       .setSampleRate(16000)
                       .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                       .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                       .build())
               .setBufferSizeInBytes(Math.max(s, 32000))
               .setTransferMode(AudioTrack.MODE_STATIC)
               .build();
    line.write(new byte[32000], 0, 32000);
    line.setLoopPoints(0, 16000, -1);
    line.play();
    near = getSystemService(PowerManager.class)
               .newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "hilarios-bell:near");
    if (rings)
      h.postDelayed(() -> {
        a.setMode(AudioManager.MODE_IN_COMMUNICATION);
        Log.i("HilariOSBell", "made-up call answered");
        h.postDelayed(() -> {
          near.acquire(26000);
          Log.i("HilariOSBell", "asks for the ear sensor");
        }, 200);
      }, 1500);
    else near.acquire(26000);
    Log.i("HilariOSBell", "made-up call running");
    h.postDelayed(this::finish, 25000);
  }

  private void add(LinearLayout l, String s, View.OnClickListener c) {
    Button b = new Button(this);
    b.setText(s);
    b.setAllCaps(false);
    b.setOnClickListener(c);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(800, 190);
    p.topMargin = 40;
    l.addView(b, p);
  }

  private boolean lets() { return getIntent().getBooleanExtra("lets", false); }

  @Override
  protected void onStop() {
    super.onStop();
    if (lets() && near.isHeld()) near.release();
  }

  @Override
  protected void onRestart() {
    super.onRestart();
    if (lets() && !near.isHeld()) near.acquire(26000);
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    h.removeCallbacksAndMessages(null);
    if (near.isHeld()) near.release();
    line.release();
    if (self == this) self = null;
    getSystemService(AudioManager.class).setMode(AudioManager.MODE_NORMAL);
    Log.i("HilariOSBell", "made-up call over");
  }
}

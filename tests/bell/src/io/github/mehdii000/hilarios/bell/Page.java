package io.github.mehdii000.hilarios.bell;

import android.app.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.graphics.*;
import android.media.*;
import android.media.session.*;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.view.ViewGroup;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A page with nothing private on it, to look at glass over something bright, dark or colourful, and a source of silence
 * for testing the volume. Only the PC can open it. am start -n io.github.mehdii000.hilarios.bell/.Page --es look
 * white|black|colours|roll|bank|chat|face --es secret yes|no --es turn up|side|other --es play
 * none|media|alarm|cast|call|ring --es talk speaker|ear What is not eaten by somebody else reaches onKeyDown and is
 * written into the log (tag HilariOSBell).
 */
public class Page extends Activity {
  private String look = "white";
  private MediaSession session;
  private AudioTrack track;
  private int far = 12;
  private long began;
  private static final int[] C = {
      0xFFFF5A4E, 0xFFFFB02E, 0xFFFFF3D6, 0xFF35C759, 0xFF1AA7EC, 0xFF6C5CE7, 0xFFFFFFFF, 0xFFFF6FB5, 0xFF14213D};

  @Override
  protected void onCreate(Bundle s) {
    super.onCreate(s);
    began = SystemClock.uptimeMillis();
    Window w = getWindow();
    w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    w.setDecorFitsSystemWindows(false);
    WindowManager.LayoutParams p = w.getAttributes();
    p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
    w.setAttributes(p);
    setContentView(new View(this) {
      private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
      @Override
      protected void onDraw(Canvas c) {
        if (look.equals("black")) {
          c.drawColor(0xFF000000);
          return;
        }
        if (look.equals("bank") || look.equals("chat") || look.equals("face")) {
          made(c, q, getWidth(), getHeight());
          return;
        }
        c.drawColor(0xFFFFFFFF);
        float off = look.equals("roll") ? (SystemClock.uptimeMillis() - began) * .5f % (C.length * 220) : 0;
        if (look.equals("white")) {
          q.setColor(0xFFE5E5EA);
          for (int i = 0; i < 14; i++)
            c.drawRoundRect(48, 160 + i * 170, getWidth() - 48, 290 + i * 170, 40, 40, q);
          return;
        }
        for (int i = -C.length; i < 24; i++) {
          q.setColor(C[Math.floorMod(i, C.length)]);
          c.drawRect(0, i * 220 + off, getWidth(), i * 220 + 220 + off, q);
          q.setColor(C[Math.floorMod(i + 4, C.length)]);
          c.drawCircle(getWidth() - 130, i * 220 + 110 + off, 70, q);
        }
        if (look.equals("roll")) postInvalidateOnAnimation();
      }
    });
    onNewIntent(getIntent());
  }

  @Override
  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    String l = i.getStringExtra("look"), t = i.getStringExtra("turn"), p = i.getStringExtra("play");
    if (l != null) look = l;
    String x = i.getStringExtra("secret");
    if (x != null) {
      if (x.equals("yes")) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
      else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    if (t != null)
      setRequestedOrientation(t.equals("side") ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
              : t.equals("other")              ? ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                                               : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    if (p != null) play(p);
    if (i.getStringExtra("talk") != null) talk(i.getStringExtra("talk").equals("speaker"));
    getWindow().getDecorView().findViewById(android.R.id.content).invalidate();
    ((ViewGroup) findViewById(android.R.id.content)).getChildAt(0).invalidate();
  }

  /**
   * What people lock: large numbers, names and messages, a face. All made up, to see whether any of it can still be
   * made out in the switcher (tests/frost.sh).
   */
  private void made(Canvas c, Paint q, int w, int h) {
    q.setTypeface(Typeface.DEFAULT_BOLD);
    String[] who = {"Lina Test", "Omar Test", "Coffee Corner", "City Tram", "Test Books", "Water Works", "Night Cinema",
        "Garden Shop"};
    if (look.equals("bank")) {
      c.drawColor(0xFFF4F5F8);
      q.setColor(0xFF1B3A8A);
      c.drawRect(0, 0, w, 760, q);
      q.setColor(0xFFFFFFFF);
      q.setTextSize(52);
      c.drawText("Total balance", 70, 330, q);
      q.setTextSize(150);
      c.drawText("$12,480.55", 66, 510, q);
      q.setColor(0xFFFFB02E);
      c.drawRoundRect(70, 590, 400, 690, 50, 50, q);
      q.setColor(0xFF14213D);
      q.setTextSize(44);
      c.drawText("Send", 180, 656, q);
      for (int i = 0; i < 8; i++) {
        float y = 900 + i * 180;
        q.setColor(C[(i * 2 + 3) % 8]);
        c.drawCircle(120, y, 52, q);
        q.setColor(0xFF15171C);
        q.setTextSize(46);
        c.drawText(who[i], 210, y + 16, q);
        q.setColor(i % 3 == 0 ? 0xFF1E9E4A : 0xFF15171C);
        c.drawText((i % 3 == 0 ? "+" : "-") + "$" + (37 + i * 83) + ".20", 800, y + 16, q);
      }
      return;
    }
    if (look.equals("chat")) {
      c.drawColor(0xFF0E1621);
      for (int i = 0; i < 11; i++) {
        boolean me = i % 3 == 1;
        float y = 220 + i * 195, x = me ? 330 : 40;
        q.setColor(me ? 0xFF2B7A4B : 0xFF253241);
        c.drawRoundRect(x, y, x + 710, y + 160, 40, 40, q);
        q.setColor(0xFFF2F4F7);
        q.setTextSize(46);
        c.drawText(i == 4 ? "The code is 4821 77"
                : me      ? "See you at eight then"
                          : "Meet me at the bridge",
            x + 40, y + 98, q);
      }
      return;
    }
    c.drawColor(0xFF7FB3D5);
    q.setColor(0xFF3B2314);
    c.drawOval(150, 380, w - 150, 1500, q);
    q.setColor(0xFFE0A37E);
    c.drawOval(230, 560, w - 230, 1800, q);
    q.setColor(0xFFFFFFFF);
    c.drawOval(330, 1010, 490, 1100, q);
    c.drawOval(w - 490, 1010, w - 330, 1100, q);
    q.setColor(0xFF2B1A10);
    c.drawCircle(412, 1055, 38, q);
    c.drawCircle(w - 412, 1055, 38, q);
    c.drawRoundRect(310, 920, 500, 950, 14, 14, q);
    c.drawRoundRect(w - 500, 920, w - 310, 950, 14, 14, q);
    q.setColor(0xFFC98560);
    c.drawOval(490, 1120, 590, 1330, q);
    q.setColor(0xFFB23A48);
    c.drawOval(400, 1450, 680, 1560, q);
    q.setColor(0xFF2E5E4E);
    c.drawRect(120, 1880, w - 120, h, q);
  }

  @Override
  public void onWindowFocusChanged(boolean f) {
    if (!f) return;
    WindowInsetsController c = getWindow().getInsetsController();
    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    c.hide(WindowInsets.Type.systemBars());
  }

  @Override
  public boolean onKeyDown(int k, KeyEvent e) {
    if (e.getRepeatCount() == 0) Log.i("HilariOSBell", "the page got key " + k);
    return k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || super.onKeyDown(k, e);
  }

  /**
   * How long a touch takes from the screen to an app, in microseconds: half of them, 95 of 100, and how many. For
   * tests/touch.sh.
   */
  private final List<Long> took = new ArrayList<>();

  @Override
  public boolean dispatchTouchEvent(MotionEvent e) {
    int a = e.getActionMasked();
    if (a == MotionEvent.ACTION_DOWN) {
      Log.i("HilariOSBell", "the page got a touch");
      took.clear();
      findViewById(android.R.id.content).requestUnbufferedDispatch(e);
    }
    if (Build.VERSION.SDK_INT >= 34) took.add((System.nanoTime() - e.getEventTimeNanos()) / 1000);
    if (a == MotionEvent.ACTION_UP && took.size() > 50) {
      Collections.sort(took);
      Log.i("HilariOSBell",
          "touch " + took.get(took.size() / 2) + " " + took.get(took.size() * 95 / 100) + " " + took.size());
    }
    return super.dispatchTouchEvent(e) || true;
  }

  /** In a call: through the loudspeaker or at the ear, two devices with a volume of their own. */
  private void talk(boolean loud) {
    AudioManager a = getSystemService(AudioManager.class);
    for (AudioDeviceInfo d : a.getAvailableCommunicationDevices())
      if (d.getType() == (loud ? AudioDeviceInfo.TYPE_BUILTIN_SPEAKER : AudioDeviceInfo.TYPE_BUILTIN_EARPIECE))
        Log.i("HilariOSBell", "talks through " + d.getType() + ": " + a.setCommunicationDevice(d));
  }

  @Override
  protected void onDestroy() {
    play("none");
    super.onDestroy();
  }

  private void play(String what) {
    AudioManager a = getSystemService(AudioManager.class);
    if (session != null) {
      session.release();
      session = null;
    }
    if (track != null) {
      track.release();
      track = null;
    }
    a.setMode(what.equals("call") ? AudioManager.MODE_IN_COMMUNICATION
            : what.equals("ring") ? AudioManager.MODE_RINGTONE
                                  : AudioManager.MODE_NORMAL);
    int use = what.equals("alarm") ? AudioAttributes.USAGE_ALARM
        : what.equals("call")      ? AudioAttributes.USAGE_VOICE_COMMUNICATION
                                   : AudioAttributes.USAGE_MEDIA;
    if (what.equals("media") || what.equals("alarm") || what.equals("call")) { // silence, but it counts as playing
      track = new AudioTrack.Builder()
                  .setAudioAttributes(new AudioAttributes.Builder().setUsage(use).build())
                  .setAudioFormat(new AudioFormat.Builder()
                          .setSampleRate(48000)
                          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                          .build())
                  .setTransferMode(AudioTrack.MODE_STATIC)
                  .setBufferSizeInBytes(96000)
                  .build();
      track.write(new short[48000], 0, 48000);
      track.setLoopPoints(0, 48000, -1);
      track.play();
    }
    if (what.equals("cast")) {
      far = 12;
      session = new MediaSession(this, "far");
      session.setCallback(new MediaSession.Callback() {}); // without one Android throws the wishes away
      session.setMetadata(new MediaMetadata.Builder()
              .putString(MediaMetadata.METADATA_KEY_TITLE, "Made up")
              .putString(MediaMetadata.METADATA_KEY_ARTIST, "HilariOS Bell")
              .build());
      session.setPlaybackToRemote(new VolumeProvider(VolumeProvider.VOLUME_CONTROL_ABSOLUTE, 30, far) {
        @Override
        public void onSetVolumeTo(int v) {
          far = v;
          new Handler(getMainLooper()).postDelayed(() -> {
            setCurrentVolume(v);
            Log.i("HilariOSBell", "far away: " + v);
          }, 120);
        }
        @Override
        public void onAdjustVolume(int d) {
          onSetVolumeTo(Math.max(0, Math.min(30, far + d)));
        }
      });
      session.setPlaybackState(new PlaybackState.Builder()
              .setState(PlaybackState.STATE_PLAYING, 0, 1)
              .setActions(PlaybackState.ACTION_PAUSE)
              .build());
      session.setActive(true);
    }
    Log.i("HilariOSBell", "plays " + what);
  }
}

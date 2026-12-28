package io.github.mehdii000.hilarios;

import android.content.Context;
import android.os.*;
import android.util.Log;
import java.io.*;
import java.util.concurrent.*;

/**
 * What the finger feels. After Apple's "Playing haptics": the same feeling always means the same thing, it comes with
 * something one has done, it is as strong as what one sees, and there is no more of it than needed. A phone with a
 * precise motor (Redmi Note 12 Pro) gets Android's own effects, straight from here: the way through a View is up to
 * HyperOS, and there a long press was silent and the smallest tick the strongest of all. A simple spinning motor (Redmi
 * Note 13) knows none of them: Android drops every small tick there without a word, and a long press becomes a double
 * buzz of 136 ms. It gets single pulses of ours. Measured with its motion sensor: up to 30 ms there is next to nothing,
 * 50 is light, 76 firm. HyperOS turns exactly 20 into 40 and exactly 30 into 50.
 */
final class Buzz {
  /**
   * From light to firm: TICK = something passes by (a row, a letter, the dial, the end of a slider), TAP = a button,
   * or something falls into place, GRIP = a long press takes hold, FIRM = everything changes (arranging begins). Two
   * that say how something ended: DONE = what took a while has worked (a light one, then a firmer one), NO = it did
   * not, or it is not possible (three alike).
   */
  static final int TICK = 0, TAP = 1, GRIP = 2, FIRM = 3, DONE = 4, NO = 5;

  /**
   * On a precise motor, measured with the motion sensor of the Redmi Note 12 Pro: TICK 0.21, CLICK 0.22, THUD 0.27,
   * HEAVY_CLICK 0.36. More than one = one after the other.
   */
  private static final int[][] THEIRS = {{VibrationEffect.EFFECT_TICK}, {VibrationEffect.EFFECT_CLICK},
      {VibrationEffect.EFFECT_HEAVY_CLICK}, {VibrationEffect.EFFECT_HEAVY_CLICK},
      {VibrationEffect.EFFECT_TICK, VibrationEffect.EFFECT_CLICK},
      {VibrationEffect.EFFECT_CLICK, VibrationEffect.EFFECT_CLICK, VibrationEffect.EFFECT_CLICK}};

  /** And what "Light" is there: one step gentler each, because Android gives no strength for them. */
  private static final int[][] GENTLE = {{VibrationEffect.EFFECT_TICK}, {VibrationEffect.EFFECT_TICK},
      {VibrationEffect.EFFECT_CLICK}, {VibrationEffect.EFFECT_CLICK},
      {VibrationEffect.EFFECT_TICK, VibrationEffect.EFFECT_TICK},
      {VibrationEffect.EFFECT_TICK, VibrationEffect.EFFECT_TICK, VibrationEffect.EFFECT_TICK}};

  /** On a simple one, in ms. Chosen by feel: 42 to 64 and 60 to 90 both felt good, depending on the context. */
  private static final int[] OURS = {42, 56, 70, 90, 50, 50};
  private static Vibrator motor;
  private static boolean plain;
  private static volatile int force = 100;
  private static File said;
  private static volatile long looked;
  private static long free;
  private static final VibrationAttributes TOUCH =
      new VibrationAttributes.Builder()
          .setUsage(VibrationAttributes.USAGE_TOUCH)
          .build(); // so Android's own switch for touch feedback counts for ours too
  /**
   * Asking the motor takes a call into the system, and no frame may wait for that. The thread goes away again when
   * nothing is felt.
   */
  private static final ThreadPoolExecutor line =
      new ThreadPoolExecutor(1, 1, 3, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> new Thread(r, "buzz"));
  static { line.allowCoreThreadTimeOut(true); }

  static synchronized void init(Context c) {
    if (motor != null) return;
    motor = c.getSystemService(VibratorManager.class).getDefaultVibrator();
    said = new File(c.getExternalFilesDir(null), "feel");
    plain = motor.hasVibrator() && !motor.hasAmplitudeControl()
        && motor.areAllEffectsSupported(VibrationEffect.EFFECT_TICK) != Vibrator.VIBRATION_EFFECT_SUPPORT_YES;
    Log.i("HilariOS", "motor: " + (plain ? "simple, pulses of ours" : "precise, Android's effects"));
    line.execute(Buzz::look);
  }

  /**
   * The three steps of the button in the Control Centre (hold Silent). Set once, like the switch in the settings of an
   * iPhone, and on purpose not tied to Do Not Disturb: that is for others who disturb, this only answers one's own
   * finger.
   */
  private static final int LIGHT = 80;

  static String says() { return force <= 0 ? "Off" : force < 100 ? "Light" : "Strong"; }

  static void next() {
    int n = force <= 0 ? 100 : force < 100 ? 0 : LIGHT;
    force = n;
    looked = SystemClock.uptimeMillis();
    line.execute(() -> write(n));
  }

  static synchronized void play(int kind) {
    if (motor == null) return;
    long t = SystemClock.uptimeMillis();
    if (kind == TICK && t < free) return; // ticks that come faster than the motor stops would melt into one long buzz
    free = t + (kind >= DONE ? 260 : plain ? OURS[kind] + 40 : 45);
    line.execute(() -> pulse(kind));
  }

  private static void pulse(int kind) {
    look();
    if (force <= 0) return;
    int n = OURS[kind], f = Math.round(n * force / 100f);
    if (f == 20 || f == 30) f++;
    try {
      if (!plain) {
        int[] e = (force < 100 ? GENTLE : THEIRS)[kind];
        for (int i = 0; i < e.length; i++) {
          if (i > 0) SystemClock.sleep(kind == DONE ? 130 : 95);
          motor.vibrate(VibrationEffect.createPredefined(e[i]), TOUCH);
        }
        return;
      }
      motor.vibrate(kind == DONE ? VibrationEffect.createWaveform(new long[] {0, f, 70, Math.round(f * 1.6f)}, -1)
              : kind == NO       ? VibrationEffect.createWaveform(new long[] {0, f, 55, f, 55, f}, -1)
                                 : VibrationEffect.createOneShot(f, VibrationEffect.DEFAULT_AMPLITUDE),
          TOUCH);
    } catch (RuntimeException e) {
      Log.w("HilariOS", "motor", e);
    }
  }

  /** Somebody at the PC may have changed it. */
  private static void look() {
    long t = SystemClock.uptimeMillis();
    if (looked == 0 || t - looked > 2000) {
      looked = t;
      int n = read();
      if (looked == t) force = n;
    }
  } // not if the button was pressed meanwhile

  /** Written beside it and then moved: the old one may belong to the shell. */
  private static void write(int n) {
    File f = new File(said.getPath() + ".new");
    try (FileWriter w = new FileWriter(f)) {
      w.write(n + "\n");
    } catch (IOException e) {
      Log.w("HilariOS", "feel", e);
      return;
    }
    if (!f.renameTo(said)) {
      said.delete();
      if (!f.renameTo(said)) Log.w("HilariOS", "feel: could not be kept");
    }
  }

  /** How strong in percent, 0 = off. */
  private static int read() {
    if (!said.exists()) return 100;
    try (BufferedReader r = new BufferedReader(new FileReader(said))) {
      return Math.max(0, Math.min(200, Integer.parseInt(r.readLine().trim())));
    } catch (Exception e) {
      return 100;
    }
  }
}

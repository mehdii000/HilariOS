import android.os.SystemClock;
import android.view.*;
import java.io.*;
import java.lang.reflect.Method;
import java.util.*;

/**
 * Plays a list of gestures on the phone with exact timing and writes down when each one happened, so the finger can be
 * drawn into the recording later. Runs as the adb shell user: CLASSPATH=play.jar app_process / Play <script> <log>.
 * Stops at the first surprise.
 */
public class Play {
  static Object im;
  static Method inject;
  static PrintStream log;
  static long down;
  static float X, Y;

  static void send(int a, float x, float y) throws Exception {
    long t = SystemClock.uptimeMillis();
    if (a == MotionEvent.ACTION_DOWN) down = t;
    MotionEvent e = MotionEvent.obtain(down, t, a, x, y, a == MotionEvent.ACTION_UP ? 0 : 1, 1, 0, 1, 1, 0, 0);
    e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
    log.println("touch " + SystemClock.elapsedRealtimeNanos() + " "
        + (a == 0        ? "down"
                : a == 1 ? "up"
                         : "move")
        + " " + Math.round(x) + " " + Math.round(y));
    inject.invoke(im, e, 0);
    e.recycle();
    X = x;
    Y = y;
  }

  /** f: speeds up and is let go while moving, d: slows down to a stop, s: starts and ends gently, l: even */
  static float shape(char c, float u) {
    return c == 'f' ? (float) Math.pow(u, 1.45)
        : c == 'd'  ? 1 - (float) Math.pow(1 - u, 2.4)
        : c == 's'  ? u * u * (3 - 2 * u)
                    : u;
  }

  static void go(float x, float y, int ms, char c) throws Exception {
    float x0 = X, y0 = Y;
    long t0 = System.nanoTime();
    while (true) {
      Thread.sleep(7);
      float u = Math.min(1, (System.nanoTime() - t0) / 1e6f / ms), k = shape(c, u);
      send(MotionEvent.ACTION_MOVE, x0 + (x - x0) * k, y0 + (y - y0) * k);
      if (u >= 1) return;
    }
  }

  static void fingers(int ms, char c, String[] w) throws Exception {
    int n = (w.length - 3) / 4;
    float[] x = new float[n], y = new float[n];
    for (int i = 0; i < n; i++) {
      x[i] = Float.parseFloat(w[3 + i * 4]);
      y[i] = Float.parseFloat(w[4 + i * 4]);
    }
    down = SystemClock.uptimeMillis();
    for (int i = 0; i < n; i++) {
      many(i == 0 ? 0 : 5 | i << 8, i + 1, x, y);
      Thread.sleep(18);
    }
    long t0 = System.nanoTime();
    while (true) {
      Thread.sleep(7);
      float u = Math.min(1, (System.nanoTime() - t0) / 1e6f / ms), k = shape(c, u);
      float[] a = new float[n], b = new float[n];
      for (int i = 0; i < n; i++) {
        a[i] = x[i] + (Float.parseFloat(w[5 + i * 4]) - x[i]) * k;
        b[i] = y[i] + (Float.parseFloat(w[6 + i * 4]) - y[i]) * k;
      }
      many(2, n, a, b);
      if (u >= 1) {
        for (int i = n - 1; i >= 0; i--) {
          many(i == 0 ? 1 : 6 | i << 8, i + 1, a, b);
          Thread.sleep(6);
        }
        return;
      }
    }
  }

  static void many(int a, int n, float[] x, float[] y) throws Exception {
    MotionEvent.PointerProperties[] p = new MotionEvent.PointerProperties[n];
    MotionEvent.PointerCoords[] q = new MotionEvent.PointerCoords[n];
    for (int i = 0; i < n; i++) {
      p[i] = new MotionEvent.PointerProperties();
      p[i].id = i;
      p[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
      q[i] = new MotionEvent.PointerCoords();
      q[i].x = x[i];
      q[i].y = y[i];
      q[i].pressure = 1;
      q[i].size = 1;
    }
    MotionEvent e = MotionEvent.obtain(
        down, SystemClock.uptimeMillis(), a, n, p, q, 0, 0, 1, 1, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
    log.println("touch " + SystemClock.elapsedRealtimeNanos() + " "
        + (a == 0        ? "down"
                : a == 1 ? "up"
                         : "move")
        + " " + Math.round(x[0]) + " " + Math.round(y[0]));
    inject.invoke(im, e, 0);
    e.recycle();
  }

  /**
   * A key of a keyboard that is really plugged in as far as Android knows: 115 louder, 114 quieter. "input keyevent"
   * goes past the key filter, and then Android's own white bar comes instead of ours.
   */
  static OutputStream keys;

  static void press(int k, int ms) throws Exception {
    if (keys == null) {
      keys = new ProcessBuilder("uinput", "-").redirectOutput(new File("/dev/null")).start().getOutputStream();
      say("{\"id\":1,\"command\":\"register\",\"name\":\"Film Keys\",\"vid\":6353,\"pid\":11268,\"bus\":\"usb\","
          + "\"configuration\":[{\"type\":100,\"data\":[1]},{\"type\":101,\"data\":[114,115]}]}");
      Thread.sleep(1500);
    }
    if (k == 0) return; // only plug it in
    say("{\"id\":1,\"command\":\"inject\",\"events\":[1," + k + ",1,0,0,0]}");
    Thread.sleep(ms);
    say("{\"id\":1,\"command\":\"inject\",\"events\":[1," + k + ",0,0,0,0]}");
  }

  static void say(String s) throws Exception {
    keys.write((s + "\n").getBytes());
    keys.flush();
  }

  static String run(String c) throws Exception {
    Process p = new ProcessBuilder("sh", "-c", c).redirectErrorStream(true).start();
    BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
    StringBuilder b = new StringBuilder();
    for (String l; (l = r.readLine()) != null;)
      b.append(l).append('\n');
    p.waitFor();
    return b.toString().trim();
  }

  static String front() throws Exception {
    return run("dumpsys window 2>/dev/null | grep mCurrentFocus | grep -oE '[a-z.A-Z]+/' | head -1").replace("/", "");
  }

  /**
   * Which home page is showing (1-3), or 0 for the App Library. HilariOS notes it in the log whenever a page has come
   * to rest.
   */
  static int page() throws Exception {
    String s = run("logcat -d -s HilariOS:I | grep -oE 'page [0-9]$' | tail -1");
    return s.isEmpty() ? -1 : s.charAt(s.length() - 1) - '0';
  }

  static void stop(String why) {
    log.println("stopped " + SystemClock.elapsedRealtimeNanos() + " " + why);
    log.flush();
    System.out.println("STOPPED: " + why);
    System.exit(1);
  }

  /**
   * After the word "guard", every single touch checks that the app from the last "need" is still in front. A tap that
   * opened something by mistake is then the last one. It takes 0.1 s, so films do without.
   */
  static String guard;
  static boolean on;

  static void safe(int n) throws Exception {
    if (!on || guard == null) return;
    String f = front();
    if (!f.equals(guard)) stop("line " + n + ": " + f + " came to the front, expected " + guard);
  }

  /** The home screen has said this since the last "mark" (it notes what it does in the log). */
  static String marked = "";

  static boolean seen(String t) throws Exception {
    return run("logcat -d -s HilariOS:I" + (marked.isEmpty() ? "" : " -T " + marked)).contains(t);
  }

  public static void main(String[] a) throws Exception {
    Class<?> g = Class.forName(android.os.Build.VERSION.SDK_INT >= 34 ? "android.hardware.input.InputManagerGlobal"
                                                                      : "android.hardware.input.InputManager");
    im = g.getMethod("getInstance").invoke(null);
    inject = g.getMethod("injectInputEvent", InputEvent.class, int.class);
    log = new PrintStream(new BufferedOutputStream(new FileOutputStream(a[1])));
    BufferedReader r = new BufferedReader(new FileReader(a[0]));
    int n = 0;
    for (String l; (l = r.readLine()) != null;) {
      n++;
      l = l.trim();
      if (l.isEmpty() || l.startsWith("#")) continue;
      String[] w = l.split("\\s+");
      switch (w[0]) {
        case "scene":
        case "slow":
        case "past":
          log.println(w[0] + " " + SystemClock.elapsedRealtimeNanos() + l.substring(w[0].length()));
          break;
        case "wait":
          Thread.sleep(Integer.parseInt(w[1]));
          break;
        case "tap":
          safe(n);
          send(0, Float.parseFloat(w[1]), Float.parseFloat(w[2]));
          Thread.sleep(w.length > 3 ? Integer.parseInt(w[3]) : 70);
          send(1, X, Y);
          break;
        case "down":
          safe(n);
          send(0, Float.parseFloat(w[1]), Float.parseFloat(w[2]));
          break;
        case "to":
          go(Float.parseFloat(w[1]), Float.parseFloat(w[2]), Integer.parseInt(w[3]),
              w.length > 4 ? w[4].charAt(0) : 'f');
          break;
        case "hold": {
          long e = System.nanoTime() + Integer.parseInt(w[1]) * 1000000L;
          while (System.nanoTime() < e) {
            Thread.sleep(16);
            send(2, X, Y);
          }
          break;
        }
        case "up":
          send(1, X, Y);
          break;
        // Several fingers at once: fingers <ms> <shape> then for each one where it begins and where it ends. They come
        // down and lift a little apart, as real ones do.
        case "fingers":
          fingers(Integer.parseInt(w[1]), w[2].charAt(0), w);
          break;
        case "text":
        case "key":
          run("input " + (w[0].equals("key") ? "keyevent " : "text ") + w[1]);
          break;
        case "press":
          press(Integer.parseInt(w[1]), w.length > 2 ? Integer.parseInt(w[2]) : 90);
          break;
        case "start":
          run("am start " + l.substring(6));
          break;
        case "end":
          if (!w[1].matches(
                  "com\\.android\\.settings|com\\.miui\\.calculator|com\\.android\\.deskclock|dev\\.hilarios-bell"))
            stop("line " + n + ": only the test apps are ended");
          run("am kill " + w[1]);
          break; // from memory, so the next start is a slow one
        case "song":
          new ProcessBuilder("sh", "-c", "exec app_process / Song " + w[1] + " c.png")
              .redirectErrorStream(true)
              .redirectOutput(new File("/dev/null"))
              .start();
          break; // a made-up song for so many seconds
        case "ring":
          run("am broadcast --receiver-foreground -n io.github.mehdii000.hilarios.bell/.Ring --es kind " + w[1]);
          break; // a made-up notification (tests/bell.sh install)
        // Up to about ten seconds: on Android 13 what a button sends can wait behind the work of other apps
        case "said": {
          String t = l.substring(5);
          String got = "";
          for (int i = 0; i < 60
              && !(got = run("logcat -d -s HilariOSBell:I" + (marked.isEmpty() ? "" : " -T " + marked))).contains(t);
              i++)
            Thread.sleep(100);
          if (!got.contains(t)) stop("line " + n + ": the bell did not say \"" + t + "\"");
          break;
        }
        case "unseen":
          if (seen(l.substring(7))) stop("line " + n + ": should not have seen \"" + l.substring(7) + "\"");
          break;
        case "shot":
          run("screencap -p " + w[1]);
          break;
        case "need": {
          String f = front();
          if (!f.equals(w[1])) stop("line " + n + ": wanted " + w[1] + " but " + f + " is in front");
          guard = w[1];
          break;
        }
        case "deck":
          if (!run("dumpsys window windows").matches("(?s).*GlassStage\\}(?:(?!Window #).)*mViewVisibility=0x0.*"))
            stop("line " + n + ": the cards are not there");
          break; // before every touch that is meant for a card
        case "guard":
          on = true;
          break;
        case "free":
          guard = null;
          break; // only for a moment in which one app turns into another
        case "mark":
          marked = run("date +%s.%N | cut -c1-14");
          break;
        case "seen": {
          String t = l.substring(5);
          for (int i = 0; i < 10 && !seen(t); i++)
            Thread.sleep(100);
          if (!seen(t)) stop("line " + n + ": did not see \"" + t + "\"");
          break;
        }
        case "page": {
          int p = page();
          if (p != Integer.parseInt(w[1])) stop("line " + n + ": wanted page " + w[1] + " but saw " + p);
          break;
        }
        default:
          stop("line " + n + ": unknown word " + w[0]);
      }
    }
    log.println("end " + SystemClock.elapsedRealtimeNanos());
    log.close();
    System.out.println("done");
    System.exit(0);
  }
}

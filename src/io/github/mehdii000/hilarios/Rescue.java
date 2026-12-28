package io.github.mehdii000.hilarios;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Process;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

/**
 * The way out when this app itself is broken. A home screen that does not start must never leave somebody without
 * buttons, without calls or without another home screen.
 *
 * - After a crash, HyperOS's message cards and its three buttons are back.
 * - After three crashes within two minutes, or if the home screen cannot be built, a plain page takes its place. It
 * uses nothing of ours: no glass, no layout, no pictures.
 */
final class Rescue {
  private static final int OFTEN = 3;
  private static final long SOON = 120_000;
  private static boolean guarded;

  /** The plain page is there: everything else of ours keeps still. */
  static volatile boolean on;

  /** Once per process: from now on a crash is noted down, and gives the phone back first. */
  static void guard(Context x) {
    if (guarded) return;
    guarded = true;
    Context c = x.getApplicationContext();
    Thread.UncaughtExceptionHandler rest = Thread.getDefaultUncaughtExceptionHandler();
    Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
      // each for itself: whatever goes wrong with one, the others still come back
      still(() -> Gestures.buttons(c, true));
      still(() -> Gestures.popups(c, true));
      still(() -> Ear.tidy(c));
      still(() -> note(c));
      if (rest != null) rest.uncaughtException(t, e);
    });
  }

  private static void still(Runnable r) {
    try {
      r.run();
    } catch (Throwable worse) { /* the crash itself is what counts */
    }
  }

  private static File file(Context c) { return new File(c.getFilesDir(), "crashes"); }

  /** The third one in a short time is remembered until somebody presses a button on the page. */
  private static final String STOP = "stop";

  private static void note(Context c) {
    write(c, System.currentTimeMillis() + "\n");
    if (bad(c)) write(c, STOP + "\n");
  }

  private static void write(Context c, String s) {
    try (FileWriter w = new FileWriter(file(c), true)) {
      w.write(s);
    } catch (IOException e) {
      Log.w("HilariOS", "crash not noted down", e);
    }
  }

  /** It keeps crashing: better not to try again without being asked. */
  static boolean bad(Context c) {
    File f = file(c);
    if (!f.exists()) return false;
    try {
      long now = System.currentTimeMillis();
      List<String> all = Files.readAllLines(f.toPath());
      if (all.contains(STOP)) return true;
      long recent = all.stream()
                        .filter(s -> {
                          try {
                            long t = Long.parseLong(s.trim());
                            return t <= now && now - t < SOON;
                          } catch (NumberFormatException e) {
                            return false;
                          }
                        })
                        .count();
      if (recent == 0) f.delete();
      return recent >= OFTEN;
    } catch (IOException | RuntimeException e) {
      f.delete();
      return false;
    }
  }

  /** Main thread. Lies over the home screen and swallows every touch. */
  static void show(Home home) {
    Log.w("HilariOS", "rescue page");
    on = true;
    Gestures g = Gestures.self;
    if (g != null) g.rest();
    Gestures.popups(home, true);
    Gestures.buttons(home, true);
    LinearLayout page = new LinearLayout(home);
    page.setOrientation(LinearLayout.VERTICAL);
    page.setGravity(Gravity.CENTER);
    page.setBackgroundColor(0xFF101014);
    page.setClickable(true);
    int gap = Math.round(24 * home.getResources().getDisplayMetrics().density);
    page.setPadding(gap, gap, gap, gap);
    page.addView(text(home, "HilariOS could not start", 24));
    page.addView(text(home, "Your apps and files are fine. Your calls and messages show up as before.", 16));
    button(page, "Try Again", () -> {
      file(home).delete();
      again();
    });
    button(page, "Start with the Standard Layout", () -> {
      file(home).delete();
      Layout.aside(home);
      again();
    });
    button(page, "Choose Another Home Screen", () -> open(home, new Intent(Settings.ACTION_HOME_SETTINGS)));
    button(page, "Phone", () -> open(home, new Intent(Intent.ACTION_DIAL)));
    button(page, "Settings", () -> open(home, new Intent(Settings.ACTION_SETTINGS)));
    button(page, "Remove HilariOS",
        () -> open(home, new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + home.getPackageName()))));
    home.addContentView(
        page, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
  }

  private static TextView text(Context c, String s, int size) {
    TextView t = new TextView(c);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(Color.WHITE);
    t.setGravity(Gravity.CENTER);
    int gap = Math.round(12 * c.getResources().getDisplayMetrics().density);
    t.setPadding(0, gap, 0, gap);
    return t;
  }

  private static void button(LinearLayout to, String s, Runnable go) {
    Button b = new Button(to.getContext());
    b.setText(s);
    b.setAllCaps(false);
    b.setOnClickListener((View v) -> go.run());
    to.addView(
        b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
  }

  private static void open(Activity a, Intent i) {
    try {
      a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    } catch (RuntimeException e) {
      Log.w("HilariOS", "nobody for " + i.getAction());
    }
  }

  /** From nothing: Android starts the home screen again at once. */
  private static void again() { Process.killProcess(Process.myPid()); }

  private Rescue() {}
}

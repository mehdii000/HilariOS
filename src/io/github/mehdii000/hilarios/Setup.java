package io.github.mehdii000.hilarios;

import android.accessibilityservice.AccessibilityService;
import android.app.AppOpsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Process;
import android.provider.Settings;
import android.util.Log;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * What only a finger on this phone can allow.
 *
 * The installer gives everything over USB. But HyperOS keeps a list of its own and writes it over Android's after every
 * restart: what was not switched on by hand there is gone by then (docs/gestures.md). So the home screen asks, one
 * question at a time, opens the right page, and comes back by itself as soon as the switch is on. When nothing is
 * missing, nobody ever sees it.
 */
final class Setup {
  /** One switch, and the page where it is. */
  record Step(String key, String title, String text, Predicate<Context> there, Function<Context, Intent> page) {}

  private static final String XIAOMI = "com.miui.securitycenter";

  /** HyperOS's number for Autostart. */
  private static final int AUTOSTART = 10008;

  private static final List<Step> STEPS = List.of(
      new Step("gestures", "Switch On Gestures", "Choose HilariOS gestures on the next page and switch them on.",
          c -> Gestures.self != null || enabled(c), c -> new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)),
      new Step("start", "Switch On Autostart", "HyperOS asks for this once. Without it nothing works after a restart.",
          c
          -> !xiaomi() || allowed(c, AUTOSTART),
          c
          -> new Intent().setComponent(
              new ComponentName(XIAOMI, "com.miui.permcenter.autostart.AutoStartManagementActivity"))),
      new Step("over", "Allow Pop-up Windows", "Apps need this to grow out of their icons. It is asked only once.",
          Settings::canDrawOverlays,
          c
          -> xiaomi()
              ? new Intent("miui.intent.action.APP_PERM_EDITOR")
                    .setComponent(
                        new ComponentName(XIAOMI, "com.miui.permcenter.permissions.PermissionsEditorActivity"))
                    .putExtra("extra_pkgname", c.getPackageName())
              : new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.getPackageName()))),
      new Step("write", "Allow System Settings", "For brightness, rotation and hotspot. It is asked only once.",
          Settings.System::canWrite,
          c -> new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.getPackageName()))));

  /** How often, and for how long, somebody on such a page is looked after. */
  private static final int LOOK = 700, PATIENCE = 180;

  /** Somebody pressed "Later": not again until this app starts anew. */
  private static final Set<String> later = ConcurrentHashMap.newKeySet();

  /** Goes up with every page that is opened, so that only the last one is watched. */
  private static int watched;

  static boolean xiaomi() { return "Xiaomi".equalsIgnoreCase(Build.MANUFACTURER); }

  /** The first thing that is missing, null = everything is there. Slow. */
  static Step missing(Context c) {
    for (Step s : STEPS) {
      if (later.contains(s.key) || s.there.test(c)) continue;
      if (c.getPackageManager().resolveActivity(s.page.apply(c), 0) != null) return s;
      Log.w("HilariOS", "no page for " + s.key);
    }
    return null;
  }

  /** Main thread, with Scene's lock. */
  static void ask(Home home, Step s) {
    Log.i("HilariOS", "asks for " + s.key);
    Menu.question(s.title, s.text,
        List.of(new Menu.Row("Open Settings", 0, false, () -> open(home, s)),
            new Menu.Row("Later", 0, false, () -> later.add(s.key))));
  }

  private static void open(Home home, Step s) {
    int n = ++watched;
    try {
      home.startActivity(s.page.apply(home).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
      Context c = home.getApplicationContext();
      Home.main.postDelayed(() -> look(c, s, n, 0), LOOK);
    } catch (RuntimeException e) {
      Log.w("HilariOS", "that page did not open: " + s.key, e);
      later.add(s.key);
    }
  }

  /** As soon as the switch is on: a moment to see it, then home, where the next question waits. */
  private static void look(Context c, Step s, int n, int times) {
    if (n != watched || times > PATIENCE || Home.front && times > 2) return;
    if (!s.there.test(c)) {
      Home.main.postDelayed(() -> look(c, s, n, times + 1), LOOK);
      return;
    }
    if (Gestures.self == null && times < PATIENCE) { // switched on, but Android has not started it yet
      Home.main.postDelayed(() -> look(c, s, n, times + 1), LOOK);
      return;
    }
    Log.i("HilariOS", s.key + " is on");
    Home.main.postDelayed(() -> {
      Gestures g = Gestures.self;
      if (g != null && !Home.front && n == watched) g.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME);
    }, LOOK);
  }

  /** Is the service switched on? It can still take a while until it is there, after a crash for example. */
  private static boolean enabled(Context c) {
    String all = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
    return all != null && all.contains(new ComponentName(c, Gestures.class).flattenToString());
  }

  /** HyperOS counts its own permissions by number, and Android only answers to names. */
  private static boolean allowed(Context c, int op) {
    try {
      Object mode = AppOpsManager.class.getMethod("checkOpNoThrow", int.class, int.class, String.class)
                        .invoke(c.getSystemService(AppOpsManager.class), op, Process.myUid(), c.getPackageName());
      return mode instanceof Integer i && i == AppOpsManager.MODE_ALLOWED;
    } catch (ReflectiveOperationException | RuntimeException e) {
      Log.w("HilariOS", "nobody knows about autostart: " + e.getClass().getSimpleName());
      return true; // better no question than one that never goes away
    }
  }

  private Setup() {}
}

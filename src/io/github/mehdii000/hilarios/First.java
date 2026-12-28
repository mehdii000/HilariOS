package io.github.mehdii000.hilarios;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The first day: what is on the home screen before anybody has moved anything. No list of package names. It asks the
 * phone which app makes calls, which one takes pictures and so on, so every phone gets a full first page with its own
 * apps. In the format of Layout.
 */
final class First {
  private static final int ROW = 4;

  private final Context c;
  private final PackageManager m;
  private final Set<String> used = new HashSet<>();

  private First(Context c) {
    this.c = c;
    m = c.getPackageManager();
  }

  static List<String> lines(Context c) { return new First(c).make(); }

  private List<String> make() {
    List<String> dock = new ArrayList<>(), top = new ArrayList<>(), tools = new ArrayList<>(),
                 google = new ArrayList<>(), out = new ArrayList<>();
    for (Intent i : new Intent[] {new Intent(Intent.ACTION_DIAL), new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
             new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org"))})
      add(dock, i);
    add(top, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));
    for (String s : new String[] {Intent.CATEGORY_APP_GALLERY, Intent.CATEGORY_APP_MAPS, Intent.CATEGORY_APP_EMAIL,
             Intent.CATEGORY_APP_MUSIC, Intent.CATEGORY_APP_MARKET})
      add(top, of(s));
    add(top, new Intent(Settings.ACTION_SETTINGS));
    add(tools, new Intent(AlarmClock.ACTION_SHOW_ALARMS));
    for (String s : new String[] {Intent.CATEGORY_APP_CALCULATOR, Intent.CATEGORY_APP_FILES,
             Intent.CATEGORY_APP_CONTACTS, Intent.CATEGORY_APP_CALENDAR, Intent.CATEGORY_APP_WEATHER})
      add(tools, of(s));
    for (ResolveInfo r :
        m.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
      if (r.activityInfo.packageName.startsWith("com.google.") && used.add(r.activityInfo.packageName))
        google.add(name(r));

    out.add("page");
    out.add("clock 0 0");
    out.add("date 2 0");
    for (int n = 0; n < Math.min(top.size(), 2 * ROW); n++)
      out.add(top.get(n) + " " + n % ROW + " " + (2 + n / ROW));
    int col = 0, row = 2 + (Math.min(top.size(), 2 * ROW) + ROW - 1) / ROW;
    if (google.size() > 1) {
      out.add("folder=Google " + col + " " + row + " " + String.join(",", google));
      col += 2;
    }
    if (tools.size() > 1) out.add("folder=Tools " + col + " " + row + " " + String.join(",", tools));
    out.add("page");
    out.add("month 0 0");
    out.add("battery 0 2");
    out.add("rings 2 2");
    for (String s : dock)
      out.add("dock " + s);
    return out;
  }

  private static Intent of(String category) { return Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category); }

  /** The app that answers to this, if it has an icon and is not in use yet. */
  private void add(List<String> to, Intent i) {
    ResolveInfo r = find(i);
    if (r != null && used.add(r.activityInfo.packageName)) to.add(name(r));
  }

  /** The one Android would take. If it would ask, the one that came with the phone. */
  private ResolveInfo find(Intent i) {
    ResolveInfo r = m.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY), s = r == null ? null : icon(r);
    if (s != null) return s;
    ResolveInfo any = null;
    for (ResolveInfo o : m.queryIntentActivities(i, 0)) {
      ResolveInfo k = icon(o);
      if (k == null) continue;
      if ((o.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0) return k;
      if (any == null) any = k;
    }
    return any;
  }

  /** Its entry in the list of apps, null if it has none. */
  private ResolveInfo icon(ResolveInfo r) {
    List<ResolveInfo> l = m.queryIntentActivities(
        new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(r.activityInfo.packageName), 0);
    return l.isEmpty() ? null : l.get(0);
  }

  private String name(ResolveInfo r) {
    String n = Layout.pack(String.valueOf(r.loadLabel(m)));
    return r.activityInfo.packageName + "/" + r.activityInfo.name + "="
        + (n.isEmpty() ? r.activityInfo.packageName : n);
  }

  /** Which app a widget opens: the clock or the calendar of this phone. */
  static ComponentName behind(Context c, int type) {
    Intent i = type == Scene.CLOCK                  ? new Intent(AlarmClock.ACTION_SHOW_ALARMS)
        : type == Scene.DATE || type == Scene.MONTH ? of(Intent.CATEGORY_APP_CALENDAR)
                                                    : null;
    if (i == null) return null;
    ResolveInfo r = new First(c).find(i);
    return r == null ? null : new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
  }
}

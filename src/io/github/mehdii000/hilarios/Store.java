package io.github.mehdii000.hilarios;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.*;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The finished icons and the names of your apps, kept in this app's own private folder. Without it every start of the
 * home screen has to open some seventy apps just to look at their icons, which takes over a second. An entry only
 * counts as long as the app is still the very same file; everything is made afresh after a system update, a change of
 * language, an update of HilariOS, and once a week (a new icon theme does not announce itself).
 */
final class Store {
  private static final int MAGIC = 0x47484931, S = 192, SIZE = S * S * 4;
  private static final long WEEK = 7 * 86400000L;

  static final class Entry {
    String mark, name;
    long since;
    Bitmap icon;
  }

  /** One store for each edition of the icons (Parts). Only the one in use stays in memory. */
  private static final List<Map<String, Entry>> all =
      List.of(new ConcurrentHashMap<>(), new ConcurrentHashMap<>(), new ConcurrentHashMap<>());
  static volatile int use;
  private static final boolean[] dirty = new boolean[3], read = new boolean[3];

  private static File file(Context c, int k) { return new File(c.getCacheDir(), k == 0 ? "icons" : "icons." + k); }

  /** What everything in here depends on. */
  private static String basis(Context c) {
    return Build.FINGERPRINT + "|" + c.getApplicationInfo().sourceDir + "|"
        + c.getResources().getConfiguration().getLocales().toLanguageTags();
  }

  static void read(Context c) { read(c, use = Style.edition()); }

  private static synchronized void read(Context c, int k) {
    if (read[k]) return;
    read[k] = true;
    Map<String, Entry> had = all.get(k);
    try (RandomAccessFile f = new RandomAccessFile(file(c, k), "r"); FileChannel ch = f.getChannel()) {
      ByteBuffer b = ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size());
      if (b.getInt() != MAGIC) return;
      long age = System.currentTimeMillis() - b.getLong();
      if (!text(b).equals(basis(c)) || age < 0 || age > WEEK) return;
      int n = b.getInt(), at = b.getInt();
      if (n < 0 || n > 2000 || at + (long) n * SIZE != ch.size()) return;
      for (int i = 0; i < n; i++) {
        String key = text(b);
        Entry e = new Entry();
        e.mark = text(b);
        e.name = text(b);
        e.since = b.getLong();
        ByteBuffer p = b.duplicate();
        p.position(at + i * SIZE).limit(at + (i + 1) * SIZE);
        e.icon = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        e.icon.copyPixelsFromBuffer(p);
        e.icon.setHasMipMap(true);
        Style.mark(e.icon, k);
        had.put(key, e);
      }
    } catch (FileNotFoundException e) {
    } catch (Exception e) {
      had.clear();
      Log.w("HilariOS", "icon store not readable", e);
    }
  }

  private static String text(ByteBuffer b) {
    int n = b.getInt();
    if (n < 0 || n > 4096) throw new IllegalStateException("text of " + n);
    byte[] t = new byte[n];
    b.get(t);
    return new String(t, StandardCharsets.UTF_8);
  }

  private static void text(DataOutputStream o, String s) throws IOException {
    byte[] t = s.getBytes(StandardCharsets.UTF_8);
    o.writeInt(t.length);
    o.write(t);
  }

  /** Icon, name and age of this app: from the store, or looked up now. */
  static Entry of(Context c, ActivityInfo a) { return of(c, a, use, null); }

  /** p = the icon taken apart, if somebody has it already. */
  private static Entry of(Context c, ActivityInfo a, int k, Parts[] p) {
    ComponentName n = new ComponentName(a.packageName, a.name);
    String key = n.flattenToString(), mark = a.applicationInfo.sourceDir;
    Entry e = all.get(k).get(key);
    if (e != null && e.mark.equals(mark)) return e;
    Entry o = null;
    for (Map<String, Entry> m : all) {
      Entry x = m.get(key);
      if (x != null && x.mark.equals(mark)) o = x;
    }
    e = new Entry();
    e.mark = mark;
    if (o != null) {
      e.name = o.name;
      e.since = o.since;
    } else {
      PackageManager pm = c.getPackageManager();
      e.name = String.valueOf(a.loadLabel(pm)).trim();
      try {
        e.since = pm.getPackageInfo(a.packageName, 0).firstInstallTime;
      } catch (PackageManager.NameNotFoundException x) {
      }
    }
    if (p == null) e.icon = Scene.icon(c, n, k);
    else {
      if (p[0] == null) p[0] = Scene.parts(c, n);
      e.icon = Scene.icon(p[0], k);
    }
    all.get(k).put(key, e);
    dirty[k] = true;
    return e;
  }

  /** Everything at once, on several cores. Quick if it is all in the store already. */
  static void fill(Context c, List<ResolveInfo> apps) {
    int k = use;
    apps.parallelStream().forEach(i -> of(c, i.activityInfo, k, null));
    if (all.get(k).keySet().retainAll(keys(apps))) dirty[k] = true;
  }

  private static Set<String> keys(List<ResolveInfo> apps) {
    Set<String> now = new HashSet<>();
    for (ResolveInfo i : apps)
      now.add(new ComponentName(i.activityInfo.packageName, i.activityInfo.name).flattenToString());
    return now;
  }

  static Bitmap icon(ComponentName n) {
    Entry e = all.get(use).get(n.flattenToString());
    return e == null ? null : e.icon;
  }

  // ---- other editions
  // ------------------------------------------------------------------------------------------------
  /** Comes before the locks of Store and Scene, never after them. */
  static final Object MAKING = new Object();
  private static volatile boolean wide;

  /**
   * Makes sure that this edition is there, -1 = all of them. An app has to be opened only once for all that are
   * missing. Slow the first time after an install (about two seconds for seventy apps), then a matter of reading a
   * file.
   */
  static void ready(Context c, int which) {
    synchronized (MAKING) {
      int[] k = which < 0 ? new int[] {0, 1, 2} : new int[] {which};
      for (int i : k)
        read(c, i);
      List<ResolveInfo> apps = c.getPackageManager().queryIntentActivities(
          new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
      for (int i : k) {
        Scene.torch(i);
        Live.ready(i);
      }
      apps.parallelStream().forEach(a -> {
        int own = Process.getThreadPriority(Process.myTid());
        try {
          Process.setThreadPriority(Math.max(own, 6)); /* motion comes first */
          Parts[] p = {null};
          for (int i : k)
            of(c, a.activityInfo, i, p);
        } finally {
          Process.setThreadPriority(own);
        }
      });
      Set<String> now = keys(apps);
      boolean made = false;
      for (int i : k) {
        if (i != use && all.get(i).keySet().retainAll(now)) dirty[i] = true;
        made |= save(c, i);
      }
      if (made) clean();
    }
  }

  /**
   * Opening an app for its icon opens its package; Android closes them only when it cleans up. Measured for seventy:
   * 298 MB before, 99 MB after.
   */
  static void clean() {
    Runtime.getRuntime().gc();
    System.runFinalization();
    Runtime.getRuntime().gc();
  }

  /** While somebody is choosing, all three are at hand. */
  static void wide(Context c, boolean on) {
    wide = on;
    if (on) all(c);
    else new Thread(Store::trim, "editions").start();
  }

  /**
   * Somebody has opened the menu in which the choice is: whatever is missing gets made now, so that the first tap does
   * not have to wait.
   */
  static void soon(Context c) { all(c); }

  private static void all(Context c) {
    new Thread(() -> {
      Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
      Looks.ready();
      long t = System.currentTimeMillis();
      ready(c, -1);
      Log.i("HilariOS", "all editions ready after " + (System.currentTimeMillis() - t) + " ms");
      if (!wide) trim();
    }, "editions").start();
  }

  private static final AtomicInteger tidy = new AtomicInteger();

  /** Nobody is choosing any more: only the edition in use stays. */
  static void trim() {
    int n = tidy.incrementAndGet();
    SystemClock.sleep(1200); /* until it has faded, and the sheet is gone */
    synchronized (MAKING) {
      if (wide || n != tidy.get()) return; /* the last one does it */
      boolean some = false;
      synchronized (Store.class) {
        for (int i = 0; i < 3; i++)
          if (i != use && read[i]) {
            some = true;
            all.get(i).clear();
            read[i] = false;
          }
      }
      if (some) clean();
    }
  }

  /** Writes it down if anything is new. True if it was. */
  static boolean save(Context c) { return save(c, use); }

  private static synchronized boolean save(Context c, int k) {
    if (!dirty[k]) return false;
    dirty[k] = false;
    File f = file(c, k), t = new File(f.getPath() + ".new");
    List<Map.Entry<String, Entry>> l = new ArrayList<>(all.get(k).entrySet());
    try {
      ByteArrayOutputStream head = new ByteArrayOutputStream();
      DataOutputStream o = new DataOutputStream(head);
      for (Map.Entry<String, Entry> e : l) {
        text(o, e.getKey());
        text(o, e.getValue().mark);
        text(o, e.getValue().name);
        o.writeLong(e.getValue().since);
      }
      ByteArrayOutputStream top = new ByteArrayOutputStream();
      o = new DataOutputStream(top);
      o.writeInt(MAGIC);
      o.writeLong(System.currentTimeMillis());
      text(o, basis(c));
      o.writeInt(l.size());
      o.writeInt(top.size() + 4 + head.size());
      try (FileOutputStream w = new FileOutputStream(t)) {
        w.write(top.toByteArray());
        w.write(head.toByteArray());
        byte[] px = new byte[SIZE];
        for (Map.Entry<String, Entry> e : l) {
          ByteBuffer b = ByteBuffer.wrap(px);
          e.getValue().icon.copyPixelsToBuffer(b);
          w.write(px);
        }
        w.getFD().sync();
      }
      if (!t.renameTo(f)) t.delete();
    } catch (Exception e) {
      t.delete();
      Log.w("HilariOS", "icon store not written", e);
    }
    return true;
  }
}

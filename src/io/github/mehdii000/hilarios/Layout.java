package io.github.mehdii000.hilarios;

import android.content.Context;
import android.util.Log;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What is where on the home screen. It begins with what First makes of the apps on this phone; every change goes into
 * the same list. A copy of it lies in the app's folder on the shared storage, so layout.sh can fetch it over USB. Other
 * apps cannot read either.
 */
final class Layout {
  /** First line of a list written here: it names the torch like everything else, instead of leaving it to the dock. */
  static final String OWN = "own";

  private static File file(Context c) { return new File(c.getFilesDir(), "layout"); }

  /** A list sent from the PC (layout.sh put) takes the place of the one here. True if there was one. Slow. */
  static boolean fetch(Context c) {
    File x = c.getExternalFilesDir(null), n = x == null ? null : new File(x, "layout.new");
    if (n == null || !n.exists()) return false;
    try {
      String s = new String(Files.readAllBytes(n.toPath()), StandardCharsets.UTF_8);
      List<String> l = clean(List.of(s.split("\n")));
      if (!valid(l) || l.stream().allMatch(k -> k.equals(OWN) || k.equals("page"))) {
        n.renameTo(new File(x, "layout.bad"));
        Log.w("HilariOS", "the sent layout is not one");
        return false;
      }
      if (!write(file(c), s)) return false;
      if (!n.renameTo(new File(x, "layout.txt"))) n.delete(); /* what layout.sh fetches is always what is in use */
      Log.i("HilariOS", "new layout from the PC");
      return true;
    } catch (IOException e) {
      Log.w("HilariOS", "sent layout not readable", e);
      return false;
    }
  }

  static List<String> read(Context c) throws IOException {
    fetch(c);
    File f = file(c);
    if (f.exists()) try {
        List<String> l = clean(Files.readAllLines(f.toPath()));
        if (l.contains("page")) {
          show(c, l);
          return l;
        }
      } catch (IOException | RuntimeException e) {
        Log.w("HilariOS", "own layout not readable", e);
      }
    List<String> l = First.lines(c);
    write(f, String.join("\n", l) + "\n");
    show(c, l);
    return l;
  }

  /** What layout.sh and the tests read. It is written with every change, so only a new phone has none. */
  private static void show(Context c, List<String> l) {
    File x = c.getExternalFilesDir(null), f = x == null ? null : new File(x, "layout.txt");
    if (f != null && !f.exists()) write(f, String.join("\n", l) + "\n");
  }

  /** Begins afresh with the next start (Rescue). The old list stays beside it. */
  static void aside(Context c) {
    File f = file(c), x = c.getExternalFilesDir(null);
    if (f.exists() && !f.renameTo(new File(f.getPath() + ".old"))) f.delete();
    if (x == null) return;
    new File(x, "layout.new").delete();
    new File(x, "layout.txt").renameTo(new File(x, "layout.old.txt"));
  }

  /** One thing on a page: what=name column row, and for a folder what is in it. */
  static final Pattern LINE = Pattern.compile("^(\\S+?)(?:=(.+?))? ([0-3]) ([0-6])(?: (\\S+=.+))?$");

  private static boolean valid(List<String> l) {
    boolean page = false;
    for (String s : l) {
      if (s.equals(OWN)) continue;
      if (s.equals("page")) page = true;
      else if (s.startsWith("dock ")) {
        if (s.indexOf('=') < 6) return false;
      } else {
        Matcher m = LINE.matcher(s);
        if (!page || !m.matches()) return false;
        if (m.group(5) != null)
          for (String k : m.group(5).split(","))
            if (k.indexOf('=') < 1) return false;
      }
    }
    return page;
  }

  private static List<String> clean(List<String> all) {
    List<String> l = new ArrayList<>();
    for (String s : all) {
      s = s.trim();
      if (!s.isEmpty() && !s.startsWith("#")) l.add(s);
    }
    return l;
  }

  /** Names may contain the very characters that separate things in the list. */
  static String pack(String s) {
    return s.replaceAll("\\s+", " ").trim().replace("%", "%25").replace("=", "%3D").replace(",", "%2C");
  }

  static String unpack(String s) { return s.replace("%2C", ",").replace("%3D", "=").replace("%25", "%"); }

  private static final String[] KIND = {null, "folder", "clock", "date", "battery", "month", "rings"};

  static String kind(int type) { return KIND[type]; }

  private static String app(Scene.Item i) {
    return i.cn == null ? "torch=Torch" : i.cn.getPackageName() + "/" + i.cn.getClassName() + "=" + pack(i.label);
  }

  private static String text() {
    StringBuilder s = new StringBuilder(OWN).append('\n');
    boolean any = false;
    for (List<Scene.Item> page : Scene.pages) {
      if (page.isEmpty()) continue;
      any = true;
      s.append("page\n");
      for (Scene.Item i : page) {
        if (i.type == Scene.FOLDER && i.kids.isEmpty()) continue;
        if (i.type == Scene.APP) s.append(app(i));
        else if (i.type == Scene.FOLDER) s.append("folder=").append(pack(i.label));
        else s.append(KIND[i.type]);
        s.append(' ').append(i.col).append(' ').append(i.row);
        if (i.type == Scene.FOLDER) {
          char c = ' ';
          for (Scene.Item k : i.kids) {
            s.append(c).append(app(k));
            c = ',';
          }
        }
        s.append('\n');
      }
    }
    if (!any) s.append("page\n");
    for (Scene.Item i : Scene.dock)
      s.append("dock ").append(app(i)).append('\n');
    return s.toString();
  }

  private static volatile String latest;
  /** Goes up with every change. A list of apps that was being read meanwhile is out of date then. */
  static int revision;

  /** Needs Scene's lock. Writes a little later, on the thread for slow things. */
  static void save(Context c) {
    if (!Scene.ready) return;
    revision++;
    String s = latest = text();
    Library.work.execute(() -> {
      if (s != latest) return;
      write(file(c), s);
      File x = c.getExternalFilesDir(null);
      if (x != null) write(new File(x, "layout.txt"), s);
    });
  }

  /** All or nothing, so a phone that switches off in the middle keeps the old list. */
  private static boolean write(File f, String s) {
    File t = new File(f.getPath() + ".new");
    try (FileOutputStream o = new FileOutputStream(t)) {
      o.write(s.getBytes(StandardCharsets.UTF_8));
      o.getFD().sync();
    } catch (IOException e) {
      Log.w("HilariOS", "layout not written", e);
      t.delete();
      return false;
    }
    if (t.renameTo(f)) return true;
    t.delete();
    return false;
  }

  private Layout() {}
}

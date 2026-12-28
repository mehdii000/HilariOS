package io.github.mehdii000.hilarios;

import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.os.Process;
import android.util.Log;
import java.io.*;
import java.nio.file.Files;
import java.text.Collator;
import java.text.Normalizer;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * The page after the last one: every app on the phone, sorted into groups by itself, plus one long list with a search
 * field. It shares Scene's lock and is drawn through it.
 */
final class Library {
  static final int W = Scene.W, H = Scene.H;

  /** First group, distance between groups; search field; first line of the list, its height and icon. */
  static final float TOP = 398, STEP = 532, LEFT = 75, ACROSS = 495, FL = 75, FR = 1005, FT = 200, FH = 118, FRAD = 59,
                     TX = 108, FS = 48, CANCEL = 222, LT = 352, ROW = 182, RI = 132, RX = 75, DOWN = 275;

  /** A group's square; the icons inside grow with it. */
  static final int SIZE = 435;
  static volatile boolean ready;

  /** the list is open */
  static volatile boolean listing;
  static volatile int keys;
  static final List<Scene.Item> groups = new ArrayList<>(), all = new ArrayList<>(), rows = new ArrayList<>();
  static final Scroll grid = new Scroll(), lines = new Scroll(), sheet = new Scroll();

  /** 0 = groups, 1 = list. */
  static final Spring list = new Spring(.42f, 1);
  private static String query = "";

  /**
   * What is in the search field; the field itself is only on the home screen, so a moving picture of it needs the
   * words painted.
   */
  static String typed = "";
  static boolean window = true;

  private static volatile int worker, calm;

  /**
   * Somebody is waiting for a picture with a finger on the glass: that thread goes first until this is called with
   * false, at the end of that work. On a busy phone it hardly gets a turn otherwise (after a restart 0.4 to 0.8 s).
   */
  static void hurry(boolean on) {
    if (worker != 0) Process.setThreadPriority(worker, on ? Process.THREAD_PRIORITY_DISPLAY : calm);
  }

  /** One thread for everything slow about apps. */
  static final ScheduledExecutorService work = Executors.newSingleThreadScheduledExecutor(r -> {
    Thread t = new Thread(() -> {
      calm = Process.getThreadPriority(Process.myTid());
      worker = Process.myTid();
      r.run();
    }, "apps");
    t.setPriority(Thread.MIN_PRIORITY + 1);
    return t;
  });

  // ---- which apps --------------------------------------------------------------------------------------------
  private static final String[] ORDER = {"Social", "Productivity & Finance", "Entertainment", "Utilities", "Creativity",
      "Shopping & Food", "Travel", "Information & Reading", "Games", "Health & Fitness", "Education", "Other"};
  private static final Map<String, String> NAMES =
      Map.of("Productivity", "Productivity & Finance", "Finance", "Productivity & Finance", "Shopping",
          "Shopping & Food", "Information", "Information & Reading", "Health", "Health & Fitness");
  private static Map<String, String> table;
  private static List<String[]> makers;
  private static Context app;
  private static final Map<String, Long> since = new HashMap<>();

  static void context(Context c) {
    if (app == null) app = Gestures.real(c);
  }

  private static boolean watching;

  /** Slow. Called with the list of everything that can be opened. */
  static void fill(Context c, List<ResolveInfo> infos) {
    context(c);
    uses();
    PackageManager pm = c.getPackageManager();
    if (table == null) table(c);
    List<Scene.Item> a = new ArrayList<>();
    Map<String, List<Scene.Item>> by = new LinkedHashMap<>();
    for (String o : ORDER)
      by.put(o, new ArrayList<>());
    Map<String, Long> when = new HashMap<>();
    Set<String> seen = new HashSet<>();
    for (ResolveInfo i : infos) {
      String pkg = i.activityInfo.packageName, own;
      Store.Entry known = Store.of(c, i.activityInfo);
      own = known.name;
      if (!seen.add(pkg + "\n" + own)) continue;
      Scene.Item home = Scene.onPages(pkg), x = new Scene.Item();
      x.lib = true;
      x.cn = new ComponentName(pkg, i.activityInfo.name);
      x.label = home != null && home.cn.equals(x.cn) ? home.label : own;
      x.plain = plain(x.label);
      x.words = " " + x.plain.replaceAll("[^\\p{L}\\p{N}]+", " ");
      char f = x.plain.isEmpty() ? '#' : Character.toUpperCase(x.plain.charAt(0));
      x.initial = f >= 'A' && f <= 'Z' ? f : '#';
      x.icon = Scene.art(c, x.cn);
      x.text = Scene.text(x.label);
      x.icon.prepareToDraw();
      x.text.prepareToDraw();
      a.add(x);
      by.get(kind(i.activityInfo.applicationInfo)).add(x);
      if ((i.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) == 0) when.put(pkg, known.since);
    }
    Collator k = Collator.getInstance();
    k.setStrength(Collator.PRIMARY);
    Comparator<Scene.Item> az = (p, q) -> {
      int n = p.initial == '#' ? 999 : p.initial, m = q.initial == '#' ? 999 : q.initial;
      return n != m ? n - m : k.compare(p.label, q.label);
    };
    a.sort(az); // by heading first, whatever the language thinks of accents
    List<Scene.Item> g = new ArrayList<>(), fresh = new ArrayList<>(a);
    fresh.removeIf(x -> !when.containsKey(pkg(x)));
    fresh.sort((p, q) -> Long.compare(when.get(pkg(q)), when.get(pkg(p))));
    g.add(group("Suggestions", new ArrayList<>()));
    g.add(group("Recently Added", fresh.subList(0, Math.min(8, fresh.size()))));
    for (Map.Entry<String, List<Scene.Item>> e : by.entrySet())
      if (!e.getValue().isEmpty()) {
        e.getValue().sort(az);
        byUse(e.getValue());
        g.add(group(e.getKey(), e.getValue()));
      }
    for (Scene.Item o : g) {
      List<Scene.Item> s = new ArrayList<>(o.kids);
      s.sort(az);
      for (int m = 0; m < s.size(); m++)
        s.get(m).at = m;
    }
    synchronized (Scene.class) {
      Source.gone();
      all.clear();
      all.addAll(a);
      groups.clear();
      groups.addAll(g);
      Scene.each(i -> Style.right(i, null));
      for (int n = 0; n < g.size(); n++) {
        Scene.Item o = g.get(n);
        o.col = n % 2 * 2;
        o.row = n / 2;
      }
      if (Scene.open != null && Scene.open.lib) {
        Scene.Item was = Scene.open;
        Scene.open = null;
        for (Scene.Item o : g)
          if (o.label.equals(was.label) && !o.kids.isEmpty()) Scene.open = o;
        if (Scene.open == null) Scene.fold.set(0);
      }
      suggest();
      sift();
      fit();
      for (Scroll s : new Scroll[] {grid, lines, sheet})
        if (!s.held && s.v == 0) s.to(s.y);
      ready = true;
      Scene.stamp++;
      Scene.built++;
    }
    Home.refreshed();
    if (Store.save(c)) Store.clean();
  }

  private static String pkg(Scene.Item i) { return i.cn.getPackageName(); }

  /** A name for a folder with these two in it: the group one of them belongs to. */
  static String kind(Scene.Item a, Scene.Item b) {
    for (Scene.Item i : new Scene.Item[] {a, b})
      if (i.cn != null)
        for (int g = 2; g < groups.size(); g++)
          for (Scene.Item k : groups.get(g).kids)
            if (pkg(k).equals(pkg(i)) && !groups.get(g).label.equals("Other"))
              return groups.get(g).label.split(" & ")[0];
    return "Folder";
  }

  private static Scene.Item copy(Scene.Item i) {
    Scene.Item o = new Scene.Item();
    o.lib = true;
    o.cn = i.cn;
    o.label = i.label;
    o.icon = i.icon;
    o.text = i.text;
    o.plain = i.plain;
    o.words = i.words;
    o.initial = i.initial;
    return o;
  }

  private static Scene.Item group(String name, List<Scene.Item> l) {
    Scene.Item o = new Scene.Item();
    o.type = Scene.FOLDER;
    o.lib = true;
    o.label = name;
    o.text = Scene.text(name, 440);
    o.text.prepareToDraw();
    for (Scene.Item i : l)
      o.kids.add(copy(i));
    return o;
  }

  private static void table(Context c) {
    table = new HashMap<>();
    makers = new ArrayList<>();
    try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("categories.txt")))) {
      for (String s; (s = r.readLine()) != null;) {
        if (s.startsWith("prefix ")) {
          String[] p = s.substring(7).split(" = ");
          if (p.length == 2) makers.add(new String[] {p[0].trim(), p[1].trim()});
          continue;
        }
        int i = s.indexOf(':');
        if (i > 0)
          for (String p : s.substring(i + 1).trim().split("\\s+"))
            table.putIfAbsent(p, s.substring(0, i).trim());
      }
    } catch (IOException e) {
      Log.w("HilariOS", "no category table", e);
    }
  }

  private static String kind(ApplicationInfo a) {
    String k = sort(a);
    return NAMES.getOrDefault(k, k);
  }

  private static String sort(ApplicationInfo a) {
    String k = table.get(a.packageName);
    if (k == null)
      for (String[] m : makers)
        if (a.packageName.startsWith(m[0])) {
          k = m[1];
          break;
        }
    if (k != null) return k;
    switch (a.category) {
      case ApplicationInfo.CATEGORY_GAME:
        return "Games";
      case ApplicationInfo.CATEGORY_AUDIO:
      case ApplicationInfo.CATEGORY_VIDEO:
        return "Entertainment";
      case ApplicationInfo.CATEGORY_IMAGE:
        return "Creativity";
      case ApplicationInfo.CATEGORY_SOCIAL:
        return "Social";
      case ApplicationInfo.CATEGORY_NEWS:
        return "Information";
      case ApplicationInfo.CATEGORY_MAPS:
        return "Travel";
      case ApplicationInfo.CATEGORY_PRODUCTIVITY:
        return "Productivity";
    }
    return (a.flags & ApplicationInfo.FLAG_SYSTEM) != 0 ? "Utilities" : "Other";
  }

  /** Notices when apps come and go. Several messages about one app count as one. */
  static void watch(Context x) {
    context(x);
    Context c = app;
    if (watching) return;
    watching = true;
    IntentFilter f = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
    f.addAction(Intent.ACTION_PACKAGE_REMOVED);
    f.addAction(Intent.ACTION_PACKAGE_REPLACED);
    f.addAction(Intent.ACTION_PACKAGE_CHANGED);
    f.addDataScheme("package");
    c.registerReceiver(new BroadcastReceiver() {
      public void onReceive(Context x, Intent i) {
        String p = i.getData() == null ? null : i.getData().getSchemeSpecificPart();
        if (p == null || p.equals(c.getPackageName())
            || i.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                && !Intent.ACTION_PACKAGE_REPLACED.equals(i.getAction()))
          return;
        boolean small = Intent.ACTION_PACKAGE_CHANGED.equals(i.getAction());
        work.schedule(() -> {
          Scene.Item had;
          synchronized (Scene.class) { had = any(p); }
          Intent has = c.getPackageManager().getLaunchIntentForPackage(p);
          if (ready
              && (had == null && has == null
                  || small && had != null && has != null && had.cn.equals(has.getComponent())))
            return; /* before that nobody can say what is known: look again */
          if (has == null)
            Home.main.post(() -> {
              synchronized (Scene.class) {
                if (Edit.on) Edit.gone(p);
              }
            });
          Scene.changed(c, p);
          Gestures s = Gestures.self;
          if (s != null && had != null && has != null) s.stage.deck.renew(p);
        }, 700, TimeUnit.MILLISECONDS);
      }
    }, f);
  }

  // ---- how often you use them (stays in this app's private storage) --------------------------------------------
  private static volatile Map<String, double[]> use;
  private static final double DAY = 86400000.0;
  private static final Object USE = new Object();

  private static void uses() {
    synchronized (USE) {
      if (use != null || app == null) return;
      Map<String, double[]> use = new HashMap<>();
      app.deleteFile("use");
      try {
        for (String s : Files.readAllLines(app.getFileStreamPath("usage").toPath())) {
          String[] p = s.split(" ");
          if (p.length == 3) use.put(p[0], new double[] {Double.parseDouble(p[1]), Double.parseDouble(p[2])});
        }
      } catch (Exception e) {
      }
      Library.use = use;
    }
  }

  /** Counts every time an app comes to the front; older times count less and less. */
  static void used(String p) {
    work.execute(() -> {
      uses();
      if (use == null) return;
      synchronized (Scene.class) {
        double t = System.currentTimeMillis();
        double[] u = use.computeIfAbsent(p, x -> new double[] {0, t});
        u[0] = u[0] * Math.exp((u[1] - t) / (5 * DAY)) + 1;
        u[1] = t;
      }
    });
  }

  private static double score(Scene.Item i) { return score(pkg(i)); }

  static double score(String of) {
    double[] u = use == null ? null : use.get(of);
    return u == null ? 0 : u[0] * Math.exp((u[1] - System.currentTimeMillis()) / (5 * DAY));
  }

  private static void byUse(List<Scene.Item> l) {
    Map<Scene.Item, Double> s = new IdentityHashMap<>();
    synchronized (Scene.class) {
      for (Scene.Item i : l)
        s.put(i, score(i));
    }
    l.sort((p, q) -> Double.compare(s.get(q), s.get(p)));
  }

  /** The apps you use most that are not in the dock anyway. */
  static List<Scene.Item> most(int many) {
    uses();
    List<Scene.Item> l = new ArrayList<>(all);
    l.removeIf(i -> {
      for (Scene.Item d : Scene.dock)
        if (d.cn != null && pkg(d).equals(pkg(i))) return true;
      return false;
    });
    if (!Scene.pages.isEmpty()) {
      List<Scene.Item> first = new ArrayList<>();
      for (Scene.Item h : Scene.pages.get(0))
        if (h.type == Scene.APP)
          for (Scene.Item i : l)
            if (i.cn.equals(h.cn)) first.add(i);
      l.removeAll(first);
      l.addAll(0, first);
    }
    byUse(l);
    return l.subList(0, Math.min(many, l.size()));
  }

  private static void suggest() {
    if (groups.isEmpty()) return;
    List<Scene.Item> l = most(4);
    Scene.Item g = groups.get(0);
    g.kids.clear();
    for (int i = 0; i < l.size(); i++) {
      Scene.Item k = copy(l.get(i));
      k.at = i;
      g.kids.add(k);
    }
  }

  /** The home screen is out of sight: a good moment to put things in order. */
  static void hidden() {
    synchronized (Scene.class) {
      if (listing) {
        shut();
        list.set(0);
      }
      still();
      if (Scene.open == null) suggest();
      Scene.stamp++;
    }
    work.execute(() -> {
      StringBuilder s = new StringBuilder();
      synchronized (Scene.class) {
        if (use == null || app == null) return;
        for (Map.Entry<String, double[]> e : use.entrySet())
          s.append(e.getKey())
              .append(' ')
              .append((float) e.getValue()[0])
              .append(' ')
              .append((long) e.getValue()[1])
              .append('\n');
      }
      try {
        Files.write(app.getFileStreamPath("usage").toPath(), s.toString().getBytes());
      } catch (IOException e) {
      }
    });
  }

  // ---- list and search ---------------------------------------------------------------------------------------
  static String plain(String s) {
    return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
  }

  static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ#";
  private static String letters = "";
  private static final List<Integer> starts = new ArrayList<>();
  /** where each line begins, without scrolling */
  private static float[] tops = {};
  private static float length;

  /**
   * Height of the keyboard the last time it was up, so the letters can take their place before it is there; and the
   * edge they end at.
   */
  static int usual = 880;
  private static final Spring rail = new Spring(.36f, 1);

  static void keyboard(int k) {
    keys = k;
    if (k > 0) usual = k;
    rail.to = Math.max(k, 60);
    fit();
    Scene.stamp++;
  }

  static void search(String q) {
    synchronized (Scene.class) {
      typed = q;
      query = plain(q.trim());
      sift();
      lines.to(0);
      Scene.stamp++;
    }
  }

  /** Names that start with it first, then words that start with it, then names that contain it. */
  private static void sift() {
    rows.clear();
    if (query.isEmpty()) rows.addAll(all);
    else {
      List<List<Scene.Item>> r = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
      for (Scene.Item i : all) {
        String n = i.plain;
        int k = n.startsWith(query) ? 0 : i.words.contains(" " + query) ? 1 : n.contains(query) ? 2 : 3;
        if (k < 3) r.get(k).add(i);
      }
      for (List<Scene.Item> l : r)
        rows.addAll(l);
    }
    StringBuilder s = new StringBuilder();
    starts.clear();
    if (query.isEmpty())
      for (int i = 0; i < rows.size(); i++) {
        char c = rows.get(i).initial;
        if (s.length() == 0 || s.charAt(s.length() - 1) != c) {
          s.append(c);
          starts.add(i);
        }
      }
    letters = s.toString();
    tops = new float[rows.size()];
    for (int i = 0; i < tops.length; i++)
      tops[i] = LT + i * ROW;
    length = LT + tops.length * ROW;
    fit();
  }

  static void fit() {
    grid.max = Math.max(0, TOP + (groups.size() + 1) / 2 * STEP + 60 - H);
    lines.max = Math.max(0, length + 40 + Math.max(keys, 90) - H);
    if (Scene.open != null) sheet.max = Scene.overflow(Scene.open);
  }

  /** keyboard = it will come up right away. */
  static void show(boolean keyboard) {
    synchronized (Scene.class) {
      Soft.cover();
      query = "";
      sift();
      lines.to(0);
      listing = true;
      list.to = 1;
      rail.set(keyboard ? usual : 60);
    }
  }

  static void shut() {
    listing = false;
    typed = "";
    list.to = 0;
    Scene.stamp++;
  }

  static boolean fielded(float x, float y) { return y > FT - 20 && y < FT + FH + 20; }

  static void lineIcon(int n, RectF o) {
    float y = tops[n] - lines.y + (ROW - RI) / 2;
    o.set(RX, y, RX + RI, y + RI);
  }

  static int line(float y) {
    if (y < LT - 20) return -1;
    for (int n = 0; n < tops.length; n++)
      if (y >= tops[n] - lines.y && y < tops[n] - lines.y + ROW) return n;
    return -1;
  }

  /** The letters at the right edge. */
  private static float pitch() { return Math.min(42, (H - rail.x - LT - 30) / LETTERS.length()); }

  private static float first() { return (LT + H - rail.x) / 2 - pitch() * LETTERS.length() / 2; }

  static int mark(float x, float y, boolean on) {
    if (letters.length() < 2
        || !on && (x < W - 84 || y < first() - 30 || y > first() + pitch() * LETTERS.length() + 30))
      return -1;
    return Math.max(0, Math.min(LETTERS.length() - 1, (int) ((y - first()) / pitch())));
  }

  /** A letter without apps leads to the next one that has some. True when the list moved. */
  static boolean jump(int n) {
    synchronized (Scene.class) {
      if (n < 0 || letters.isEmpty()) return false;
      int k = 0;
      while (k < letters.length() - 1 && LETTERS.indexOf(letters.charAt(k)) < n)
        k++;
      float was = lines.y;
      lines.to(tops[starts.get(k)] - LT);
      Scene.stamp++;
      return lines.y != was;
    }
  }

  // ---- motion ------------------------------------------------------------------------------------------------
  /** How far this page is in view, 0..1. */
  static float near() { return ready ? Scene.cl(Scene.pageX / W - (Scene.pages.size() - 1)) : 0; }

  static boolean here() { return ready && Math.round(Scene.pageX / W) == Scene.pages.size(); }

  static boolean step(float dt) {
    boolean go = grid.step(dt) | lines.step(dt) | sheet.step(dt);
    if (list.x != list.to || list.v != 0) {
      list.step(dt);
      go |= !list.rest(.0015f);
      Scene.stamp++;
    }
    if (rail.x != rail.to || rail.v != 0) {
      rail.step(dt);
      go |= !rail.rest(.5f);
      Scene.stamp++;
    }
    if (go) Scene.stamp++;
    return go;
  }

  static void still() {
    if (grid.moving() || lines.moving() || sheet.moving() || list.x != list.to || rail.x != rail.to) Scene.stamp++;
    for (Scroll s : new Scroll[] {grid, lines, sheet})
      s.to(s.y);
    list.set(list.to);
    rail.set(rail.to);
  }

  // ---- an opened group ----------------------------------------------------------------------------------------
  /**
   * Where its first icon begins: a short group sits in the middle of the screen, a long one starts under its title and
   * scrolls.
   */
  static float open(Scene.Item f) {
    float h = (f.kids.size() + 3) / 4 * DOWN;
    return Math.max(392, (H - h) / 2 - 30);
  }

  static void title(Canvas c, float a, float f) {
    float al = a * Scene.cl(f * 1.8f - .8f), top = open(Scene.open) - sheet.y;
    if (sheet.y > 1) Glass.mask(c, 236, a * f * Scene.cl(sheet.y / 80));
    tp.setTypeface(Scene.semi);
    tp.setTextAlign(Paint.Align.LEFT);
    tp.setTextSize(84);
    tp.setColor(WARM);
    float gone = sheet.max > 0 ? Scene.cl(sheet.y / 150) : 0;
    tp.setAlpha(Math.round(255 * al * (1 - gone)));
    c.drawText(Scene.open.label, Scene.X0 + 4, top - 82 + 40 * (1 - f), tp);
    if (gone > 0) {
      tp.setTextSize(47);
      tp.setTextAlign(Paint.Align.CENTER);
      tp.setAlpha(Math.round(255 * al * Scene.cl(gone * 2 - 1)));
      c.drawText(Scene.open.label, W / 2f, 176, tp);
    } // the big title turns into a small one at the top
  }

  // ---- places ------------------------------------------------------------------------------------------------
  /** Where an app sits on this page, or null when it is not in view. */
  static Scene.Item find(String p, RectF o) {
    RectF t = new RectF();
    if (listing) {
      for (int n = 0; n < rows.size(); n++)
        if (pkg(rows.get(n)).equals(p)) {
          lineIcon(n, o);
          return o.top > LT - 40 && o.bottom < H ? rows.get(n) : null;
        }
      return null;
    }
    for (int pass = 0; pass < 2; pass++)
      for (Scene.Item g : groups) {
        Scene.place(g, Scene.pages.size(), t);
        for (int n = 0; n < Math.min(7, g.kids.size()); n++) {
          Scene.Item k = g.kids.get(n);
          if (pkg(k).equals(p) && (pass == 1 || k == last)) {
            Scene.inTile(t, n, g.kids.size(), o);
            if (o.top > LT - 40 && o.bottom < H) return k;
          }
        }
      }
    return null;
  }

  /** The very icon that was tapped last, so the app goes back to that one. */
  static Scene.Item last;

  static Scene.Item any(String p) {
    for (Scene.Item i : all)
      if (pkg(i).equals(p)) return i;
    return null;
  }

  // ---- drawing -----------------------------------------------------------------------------------------------
  private static final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG),
                             ip = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private static final RectF r = new RectF();
  private static final int WARM = 0xFFFFF7EC, SOFT = 0xFFC9C3BC;

  /** The groups. a = how solid. Called by Scene with its lock held. */
  static void groups(Canvas c, float a, Scene.Item hide) {
    float dx = Scene.pages.size() * W - Scene.pageX;
    if (!ready || dx >= W || a <= .004f) return;
    for (Scene.Item i : groups)
      if (!Scene.skips(i)) Scene.item(c, i, Scene.pages.size(), a, hide);
    if (grid.y > 1)
      lens(c, lens.get(), near() * near() * a * Scene.cl(grid.y / 60), k -> {
        for (Scene.Item i : groups)
          if (!Scene.skips(i) && TOP + STEP * i.row - grid.y < LT) Scene.item(k, i, Scene.pages.size(), 1, hide);
      });
  }

  private static final int LENS = 4;
  private static final Paint fade = new Paint();
  static {
    fade.setShader(new LinearGradient(0, 0, 0, LT, new int[] {0, 0x30000000, 0xB0000000, 0xFF000000, 0xE0000000, 0},
        new float[] {.06f, .30f, FT / LT, (FT + FH) / LT, .955f, 1}, Shader.TileMode.CLAMP));
    fade.setBlendMode(BlendMode.DST_IN);
  }

  /** One per thread that draws: the home screen, the sheet above everything, and the maker of the blurred pictures. */
  private static final ThreadLocal<RenderNode>
      lens = ThreadLocal.withInitial(Library::lens),
      lens2 = ThreadLocal.withInitial(Library::lens); // the groups and the list can both be on screen for a moment

  private static RenderNode lens() {
    RenderNode n = new RenderNode("lens");
    n.setPosition(0, 0, W / LENS, (int) LT / LENS);
    n.setRenderEffect(RenderEffect.createBlurEffect(4.5f, 4.5f, Shader.TileMode.CLAMP));
    return n;
  }

  /**
   * Whatever scrolls away at the top goes out of focus, shines through the search field and is gone at the clock,
   * instead of being cut off.
   */
  private static void lens(Canvas c, RenderNode n, float a, Consumer<Canvas> what) {
    if (a <= .01f) return;
    Glass.mask(c, LT, a);
    Canvas k = n.beginRecording();
    try {
      k.scale(1f / LENS, 1f / LENS);
      what.accept(k);
      k.drawRect(0, 0, W, LT, fade);
    } finally {
      n.endRecording();
    }
    n.setAlpha(a);
    c.save();
    c.scale(LENS, LENS);
    c.drawRenderNode(n);
    c.restore();
  }

  /**
   * The search field. It belongs to the library page; when search is opened from the home screen it comes in from the
   * top.
   */
  static void field(Canvas c, float a) {
    float dx = Scene.pages.size() * W - Scene.pageX, l = Scene.cl(list.x);
    if (!ready) return;
    if (dx >= W) {
      if (l <= 0) return;
      a *= Scene.cl(l * 1.6f);
      c.save();
      c.translate(0, -90 * (1 - l));
      field(c, 0, a, l);
      c.restore();
    } else field(c, dx, a, l);
  }

  private static void field(Canvas c, float dx, float a, float l) {
    if (a <= .004f) return;
    float right = FR - CANCEL * l, y = FT + FH / 2;
    r.set(FL + dx, FT, right + dx, FT + FH);
    Glass.panel(c, r, FRAD, Glass.CLEAR, a, Scene.cl(Math.max((1 - l) * grid.y, l * lines.y) / 60));
    tp.setTypeface(Scene.med);
    tp.setTextSize(FS);
    tp.setTextAlign(Paint.Align.LEFT);
    float w = tp.measureText("App Library"), x = Scene.mix((FL + FR - w) / 2 + 32, FL + TX, l) + dx, m = x - 48;
    tp.setColor(SOFT);
    tp.setAlpha(Math.round(255 * a));
    tp.setStyle(Paint.Style.STROKE);
    tp.setStrokeWidth(5.5f);
    tp.setStrokeCap(Paint.Cap.ROUND);
    c.drawCircle(m - 4, y - 4, 15.5f, tp);
    c.drawLine(m + 7.5f, y + 7.5f, m + 19, y + 19, tp);
    tp.setStyle(Paint.Style.FILL);
    if (query.isEmpty() || !listing) c.drawText("App Library", x, y + 17, tp);
    else {
      float q = right - 58;
      tp.setAlpha(Math.round(150 * a));
      c.drawCircle(q, y, 25, tp);
      tp.setColor(0xFF23262F);
      tp.setAlpha(Math.round(255 * a));
      tp.setStrokeWidth(4.5f);
      c.drawLine(q - 9, y - 9, q + 9, y + 9, tp);
      c.drawLine(q + 9, y - 9, q - 9, y + 9, tp);
    }
    if (!window && listing && !typed.isEmpty()) {
      tp.setColor(WARM);
      tp.setAlpha(Math.round(255 * a));
      c.drawText(typed, x, y + 17, tp);
    }
    if (l > .3f) {
      tp.setColor(WARM);
      tp.setAlpha(Math.round(255 * a * Scene.cl((l - .3f) / .5f)));
      c.drawText("Cancel", right + 48 + dx, y + 17, tp);
    } // always the same distance from the field, so the two never touch
  }

  static void lines(Canvas c, float solid, Scene.Item hide) {
    float l = Scene.cl(list.x), a = solid * Scene.cl(l * 1.8f - .8f);
    if (a <= .004f) return;
    c.save();
    c.translate(0, (1 - l) * 90);
    rows(c, a, H, hide);
    c.restore();
    if (lines.y > 1) lens(c, lens2.get(), a * Scene.cl(lines.y / 60), k -> rows(k, 1, LT, hide));
    if (rows.isEmpty()) {
      tp.setTypeface(Scene.med);
      tp.setTextSize(44);
      tp.setTextAlign(Paint.Align.CENTER);
      tp.setColor(SOFT);
      tp.setAlpha(Math.round(255 * a));
      c.drawText("No app with that name", W / 2f, LT + 190, tp);
    }
    if (letters.length() > 1) {
      tp.setTypeface(Scene.semi);
      tp.setTextSize(28);
      tp.setTextAlign(Paint.Align.CENTER);
      tp.setColor(WARM);
      tp.setAlpha(Math.round(225 * a));
      float p = pitch(), y = first();
      for (int i = 0; i < LETTERS.length(); i++)
        c.drawText(LETTERS, i, i + 1, W - 38, y + p * (i + .5f) + 10, tp);
    }
  }

  /** The lines that begin above low. */
  private static void rows(Canvas c, float a, float low, Scene.Item hide) {
    for (int n = 0; n < tops.length; n++) {
      if (tops[n] - lines.y < 40 - ROW || tops[n] - lines.y > low) continue;
      Scene.Item i = rows.get(n);
      lineIcon(n, r);
      float y = r.top - (ROW - RI) / 2;
      boolean found = !query.isEmpty();
      if (found && n == 0) {
        tp.setColor(0xFFFFFFFF);
        tp.setAlpha(Math.round(26 * a));
        c.drawRoundRect(RX - 25, y + 4, W - RX + 25, y + ROW - 4, 48, 48, tp);
      } /* the one that Go on the keyboard opens */
      if (i.press.x > .01f) {
        tp.setColor(0xFFFFFFFF);
        tp.setAlpha(Math.round(30 * a * Scene.cl(i.press.x)));
        c.drawRoundRect(RX - 25, y + 4, found ? W - RX + 25 : W - 84, y + ROW - 4, 48, 48, tp);
      }
      ip.setAlpha(Math.round(255 * a));
      if (i != hide) Style.icon(c, i.icon, r, ip, 0);
      tp.setTypeface(Scene.med);
      tp.setTextSize(48);
      tp.setTextAlign(Paint.Align.LEFT);
      tp.setColor(WARM);
      tp.setAlpha(Math.round(255 * a));
      c.drawText(i.label, RX + RI + 44, r.centerY() + 17, tp);
      if (n < tops.length - 1 && !(found && n == 0)) {
        tp.setColor(0xFFFFFFFF);
        tp.setAlpha(Math.round(34 * a));
        c.drawRect(RX + RI + 44, y + ROW - 1.5f, W - 92, y + ROW, tp);
      }
    }
  }

  private Library() {}
}

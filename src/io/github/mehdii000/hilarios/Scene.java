package io.github.mehdii000.hilarios;

import android.app.ActivityManager;
import android.content.*;
import android.content.pm.*;
import android.content.res.Resources;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.os.Process;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.*;
import android.util.Log;
import java.text.DateFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.FutureTask;
import java.util.function.Consumer;
import java.util.regex.Matcher;

/**
 * Everything on the home screen and how it is drawn. The home activity and the gesture layer share it, so an app can
 * fly back into the very icon you see.
 */
final class Scene {
  static final int W = Size.W, H = Size.H, IC = 168, X0 = 75, Y0 = 188 + Size.DOWN, P = 254, TILE = 422;
  static final float DOCK_T = 2052 + Size.LOWER, DOCK_H = 278;
  static final int DOCK_X = 103, DOCK_P = 235;
  static final int APP = 0, FOLDER = 1, CLOCK = 2, DATE = 3, BATTERY = 4, MONTH = 5, RINGS = 6, WIDE = P * 3 + IC;

  static final class Item {
    int type, col, row;
    String label;
    ComponentName cn;
    Bitmap icon, text, glass, tintOf;
    int tint;
    List<Item> kids = new ArrayList<>();
    final Spring press = new Spring(.28f, .8f);
    boolean dock;

    /** belongs to the App Library page */
    boolean lib;

    /** opens this instead of an app */
    Intent go;
    /** place in the opened group, which is sorted by name */
    int at;
    /** the name without accents, for sorting and searching */
    String plain = "", words = "";
    /** ready to be compared by the search */
    volatile Source.Name name;
    char initial = '#';

    /**
     * How far it still is from its place while things make room for each other (null = it is there); unread
     * notifications; the badge appearing; its own rhythm when shaking.
     */
    Spring mx, my, pop;
    int unread;
    final float phase = (float) Math.random();
  }

  static final List<List<Item>> pages = new ArrayList<>();
  static final List<Item> dock = new ArrayList<>();
  static volatile float pageX;
  static volatile Item open;
  static final Spring fold = new Spring(.40f, .84f);
  static volatile boolean ready;
  /** The icon now in the air, so the home screen leaves its place empty. */
  static volatile Item flying;
  static Typeface med, semi;
  private static final Paint ip = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG),
                             tp = new Paint(Paint.FILTER_BITMAP_FLAG), vp = new Paint(Paint.ANTI_ALIAS_FLAG);
  private static final RectF r = new RectF(), q = new RectF();
  private static final int CORAL = 0xFFFF8A76, WARM = 0xFFFFF7EC;

  /**
   * Goes up whenever something on the home screen changed that a ready-made picture of it (see Stage) would not know
   * about.
   */
  static volatile int stamp;

  /** which edition of the icons is on screen; a new one comes with every install */
  static volatile int built;
  private static final Object LOADING = new Object();

  static void load(Context c) throws Exception {
    synchronized (LOADING) {
      if (ready) return;
      FutureTask<Void> rest = new FutureTask<>(() -> {
        Style.read(c);
        Store.read(c);
        med = Typeface.createFromAsset(c.getAssets(), "medium.ttf");
        semi = Typeface.createFromAsset(c.getAssets(), "semibold.ttf");
        torch(Store.use);
        torches[Store.use][1].prepareToDraw();
        face = face();
        face.prepareToDraw();
        Live.icon("com.android.deskclock");
        system(c);
        return null;
      });
      new Thread(rest, "load icons").start();
      Glass.init(c);
      rest.get();
      synchronized (Scene.class) { Style.repainted(); }
      Library.watch(c);
      fill(c);
      Style.check(c);
      Library.work.execute(() -> Wall.check(c));
    }
  }

  /** An app was installed, updated or removed. */
  static void changed(Context c, String pkg) {
    synchronized (LOADING) {
      if (!ready) return;
      try {
        fill(c);
      } catch (Exception e) {
        Log.e("HilariOS", "refresh", e);
      }
    }
  }

  /**
   * Finds out which apps there are and builds the pages. Takes a while; the old ones stay on screen until everything
   * is ready.
   */
  private static void fill(Context c) throws Exception {
    synchronized (Store.MAKING) { build(c); }
  } // or other icons are being made from a list that is no longer true, and the old ones win

  private static void build(Context c) throws Exception {
    int worn = Store.use;
    PackageManager pm = c.getPackageManager();
    Map<String, ComponentName> apps = new HashMap<>();
    List<ResolveInfo> all =
        pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
    List<List<Item>> pages = new ArrayList<>();
    List<Item> dock = new ArrayList<>();
    Store.fill(c, all);
    for (ResolveInfo i : all)
      apps.putIfAbsent(i.activityInfo.packageName, new ComponentName(i.activityInfo.packageName, i.activityInfo.name));
    // what goes where: see Layout
    List<List<String>> layout = new ArrayList<>();
    List<String> low = new ArrayList<>();
    boolean own = false;
    int rev;
    synchronized (Scene.class) { rev = Layout.revision; }
    for (String l : Layout.read(c)) {
      if (l.equals(Layout.OWN)) own = true;
      else if (l.equals("page")) layout.add(new ArrayList<>());
      else if (l.startsWith("dock ")) low.add(l.substring(5));
      else if (!layout.isEmpty()) layout.get(layout.size() - 1).add(l);
    }
    for (ResolveInfo i : all) {
      ComponentName n = new ComponentName(i.activityInfo.packageName, i.activityInfo.name);
      apps.put(n.getPackageName() + "/" + n.getClassName(), n);
    }
    for (List<String> pg : layout) {
      List<Item> l = new ArrayList<>();
      for (String s : pg) {
        Matcher m = Layout.LINE.matcher(s);
        if (!m.matches()) {
          Log.w("HilariOS", "a line of the layout makes no sense");
          continue;
        } // never let one bad line cost the whole home screen
        Item i;
        switch (m.group(1)) {
          case "clock":
            i = new Item();
            i.type = CLOCK;
            i.cn = behind(c, apps, CLOCK);
            break;
          case "date":
            i = new Item();
            i.type = DATE;
            i.cn = behind(c, apps, DATE);
            break;
          case "battery":
            i = new Item();
            i.type = BATTERY;
            break;
          case "month":
            i = new Item();
            i.type = MONTH;
            i.cn = behind(c, apps, MONTH);
            break;
          case "rings":
            i = new Item();
            i.type = RINGS;
            i.go = new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
            break;
          case "folder":
            i = new Item();
            i.type = FOLDER;
            i.label = Layout.unpack(m.group(2));
            i.text = text(i.label);
            if (m.group(5) != null)
              for (String k : m.group(5).split(",")) {
                Item a = app(c, apps, k);
                if (a != null) {
                  a.text = text(a.label, INSIDE);
                  i.kids.add(a);
                }
              }
            if (i.kids.isEmpty()) i = null;
            break;
          default:
            i = app(c, apps, m.group(1) + "=" + (m.group(2) == null ? "" : m.group(2)));
        }
        if (i == null) continue;
        i.col = Integer.parseInt(m.group(3));
        i.row = Integer.parseInt(m.group(4));
        l.add(i);
      }
      pages.add(l);
    }
    for (String s : low) {
      Item i = app(c, apps, s);
      if (i != null) {
        i.dock = true;
        i.col = dock.size();
        dock.add(i);
      }
    }
    if (!own && dock.size() < 4) {
      Item t = lamp();
      t.dock = true;
      t.col = dock.size();
      dock.add(t);
    }
    for (List<Item> l : pages)
      for (Item i : l) {
        upload(i);
        for (Item k : i.kids)
          upload(k);
      }
    for (Item i : dock)
      upload(i);
    synchronized (Scene.class) {
      if (Edit.on) {
        Edit.stale = true;
        return;
      }
      if (rev != Layout.revision) {
        Library.work.execute(() -> changed(c, null));
        return;
      } // someone is moving icons around right now: this has to wait
      Scene.pages.clear();
      Scene.pages.addAll(pages);
      Scene.dock.clear();
      Scene.dock.addAll(dock);
      each(i -> Style.right(i, null));
      unread();
      calm();
      if (open != null && !open.lib) {
        open = null;
        fold.set(0);
      }
      for (int p = 0; p < pages.size(); p++)
        for (Item i : pages.get(p))
          if (i.type != APP) glaze(i, p);
      dots();
      if (searchG == null) {
        dotsR(q, 1);
        searchG = Glass.still(q, 31, Glass.CLEAR);
        word = word();
      }
      ready = true;
      stamp++;
      built++;
    }
    since("home screen");
    Home.redraw(null); // the pages first; the library behind them can take its time
    Library.fill(c, all);
    since("library");
    Source.ready(c);
    if (worn != Store.use) Library.work.execute(() -> changed(c, null)); // somebody chose other icons meanwhile
  }

  /** For the speed tests: how long after the start of this process something was ready. */
  private static void since(String what) {
    Log.i("HilariOS",
        what + " ready " + (SystemClock.uptimeMillis() - Process.getStartUptimeMillis()) + " ms after the start");
  }

  /** Finished panes of glass, by their place. */
  private static final Map<String, Bitmap> panes = new HashMap<>();

  private static String pane(Item i) { return i.type + " " + i.col + " " + i.row; }

  private static void glaze(Item i, int p) {
    String k = pane(i);
    Bitmap b = panes.get(k);
    if (b == null) {
      place(i, p, r);
      r.offset(pageX - p * W, 0);
      panes.put(k, b = Glass.still(r, 92, kind(i)));
    }
    i.glass = b;
  }

  /** Something has a new place: use the pane made for it, if there is one. Until then the glass is painted live. */
  static void pane(Item i, boolean page) { i.glass = page && i.type != APP ? panes.get(pane(i)) : null; }

  /**
   * After moving things around: makes the missing panes, one at a time so nothing has to wait long, and forgets the
   * ones nobody needs.
   */
  static void glaze() {
    Library.work.execute(() -> {
      List<List<Item>> all = new ArrayList<>();
      synchronized (Scene.class) {
        for (List<Item> l : pages)
          all.add(new ArrayList<>(l));
      }
      Set<String> used = new HashSet<>();
      for (int p = 0; p < all.size(); p++)
        for (Item i : all.get(p))
          if (i.type != APP) synchronized (Scene.class) {
              if (Edit.on) return;
              if (p < pages.size() && pages.get(p).contains(i)) {
                glaze(i, p);
                used.add(pane(i));
              }
            }
      synchronized (Scene.class) {
        if (!Edit.on) {
          panes.keySet().retainAll(used);
          dots();
          stamp++;
        }
      }
      Home.redraw(null);
    });
  }

  /** The capsule is as wide as there are pages. */
  private static int dotsOf;

  private static void dots() {
    if (dotsOf == pages.size()) return;
    dotsR(q, 0);
    dotsG = Glass.still(q, 31, Glass.CLEAR);
    dotsOf = pages.size();
  }

  static Bitmap art(Context c, ComponentName n) {
    Bitmap b = kept(n);
    return b != null ? b : icon(c, n, Store.use);
  }

  /** Only if it is at hand. */
  static Bitmap kept(ComponentName n) {
    Bitmap b = Live.icon(n.getPackageName());
    return b != null ? b : Store.icon(n);
  }

  /** by edition; off, on */
  private static final Bitmap[][] torches = new Bitmap[3][];

  static Bitmap torch() {
    torch(Store.use);
    return torches[Store.use][lit ? 1 : 0];
  }

  private static Bitmap dotsG;
  private static boolean lit;

  static synchronized void torch(boolean on) {
    if (on == lit) return;
    lit = on;
    for (Item i : dock)
      lamp(i);
    for (List<Item> l : pages)
      for (Item i : l) {
        lamp(i);
        for (Item k : i.kids)
          lamp(k);
      }
    if (Edit.held != null) lamp(Edit.held);
    stamp++;
  }

  static boolean isLamp(Item i) { return i.type == APP && i.cn == null && i.go == null; }

  private static void lamp(Item i) {
    if (isLamp(i)) i.icon = torch();
  }

  static Item lamp() {
    Item t = new Item();
    t.label = "Torch";
    t.text = text(t.label);
    lamp(t);
    return t;
  }

  /** Sends the pictures to the graphics chip ahead of time, so the first swipe does not have to. */
  private static void upload(Item i) {
    if (i.icon != null) i.icon.prepareToDraw();
    if (i.text != null) i.text.prepareToDraw();
  }

  /** Widgets lean a little towards the calmer glass: there is writing on them. */
  private static float kind(Item i) { return i.type == FOLDER ? Glass.CLEAR : .3f; }

  /** What a widget opens. Google's calendar if it is there, else whatever this phone has. */
  private static ComponentName behind(Context c, Map<String, ComponentName> apps, int type) {
    ComponentName n = apps.get(type == CLOCK ? "com.android.deskclock" : "com.google.android.calendar");
    return n != null ? n : First.behind(c, type);
  }

  /** s = "package/class=name", as in the layout. Without a name it gets its own. */
  private static Item app(Context c, Map<String, ComponentName> apps, String s) {
    int is = s.indexOf('=');
    String pkg = is < 0 ? s : s.substring(0, is), label = is < 0 ? "" : Layout.unpack(s.substring(is + 1)).trim();
    if (pkg.equals("torch")) return lamp();
    ComponentName n = apps.get(pkg);
    int cut = pkg.indexOf('/');
    if (n == null && cut > 0) n = apps.get(pkg.substring(0, cut)); /* an update gave it another first screen */
    if (n == null) {
      Log.w("HilariOS", "an app of the layout is not on this phone");
      return null;
    }
    if (label.isEmpty()) label = name(c, n);
    Item i = new Item();
    i.cn = n;
    i.label = label;
    i.icon = art(c, n);
    i.text = text(label);
    return i;
  }

  /** A widget that was not on the home screen. */
  private static String name(Context c, ComponentName n) {
    try {
      return String.valueOf(c.getPackageManager().getActivityInfo(n, 0).loadLabel(c.getPackageManager()));
    } catch (PackageManager.NameNotFoundException e) {
      return n.getPackageName();
    }
  }

  static Item make(Context c, int type) {
    Item i = new Item();
    i.type = type;
    String p = type == CLOCK            ? "com.android.deskclock"
        : type == DATE || type == MONTH ? "com.google.android.calendar"
                                        : null;
    Intent n = p == null ? null : c.getPackageManager().getLaunchIntentForPackage(p);
    if (n != null) i.cn = n.getComponent();
    else if (p != null) i.cn = First.behind(c, type);
    if (type == RINGS)
      i.go = new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
    return i;
  }

  /** Everything there is an icon of, on the pages and in the library. Needs the lock. */
  static void each(Consumer<Item> f) {
    dock.forEach(f);
    for (List<Item> l : pages)
      for (Item i : l) {
        f.accept(i);
        i.kids.forEach(f);
      }
    if (Edit.held != null) f.accept(Edit.held);
    Library.all.forEach(f);
    for (Item g : Library.groups)
      g.kids.forEach(f);
  }

  /** The outline of a box with soft corners, n = 2 is a plain arc. */
  static void soften(Path p, RectF o, float rad, float n) {
    p.rewind();
    float[] s = new float[17];
    for (int i = 0; i < 17; i++)
      s[i] = rad * (float) Math.pow(Math.sin(i * Math.PI / 32), 2 / n);
    for (int k = 0; k < 4; k++)
      for (int i = 0; i < 17; i++) {
        float u = s[k % 2 == 0 ? i : 16 - i], v = s[k % 2 == 0 ? 16 - i : i],
              x = k < 2 ? o.right - rad + u : o.left + rad - u,
              y = k == 0 || k == 3 ? o.top + rad - v : o.bottom - rad + v;
        if (k + i == 0) p.moveTo(x, y);
        else p.lineTo(x, y);
      }
    p.close();
  }

  // ---- icons -------------------------------------------------------------------------------------------------
  /** The soft-cornered square iPhone icons use (a superellipse). */
  static Path squircle(float s) {
    Path p = new Path();
    for (int i = 0; i <= 180; i++) {
      double a = i * Math.PI / 90, x = Math.cos(a), y = Math.sin(a);
      float X = (float) (s / 2 * (1 + Math.signum(x) * Math.pow(Math.abs(x), .4))),
            Y = (float) (s / 2 * (1 + Math.signum(y) * Math.pow(Math.abs(y), .4)));
      if (i == 0) p.moveTo(X, Y);
      else p.lineTo(X, Y);
    }
    p.close();
    return p;
  }

  static Bitmap finish(Bitmap art) { return finish(art, Parts.FULL); }

  /** A plate one can see through needs more of an edge. */
  static Bitmap finish(Bitmap art, int kind) {
    int s = 192;
    Bitmap o = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
    Canvas k = new Canvas(o);
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    p.setShader(new BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
    Path q = squircle(s);
    k.drawPath(q, p);
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(4.5f);
    p.setShader(new LinearGradient(0, 0, s, s,
        kind == Parts.BARE ? new int[] {0xA8FFFFFF, 0x2CFFFFFF, 0x1AFFFFFF, 0x70FFFFFF}
                           : new int[] {0x80FFFFFF, 0x10FFFFFF, 0x08FFFFFF, 0x55FFFFFF},
        new float[] {0, .38f, .62f, 1}, Shader.TileMode.CLAMP));
    k.clipPath(q);
    k.drawPath(q, p);
    o.setHasMipMap(true);
    return o; // thin bright rim, like glass
  }

  static Bitmap icon(Context c, ComponentName n, int kind) { return icon(parts(c, n), kind); }

  static Bitmap icon(Parts p, int kind) {
    Bitmap b = Bitmap.createBitmap(Parts.S, Parts.S, Bitmap.Config.ARGB_8888);
    b.setPixels(p.make(kind), 0, Parts.S, 0, 0, Parts.S, Parts.S);
    return Style.mark(finish(b, kind), kind);
  }

  static int[] paint(Consumer<Canvas> d) {
    int s = Parts.S;
    Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
    d.accept(new Canvas(b));
    int[] p = new int[s * s];
    b.getPixels(p, 0, s, 0, 0, s, s);
    return p;
  }

  private static int[] layer(Drawable l) {
    if (l == null) return null;
    int s = Parts.S, e = s / 4;
    return paint(k -> {
      l.setBounds(-e, -e, s + e, s + e);
      l.draw(k);
    });
  }

  static Parts parts(Context c, ComponentName n) { return taken(c, n).by(n.getPackageName()); }

  private static Parts taken(Context c, ComponentName n) {
    int s = Parts.S;
    PackageManager pm = c.getPackageManager();
    String g = n.getPackageName();
    Drawable d = null;
    try {
      boolean sys = g.startsWith("com.miui") || g.startsWith("com.xiaomi")
          || g.startsWith("com.android.") && !g.equals("com.android.chrome");
      if (!sys) {
        ActivityInfo a = pm.getActivityInfo(n, 0);
        int id = a.icon != 0 ? a.icon : a.applicationInfo.icon;
        Resources rs = pm.getResourcesForApplication(a.applicationInfo);
        d = rs.getDrawableForDensity(id, 640, null);
      }
      if (d == null) d = pm.getActivityIcon(n);
    } catch (Exception e) {
      d = pm.getDefaultActivityIcon();
    }
    if (d instanceof AdaptiveIconDrawable) {
      AdaptiveIconDrawable a = (AdaptiveIconDrawable) d;
      Drawable u = a.getBackground(), o = a.getForeground();
      int e = s / 4;
      int[] back = paint(k -> {
        k.drawColor(Color.WHITE);
        if (u != null) {
          u.setBounds(-e, -e, s + e, s + e);
          u.draw(k);
        }
      });
      return new Parts(paint(k -> {
        k.drawColor(Color.WHITE);
        for (Drawable l : new Drawable[] {u, o})
          if (l != null) {
            l.setBounds(-e, -e, s + e, s + e);
            l.draw(k);
          }
      }),
          back, layer(o), layer(a.getMonochrome()));
    }
    // Older icons have their own outline: measure it, then either let it fill the shape or place it on white.
    Drawable f = d;
    Bitmap raw = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
    f.setBounds(0, 0, s, s);
    f.draw(new Canvas(raw));
    int[] px = new int[s * s];
    raw.getPixels(px, 0, s, 0, 0, s, s);
    int l = s, t = s, R = 0, B = 0, solid = 0;
    for (int y = 0; y < s; y++)
      for (int x = 0; x < s; x++)
        if ((px[y * s + x] >>> 24) > 200) {
          solid++;
          l = Math.min(l, x);
          R = Math.max(R, x);
          t = Math.min(t, y);
          B = Math.max(B, y);
        }
    if (R <= l || B <= t) return new Parts(px, null, null, null);
    float full = solid / (float) ((R - l + 1) * (B - t + 1));
    Rect src = new Rect(l, t, R + 1, B + 1);
    Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    if (full > .9f) {
      int e = Math.round(s * .025f), edge = px[((t + B) / 2) * s + l + 4] | 0xFF000000;
      return new Parts(paint(k -> {
        k.drawBitmap(raw, src, new Rect(-e, -e, s + e, s + e), p);
        k.drawColor(edge, PorterDuff.Mode.DST_OVER);
      }),
          null, null, null);
    }
    int e = Math.round(s * .13f);
    int[] white = new int[s * s];
    Arrays.fill(white, 0xFFFFFFFF);
    return new Parts(paint(k -> {
      k.drawColor(Color.WHITE);
      k.drawBitmap(raw, src, new Rect(e, e, s - e, s - e), p);
    }),
        white, paint(k -> k.drawBitmap(raw, src, new Rect(e, e, s - e, s - e), p)), null);
  }

  /**
   * The torch of the dock: grey, yellow when it is on. In the dark only the torch itself lights up; as a figure alone
   * the plate fills up, like a button of the Control Centre.
   */
  static synchronized void torch(int kind) {
    if (torches[kind] != null) return;
    Bitmap[] t = new Bitmap[2];
    for (int on = 0; on < 2; on++)
      t[on] = Style.mark(kind == Parts.FULL ? torch(on == 0 ? 0xFFE9E7E4 : 0xFFFFD75E, 0xFF1C1D22)
              : kind == Parts.NIGHT         ? torch(0, on == 0 ? 0xFFF2F2F4 : 0xFFFFD75E)
                                            : torch(on == 0 ? 0 : 0xE6FFFFFF, on == 0 ? 0xF7FFFFFF : 0),
          kind);
    torches[kind] = t;
  }

  private static Bitmap torch(int back, int ink) {
    int s = 192;
    Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
    Canvas k = new Canvas(b);
    if (back != 0) k.drawColor(back);
    else if (ink != 0xF7FFFFFF) {
      Paint g = new Paint();
      for (int y = 0; y < s; y++) {
        g.setColor(Parts.plate(y));
        k.drawRect(0, y, s, y + 1, g);
      }
    }
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), hole = new Paint(Paint.ANTI_ALIAS_FLAG);
    p.setColor(ink);
    hole.setColor(back);
    if (ink == 0) p.setBlendMode(BlendMode.CLEAR);
    if (back == 0) hole.setBlendMode(BlendMode.CLEAR);
    if (ink == 0) hole.setColor(0xE6FFFFFF);
    if (ink == 0) hole.setBlendMode(BlendMode.SRC);
    if (back == 0 && ink != 0xF7FFFFFF) {
      hole.setBlendMode(BlendMode.SRC);
      hole.setColor(Parts.plate(113));
    }
    k.drawRoundRect(64, 38, 128, 56, 7, 7, p);
    Path q = new Path();
    q.moveTo(64, 63);
    q.lineTo(128, 63);
    q.lineTo(112, 92);
    q.lineTo(80, 92);
    q.close();
    k.drawPath(q, p);
    k.drawRoundRect(80, 90, 112, 154, 9, 9, p);
    k.drawRoundRect(91, 104, 101, 122, 5, 5, hole);
    return finish(b, ink == 0 || ink == 0xF7FFFFFF ? Parts.BARE : Parts.FULL);
  }

  /** Names inside a folder have a little more room. */
  static final int INSIDE = 282;

  static Bitmap text(String s) { return text(s, 250); }

  static Bitmap text(String s, int w) {
    TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    p.setTypeface(med);
    p.setTextSize(31);
    p.setColor(WARM);
    p.setShadowLayer(11, 0, 3, 0x8C000000);
    if (p.measureText(s) > w - 14) {
      p.setLetterSpacing(-.02f);
      p.setTextScaleX(.94f);
    } /* a little tighter before anything is cut off */
    String e = TextUtils.ellipsize(s, p, w - 14, TextUtils.TruncateAt.END).toString();
    Bitmap b = Size.picture(w, 50);
    Size.canvas(b).drawText(e, w / 2f - p.measureText(e) / 2, 34, p);
    return b;
  }

  // ---- places ------------------------------------------------------------------------------------------------
  static int big(Item i) { return i.type == APP ? IC : i.lib ? Library.SIZE : TILE; }

  static int wide(Item i) { return i.type == MONTH ? WIDE : big(i); }

  /** The dock leaves with the last page when the library comes in. */
  static void place(Item i, int page, RectF o) {
    float x = i.dock ? DOCK_X + DOCK_P * (i.col + (4 - dock.size()) / 2f) - Library.near() * W
        : i.lib      ? Library.LEFT + i.col / 2 * Library.ACROSS
                     : X0 + P * i.col,
          y = i.dock ? DOCK_T + (DOCK_H - IC) / 2
        : i.lib      ? Library.TOP + Library.STEP * i.row - Library.grid.y
                     : Y0 + P * i.row;
    if (!i.dock) x += page * W - pageX;
    o.set(x, y, x + wide(i), y + big(i));
  }

  /** Where app number n sits inside the closed folder tile. */
  static void inTile(RectF t, int n, int of, RectF o) {
    float k = t.width() / TILE, s, x, y;
    if (n < 3 || n == 3 && of == 4) {
      s = 156;
      x = 35 + 193 * (n % 2);
      y = 35 + 193 * (n / 2);
    } else {
      int m = Math.min(n - 3, 3);
      s = 72;
      x = 228 + 84 * (m % 2);
      y = 228 + 84 * (m / 2);
    }
    o.set(t.left + x * k, t.top + y * k, t.left + (x + s) * k, t.top + (y + s) * k);
  }

  static final int MOST = 6;

  static float overflow(Item f) {
    if (f.lib) return Math.max(0, Library.open(f) + (f.kids.size() + 3) / 4 * Library.DOWN + 90 - H);
    return Math.max(0, (f.kids.size() + 2) / 3 - MOST) * 276;
  }

  static void sheet(Item f, RectF o) {
    if (f.lib) {
      o.set(0, 0, W, H);
      return;
    }
    int rows = Math.max(3, Math.min(MOST, (f.kids.size() + 2) / 3)); // three rows at least, as on an iPhone
    float h = 96 + rows * 276;
    o.set(90, 1130 - h / 2, 990, 1130 + h / 2);
  }

  /**
   * Which place an app of the closed tile gets in the opened folder. The tile has two columns and the folder three;
   * placed one after the other, the icons would run through each other on the way.
   */
  private static int cell(int n, int of) {
    if (n > 6 || of < 4) return n;
    if (of == 4) return n < 2 ? n : 5 - n;
    return of == 6 && n == 5 ? 5 : CELLS[n];
  }

  private static final int[] CELLS = {0, 1, 3, 4, 2, 6, 5};

  static void inSheet(Item f, int n, RectF o) {
    if (f.lib) {
      int m = f.kids.get(n).at;
      float x = X0 + P * (m % 4), y = Library.open(f) + m / 4 * Library.DOWN - Library.sheet.y;
      o.set(x, y, x + IC, y + IC);
      return;
    }
    sheet(f, o);
    n = cell(n, f.kids.size());
    float x = o.left + 81 + (n % 3) * 285, y = o.top + 66 + (n / 3) * 276 - Library.sheet.y;
    o.set(x, y, x + IC, y + IC);
  }

  /** The icon an app returns to, or null when it is not on the page in view. */
  static synchronized Item find(String pkg, RectF o) {
    if (!ready) return null;
    if (Find.on) return Find.find(pkg, o);
    int pg = Math.round(pageX / W);
    if (open != null)
      for (int n = 0; n < open.kids.size(); n++)
        if (is(open.kids.get(n), pkg)) {
          inSheet(open, n, o);
          sheet(open, q);
          return o.top > q.top - 40 && o.bottom < q.bottom + 40 && (!open.lib || o.bottom > 200) ? open.kids.get(n)
                                                                                                 : null;
        }
    if (open != null) return null; // whatever is behind an open group cannot be seen
    if (pg == pages.size() || Library.listing) return Library.ready ? Library.find(pkg, o) : null;
    for (Item i : dock)
      if (is(i, pkg)) {
        place(i, 0, o);
        return i;
      }
    if (pg < 0 || pg >= pages.size()) return null;
    for (Item i : pages.get(pg)) {
      if (i.type == APP && is(i, pkg)) {
        place(i, pg, o);
        return i;
      }
      if (i.type == FOLDER)
        for (int n = 0; n < Math.min(7, i.kids.size()); n++)
          if (is(i.kids.get(n), pkg)) {
            place(i, pg, q);
            inTile(q, n, i.kids.size(), o);
            return i.kids.get(n);
          }
    }
    return null;
  }

  /** The home screen's own entry for an app, wherever it sits. */
  static synchronized Item any(String pkg) {
    Item i = onPages(pkg);
    return i != null || !Library.ready ? i : Library.any(pkg);
  }

  static synchronized Item onPages(String pkg) {
    if (!ready && pages.isEmpty()) return null;
    for (Item i : dock)
      if (is(i, pkg)) return i;
    for (List<Item> l : pages)
      for (Item i : l) {
        if (i.type == APP && is(i, pkg)) return i;
        for (Item k : i.kids)
          if (is(k, pkg)) return k;
      }
    return null;
  }

  private static boolean is(Item i, String pkg) { return i.cn != null && i.cn.getPackageName().equals(pkg); }

  // ---- another wallpaper ---------------------------------------------------------------------------------------
  /** The page in view, with its glass, as it would look in front of another wallpaper. */
  static synchronized void sample(Canvas c, Glass.Look l) { Glass.as(l, () -> plain(c)); }

  /**
   * The page in view for a picture: nothing shakes, and the dots are there, never "Search" in one picture and dots in
   * the next.
   */
  static synchronized void plain(Canvas c) {
    Edit.rest();
    float k = pill.x;
    pill.x = 0;
    try {
      page(c, null, true, null);
    } finally {
      pill.x = k;
    }
  }

  /**
   * The wallpaper is another one: every finished piece of glass is made again. Until then it is painted live. Needs
   * the lock.
   */
  static void repainted() {
    Style.repainted();
    panes.clear();
    for (List<Item> l : pages)
      for (Item i : l)
        i.glass = null;
    dotsOf = -1;
    dots();
    dotsR(q, 1);
    searchG = Glass.still(q, 31, Glass.CLEAR);
    stamp++;
    glaze();
    Soft.ask();
  }

  // ---- drawing -----------------------------------------------------------------------------------------------
  static float cl(float v) { return Math.max(0, Math.min(1, v)); }

  static float mix(float a, float b, float t) { return a + (b - a) * t; }

  /**
   * The wallpaper alone, sharp to blurred, settling back a little; the icons come from ready-made pictures (see
   * Stage). hole = the part an app hides.
   */
  static synchronized void back(Canvas c, float veil, RectF hole, boolean over) {
    if (!ready) return;
    float z = 1 + .06f * cl(veil);
    if (hole != null)
      hole.set((hole.left - W / 2f) / z + W / 2f, (hole.top - H / 2f) / z + H / 2f, (hole.right - W / 2f) / z + W / 2f,
          (hole.bottom - H / 2f) / z + H / 2f);
    c.save();
    c.scale(z, z, W / 2f, H / 2f);
    Glass.wall(c, Math.max(cl(veil), behind()), hole, over);
    c.restore();
  }

  /** How far something that is open on the home screen has pushed the wallpaper out of focus. */
  private static float behind() {
    return Math.max(Math.max(Library.near(), cl(fold.x)), Math.max(cl(Library.list.x), cl(Find.show.x)));
  }

  /** Everything on the home screen except the wallpaper. */
  static synchronized void front(Canvas c, Item hide) {
    Library.window = false;
    if (ready) things(c, cl(fold.x), 1, hide);
  }

  /** The home screen itself. lift = how far a swipe up has pushed it back. */
  static synchronized void draw(Canvas c, float lift, Item hide) {
    if (!ready) return;
    if (Gallery.seen()) {
      Gallery.draw(c);
      return;
    }
    Library.window = true;
    float b = behind();
    if (Wall.ours) Glass.wall(c, b, null);
    else {
      if (b < .995f) Glass.patch(c);
      Glass.veil(c, b);
    }
    if (lift != 0) {
      float k = 1 - .10f * lift;
      c.save();
      c.scale(k, k, W / 2f, H / 2f);
    }
    things(c, cl(fold.x), 1, hide);
    if (lift != 0) c.restore();
    if (Edit.held == null) {
      Edit.over(c);
      Menu.draw(c);
    } else {
      Menu.draw(c);
      Edit.over(c);
    }
    Looks.draw(c); /* what is in the hand is above everything */
  }

  /**
   * For Soft: what is on the home screen, without the search field. only = just the page, without what is open on it
   * and without this folder.
   */
  static synchronized void page(Canvas c, Item without, boolean only, Item hide) {
    omit = without;
    bare = only;
    soft = true;
    Library.window = false;
    try {
      things(c, only ? 0 : cl(fold.x), 1, hide);
    } finally {
      omit = null;
      bare = soft = false;
    }
  }

  private static Item omit;
  private static boolean bare, soft;

  static boolean skips(Item i) { return i == omit || i == open && !bare; }

  private static void things(Canvas c, float f, float a, Item hide) {
    float lib = Library.near(), l = bare ? 0 : cl(Library.list.x), look = bare ? 0 : cl(Find.show.x),
          b = Math.max(Math.max(f, l), look);
    Glass.soften = lib;
    float part = pageX / W - (float) Math.floor(pageX / W);
    Glass.swing = part < .002f || part > .998f ? 0 : .62f * (float) Math.sin(2 * Math.PI * part);
    Soft s = b > 0 ? Soft.beneath() : null;
    float sharp = s != null ? a * Soft.sharp(b) : a * (1 - cl(b * 1.15f)), us = 1 - .06f * Math.max(f, l) - .03f * look;
    c.save();
    c.scale(us, us, W / 2f, H / 2f);
    if (s != null)
      s.draw(c, b,
          l > 0 || open != null && open.lib ? a * (1 - Soft.smooth((b - .4f) / .5f))
                                            : a * (1 - Soft.smooth((look - .55f) / .4f)),
          null); // stays behind a folder; behind a list or a full-screen group it goes away in the end
    if (sharp > .004f) {
      for (int p = 0; p < pages.size(); p++) {
        float dx = p * W - pageX;
        if (dx <= -W || dx >= W) continue;
        for (Item i : pages.get(p))
          if (!skips(i)) item(c, i, p, sharp, hide);
      }
      Library.groups(c, sharp, hide);
      if (lib < 1) {
        float side = -lib * W; /* moved, not only drawn elsewhere: on its way the glass has to bend the wallpaper it is
                                  passing over */
        if (look <= 0) pager(c, sharp, side);
        Glass.dock(c, sharp, side, Library.window ? cl(feel.x) : 0, feelX, feelY, embers(), pageX);
        for (Item i : dock)
          item(c, i, 0, sharp, hide);
      }
    }
    c.restore();
    if (s != null && look > 0) s.mist(c, a * Soft.smooth((look - .4f) / .5f) * Find.haze());
    if (l > 0) Library.lines(c, a, hide);
    if (!soft) Library.field(c, a * (1 - cl(f * 2.5f)));
    if (look > 0) Find.draw(c, a, hide, soft, s);
    if (open != null && !bare) folder(c, f, a, hide);
  }

  /** A pressed icon goes a little darker. */
  static ColorFilter shade(float press) { return press > .02f ? SHADES[Math.min(16, Math.round(press * 16))] : null; }

  private static final ColorFilter[] SHADES = new ColorFilter[17];
  static {
    for (int i = 0; i < 17; i++) {
      int v = Math.round(255 * (1 - .28f * i / 16));
      SHADES[i] = new LightingColorFilter(Color.rgb(v, v, v), 0);
    }
  }
  private static final Paint gp = new Paint(Paint.FILTER_BITMAP_FLAG);

  private static void glass(Canvas c, Bitmap b, RectF o, float al) {
    if (al <= .004f) return;
    gp.setAlpha(Math.round(255 * al));
    c.drawBitmap(b, null, o, gp);
  }

  private static void bmp(Canvas c, Bitmap b, RectF o, float al, float press) {
    if (al <= .004f || b == null) return;
    ip.setAlpha(Math.round(255 * al));
    Style.icon(c, b, o, ip, press);
  }

  private static void label(Canvas c, Bitmap t, float cx, float y, float al) {
    if (t == null || al <= .004f) return;
    tp.setAlpha(Math.round(255 * al));
    Size.draw(c, t, cx - Size.in(t.getWidth()) / 2, y, tp);
  }

  static void item(Canvas c, Item i, int page, float a, Item hide) {
    if (Edit.out(i)) return;
    place(i, page, r);
    if (i.mx != null) r.offset(i.mx.x, i.my.x);
    if (r.right < -45 || r.left > W + 45 || r.bottom < -60 || r.top > H) return;
    boolean shaky = Edit.amount.x > .003f && !i.lib;
    if (shaky) {
      c.save();
      Edit.shake(c, i, r);
    }
    boolean still = pageX == page * W && i.mx == null && !shaky;
    body(c, i, r, a, i.dock ? 0 : a, hide, still);
    if (shaky) {
      Edit.minus(c, r, a);
      c.restore();
    }
  }

  /**
   * One icon, folder or widget at this place. words = how solid its name is; still = it sits in its own place, so its
   * finished pane of glass fits.
   */
  static void body(Canvas c, Item i, RectF r, float a, float words, Item hide, boolean still) {
    float pr = cl(i.press.x), k = 1 - .025f * i.press.x;
    if (i == Menu.of()) words *= 1 - cl(Menu.open.x * 3); /* the sheet would cut its name in half */
    if (k != 1) r.inset(r.width() * (1 - k) / 2, r.height() * (1 - k) / 2);
    if (i == Edit.into) Edit.ring(c, r, a);
    if (i.type == APP) {
      if (i != hide) {
        bmp(c, i.icon, r, a, pr);
        if (!i.lib) badge(c, r, i.unread, a, i.pop);
      }
      label(c, i.text, r.centerX(), r.bottom + 5, words);
      return;
    }
    if (k == 1 && i.glass != null && Glass.level()
        && (still || r.width() == wide(i) && Edit.amount.x > .003f && i.mx == null && pageX % W == 0))
      glass(c, i.glass, r, a);
    else Glass.panel(c, r, 92 * r.height() / big(i), kind(i), a);
    if (i.type == FOLDER) {
      int more = 0, n = i.kids.size();
      for (int j = 0; j < n; j++) {
        Item kid = i.kids.get(j);
        boolean small = j > 3 || j == 3 && n > 4;
        if (small) more += kid.unread;
        if (j > 6 || kid == hide || Edit.out(kid)) continue;
        inTile(r, j, n, q);
        bmp(c, kid.icon, q, a, 0);
        if (!small && !i.lib) badge(c, q, kid.unread, a, kid.pop);
      }
      if (more > 0 && !i.lib) {
        q.set(r.left + 228 * r.width() / TILE, r.top + 228 * r.height() / TILE, r.right - 38 * r.width() / TILE,
            r.bottom - 38 * r.height() / TILE);
        badge(c, q, more, a, null);
      }
      label(c, i.text, r.centerX(), r.bottom + 5, words);
    } else widget(c, i, r, a);
  }

  // ---- red badges --------------------------------------------------------------------------------------------
  private static final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);

  /** Sits on the upper right corner and grows to the left when the number gets longer. */
  static void badge(Canvas c, RectF r, int n, float a, Spring pop) {
    if (n <= 0 || a <= .004f) return;
    String t = n > 9999 ? "9999" : "" + n;
    bp.setTypeface(med);
    bp.setTextSize(43);
    bp.setTextAlign(Paint.Align.CENTER);
    float w = Math.max(68, bp.measureText(t) + 36), s = pop == null ? 1 : Math.max(0, pop.x),
          x = r.right - 8 + 34 - w / 2, y = r.top + 8;
    boolean z = s != 1;
    if (z) {
      c.save();
      c.scale(s, s, x, y);
    }
    bp.setColor(0xFFFF3B30);
    bp.setAlpha(Math.round(255 * a));
    c.drawRoundRect(x - w / 2, y - 34, x + w / 2, y + 34, 34, 34, bp);
    bp.setColor(0xFFFFFFFF);
    bp.setAlpha(Math.round(255 * a));
    c.drawText(t, x, y + 15.5f, bp);
    if (z) c.restore();
  }

  /** Which app has how many; see Notices. True when something on the home screen changed. Needs the lock. */
  static boolean unread() {
    boolean any = false;
    for (Item i : dock)
      any |= unread(i);
    for (List<Item> l : pages)
      for (Item i : l) {
        any |= unread(i);
        for (Item k : i.kids)
          any |= unread(k);
      }
    if (any) stamp++;
    return any;
  }

  private static boolean unread(Item i) {
    int n = i.cn == null || i.type != APP ? 0 : Notices.count(i.cn.getPackageName());
    if (n == i.unread) return false;
    if (i.unread == 0) {
      i.pop = new Spring(.30f, .55f);
      i.pop.set(.4f);
      i.pop.to = 1;
      popping.add(i);
    }
    i.unread = n;
    return true;
  }

  /** Nobody is looking: the badges are simply there. */
  static void calm() {
    for (Item i : popping)
      i.pop = null;
    popping.clear();
  }

  private static final List<Item> popping = new ArrayList<>();

  static boolean pops(float dt) {
    popping.removeIf(i -> {
      if (i.pop == null) return true;
      i.pop.step(dt);
      if (!i.pop.rest(.01f)) return false;
      i.pop = null;
      return true;
    });
    return !popping.isEmpty();
  }

  private static final RectF fT = new RectF(), fO = new RectF(), fB = new RectF(), fU = new RectF(), fV = new RectF();

  private static void folder(Canvas c, float f, float a, Item hide) {
    int pg = Math.round(pageX / W);
    RectF t = fT, o = fO, b = fB, u = fU, v = fV;
    place(open, pg, t);
    float g = fold.x;
    if (open.lib) {
      group(c, f, g, a, hide);
      return;
    }
    sheet(open, o);
    b.set(mix(t.left, o.left, g), mix(t.top, o.top, g), mix(t.right, o.right, g), mix(t.bottom, o.bottom, g));
    Soft s = Soft.beneath();
    Glass.over(c, b, mix(92, 118, f), Glass.TINTED * f, a, s, Soft.smooth((f - .06f) / .5f), 0);
    boolean cut = overflow(open) > 0;
    if (cut) {
      c.save();
      c.clipRect(b.left, b.top + 18 * f, b.right, b.bottom - 18 * f);
    }
    for (int n = open.kids.size() - 1; n >= 0; n--) {
      Item i = open.kids.get(n);
      if (Edit.out(i)) continue;
      inTile(t, n, open.kids.size(), u);
      inSheet(open, n, v);
      if (i.mx != null) v.offset(i.mx.x, i.my.x);
      if (n >= 7 && (v.bottom < o.top - 80 || v.top > o.bottom + 40)) continue;
      float k = 1 - .025f * i.press.x, up = n == 2 && open.kids.size() == 3 ? g * g * g : g;
      u.set(mix(u.left, v.left, g), mix(u.top, v.top, up), mix(u.right, v.right, g), mix(u.bottom, v.bottom, up));
      float cx = u.centerX(), cy = u.centerY(), h = u.width() / 2 * k;
      u.set(cx - h, cy - h, cx + h, cy + h);
      boolean shaky = Edit.amount.x > .003f;
      if (shaky) {
        c.save();
        Edit.shake(c, i, u);
      }
      if (i != hide) {
        bmp(c, i.icon, u, n < 7 ? a : a * f, cl(i.press.x));
        badge(c, u, i.unread, a * f, i.pop);
      }
      label(c, i.text, cx, cy + IC / 2f + 5, a * cl(f * 2.5f - 1.5f));
      if (shaky) {
        Edit.minus(c, u, a * f);
        c.restore();
      }
    }
    if (cut) c.restore();
    label(c, open.text, t.centerX(), t.bottom + 5, a * cl(1 - f * 6));
    vp.setTypeface(med);
    vp.setTextSize(82);
    vp.setColor(WARM);
    vp.setTextAlign(Paint.Align.CENTER);
    float ta = a * cl((f - .62f) / .33f), ty = titleY(open) + 30 * (1 - f);
    if (Edit.amount.x > .003f) Edit.titleBox(c, vp.measureText(open.label), ty, ta);
    if (naming) return;
    vp.setAlpha(Math.round(255 * ta));
    c.drawText(open.label, W / 2f, ty, vp);
  }

  /** The name of the open folder is being typed right now. */
  static boolean naming;

  static float titleY(Item f) {
    sheet(f, fB);
    return Math.max(196, fB.top - 116);
  }

  /**
   * A group of the library fills the screen. It opens like a zoom: the tile grows and its few icons fade into all of
   * them, which are already in their places and grow along.
   */
  private static void group(Canvas c, float f, float g, float a, Item hide) {
    RectF t = fT, b = fB, u = fU, v = fV;
    float top = Library.open(open) - 40 - Library.sheet.y, wide = W - 48,
          tall = 80 + (open.kids.size() + 3) / 4 * Library.DOWN;
    b.set(mix(t.left, 24, g), mix(t.top, top, g), mix(t.right, W - 24, g), mix(t.bottom, top + tall, g));
    float few = a * (1 - Soft.smooth(f / .5f)), many = a * Soft.smooth((f - .12f) / .5f), z = b.width() / wide;
    Glass.panel(c, b, mix(92, 118, f), Glass.CLEAR, a * cl(1 - f * 1.6f));
    boolean cut = f < .999f;
    if (cut) {
      c.save();
      c.clipRect(b);
    }
    if (few > .004f)
      for (int n = 0; n < Math.min(7, open.kids.size()); n++)
        if (open.kids.get(n) != hide) {
          inTile(b, n, open.kids.size(), u);
          bmp(c, open.kids.get(n).icon, u, few, 0);
        }
    if (many > .004f)
      for (int n = 0; n < open.kids.size(); n++) {
        Item i = open.kids.get(n);
        inSheet(open, n, v);
        if (v.bottom < -80 || v.top > H + 200) continue;
        float x = b.left + (v.centerX() - 24) * z, y = b.top + (v.centerY() - top) * z,
              h = IC / 2f * z * (1 - .025f * i.press.x);
        u.set(x - h, y - h, x + h, y + h);
        if (i != hide) bmp(c, i.icon, u, many, cl(i.press.x));
        label(c, i.text, x, y + IC / 2f * z + 5, a * cl(f * 3 - 2));
      }
    if (cut) c.restore();
    label(c, open.text, t.centerX(), t.bottom + 5, a * cl(1 - f * 6));
    Library.title(c, a, f);
  }

  /** A finger on the dock, and where. */
  static final Spring feel = new Spring(.26f, .8f);
  static float feelX, feelY;

  /**
   * The colours that the lowest things on each page would throw down on the dock, side by side for all pages, one
   * pixel for 30. Made anew when something on the home screen has changed. An empty page on both sides, for pulling
   * past the end.
   */
  private static BitmapShader embers;
  private static int emberOf, emberN;
  static final int CELL = 30;

  /**
   * height of a row of it, and how many: strongest right at the rim, where glass collects light, then fading softly
   * into it
   */
  static final int FALL = 9, FALLS = 12;

  private static BitmapShader embers() {
    if (embers != null && emberN == pages.size() && (Edit.held != null || Style.moving())) return embers;
    int now = pages.size() + 31 * Style.rev();
    for (int p = 0; p < pages.size(); p++, now = now * 31 + p)
      for (int n = 0; n < pages.get(p).size(); n++) {
        Item i = pages.get(p).get(n);
        now = now * 31 + i.type * 64 + i.col * 8 + i.row;
        now = now * 31 + System.identityHashCode(i.icon);
        for (int k = 0; k < Math.min(4, i.kids.size()); k++)
          now = now * 31 + System.identityHashCode(i.kids.get(k).icon);
      } /* "stamp" also counts while the capsule moves */
    if (embers != null && now == emberOf) return embers;
    emberOf = now;
    emberN = pages.size();
    int w = (emberN + 2) * W / CELL;
    float[][] v = new float[3][w];
    RectF o = new RectF();
    for (int p = 0; p < emberN; p++)
      for (Item i : pages.get(p)) {
        int col = tint(i);
        if (col == 0) continue;
        place(i, p, o);
        float mid = o.centerX() + pageX + W, half = o.width() * .3f, near = (float) Math.exp((o.bottom - DOCK_T) / 420);
        for (int n = Math.max(0, (int) ((mid - 480) / CELL)); n < Math.min(w, (mid + 480) / CELL); n++) {
          float d = Math.max(0, Math.abs((n + .5f) * CELL - mid) - half) / 95, a = near * (float) Math.exp(-d * d);
          v[0][n] += Color.red(col) * a;
          v[1][n] += Color.green(col) * a;
          v[2][n] += Color.blue(col) * a;
        }
      }
    int[] px = new int[w * FALLS];
    for (int n = 0; n < w; n++) {
      float most = Math.max(1, Math.max(v[0][n], Math.max(v[1][n], v[2][n])) / 235);
      for (int h = 0; h < FALLS; h++) {
        float a = h == FALLS - 1
            ? 0
            : (float) (.34 * Math.exp(-h * FALL / 50.0) * (1 - h / (FALLS - 1.0)) + (h == 0 ? .28 : 0)) / most;
        px[h * w + n] = Color.rgb(Math.round(v[0][n] * a), Math.round(v[1][n] * a), Math.round(v[2][n] * a));
      }
    }
    BitmapShader x = new BitmapShader(
        Bitmap.createBitmap(px, w, FALLS, Bitmap.Config.ARGB_8888), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    x.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
    return embers = x;
  }

  /**
   * The colour of an icon as one sees it from far away: its strong colours count, grey hardly does. A folder has that
   * of its first icons, a widget none.
   */
  private static int tint(Item i) {
    if (i.type == FOLDER) {
      int r = 0, g = 0, b = 0, n = 0;
      for (Item k : i.kids) {
        if (n == 4) break;
        int c = tint(k);
        r += Color.red(c);
        g += Color.green(c);
        b += Color.blue(c);
        n++;
      }
      return n == 0 ? 0 : Color.rgb(r / n, g / n, b / n);
    }
    if (i.type != APP || i.icon == null || i.icon.getConfig() == Bitmap.Config.HARDWARE) return 0;
    if (Style.bare(i.icon)) return Style.ember();
    if (i.tintOf == i.icon) return i.tint;
    Bitmap s = Bitmap.createScaledBitmap(i.icon, 12, 12, true);
    int[] p = new int[144];
    s.getPixels(p, 0, 12, 0, 0, 12, 12);
    float r = 0, g = 0, b = 0, all = 0;
    for (int c : p) {
      int R = Color.red(c), G = Color.green(c), B = Color.blue(c), hi = Math.max(R, Math.max(G, B));
      float w = Color.alpha(c) / 255f * (.06f + (hi - Math.min(R, Math.min(G, B))) / 255f);
      r += R * w;
      g += G * w;
      b += B * w;
      all += w;
    }
    i.tintOf = i.icon;
    return i.tint = all < 1 ? 0 : Color.rgb(Math.round(r / all), Math.round(g / all), Math.round(b / all));
  }

  /**
   * The little capsule above the dock. At rest it says Search and opens it; while pages move it shows which one you
   * are on.
   */
  static final Spring pill = new Spring(.30f, 1);
  static { pill.set(1); }
  static final float PILL_T = 1946 + Size.LOWER, PILL_H = 62;
  private static Bitmap word, searchG;

  private static void dotsR(RectF o, float k) {
    float w = mix(44 + pages.size() * 34, 204, k);
    o.set(W / 2f - w / 2, PILL_T, W / 2f + w / 2, PILL_T + PILL_H);
  }

  static boolean onPill(float x, float y) {
    return Math.abs(x - W / 2f) < 150 && y > PILL_T - 24 && y < PILL_T + PILL_H + 22;
  }

  private static void pager(Canvas c, float a, float side) {
    int n = pages.size();
    float k = cl(pill.x), y = PILL_T + PILL_H / 2, d = a * cl(1 - k * 2);
    dotsR(q, k);
    q.offset(side, 0);
    if (Glass.level() && side == 0 && (k == 1 || k == 0 && dotsOf == n)) glass(c, k == 0 ? dotsG : searchG, q, a);
    else Glass.panel(c, q, 31, Glass.CLEAR, a);
    if (d > 0)
      for (int i = 0; i < n; i++) {
        float on = cl(1 - Math.abs(pageX / W - i));
        vp.setColor(WARM);
        vp.setAlpha(Math.round(255 * d * (.34f + .66f * on)));
        c.drawCircle(side + W / 2f - (n - 1) * 17 + i * 34, y, 8, vp);
      }
    label(c, word, side + W / 2f, PILL_T + (PILL_H - 50) / 2, a * cl(k * 2 - 1));
  }

  private static Bitmap word() {
    Bitmap b = Size.picture(180, 50);
    Canvas k = Size.canvas(b);
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    p.setTypeface(med);
    p.setTextSize(33);
    p.setColor(0xE6FFF7EC);
    float w = p.measureText("Search"), x = (180 - w - 32) / 2;
    k.drawText("Search", x + 32, 36, p);
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(3.6f);
    p.setStrokeCap(Paint.Cap.ROUND);
    k.drawCircle(x + 9.5f, 22.5f, 8.5f, p);
    k.drawLine(x + 16, 29, x + 22, 35, p);
    b.prepareToDraw();
    return b;
  }

  // ---- widgets -----------------------------------------------------------------------------------------------
  private static Bitmap face;
  static int battery = -1;
  static boolean charging;
  private static final Calendar cal = Calendar.getInstance();
  private static long minute;
  private static String day = "", num = "", month = "", year = "";

  /** Date and time texts are only worked out when the minute changes. */
  private static void now() {
    long t = System.currentTimeMillis();
    if (t / 60000 == minute) return;
    minute = t / 60000;
    cal.setTimeZone(TimeZone.getDefault());
    cal.setTimeInMillis(t);
    Date d = cal.getTime();
    day = new SimpleDateFormat("EEEE", Locale.UK).format(d);
    month = new SimpleDateFormat("MMMM", Locale.UK).format(d);
    num = "" + cal.get(Calendar.DAY_OF_MONTH);
    year = "" + cal.get(Calendar.YEAR);
  }

  static synchronized void clockChanged() {
    minute = 0;
    stamp++;
    TimeZone.setDefault(null);
    Live.reset();
  }

  private static Bitmap face() {
    Bitmap b = Size.picture(TILE, TILE);
    Canvas k = Size.canvas(b);
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    float m = TILE / 2f;
    for (int i = 0; i < 60; i++) {
      k.save();
      k.rotate(i * 6, m, m);
      p.setColor(i % 5 == 0 ? 0xFFFFF7EC : 0x80FFF7EC);
      p.setStrokeWidth(i % 5 == 0 ? 5 : 3);
      p.setStrokeCap(Paint.Cap.ROUND);
      k.drawLine(m, 32, m, 45, p);
      k.restore();
    }
    p.setColor(WARM);
    p.setTypeface(semi);
    p.setTextSize(43);
    p.setTextAlign(Paint.Align.CENTER);
    for (int i = 1; i <= 12; i++) {
      double a = Math.toRadians(i * 30 - 90);
      k.drawText("" + i, m + (float) Math.cos(a) * 129, m + (float) Math.sin(a) * 129 + 15, p);
    }
    return b;
  }

  /** True when the widget has something new to show. */
  static synchronized boolean battery(Intent i) {
    int was = battery;
    boolean ch = charging;
    battery = 100 * i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
        / Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
    charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    if (was == battery && ch == charging) return false;
    stamp++;
    return true;
  }

  private static void widget(Canvas c, Item i, RectF t, float a) {
    int al = Math.round(255 * a);
    now();
    c.save();
    c.translate(t.left, t.top);
    float k = t.height() / TILE, m = TILE / 2f;
    c.scale(k, k);
    if (i.type == CLOCK) {
      tp.setAlpha(al);
      Size.draw(c, face, 0, 0, tp);
      float mi = cal.get(Calendar.MINUTE), h = cal.get(Calendar.HOUR) + mi / 60;
      vp.setStrokeCap(Paint.Cap.ROUND);
      vp.setColor(WARM);
      vp.setAlpha(al);
      Live.hand(c, vp, m, m, h * 30, 24, 80, 5.5f, 14);
      vp.setColor(0xFF10131B);
      vp.setAlpha(al / 2);
      Live.hand(c, vp, m, m, mi * 6, 24, 137, 5.5f, 16); /* a dark edge where it crosses numbers and the other hand */
      vp.setColor(WARM);
      vp.setAlpha(al);
      Live.hand(c, vp, m, m, mi * 6, 24, 137, 5.5f, 11);
      vp.setColor(Style.accent(CORAL));
      vp.setAlpha(al);
      c.drawCircle(m, m, 11, vp);
      vp.setColor(0xFF161A24);
      vp.setAlpha(al);
      c.drawCircle(m, m, 4.2f, vp);
    } else if (i.type == DATE) {
      vp.setTextAlign(Paint.Align.LEFT);
      say(c, semi, 40, Style.accent(CORAL), al, day, 42, 82);
      say(c, semi, 150, WARM, al, num, 36, 226);
      say(c, semi, 38, WARM, al, month, 42, 332);
      say(c, med, 36, 0xFFC9C3BC, al, year, 42, 378);
    } else if (i.type == MONTH) {
      if (month_ == null || monthOf != cal.get(Calendar.DAY_OF_YEAR)) {
        month_ = month(false);
        red = month(true);
        monthOf = cal.get(Calendar.DAY_OF_YEAR);
      }
      int k2 = Style.accent(CORAL);
      if (k2 != redOf) {
        redOf = k2;
        redC = new LightingColorFilter(k2, 0);
      }
      tp.setAlpha(al);
      tp.setColorFilter(redC);
      Size.draw(c, red, 0, 0, tp);
      tp.setColorFilter(null);
      Size.draw(c, month_, 0, 0, tp);
    } else if (i.type == RINGS) {
      int u = Style.accent(BLUE), v = Style.accent(AMBER);
      ring(c, 136, 80, disk, u, al);
      ring(c, 136, 49, ram, v, al);
      vp.setTextAlign(Paint.Align.LEFT);
      line(c, 316, u, al, diskT, "free");
      line(c, 378, v, al, ramT, "memory");
    } else {
      vp.setStyle(Paint.Style.STROKE);
      vp.setStrokeCap(Paint.Cap.ROUND);
      vp.setStrokeWidth(21);
      vp.setColor(0x33FFFFFF);
      vp.setAlpha(al / 5);
      c.drawCircle(134, 136, 78, vp);
      vp.setColor(battery < 20 && !charging ? CORAL /* a warning keeps its colour */ : Style.accent(0xFF6FDC9A));
      vp.setAlpha(al);
      c.drawArc(56, 58, 212, 214, -90, 3.6f * Math.max(1, battery), false, vp);
      vp.setStyle(Paint.Style.FILL);
      vp.setTextAlign(Paint.Align.LEFT);
      say(c, semi, 88, WARM, al, battery + "%", 42, 328);
      say(c, med, 36, 0xFFC9C3BC, al, charging ? battery >= 100 ? "Charged" : "Charging" : "Battery", 42, 378);
      sign(c, 134, 136, al);
    }
    c.restore();
  }

  /** What the ring is about: this phone, or a flash while it charges. */
  private static final Path flash = new Path();
  static {
    flash.moveTo(8, -34);
    flash.lineTo(-20, 6);
    flash.lineTo(-3, 6);
    flash.lineTo(-8, 34);
    flash.lineTo(20, -8);
    flash.lineTo(3, -8);
    flash.close();
  }

  private static void sign(Canvas c, float x, float y, int al) {
    vp.setColor(charging ? Style.accent(0xFF6FDC9A) : WARM);
    vp.setAlpha(al);
    if (charging) {
      c.save();
      c.translate(x, y);
      c.drawPath(flash, vp);
      vp.setStyle(Paint.Style.STROKE);
      vp.setStrokeWidth(5);
      vp.setStrokeJoin(Paint.Join.ROUND);
      c.drawPath(flash, vp);
      vp.setStyle(Paint.Style.FILL);
      c.restore();
      return;
    }
    vp.setStyle(Paint.Style.STROKE);
    vp.setStrokeWidth(5);
    c.drawRoundRect(x - 18, y - 33, x + 18, y + 33, 9, 9, vp);
    vp.setStyle(Paint.Style.FILL);
    c.drawRoundRect(x - 6, y - 26, x + 6, y - 22, 2, 2, vp);
  }

  private static final int BLUE = 0xFF8DBBE8, AMBER = 0xFFF6BD52, DIM = 0xFFC9C3BC;
  private static volatile float disk, ram;
  private static volatile String diskT = "", ramT = "";

  private static void ring(Canvas c, float at, float rad, float part, int col, int al) {
    vp.setStyle(Paint.Style.STROKE);
    vp.setStrokeCap(Paint.Cap.ROUND);
    vp.setStrokeWidth(21);
    vp.setColor(0xFFFFFFFF);
    vp.setAlpha(al / 5);
    c.drawCircle(at, at, rad, vp);
    vp.setColor(col);
    vp.setAlpha(al);
    c.drawArc(at - rad, at - rad, at + rad, at + rad, -90, 360 * part, false, vp);
    vp.setStyle(Paint.Style.FILL);
  }

  private static void line(Canvas c, float y, int col, int al, String v, String n) {
    vp.setColor(col);
    vp.setAlpha(al);
    c.drawCircle(55, y - 14, 10, vp);
    say(c, semi, 43, WARM, al, v, 78, y);
    float x = 78 + vp.measureText(v + " ");
    say(c, med, 37, DIM, al, n, x, y);
  }

  /** How full the storage and the memory are. True when the widget has something new to show. */
  static boolean system(Context c) {
    StatFs s = new StatFs(Environment.getDataDirectory().getPath());
    double tot = s.getTotalBytes(), free = s.getAvailableBytes();
    ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
    c.getSystemService(ActivityManager.class).getMemoryInfo(m);
    String a = Math.round(free / 1e9) + " GB", b = Math.round(100 * (1 - (double) m.availMem / m.totalMem)) + "%";
    synchronized (Scene.class) {
      if (a.equals(diskT) && b.equals(ramT)) return false;
      disk = (float) (1 - free / tot);
      ram = 1 - (float) m.availMem / m.totalMem;
      diskT = a;
      ramT = b;
      stamp++;
      return true;
    }
  }

  /**
   * The wide calendar. It only changes once a day, so it is painted once: what is coloured on it by itself, in white,
   * so that it can take any colour (Style).
   */
  private static Bitmap month_, red;
  private static int monthOf, redOf;
  private static ColorFilter redC;

  private static Bitmap month(boolean accent) {
    Bitmap o = Size.picture(WIDE, TILE);
    Canvas k = Size.canvas(o);
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    Calendar d = (Calendar) cal.clone();
    int today = d.get(Calendar.DAY_OF_MONTH), days = d.getActualMaximum(Calendar.DAY_OF_MONTH),
        first = d.getFirstDayOfWeek(), week = d.get(Calendar.WEEK_OF_YEAR);
    d.set(Calendar.DAY_OF_MONTH, 1);
    int off = (d.get(Calendar.DAY_OF_WEEK) - first + 7) % 7;
    float gx = 445, cw = 64, top = 119, ch = 46;
    if (accent) {
      put(k, p, semi, 46, 0xFFFFFFFF, day, 50, 86);
      put(k, p, semi, 38, 0xFFFFFFFF, month, gx + 18, 68);
      int q = off + today - 1;
      k.drawCircle(gx + cw * (q % 7 + .5f), top + ch * (q / 7 + .5f), 25, p);
      o.prepareToDraw();
      return o;
    }
    put(k, p, semi, 158, WARM, num, 43, 236);
    put(k, p, med, 38, DIM, "Week " + week, 50, 380);
    p.setTextAlign(Paint.Align.CENTER);
    String[] n = new DateFormatSymbols(Locale.getDefault()).getShortWeekdays();
    for (int i = 0; i < 7; i++)
      put(k, p, semi, 26, DIM, n[(first - 1 + i) % 7 + 1].substring(0, 1).toUpperCase(Locale.getDefault()),
          gx + cw * (i + .5f), 110);
    for (int i = 1; i <= days; i++) {
      int q = off + i - 1, w = (q % 7 + first - 1) % 7;
      float x = gx + cw * (q % 7 + .5f), y = top + ch * (q / 7 + .5f);
      put(k, p, semi, 31, i != today && (w == 0 || w == 6) ? 0x8CFFFFFF : WARM, "" + i, x, y + 11);
    }
    o.prepareToDraw();
    return o;
  }

  private static void put(Canvas k, Paint p, Typeface f, float s, int col, String t, float x, float y) {
    p.setTypeface(f);
    p.setTextSize(s);
    p.setColor(col);
    k.drawText(t, x, y, p);
  }

  private static void say(Canvas c, Typeface f, float s, int col, int al, String t, float x, float y) {
    vp.setTypeface(f);
    vp.setTextSize(s);
    vp.setColor(col);
    vp.setAlpha(al);
    c.drawText(t, x, y, vp);
  }

  private Scene() {}
}

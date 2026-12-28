package io.github.mehdii000.hilarios;

import android.app.SearchManager;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.net.Uri;
import android.util.Log;
import java.io.*;
import java.text.DecimalFormatSymbols;
import java.util.*;
import java.util.regex.Pattern;

/**
 * What the search (Find) can find: one method per kind, all listed in ALL. Something new needs a method there and
 * nothing else; how it looks is up to its kind of Hit. Everything is asked from memory at every letter, on the main
 * thread with Scene's lock held, so none of it may read a file or call into the system. What is typed is never stored,
 * written to the log or sent anywhere.
 */
final class Source {
  /** One result. */
  static final class Hit {
    static final int APP = 0, SET = 1, PERSON = 2, SUM = 3, OUT = 4;
    final int kind;
    final String key, name;
    /** how well the name fits, and that with habit */
    float fit, score;
    /** the app, or whatever flies when it opens */
    Scene.Item item;
    int sign = Signs.GEAR;

    /** the colour of its tile */
    int tile = 0xFF8E8E93;
    Module m;
    People.Person who;
    Sums.Answer sum;

    /**
     * a switch: on as far as we know; known = Android has said so; until = the finger has just pressed it, and Android
     * has that long to agree
     */
    boolean on, known;
    long until;
    /** counts the presses: an answer to an older one is no answer */
    int turn;
    final Spring at = new Spring(.30f, .86f), press = new Spring(.24f, 1);

    Hit(int kind, String key, String name) {
      this.kind = kind;
      this.key = key;
      this.name = name;
    }
  }

  /** What was typed, ready to be compared: without accents, and with nothing but letters and digits. */
  static final class Ask {
    final String typed, plain, flat;
    final String[] words;

    Ask(String s) {
      typed = s;
      plain = Library.plain(s.trim()).replaceAll("\\s+", " ");
      flat = flat(plain);
      words = plain.split(" ");
    }
  }

  interface Look {
    void find(Ask q, List<Hit> to);
  }
  static final Look[] ALL = {Source::sums, Source::apps, Source::settings, People::find};

  // ---- how well a name fits ----------------------------------------------------------------------------------------
  static String flat(String s) { return s.replaceAll("[^\\p{L}\\p{N}]+", ""); }

  /** A name, taken apart once so that every letter only has to compare. */
  static final class Name {
    final String plain, flat, starts;
    final String[] words;

    /** also = more words it goes by */
    Name(String plain, String also) {
      this.plain = plain;
      flat = flat(plain);
      words = also.replaceAll("[^\\p{L}\\p{N}]+", " ").trim().split(" ");
      StringBuilder s = new StringBuilder();
      for (String w : words)
        if (!w.isEmpty()) s.append(w.charAt(0));
      starts = s.toString();
    }
  }

  /** 0 = not at all, 1 = exactly. close = only what really begins like that, for long lists. */
  static float fit(Ask q, Name n, boolean close) {
    if (q.flat.isEmpty() || n.flat.isEmpty()) return 0;
    if (n.flat.equals(q.flat)) return 1;
    if (n.plain.startsWith(q.plain) || n.flat.startsWith(q.flat))
      return .90f + .08f * q.flat.length() / n.flat.length();
    int l = q.flat.length();
    if (q.words.length == 1) {
      for (String w : n.words)
        if (w.startsWith(q.flat)) return .75f;
    } else {
      long used = 0;
      boolean all = true;
      for (int i = 0; i < q.words.length && all; i++) {
        String t = flat(q.words[i]);
        all = t.isEmpty();
        for (int k = 0; k < n.words.length && k < 64 && !all; k++)
          if ((used >> k & 1) == 0 && n.words[k].startsWith(t)) {
            used |= 1L << k;
            all = true;
          }
      }
      if (all && used != 0) return .72f;
    }
    if (l >= 2 && n.starts.length() > 1 && n.starts.startsWith(q.flat)) return .62f;
    if (close) return 0;
    if (l >= 2 && n.flat.contains(q.flat)) return .42f;
    if (l >= 4)
      for (String w : n.words)
        if (near(q.flat, w)) return .30f;
    return l >= 4 && near(q.flat, n.flat) ? .30f : 0;
  }

  /**
   * The beginning of this word, but for one slip of the finger: a letter wrong, missing, too many, or two the wrong
   * way round.
   */
  private static boolean near(String q, String w) {
    int n = 0;
    while (n < q.length() && n < w.length() && q.charAt(n) == w.charAt(n))
      n++;
    if (n == 0) return false; /* the first letter is hardly ever wrong */
    String a = q.substring(n), b = w.substring(n);
    if (a.isEmpty()) return true;
    if (b.isEmpty()) return a.length() == 1;
    return b.startsWith(a.substring(1)) || b.substring(1).startsWith(a) || b.substring(1).startsWith(a.substring(1))
        || a.length() > 1 && b.length() > 1 && a.charAt(0) == b.charAt(1) && a.charAt(1) == b.charAt(0)
        && b.substring(2).startsWith(a.substring(2));
  }

  /** What is used often comes first, above all while little has been typed. */
  private static float habit(double use, int letters) {
    return (float) (.35 * use / (use + 3)) * (letters <= 1 ? 1 : letters == 2 ? .9f : letters == 3 ? .7f : .4f);
  }

  // ---- sums, apps
  // ----------------------------------------------------------------------------------------------------
  private static char dot = '.', comma = ',';
  private static Sums.Answer said;
  private static Hit sum;

  private static void sums(Ask q, List<Hit> to) {
    Sums.Answer a = Sums.of(q.typed, dot, comma);
    if (a == null) {
      said = null;
      sum = null;
      return;
    }
    if (sum == null || !sum.name.equals(a.say)) {
      sum = new Hit(Hit.SUM, "sum", a.say);
      sum.sign = Signs.CALC;
      sum.tile = TILES.get("orange");
    }
    sum.sum = a;
    sum.score = 3;
    sum.fit = 1;
    to.add(sum);
  }

  private static final Map<Scene.Item, Hit> apps = new IdentityHashMap<>();

  /** The library is a new one: the old entries would keep their icons for ever. Needs Scene's lock. */
  static void gone() { apps.clear(); }

  private static void apps(Ask q, List<Hit> to) {
    for (Scene.Item i : Library.all) {
      if (i.name == null) i.name = new Name(i.plain, i.words);
      float f = fit(q, i.name, false);
      if (f <= 0) continue;
      Hit h = apps.computeIfAbsent(i, x -> new Hit(Hit.APP, x.cn.getPackageName(), x.label));
      h.item = i;
      h.fit = f;
      h.score = f + habit(Library.score(h.key), q.flat.length());
      to.add(h);
    }
  }

  // ---- settings
  // --------------------------------------------------------------------------------------------------------
  private static final class Page {
    final Hit hit;
    final Name name;
    final String more;
    final Intent go;

    Page(Hit hit, String more, Intent go) {
      this.hit = hit;
      this.go = go;
      name = new Name(Library.plain(hit.name), Library.plain(hit.name));
      this.more = " " + Library.plain(more) + " ";
    }
  }

  private static volatile List<Page> pages = List.of();
  private static volatile Bitmap gear;
  private static volatile ComponentName settings;

  private static void settings(Ask q, List<Hit> to) {
    if (q.flat.length() < 2) return;
    Gestures g = Gestures.self;
    boolean may = g != null && g.on;
    for (Page p : pages) {
      Hit h = p.hit;
      if (h.m != null && (!may || h.m.has != null && !g.control.exists[h.m.n])) {
        if (p.go == null) continue;
      }
      float f = fit(q, p.name, false),
            o = f >= .6f                                           ? 0
          : q.flat.length() >= 3 && p.more.contains(" " + q.plain) ? .66f
                                                                   : 0;
      f = Math.max(f * .97f, o);
      if (f <= 0) continue;
      h.fit = f;
      h.score = f + habit(Library.score("set:" + h.key), q.flat.length());
      to.add(h);
    }
  }

  /** Can its switch be used here and now? */
  static boolean live(Hit h) {
    Gestures g = Gestures.self;
    return h.kind == Hit.SET && h.m != null && g != null && g.on && (h.m.has == null || g.control.exists[h.m.n]);
  }

  // ---- out of here: only when somebody presses it, and only then does another app get to see the words
  // -------------------
  private static volatile List<Hit> outs = List.of();
  private static final Pattern SITE = Pattern.compile(
      "(?i)(https?://)?([\\w-]+\\.)+(com|org|net|io|dev|app|ma|fr|de|co|uk|eu|me|tv|info|ai|gov|edu|wiki|gg)(/\\S*)?");

  static boolean site(String s) { return SITE.matcher(s.trim()).matches(); }

  /** Browser, store and maps, as far as they are there. The words are put in when it is pressed. */
  static List<Hit> outs() { return outs; }

  static Intent out(Hit h, String s) {
    s = s.trim();
    String pkg = h.item.cn.getPackageName();
    switch (h.key) {
      case "web":
        return site(s) ? new Intent(Intent.ACTION_VIEW, Uri.parse(s.matches("(?i)https?://.*") ? s : "https://" + s))
                             .setPackage(pkg)
                       : new Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, s).setPackage(pkg);
      case "store":
        return new Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(s))).setPackage(pkg);
      default:
        return new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(s))).setPackage(pkg);
    }
  }

  /** Nothing of what was typed stays behind. */
  static void forget() {
    said = null;
    sum = null;
  }

  /** It has a page of its own to open, not only a switch. */
  static boolean paged(Hit h) {
    for (Page p : pages)
      if (p.hit == h) return p.go != null;
    return false;
  }

  /** What flies when a page of the settings opens. */
  static Scene.Item page(Hit h) {
    for (Page p : pages)
      if (p.hit == h && p.go != null && settings != null && gear != null) {
        Scene.Item i = new Scene.Item();
        i.lib = true;
        i.cn = settings;
        i.label = h.name;
        i.icon = gear;
        i.go = new Intent(p.go).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
        return i;
      }
    return null;
  }

  /** The icons are other ones now. Needs Scene's lock. */
  static void dressed(Map<Bitmap, Bitmap> m) {
    for (Hit h : outs)
      Style.right(h.item, m);
    Bitmap b = settings == null ? null : Scene.kept(settings);
    if (b != null) {
      if (gear != null && gear != b) m.put(b, gear);
      gear = b;
    }
  }

  /** The colours of iOS for dark surfaces. */
  private static final Map<String, Integer> TILES =
      Map.of("blue", 0xFF0A84FF, "green", 0xFF30D158, "indigo", 0xFF5E5CE6, "orange", 0xFFFF9F0A, "pink", 0xFFFF375F,
          "red", 0xFFFF453A, "gray", 0xFF8E8E93, "cyan", 0xFF3FB8E8, "yellow", 0xFFFFC60A, "black", 0xFF2C2C2E);

  /** Slow, once the library is there, and again when apps come and go. */
  static void ready(Context c) {
    DecimalFormatSymbols d = DecimalFormatSymbols.getInstance();
    PackageManager pm = c.getPackageManager();
    Intent home = pm.getLaunchIntentForPackage("com.android.settings");
    Map<String, Hit> had = new HashMap<>();
    for (Page p : pages)
      had.put(p.hit.key, p.hit);
    List<Page> l = new ArrayList<>();
    List<Hit> o = new ArrayList<>();
    try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("settings.txt")))) {
      for (String s; (s = r.readLine()) != null;) {
        if (s.isEmpty() || s.startsWith("#")) continue;
        String[] p = s.split("\\|", -1);
        if (p.length != 6) continue;
        for (int i = 0; i < 6; i++)
          p[i] = p[i].trim();
        Module m = p[5].isEmpty() ? null : Module.of(p[5]);
        Intent go = p[4].isEmpty() ? null : new Intent(p[4]);
        if (go != null && pm.resolveActivity(go, 0) == null) go = null;
        if (go == null && m == null) continue;
        String key = p[0].toLowerCase(Locale.ROOT).replaceAll("[^a-z]+", "-");
        Hit h = had.get(key);
        if (h == null) {
          h = new Hit(Hit.SET, key, p[0]);
          h.m = m;
          h.sign = Signs.named(p[2]);
          h.tile = TILES.getOrDefault(p[3], h.tile);
        }
        l.add(new Page(h, p[1], go));
      }
    } catch (IOException e) {
      Log.w("HilariOS", "no list of settings", e);
    }
    out(c, o, "web", "Search Web", new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")));
    out(c, o, "store", "Search Play Store", new Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=a")));
    out(c, o, "maps", "Search Maps", new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=a")));
    Bitmap b = home == null ? null : Scene.art(c, home.getComponent());
    if (b != null) b.prepareToDraw();
    synchronized (Scene.class) {
      dot = d.getDecimalSeparator();
      comma = d.getGroupingSeparator();
      if (home != null) settings = home.getComponent();
      gear = b;
      pages = l;
      outs = o;
      dressed(new IdentityHashMap<>());
    }
    List<Scene.Item> a;
    synchronized (Scene.class) { a = new ArrayList<>(Library.all); }
    for (Scene.Item i : a)
      if (i.name == null) i.name = new Name(i.plain, i.words);
    Sums.of("1 km + 1", '.', ','); // or the first letter would have to wait for it
    Log.i("HilariOS", "search knows " + l.size() + " settings, " + o.size() + " ways out");
    Home.found();
  }

  private static void out(Context c, List<Hit> to, String key, String name, Intent i) {
    ResolveInfo r = c.getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
    Intent n = r == null ? null : c.getPackageManager().getLaunchIntentForPackage(r.activityInfo.packageName);
    if (n == null || n.getComponent() == null) return;
    Hit h = new Hit(Hit.OUT, key, name);
    h.item = new Scene.Item();
    h.item.lib = true;
    h.item.cn = n.getComponent();
    h.item.label = name;
    h.item.icon = Scene.art(c, h.item.cn);
    h.item.icon.prepareToDraw();
    to.add(h);
  }

  private Source() {}
}

package io.github.mehdii000.hilarios;

import android.graphics.*;
import android.os.*;
import android.text.*;
import android.util.Log;
import io.github.mehdii000.hilarios.Source.Hit;
import java.util.*;

/**
 * The search of the home screen: pull a page down, or tap the capsule that says Search. Sizes from Apple's own pictures
 * of iOS 26 and 27 (support.apple.com/en-us/118232), 1 point = 2.69 pixels here. Those are a guide, not the goal:
 * everything lies on the same plates, lines are tighter so that more fits above the keyboard, and what stays while one
 * types glides to its new place. What it finds is up to Source; this is how it looks and moves. It shares Scene's lock
 * and is drawn through Scene. The order of things while it opens is what makes it calm (rauno.me/craft/depth): first
 * the page goes out of focus, only then the suggestions come, or one would see two rows of icons at once. The capsule
 * itself becomes the field.
 */
final class Find {
  private static final int W = Scene.W, H = Scene.H;

  /** the field: distance to the sides and to the keyboard, height, where its words begin and end */
  static final float SIDE = 22, GAP = 24, FH = 134, IN = 116, OUT = 124, FS = 47;

  /** the page: its margin, the first heading, from a heading to its plate and from a plate to the next heading */
  private static final float M = 44, TOP = 224, UNDER = 27, NEXT = 80;

  /** plates: their corners follow the round symbols inside */
  private static final float RAD = 82;

  /** icons: the plate, space around, from one to the next */
  private static final float CARD = 294, PAD = 40, STEP = 248, DOWN = 272;

  /** one app: the plate, its icon, how much its shortcuts add */
  private static final float SOLO_H = 188, SOLO_I = 120, CHIPS = 112, CHIP = 86;

  /** one thing that is no app */
  private static final float ONE_H = 184, SUM_H = 216;

  /** a line, its symbol, where words begin */
  private static final float ROW = 144, DISC = 84, LP = 32, WORDS = M + LP + DISC + 30;

  /** buttons */
  private static final float KNOB = 96, WAY_H = 176, WAY_G = 20, WAY_R = 60;

  /** the switch: 63 x 28 points, its knob 39 x 24 */
  private static final float SW = 169, SH = 75, SK = 105, SI = 5.4f;

  /** How far a finger pulls until it is all there, and from where on letting go opens it. */
  static final float PULL = 330, OVER = .45f;

  /** open, or on its way */
  static volatile boolean on;
  /**
   * 0 = the home screen, 1 = the search; the keyboard; how high the field stands without one; suggestions or results;
   * shortcuts of the app; "Copied"
   */
  static final Spring show = new Spring(.38f, 1), lift = new Spring(.30f, 1);
  private static final Spring low = new Spring(.30f, 1), found = new Spring(.20f, 1), quick = new Spring(.20f, 1),
                              copied = new Spring(.22f, 1);

  /** the colours behind it, if their picture came late */
  private static final Spring fog = new Spring(.30f, 1), chip = new Spring(.24f, 1);
  static final Scroll page = new Scroll();
  private static final Spring[] ALL = {show, lift, low, found, quick, copied, fog, chip};

  static float haze() { return Scene.cl(fog.x); }

  /**
   * While it opens the field waits where the capsule was, for the keyboard to take it up. Later it rests at the
   * bottom.
   */
  private static final float START = 332, REST = 52;

  /** Counts how often it was opened. */
  static volatile int run;
  private static boolean live;
  static String typed = "";
  private static Source.Ask ask = new Source.Ask("");
  /** counts what it shows */
  private static int edition;

  static int face() { return on ? 1 + edition : 0; }

  // ---- what is on the page -----------------------------------------------------------------------------------------
  private static final int HEAD = 0, GRID = 1, ONE = 2, LINE = 3, WAY = 4, PLATE = 5, SOLO = 6;

  private static final class Block {
    final int type;
    final float y, h;
    final Hit hit;
    final String text, more;
    final List<Scene.Item> apps;
    final int part;
    /** the last line of its part has no hairline */
    boolean last;

    Block(int type, float y, float h, Hit hit, String text, String more, List<Scene.Item> apps, int part) {
      this.type = type;
      this.y = y;
      this.h = h;
      this.hit = hit;
      this.text = text;
      this.more = more;
      this.apps = apps;
      this.part = part;
      key = type == LINE                 ? hit
          : type == HEAD                 ? "head" + part
          : type == WAY                  ? "ways"
          : type == GRID || type == SOLO ? "apps"
                                         : "plate" + part;
    }

    /** The same thing before and after a letter more. */
    final Object key;
  }

  /** Where something still is, seen from where it belongs, and how far it has faded in. */
  private static final class Slide {
    final Spring x = new Spring(.23f, 1), y = new Spring(.23f, 1), h = new Spring(.23f, 1), in = new Spring(.17f, 1);
    boolean used;

    /** new, and not at its full height yet */
    boolean grows;

    /** has never been anywhere */
    boolean fresh = true;

    /** new, and what is moving still stands in its place */
    boolean waits;

    float in() { return Scene.cl(in.x); }
  }

  /** What has just gone fades where it was, underneath the rest. */
  private static final class Ghost {
    final Block b;
    final Scene.Item app;
    final RectF at = new RectF();
    final float y;
    final Spring a = new Spring(.10f, 1);
    /** what stays and stood above and below it: when that moves in, it covers the ghost */
    Object over, under;

    Ghost(Block b, float y, Scene.Item app) {
      this.b = b;
      this.y = y;
      this.app = app;
      a.set(1);
      a.to = 0;
    }
  }

  private static final List<Ghost> ghosts = new ArrayList<>();
  private static final Map<Object, Slide> slides = new HashMap<>();
  private static final Slide NONE = new Slide();
  static { NONE.in.set(1); }
  private static List<Block> blocks = List.of();
  private static List<Hit> shown = List.of();
  private static float length;
  private static Hit first;

  /** the only app there is */
  private static Hit sole;

  /** Which parts show everything. */
  private static int wide;
  private static List<Menu.Row> rows = List.of();
  private static final float[] chips = new float[3];
  private static int chipped;
  private static final Map<String, List<Menu.Row>> known = new HashMap<>();

  private static Block head(float y, String text, String more, int part) {
    return new Block(HEAD, y - 60, 90, null, text, more, null, part);
  }

  private static float grid(int n) { return CARD + (n - 1) / 4 * DOWN; }

  static void begin() {
    if (live) clear(); /* opened again while the last one was still closing */
    run++;
    live = true;
    Soft.cover();
    fog.set(Soft.beneath() != null ? 1 : 0);
    on = true;
    typed = "";
    ask = new Source.Ask("");
    wide = 0;
    page.to(0);
    low.set(START);
    found.set(0);
    quick.set(0);
    copied.set(0);
    rows = List.of();
    slides.clear();
    shown = List.of();
    first = sole = null;
    blocks = suggestions();
    changed();
  }

  /** Before anything is typed. */
  private static List<Block> suggestions() {
    List<Scene.Item> l = new ArrayList<>(Library.most(8));
    return l.isEmpty() ? List.of()
                       : List.of(head(TOP, "Suggestions", null, 1),
                             new Block(GRID, TOP + UNDER, grid(l.size()), null, null, null, l, 1));
  }

  private static void changed() {
    typedW = typed.isEmpty() || Scene.med == null ? 0 : tp(FS, Scene.med).measureText(typed);
    String[] h = make();
    if (h != null) {
      float left = W - 2 * SIDE - OUT - IN - typedW - 26;
      hinted = h[0].isEmpty() ? 0 : tp(FS, Scene.med).measureText(h[0]);
      hints = tp(FS, Scene.med).measureText(h[1]);
      if (hinted + hints > left) {
        h[1] = "";
        hints = 0;
      }
      if (hinted + hints <= 4 || hinted + hints > left) h = null;
    }
    hint = h;
    edition++;
    Scene.stamp++;
    fit();
  }

  /** How wide the words in the field are, the rest of the name, and what Return does. */
  private static float typedW, hinted, hints;

  /** On its way out: what it shows stays until it is gone. */
  static void end() {
    on = false;
    run++;
    show.tune(.34f, 1);
    show.to = 0;
    low.to = START;
    Home.main.removeCallbacks(look);
    Scene.stamp++;
  }

  /** Gone at once, nobody sees it any more. */
  static void drop() {
    on = false;
    run++;
    show.set(0);
    lift.set(0);
    Home.main.removeCallbacks(look);
    clear();
    Scene.stamp++;
  }

  private static void clear() {
    live = false;
    typed = "";
    Source.forget();
    hint = null;
    if (pressed != null) pressed.press.set(0);
    pressed = null;
    if (Looper.getMainLooper().isCurrentThread()) lens.get().discardDisplayList();
    ask = new Source.Ask("");
    blocks = List.of();
    shown = List.of();
    rows = List.of();
    known.clear();
    slides.clear();
    ghosts.clear();
    first = sole = null;
    People.forget();
    quiet();
  }

  /** What to find is another one now. Main thread, needs the lock. */
  static void type(String s) {
    long t = SystemClock.uptimeMillis();
    typed = s;
    Source.Ask q = new Source.Ask(s);
    boolean same = q.plain.equals(ask.plain);
    ask = q;
    if (!same) {
      wide = 0;
      page.to(0);
      copied.set(0);
    }
    found.to = q.plain.isEmpty() ? 0 : 1;
    if (q.plain.isEmpty()) {
      shown = List.of();
      first = sole = null;
      rows = List.of();
      chipped = 0;
      quick.set(0);
      List<Block> c = suggestions();
      glide(c);
      blocks = c;
      room();
      Home.main.removeCallbacks(look);
      changed();
      return;
    }
    List<Hit> l = new ArrayList<>();
    for (Source.Look k : Source.ALL)
      k.find(q, l);
    float most = 0;
    for (Hit h : l)
      most = Math.max(most, h.fit);
    if (most >= .75f)
      l.removeIf(h -> h.fit < .6f); /* with something that begins like this, nobody means a slip of the finger */
    l.sort((a, b) -> Float.compare(b.score, a.score));
    Set<Hit> had = new HashSet<>(shown);
    for (Hit h : l)
      if (!had.contains(h)) {
        h.press.set(0);
        if (h.until == 0) h.known = false;
      }
    shown = l;
    arrange();
    int[] n = new int[5];
    for (Hit h : l)
      n[h.kind]++;
    Log.i("HilariOS",
        "search: " + n[Hit.APP] + " apps, " + n[Hit.SET] + " settings, " + n[Hit.PERSON] + " people, " + n[Hit.SUM]
            + " sums in " + (SystemClock.uptimeMillis() - t) + " ms");
    look();
  }

  /** Something has come late (contacts, another app): the same words once more. */
  static void again() {
    if (on && !typed.isEmpty()) type(typed);
    else if (on) type("");
  }

  private static void arrange() {
    List<Block> l = new ArrayList<>();
    List<Hit> apps = new ArrayList<>(), sets = new ArrayList<>(), people = new ArrayList<>();
    for (Hit h : shown)
      if (h.kind == Hit.APP) apps.add(h);
      else if (h.kind == Hit.SET) sets.add(h);
      else if (h.kind == Hit.PERSON) people.add(h);
    float y = TOP;
    Hit top = shown.isEmpty() ? null : shown.get(0);
    if (top != null && top.score < .55f && !apps.isEmpty()) top = apps.get(0);
    first = top;
    sole = apps.size() == 1 ? apps.get(0) : null;
    rows = sole == null ? List.of() : known.getOrDefault(id(sole.item), List.of());
    chips();
    if (top != null && top.kind != Hit.APP) {
      float h = top.kind == Hit.SUM ? SUM_H : ONE_H;
      l.add(head(y, "Top Hit", null, 0));
      l.add(new Block(ONE, y + UNDER, h, top, null, null, null, 0));
      y += UNDER + h + NEXT;
      sets.remove(top);
      people.remove(top);
    }
    if (!apps.isEmpty()) {
      boolean one = top != null && top.kind == Hit.APP;
      int n = Math.min(apps.size(), (wide & 1) != 0 ? 12 : 4);
      List<Scene.Item> i = new ArrayList<>();
      for (Hit h : apps.subList(0, n))
        i.add(h.item);
      float h = sole == null ? grid(n)
                             : SOLO_H
              + (chipped > 0 || wants() != null
                      ? CHIPS
                      : 0); /* most have shortcuts, and they come in a moment: no way down and up again */
      l.add(head(y,
          !one                  ? "Apps"
              : apps.size() > 1 ? "Top Hits"
                                : "Top Hit",
          apps.size() > 4 ? n > 4 ? "Show Less" : "Show More" : null, 1));
      l.add(new Block(sole == null ? GRID : SOLO, y + UNDER, h, one ? top : null, null, null, i, 1));
      y += UNDER + h + NEXT;
    }
    boolean who = !people.isEmpty() && (sets.isEmpty() || people.get(0).score > sets.get(0).score);
    for (int k = 0; k < 2; k++)
      y = part(
          l, y, (k == 0) == who ? people : sets, (k == 0) == who ? "Contacts" : "Settings", (k == 0) == who ? 2 : 4);
    List<Hit> outs = Source.outs();
    if (!outs.isEmpty()) {
      l.add(head(y, "Search in Apps", null, 8));
      l.add(new Block(WAY, y + UNDER, WAY_H, null, null, null, null, 8));
      y += UNDER + WAY_H + NEXT;
      if (first == null) first = outs.get(0);
    }
    glide(l);
    blocks = l;
    room();
    length = y - NEXT;
    quick.to = chipped > 0 ? 1 : 0;
    if (chipped == 0) quick.set(0);
    changed();
  }

  private static String id(Scene.Item i) { return i.cn.flattenToShortString(); }

  private static float part(List<Block> l, float y, List<Hit> of, String name, int bit) {
    if (of.isEmpty()) return y;
    int n = Math.min(of.size(), (wide & bit) != 0 ? 12 : 3);
    l.add(head(y, name, of.size() > 3 ? n > 3 ? "Show Less" : "Show More" : null, bit));
    y += UNDER;
    l.add(new Block(PLATE, y, n * ROW, null, null, null, null, bit));
    for (Hit h : of.subList(0, n)) {
      l.add(new Block(LINE, y, ROW, h, null, null, null, bit));
      y += ROW;
    }
    l.get(l.size() - 1).last = true;
    return y + NEXT;
  }

  /** What was there already starts from where it was, everything new fades in. */
  private static void glide(List<Block> l) {
    for (Slide s : slides.values())
      s.used = false;
    Map<Object, Block> was = new HashMap<>();
    for (Block b : blocks)
      was.put(b.key, b);
    Map<Scene.Item, RectF> icons = new IdentityHashMap<>();
    for (Block b : blocks)
      if (b.apps != null)
        for (int n = 0; n < b.apps.size(); n++) {
          RectF o = new RectF();
          icon(b, n, o);
          icons.put(b.apps.get(n), o);
        }
    for (Block b : l) {
      Block o = was.get(b.key);
      slide(b.key, o != null, 0, o == null ? 0 : o.y - b.y, o == null ? 0 : o.h - b.h);
      if (b.apps != null)
        for (int n = 0; n < b.apps.size(); n++) {
          RectF i = icons.get(b.apps.get(n));
          icon(b, n, r);
          slide(b.apps.get(n), i != null, i == null ? 0 : i.left - r.left, i == null ? 0 : i.top - r.top,
              i == null ? 0 : i.width() - r.width());
        }
    }
    if (ghosts.size() > 24) ghosts.clear();
    Set<Object> now = new HashSet<>();
    for (Block b : l) {
      now.add(b.key);
      if (b.apps != null) now.addAll(b.apps);
    }
    for (int j = 0; j < blocks.size(); j++) {
      Block b = blocks.get(j);
      Slide s = at(b.key);
      if (!now.contains(b.key)) {
        if (s.in() > .3f) {
          Ghost g = new Ghost(b, s.y.x, null);
          for (int k = j + 1; k < blocks.size() && g.under == null; k++)
            if (now.contains(blocks.get(k).key)) g.under = blocks.get(k).key;
          if (b.type == LINE && j > 0 && blocks.get(j - 1).type == LINE && now.contains(blocks.get(j - 1).key))
            g.over = blocks.get(j - 1).key;
          ghosts.add(g);
        }
      }
      if (b.apps != null)
        for (int n = 0; n < b.apps.size(); n++) {
          Scene.Item i = b.apps.get(n);
          if (now.contains(i) || at(i).in() < .3f) continue;
          Ghost g = new Ghost(b, 0, i);
          g.at.set(before(b, i, n));
          ghosts.add(g);
        }
    }
    slides.values().removeIf(s -> !s.used);
  }

  private static RectF before(Block b, Scene.Item i, int n) {
    Slide t = at(i);
    icon(b, n, r);
    r.offset(t.x.x, t.y.x);
    r.right += t.h.x;
    r.bottom += t.h.x;
    return r;
  }

  /**
   * New things come as soon as nothing that moves stands in their place any more. How long that takes depends on how
   * far it has to go, so no fixed delay would do.
   */
  private static boolean room() {
    boolean any = false;
    for (Block b : blocks) {
      Slide s = at(b.key);
      if (s.waits) {
        if (free(b)) {
          s.waits = false;
          s.in.to = 1;
        }
        any |= s.waits;
      } else if (s.grows && reach(b) >= b.h) s.grows = false;
      if (b.apps != null)
        for (int n = 0; n < b.apps.size(); n++) {
          Slide i = at(b.apps.get(n));
          if (!i.waits) continue;
          boolean free = !s.waits;
          icon(b, n, v);
          for (Ghost g : ghosts)
            if (g.app != null && g.a.x > .35f && RectF.intersects(g.at, v)) free = false;
          for (int k = 0; k < b.apps.size(); k++) {
            Slide t = at(b.apps.get(k));
            if (k == n || t.waits || Math.abs(t.x.x) + Math.abs(t.y.x) < 1) continue;
            before(b, b.apps.get(k), k);
            free &= !(r.left < v.right + 8 && r.right > v.left - 8 && r.top < v.bottom + 40 && r.bottom > v.top - 40);
          }
          if (free) {
            i.waits = false;
            i.in.to = 1;
          }
          any |= i.waits;
        }
    }
    return any;
  }

  /** How tall this new thing can be right now: what still moves away below it is the limit. */
  private static float reach(Block b) {
    float m = b.h;
    for (Block o : blocks) {
      Slide t = at(o.key);
      if (o.y <= b.y + 20 || t.waits || Math.abs(t.y.x) < 1 || b.type == PLATE && o.type == LINE && o.part == b.part)
        continue;
      m = Math.min(m, o.y + t.y.x + (o.type == HEAD ? 16 : 0) - b.y - 10);
    }
    return m;
  }

  private static boolean free(Block b) {
    float h = reach(b);
    if (h < (b.type == HEAD ? 62 : b.type == PLATE ? Math.min(b.h * .55f, 130) : b.type == LINE ? 118 : b.h * .88f))
      return false;
    for (Ghost g : ghosts)
      if (g.app == null && g.a.x > .35f && b.type != PLATE && g.b.type != PLATE && g.b.y + g.y < b.y + b.h - 8
          && g.b.y + g.y + g.b.h > b.y + 8)
        return false;
    for (Block o : blocks) {
      Slide t = at(o.key);
      if (o == b) continue;
      if (b.type == LINE && o.type == PLATE && o.part == b.part) {
        if (t.waits || o.y + (t.grows ? Math.min(o.h, reach(o)) : o.h + t.h.x) < b.y + 118) return false;
        continue;
      }
      if (o.y < b.y && !t.waits && t.y.x > 1
          && o.y + t.y.x + (o.type == HEAD ? 72 : o.h + t.h.x) > b.y + (o.type == LINE && b.type == LINE ? 18 : -10))
        return false;
    }
    return true;
  }

  /** What has gone is seen only as far as the things that stay have not moved over it. */
  private static void ghost(Canvas c, Ghost g, float a, Scene.Item hide) {
    float k = a * Scene.cl(g.a.x);
    if (g.app != null) {
      u.set(g.at);
      float z = u.width() * .03f * (1 - g.a.x);
      u.inset(z, z);
      Scene.body(c, g.app, u, k, 0, hide, false);
      if (g.b.type == GRID) name(c, g.app.label, g.at.centerX(), g.at.bottom + 40, k);
      return;
    }
    if (g.b.apps != null) return;
    float from = -1e5f, to = 1e5f;
    for (Block o : blocks) {
      Slide t = at(o.key);
      if (t.waits) continue;
      float y = o.y + t.y.x;
      if (o.key.equals(g.under)) to = Math.min(to, y + (o.type == HEAD ? 12 : 0));
      if (o.key.equals(g.over)) from = y + o.h;
      if (g.b.type == LINE && o.type == PLATE && o.part == g.b.part) to = Math.min(to, y + o.h + t.h.x - 4);
    }
    if (to <= from) return;
    c.save();
    c.clipRect(0, from, W, to);
    c.translate(0, g.y);
    block(c, g.b, k, hide);
    c.restore();
  }

  /** A title and its buttons come when the icons that stood there have gone. */
  private static float clean() {
    float m = 0;
    for (Ghost g : ghosts)
      if (g.app != null) m = Math.max(m, g.a.x);
    return 1 - Scene.cl(m * 2.2f);
  }

  private static void slide(Object key, boolean had, float x, float y, float h) {
    Slide s = slides.computeIfAbsent(key, k -> new Slide());
    s.used = true;
    if (had && s.fresh) s.in.set(1);
    s.fresh = false;
    if (had && s.waits) {
      s.waits = false;
      s.in.to = 1;
    }
    if (!had) {
      s.x.set(0);
      s.y.set(0);
      s.h.set(0);
      s.in.set(0);
      s.waits = s.grows = true;
      return;
    }
    s.x.x += x;
    s.y.x += y;
    s.h.x += h;
    s.x.to = s.y.to = s.h.to = 0;
  }

  private static Slide at(Object key) {
    Slide s = slides.get(key);
    return s == null ? NONE : s;
  }

  /** As many shortcuts as have room next to each other, with their whole names. */
  private static void chips() {
    chipped = 0;
    float w = 0, max = W - 2 * M - 2 * 34;
    for (Menu.Row k : rows) {
      float c = 112 + tp(38, Scene.med).measureText(k.text);
      if (chipped == 3 || w + c > max) break;
      chips[chipped++] = c;
      w += c + 16;
    }
  }

  /** The only app that was found, if its shortcuts are still to be looked up. */
  static Scene.Item wants() { return on && sole != null && !known.containsKey(id(sole.item)) ? sole.item : null; }

  static void shortcuts(Scene.Item i, List<Menu.Row> l, int of) {
    if (!on || of != run) return;
    known.put(id(i), l);
    if (sole != null && sole.item == i) {
      quick.set(0);
      arrange();
    }
  }

  /** The people on the screen whose number and face nobody has looked up yet. */
  static List<People.Person> strangers() {
    List<People.Person> l = new ArrayList<>();
    if (on)
      for (Block b : blocks)
        if (b.hit != null && b.hit.who != null && !b.hit.who.asked) {
          b.hit.who.asked = true;
          l.add(b.hit.who);
        }
    return l;
  }

  /** The end of the page has to come free of the field. */
  static void fit() {
    float end = typed.isEmpty() ? 0 : length;
    page.max = Math.max(0, end + 30 - (H - Math.max(lift.to, REST) - GAP - FH));
    if (page.y > page.max && !page.held && page.v == 0 && page.y > 0) page.v = -1;
  }

  // ---- switches ----------------------------------------------------------------------------------------------------
  private static final Runnable look = Find::look;
  private static volatile boolean tuned;
  private static boolean asked;

  /** How the switches on the page stand. Asked on the slow thread, and again now and then while they can be seen. */
  private static void look() {
    Home.main.removeCallbacks(look);
    Gestures g = Gestures.self;
    if (!on || g == null) return;
    if (!asked) {
      asked = true;
      g.later(() -> {
        g.control.has();
        Home.found();
      });
    }
    List<Hit> l = new ArrayList<>();
    boolean soon = false;
    for (Block b : blocks)
      if (b.hit != null && Source.live(b.hit)) {
        l.add(b.hit);
        soon |= b.hit.until > 0;
      }
    if (l.isEmpty()) return;
    g.later(() -> {
      Boolean[] v = new Boolean[l.size()];
      int[] t = new int[v.length];
      for (int i = 0; i < v.length; i++)
        t[i] = l.get(i).turn;
      for (int i = 0; i < v.length; i++)
        try {
          Hit h = l.get(i);
          if (h.m.n == Control.HOT && !g.control.listening) {
            tuned = true;
            Switches.listen(g, true, () -> Home.main.post(look));
          }
          v[i] = h.m.is.is(g.control);
        } catch (RuntimeException e) {
        }
      Home.main.post(() -> {
        boolean any = false;
        synchronized (Scene.class) {
          for (int i = 0; i < v.length; i++)
            if (l.get(i).turn == t[i]) any |= says(l.get(i), v[i]);
          if (any) Scene.stamp++;
        }
        if (any) Home.move();
      });
    });
    Home.main.postDelayed(look, soon ? 250 : 1500);
  }

  private static boolean says(Hit h, Boolean is) {
    if (is == null) {
      if (h.until == 0 || SystemClock.uptimeMillis() < h.until) return false;
      h.until = 0;
      h.known = false;
      return true;
    }
    boolean v = is;
    if (!h.known) {
      h.known = true;
      h.on = v;
      h.at.set(v ? 1 : 0);
      return true;
    }
    if (h.until > 0) {
      if (v == h.on) {
        h.until = 0;
        if (v && h.m.slow) Buzz.play(Buzz.DONE);
        return false;
      }
      if (SystemClock.uptimeMillis() < h.until) return false;
      h.until = 0;
      Buzz.play(Buzz.NO); /* Android did not agree: it goes back */
    }
    if (v == h.on) return false;
    h.on = v;
    h.at.to = v ? 1 : 0;
    return true;
  }

  private static void quiet() {
    Gestures g = Gestures.self;
    if (g != null)
      g.later(() -> {
        if (tuned && !g.control.listening && !on) Switches.listen(g, false, null);
        if (!on) tuned = false;
      });
  }

  /** Somebody has pressed it. This is the only way anything is switched from here. */
  static void flip(Hit h) {
    Gestures g = Gestures.self;
    if (g == null || !h.known) return;
    boolean want = !h.on;
    h.on = want;
    h.at.to = want ? 1 : 0;
    h.turn++;
    h.until = SystemClock.uptimeMillis() + (h.m.slow ? 9000 : 5000);
    Buzz.play(Buzz.TAP);
    g.ui.post(() -> h.m.press.go(g.control, want, 1));
    Library.used("set:" + h.key);
    Scene.stamp++;
    Home.main.removeCallbacks(look);
    Home.main.postDelayed(look, 300);
  }

  static void copied() {
    copied.set(0);
    copied.to = 1;
    Scene.stamp++;
    Home.main.postDelayed(() -> {
      synchronized (Scene.class) { copied.to = 0; }
      Home.move();
    }, 1500);
  }

  // ---- places
  // --------------------------------------------------------------------------------------------------------
  private static float ripe() { return Soft.smooth((show.x - .04f) / .96f); }

  /** The field as it is now, on its way from the capsule to the keyboard. */
  static void field(RectF o) {
    float e = ripe(),
          b = Math.min(Scene.mix(Scene.PILL_T + Scene.PILL_H, H - Math.max(lift.x, low.x) - GAP, e),
              H - lift.x - GAP) /* never behind the keyboard, on the way down it rides on it */,
          h = Scene.mix(Scene.PILL_H, FH, e), w = Scene.mix(102, W / 2f - SIDE, e);
    o.set(W / 2f - w, b - h, W / 2f + w, b);
  }

  /** With the keyboard gone the words stand in the middle, as a heading for what was found. */
  private static float middle() {
    return typed.isEmpty() || lift.to > 0 || low.to == START ? 0 : Soft.smooth(1 - lift.x / 420);
  }

  static float shift() {
    float m = middle();
    return m == 0 ? 0 : m * Math.max(0, W / 2f - SIDE - IN - typedW / 2);
  }

  /** How solid Android's own text field is: it only comes when the capsule has almost grown into the field. */
  static float solid() { return Soft.smooth((ripe() - .75f) / .25f); }

  private static void icon(Block b, int n, RectF o) {
    if (b.type == SOLO) {
      o.set(M + 34, b.y + 34, M + 34 + SOLO_I, b.y + 34 + SOLO_I);
      return;
    }
    float x = M + PAD + n % 4 * STEP, y = b.y + 37 + n / 4 * DOWN;
    o.set(x, y, x + Scene.IC, y + Scene.IC);
  }

  private static void disc(Block b, RectF o) {
    float s = b.hit.who != null ? b.type == ONE ? 116 : 104
        : b.type == ONE         ? 108
                                : DISC,
          x = M
        + (b.hit.who != null    ? b.type == ONE ? 34 : 24
                : b.type == ONE ? 38
                                : LP),
          y = b.y + (b.h - s) / 2;
    o.set(x, y, x + s, y + s);
  }

  private static float right(Block b) { return W - M - (b.type == ONE ? 46 : 36); }

  private static void knob(Block b, int n, RectF o) {
    float r = right(b) - n * (KNOB + 20), y = b.y + b.h / 2;
    o.set(r - KNOB, y - KNOB / 2, r, y + KNOB / 2);
  }

  private static void flipper(Block b, RectF o) {
    float r = right(b), y = b.y + b.h / 2;
    o.set(r - SW, y - SH / 2, r, y + SH / 2);
  }

  private static void chip(Block b, int n, RectF o) {
    float x = M + 34;
    for (int i = 0; i < n; i++)
      x += chips[i] + 16;
    float y = b.y + 34 + SOLO_I + 28;
    o.set(x, y, x + chips[n], y + CHIP);
  }

  private static void way(Block b, int n, RectF o) {
    int m = Math.max(1, Source.outs().size());
    float w = (W - 2 * M - (m - 1) * WAY_G) / m, x = M + n * (w + WAY_G);
    o.set(x, b.y, x + w, b.y + b.h);
  }

  /** What a finger is on. */
  static final int NOTHING = 0, FIELD = 1, CLEAR = 2, ICON = 3, SHORTCUT = 4, BODY = 5, SWITCH = 6, WRITE = 7, CALL = 8,
                   MORE = 9;

  /** something is there, but it does nothing */
  static final int DEAD = 10;

  static final class Aim {
    int what, n;
    Hit hit;
    Scene.Item item;
    Menu.Row row;
    final RectF at = new RectF();
    /** what was typed at that moment: this goes to the browser, not a letter that came later */
    final String said = typed;
  }

  static Aim aim(float x, float y) {
    Aim a = new Aim();
    field(q);
    if (y > q.top - 12) {
      if (y < q.bottom + 30) a.what = !typed.isEmpty() && x > q.right - OUT ? CLEAR : FIELD;
      return a;
    }
    if (y < 110) return a;
    float v = y + page.y;
    for (Block b : blocks) {
      Slide s = at(b.key);
      float d = s.y.x, w = v - d;
      if (b.type == PLATE || w < b.y || w >= b.y + b.h) continue;
      a.what = DEAD;
      a.n = b.part;
      a.hit = b.hit;
      if (s.waits || s.in() < .5f) return a; // what counts is where it is seen, and only once it is seen
      d -= page.y;
      if (b.type == HEAD) {
        if (b.more != null && x > W * .6f) a.what = MORE;
        return a;
      }
      if (b.type == GRID) {
        float side = (STEP - Scene.IC) / 2;
        a.hit = null;
        for (int n = 0; n < b.apps.size(); n++) {
          Slide i = at(b.apps.get(n));
          if (i.waits || i.in() < .5f) continue;
          before(b, b.apps.get(n), n);
          if (x < r.left - side || x >= r.right + side || v < r.top - 27 || v >= r.top + DOWN - 27) continue;
          a.what = ICON;
          a.item = b.apps.get(n);
          a.at.set(r);
          a.at.offset(0, -page.y);
          break;
        }
        return a;
      }
      if (b.type == SOLO) {
        a.what = ICON;
        a.item = b.apps.get(0);
        before(b, a.item, 0);
        a.at.set(r);
        if (chipped > 0 && w > b.y + 34 + SOLO_I + 14) {
          a.item = null;
          a.what = DEAD;
          if (quick.x * clean() > .5f)
            for (int n = 0; n < chipped; n++) {
              chip(b, n, r);
              if (x > r.left - 8 && x < r.right + 8) {
                a.what = SHORTCUT;
                a.n = n;
                a.row = rows.get(n);
                a.at.set(r);
                a.at.offset(0, d + page.y);
                break;
              }
            }
          if (a.what == DEAD) {
            a.what = ICON;
            a.item = b.apps.get(0);
          }
        }
        a.at.offset(0, -page.y);
        return a;
      }
      if (b.type == WAY) {
        List<Hit> l = Source.outs();
        for (int n = 0; n < l.size(); n++) {
          way(b, n, r);
          if (x > r.left - WAY_G / 2 && x <= r.right + WAY_G / 2) {
            a.what = BODY;
            a.hit = l.get(n);
            emblem(b, n, a.at);
            a.at.offset(0, d);
          }
        }
        return a;
      }
      a.what = b.hit.kind == Hit.SET && !Source.paged(b.hit) ? DEAD : BODY;
      disc(b, a.at);
      if (b.hit.kind == Hit.SET && Source.live(b.hit) && x > right(b) - SW - 40) {
        flipper(b, r);
        a.what =
            b.hit.known && x > r.left - 30 && x < r.right + 30 && w > r.top - 30 && w < r.bottom + 30 ? SWITCH : DEAD;
      } // only the switch itself switches; right next to it nothing happens at all
      if (b.hit.who != null) {
        if (b.hit.who.tel != null && x > right(b) - KNOB - 10) a.what = CALL;
        else if (writes(b.hit) && x > right(b) - 2 * KNOB - 36) a.what = WRITE;
        if (a.what != BODY) knob(b, a.what == CALL ? 0 : 1, a.at);
      }
      a.at.offset(0, d);
      return a;
    }
    return a;
  }

  private static boolean writes(Hit h) { return h.who.chat != null || h.who.tel != null; }

  /** Whether this place is empty and a tap there means "enough". */
  static boolean beside(Aim a) { return a.what == NOTHING; }

  static Hit first() { return first; }

  /** The finger has come up: is what it went down on still there? */
  static boolean same(Aim a, float x, float y) {
    Aim b = aim(x, y);
    return a.what == b.what && a.hit == b.hit && a.item == b.item && a.row == b.row && (a.what != MORE || a.n == b.n)
        && (a.hit == null || a.hit.kind != Hit.OUT || a.said.equals(b.said));
  }

  /** Where the first result is, for Return on the keyboard. */
  static void spot(RectF o) {
    for (Block b : blocks)
      if (b.apps != null && b.hit == first) {
        icon(b, 0, o);
        o.offset(0, -page.y);
        return;
      } else if (b.type == WAY && first != null && first.kind == Hit.OUT) {
        emblem(b, 0, o);
        o.offset(0, -page.y);
        return;
      } else if (b.type == ONE) {
        disc(b, o);
        o.offset(0, -page.y);
        return;
      }
    o.set(W / 2f - 60, 600, W / 2f + 60, 720);
  }

  /** The icon an app that had hardly opened goes back to. */
  static Scene.Item find(String p, RectF o) {
    for (Block b : blocks)
      if (b.apps != null)
        for (int n = 0; n < b.apps.size(); n++)
          if (b.apps.get(n).cn != null && b.apps.get(n).cn.getPackageName().equals(p)) {
            icon(b, n, o);
            o.offset(0, -page.y);
            field(q);
            return o.top > 90 && o.bottom < q.top + 60 ? b.apps.get(n) : null;
          }
    return null;
  }

  static void more(int part) {
    wide ^= part;
    arrange();
    look();
  }

  private static int held = -1;

  /** A shortcut under the finger, -1 = none. */
  static void chip(int n) {
    if (n >= 0) held = n;
    chip.to = n >= 0 ? 1 : 0;
  }

  private static Hit pressed;

  static void press(Hit h) {
    if (pressed != null && pressed != h) pressed.press.to = 0;
    pressed = h;
    if (h != null) h.press.to = 1;
  }

  // ---- motion
  // ----------------------------------------------------------------------------------------------------------
  /** Follows the finger; past the end only a little. */
  static void pull(float p) {
    show.set(p <= 0 ? 0 : p <= 1 ? p : 1 + .05f * (1 - 1 / (1 + (p - 1))));
    Scene.stamp++;
  }

  static void go(float v) {
    show.tune(.38f, 1);
    show.v = Math.max(-6, Math.min(8, v));
    show.to = 1;
  }

  /** The keyboard is about to have this height; Android tells the way there step by step (keys). */
  static void keyboard(int k) {
    lift.to = k;
    if (k > START) low.to = REST;
    fit();
  }

  static void keys(int k) {
    float to = lift.to;
    lift.x = k;
    lift.v = 0;
    if (k == to) lift.set(k);
    if (k > START) low.set(REST);
  }

  /** Android itself is moving the keyboard: the field stays exactly on it. */
  static boolean riding;

  static boolean step(float dt) {
    if (!on && show.x == 0 && show.to == 0) {
      if (live) clear();
      return false;
    }
    boolean go = page.step(dt) | riding;
    if (fog.to == 0 && Soft.beneath() != null) fog.to = 1;
    for (Spring s : ALL)
      if ((s.x != s.to || s.v != 0) && !(riding && s == lift)) {
        s.step(dt);
        go |= !s.rest(s == lift || s == low ? .5f : .0015f);
        if (s == lift || s == low || s == show || s == fog) Scene.stamp++;
        else edition();
      }
    if (!ghosts.isEmpty()) {
      for (Ghost g : ghosts)
        g.a.step(dt);
      ghosts.removeIf(g -> g.a.x < .02f);
      go = true;
      edition();
    }
    if (room()) go = true;
    for (Slide s : slides.values())
      for (int k = 0; k < 4; k++) {
        Spring p = k == 0 ? s.x : k == 1 ? s.y : k == 2 ? s.h : s.in;
        if (p.x != p.to || p.v != 0) {
          p.step(dt);
          go |= !p.rest(k == 3 ? .004f : .3f);
          edition();
        }
      }
    for (Block b : blocks)
      if (b.hit != null) go |= one(b.hit, dt);
    for (Hit h : Source.outs())
      go |= one(h, dt);
    if (go) Scene.stamp++;
    if (!on && show.x == 0) clear();
    return go;
  }

  /** Something on the page looks different. */
  static void moved() { edition(); }

  private static void edition() {
    edition++;
    Scene.stamp++;
  }

  private static boolean one(Hit h, float dt) { return one(h.at, dt) | one(h.press, dt); }

  private static boolean one(Spring s, float dt) {
    if (s.x == s.to && s.v == 0) return false;
    s.step(dt);
    edition();
    return !s.rest(.003f);
  }

  static void still() {
    for (Spring s : ALL)
      s.set(s.to);
    page.to(page.y);
    if (pressed != null) pressed.press.set(0);
    pressed = null;
    for (Slide s : slides.values()) {
      s.x.set(0);
      s.y.set(0);
      s.h.set(0);
      s.waits = false;
      s.in.set(1);
    }
    ghosts.clear();
    if (!on && show.x == 0 && live) clear();
  }

  // ---- drawing
  // -----------------------------------------------------------------------------------------------------------
  private static final TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
  private static final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), out = new Paint();
  private static final RectF q = new RectF(), r = new RectF(), u = new RectF();
  private static final Path cap = new Path(), rim = new Path();
  private static final int WARM = 0xFFFFF7EC, SOFT = 0xFFD9D3CB, GREEN = 0xFF30D158;
  private static final float EDGE = 96, CLEARED = 196;
  static {
    out.setShader(new LinearGradient(0, EDGE, 0, CLEARED, 0, 0xFF000000, Shader.TileMode.CLAMP));
    out.setBlendMode(BlendMode.DST_IN);
    Path s = Scene.squircle(182);
    rim.set(s);
  }

  private static TextPaint tp(float size, Typeface f) {
    t.setTypeface(f);
    t.setTextSize(size);
    t.setTextAlign(Paint.Align.LEFT);
    return t;
  }

  private static void say(Canvas c, String s, float x, float y, float w, float size, Typeface f, int col, float a) {
    if (a <= .004f || w < 20) return;
    tp(size, f).setColor(col);
    t.setAlpha(Math.round(Color.alpha(col) * Math.min(1, a)));
    c.drawText(t.measureText(s) <= w ? s : TextUtils.ellipsize(s, t, w, TextUtils.TruncateAt.END).toString(), x, y, t);
  }

  private static void white(float a) {
    p.setStyle(Paint.Style.FILL);
    p.setColor(0xFFFFFFFF);
    p.setAlpha(Math.round(255 * Math.min(1, a)));
  }

  /** One per thread that draws, like the lens of the library. */
  private static final ThreadLocal<RenderNode> lens = ThreadLocal.withInitial(() -> {
    RenderNode n = new RenderNode("through the field");
    n.setPosition(0, 0, W / 4, (int) (FH + 28) / 4);
    n.setRenderEffect(RenderEffect.createBlurEffect(4.2f, 4.2f, Shader.TileMode.CLAMP));
    return n;
  });

  /** a = how solid; soft = for a blurred picture, which goes without the field. */
  static void draw(Canvas c, float a, Scene.Item hide, boolean soft, Soft behind) {
    float x = Scene.cl(show.x), in = a * Soft.smooth((x - .44f) / .5f);
    field(q);
    boolean under = found.x > .01f && length - page.y > q.top - 8 && !soft;
    if (in > .004f) {
      c.save();
      c.translate(0, -52 * (1 - x));
      if (under) {
        float d = 52 * (1 - x);
        cap.rewind();
        cap.addRoundRect(q.left + 1, q.top + 1 + d, q.right - 1, q.bottom - 1 + d, FH / 2, FH / 2, Path.Direction.CW);
        c.clipRect(0, 0, W, q.centerY() + d); /* half a line between the field and the keyboard would only be noise */
        c.clipOutPath(cap);
      }
      if (page.y > .5f) {
        c.save();
        c.clipRect(0, CLEARED, W, H);
        both(c, in, hide, CLEARED, H);
        c.restore();
        int l = c.saveLayer(0, EDGE, W, CLEARED, null);
        both(c, in, hide, EDGE, CLEARED);
        c.drawRect(0, EDGE, W, CLEARED, out);
        c.restoreToCount(l);
      } else both(c, in, hide, 0, H);
      c.restore();
    }
    if (soft) return;
    float e = ripe(), was = Glass.soften;
    Glass.soften = Math.max(was, x);
    Glass.over(c, q, q.height() / 2, e, a, behind == null ? null : behind.haze(),
        Soft.smooth((x - .05f) / .4f) * Scene.cl(fog.x), .52f * e);
    Glass.soften = was;
    if (under && in > .5f) {
      RenderNode n = lens.get();
      Canvas k = n.beginRecording();
      try {
        k.scale(.25f, .25f);
        k.translate(0, -q.top + 14);
        both(k, 1, hide, q.top - 14, q.bottom + 14);
      } finally {
        n.endRecording();
      }
      n.setAlpha(.62f * in);
      c.save();
      cap.rewind();
      cap.addRoundRect(q.left + 3, q.top + 3, q.right - 3, q.bottom - 3, FH / 2, FH / 2, Path.Direction.CW);
      c.clipPath(cap);
      c.translate(0, q.top - 14);
      c.scale(4, 4);
      c.drawRenderNode(n);
      c.restore();
    }
    words(c, a, e);
  }

  private static void words(Canvas c, float a, float e) {
    float y = q.centerY(), w = tp(33, Scene.med).measureText("Search"), l = W / 2f - 90 + (180 - w - 32) / 2,
          says = Math.max(Scene.cl(Scene.pill.x * 2 - 1), Scene.cl(e * 3)), k = Scene.mix(1, 1.82f, e),
          mx = Scene.mix(l + 9.5f, q.left + 59, e), my = y + Scene.mix(-2.5f, -4, e), al = a * says;
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeCap(Paint.Cap.ROUND);
    p.setStrokeWidth(3.3f * k);
    p.setColor(WARM);
    p.setAlpha(Math.round(235 * al));
    c.drawCircle(mx, my, 8.5f * k, p);
    c.drawLine(mx + 6.5f * k, my + 6.5f * k, mx + 12.5f * k, my + 12.5f * k, p);
    p.setStyle(Paint.Style.FILL);
    if (typed.isEmpty()) {
      say(c, "Search", Scene.mix(l + 32, q.left + IN, e), y + Scene.mix(11, 16.5f, e), 400, Scene.mix(33, FS, e),
          Scene.med, WARM, al * Scene.mix(.9f, .80f, e));
      return;
    }
    float x = q.left + IN + shift(), full = q.right - OUT - q.left - IN, tw = typedW, s = solid();
    if (!Library.window || !on)
      say(c, typed, x, y + 16.5f, full, FS, Scene.med, WARM, a * (on ? 1 : Scene.cl(e * 2 - 1)));
    float go = a * s * (1 - middle()) * Scene.cl(found.x);
    String[] h = hint;
    if (h != null && go > .01f) {
      float rw = hinted, aw = hints;
      {
        white(.16f * go);
        p.setShader(fade(x + tw, rw + aw + 18));
        c.drawRoundRect(x + tw - 4, y - 33, x + tw + rw + aw + 18, y + 33, 17, 17, p);
        p.setShader(null);
        say(c, h[0], x + tw, y + 16.5f, 2000, FS, Scene.med, WARM, go * .96f);
        say(c, h[1], x + tw + rw + 2, y + 16.5f, 2000, FS, Scene.med, WARM, go * .84f);
      }
    }
    float cx = q.right - 62;
    white(.90f * a * s);
    c.drawCircle(cx, y, 25, p);
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(4.6f);
    p.setColor(0xFF2A2B30);
    p.setAlpha(Math.round(255 * a * s));
    c.drawLine(cx - 8.6f, y - 8.6f, cx + 8.6f, y + 8.6f, p);
    c.drawLine(cx + 8.6f, y - 8.6f, cx - 8.6f, y + 8.6f, p);
    p.setStyle(Paint.Style.FILL);
  }

  /**
   * Names of apps: on a plate they need no shadow, and all have the same width and the same letters. What does not fit
   * ends in dots well before the next one, and before the edge of the card.
   */
  private static void name(Canvas c, String s, float x, float y, float a) {
    if (a <= .004f) return;
    tp(31, Scene.med).setColor(WARM);
    float w = t.measureText(s);
    if (w > 212) {
      s = TextUtils.ellipsize(s, t, 212, TextUtils.TruncateAt.END).toString();
      w = t.measureText(s);
    }
    t.setAlpha(Math.round(245 * Math.min(1, a)));
    c.drawText(s, x - w / 2, y, t);
  }

  /** The highlight behind what is not typed yet comes out of the last letter instead of cutting into it. */
  private static LinearGradient fade;
  private static float fadeX, fadeW;

  private static LinearGradient fade(float x, float w) {
    if (fade == null || fadeX != x || fadeW != w) {
      fadeX = x;
      fadeW = w;
      fade = new LinearGradient(x - 2, 0, x + Math.min(70, w), 0, 0x00FFFFFF, 0xFFFFFFFF, Shader.TileMode.CLAMP);
    }
    return fade;
  }

  /**
   * With a name to complete, the end of what is typed can be seen anyway, and a line there would stand in the middle
   * of a word.
   */
  static boolean hinted() { return on && !typed.isEmpty() && middle() == 0 && hint != null; }

  /** What Return will do: the rest of the name, and the word for it. */
  private static String[] hint;

  private static String[] make() {
    Hit h = first;
    if (h == null || typed.isEmpty()) return null;
    if (h.kind == Hit.SUM) return new String[] {"", " = " + h.name};
    if (h.kind == Hit.OUT) return new String[] {"", Source.site(typed) ? " \u2014 Open" : " \u2014 " + h.name};
    String s = typed, n = h.name;
    boolean starts = n.length() >= s.length() && Library.plain(n).startsWith(Library.plain(s))
        && Library.plain(n).length() == n.length();
    String word = h.kind == Hit.SET && !Source.paged(h) ? "" : " \u2014 Open";
    return starts ? new String[] {n.substring(s.length()), word} : new String[] {"", " \u2014 " + n};
  }

  /** Everything on the page that lies between these two heights. */
  private static void both(Canvas c, float a, Scene.Item hide, float from, float to) {
    c.save();
    c.translate(0, -page.y);
    for (Ghost g : ghosts) {
      float top = g.app != null ? g.at.top : g.b.y + g.y, end = g.app != null ? g.at.bottom + 50 : top + g.b.h;
      if (top - page.y < to + 10 && end - page.y > from - 10) ghost(c, g, a, hide);
    }
    for (Block b : blocks)
      if (seen(b, from, to)) block(c, b, a, hide);
    c.restore();
  }

  private static boolean seen(Block b, float from, float to) {
    float d = at(b.key).y.x;
    return b.y + Math.min(0, d) - page.y < to + 10 && b.y + b.h + Math.max(0, d) - page.y > from - 10;
  }

  private static void block(Canvas c, Block b, float a, Scene.Item hide) {
    Slide s = at(b.key);
    a *= s.in();
    float dy = s.y.x, h = b.h + s.h.x;
    if (s.grows && b.type != LINE && b.type != HEAD) h = Math.min(h, reach(b));
    if (dy != 0) {
      c.save();
      c.translate(0, dy);
    }
    switch (b.type) {
      case HEAD: {
        float y = b.y + 60;
        say(c, b.text, M + 4, y, 620, 43, Scene.semi, WARM, a * (b.part == 8 ? .74f : .94f));
        if (b.more != null) {
          float w = tp(40, Scene.med).measureText(b.more);
          say(c, b.more, W - M - 4 - w, y, 400, 40, Scene.med, WARM, a * .62f);
        }
        break;
      }
      case PLATE:
        plate(c, b.y, h, a, 0, false);
        break;
      case GRID:
      case SOLO: {
        plate(c, b.y, h, a, 0, false);
        c.save();
        c.translate(0, -dy);
        int n = b.apps.size();
        for (int i = 0; i < n; i++) {
          Scene.Item k = b.apps.get(i);
          Slide t = at(k);
          float in = a * t.in(), g = 1 - .10f * (1 - t.in());
          icon(b, i, r);
          r.offset(t.x.x, t.y.x);
          r.right += t.h.x;
          r.bottom += t.h.x;
          if (g < 1) r.inset(r.width() * (1 - g) / 2, r.width() * (1 - g) / 2);
          if (i == 0 && b.hit != null) {
            float z = r.width() / Scene.IC;
            c.save();
            c.translate(r.left - 7 * z, r.top - 7 * z);
            c.scale(z, z);
            white(.42f * in);
            c.drawPath(rim, p);
            c.restore();
          }
          u.set(r);
          Scene.body(c, k, u, in, 0, hide, false);
          float solo = b.type == SOLO ? 1 - Scene.cl(Math.abs(t.h.x) / 30) : 0;
          if (b.type == SOLO)
            say(c, k.label, r.right + 34, r.centerY() + 18, W - M - 40 - r.right - 34, 54, Scene.semi, WARM,
                in * solo * clean());
          else name(c, k.label, r.centerX(), r.bottom + 40, in * (1 - Scene.cl(Math.abs(t.h.x) / 30)));
        }
        c.restore();
        if (b.type == SOLO && quick.x > .01f) {
          c.save();
          c.clipRect(M, b.y, W - M, b.y + h - 6);
          c.translate(0, 9 * (1 - Scene.cl(quick.x)));
          for (int i = 0; i < chipped; i++)
            chip(c, b, i, a * Scene.cl(quick.x) * clean());
          c.restore();
        }
        break;
      }
      case ONE: {
        float k = b.hit.press.x;
        if (k > .001f) {
          c.save();
          c.scale(1 - .016f * k, 1 - .016f * k, W / 2f, b.y + b.h / 2);
        }
        plate(c, b.y, h, a, k, true);
        hit(c, b, a);
        if (k > .001f) c.restore();
        break;
      }
      case LINE: {
        float k = b.hit.press.x;
        if (k > .01f) {
          white(.10f * k * a);
          cap.rewind();
          float t = b.y == top(b) ? RAD : 0, u = b.last ? RAD : 0;
          cap.addRoundRect(M, b.y, W - M, b.y + b.h, new float[] {t, t, t, t, u, u, u, u}, Path.Direction.CW);
          c.drawPath(cap, p);
        }
        hit(c, b, a);
        if (!b.last) {
          white(.13f * a);
          c.drawRect(WORDS, b.y + b.h - .9f, W - M - 36, b.y + b.h + .9f, p);
        }
        break;
      }
      case WAY: {
        List<Hit> l = Source.outs();
        for (int i = 0; i < l.size(); i++) {
          Hit o = l.get(i);
          float k = o.press.x;
          way(b, i, r);
          if (k > .001f) {
            c.save();
            c.scale(1 - .035f * k, 1 - .035f * k, r.centerX(), r.centerY());
          }
          white((.13f + .08f * k) * a);
          c.drawRoundRect(r, WAY_R, WAY_R, p);
          edge(c, r, WAY_R, a, o == first);
          emblem(b, i, u);
          white(a);
          if (o.item != hide) Style.icon(c, o.item.icon, u, p, 0);
          say(c, way(o), r.left + 28, r.bottom - 28, r.width() - 46, 40, Scene.med, WARM, a);
          if (k > .001f) c.restore();
        }
        break;
      }
    }
    if (dy != 0) c.restore();
  }

  private static String way(Hit h) {
    return h.key.equals("web") && Source.site(typed) ? "Open Page" : h.name.substring(h.name.indexOf(' ') + 1);
  }

  /**
   * The icon stands at the top left, the word below it at the bottom left: every tile begins at the same place,
   * however long its word is.
   */
  private static void emblem(Block b, int n, RectF o) {
    way(b, n, o);
    float x = o.left + 28, y = o.top + 25;
    o.set(x, y, x + 72, y + 72);
  }

  private static float top(Block of) {
    for (Block b : blocks)
      if (b.type == PLATE && b.part == of.part) return b.y;
    return -1;
  }

  /** The plate everything lies on: hardly there, with a thin edge that catches the light from above. */
  private static void plate(Canvas c, float y, float h, float a, float press, boolean chosen) {
    u.set(M, y, W - M, y + h);
    white((.13f + .07f * press + (chosen ? .035f : 0)) * a);
    c.drawRoundRect(u, RAD, RAD, p);
    edge(c, u, RAD, a, chosen);
  }

  private static final LinearGradient LIGHT =
                                          new LinearGradient(0, 0, 0, 1, new int[] {0x70FFFFFF, 0x1EFFFFFF, 0x30FFFFFF},
                                              new float[] {0, .45f, 1}, Shader.TileMode.CLAMP),
                                      BRIGHT =
                                          new LinearGradient(0, 0, 0, 1, new int[] {0x9CFFFFFF, 0x55FFFFFF, 0x70FFFFFF},
                                              new float[] {0, .5f, 1}, Shader.TileMode.CLAMP);
  private static final Matrix lay = new Matrix();
  private static final RectF v = new RectF();

  /** chosen = this is what Return opens. */
  private static void edge(Canvas c, RectF o, float rad, float a, boolean chosen) {
    LinearGradient g = chosen ? BRIGHT : LIGHT;
    float w = chosen ? 3 : 2;
    lay.setScale(1, o.height());
    lay.postTranslate(0, o.top);
    g.setLocalMatrix(lay);
    p.setColor(0xFFFFFFFF);
    p.setAlpha(Math.round(255 * Math.min(1, a)));
    p.setShader(g);
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(w);
    v.set(o);
    v.inset(w / 2, w / 2);
    c.drawRoundRect(v, rad - w / 2, rad - w / 2, p);
    p.setStyle(Paint.Style.FILL);
    p.setShader(null);
  }

  private static void sign(Canvas c, int n, float x, float y, float s, int col, float a) {
    if (a <= .004f) return;
    p.setStyle(Paint.Style.FILL);
    p.setColor(col);
    p.setAlpha(Math.round(Color.alpha(col) * Math.min(1, a)));
    u.set(x - s / 2, y - s / 2, x + s / 2, y + s / 2);
    c.drawBitmap(Signs.mask(n), null, u, p);
  }

  /** A result that is not an app: its round symbol, its name, and what can be done with it. */
  private static void hit(Canvas c, Block b, float a) {
    Hit h = b.hit;
    disc(b, r);
    boolean big = b.type == ONE;
    float x = r.centerX(), y = r.centerY(), d = r.width() / 2, from = r.right + (big ? 34 : 32), to = right(b),
          z = r.width() * .70f;
    boolean live = Source.live(h);
    if (h.who != null) {
      if (h.who.face != null) {
        white(a);
        c.drawBitmap(h.who.face, null, r, p);
      } else {
        p.setColor(0xFF8E94A6);
        p.setAlpha(Math.round(255 * a));
        c.drawCircle(x, y, d, p);
        float s = d * .8f, w = tp(s, Scene.semi).measureText(h.who.letters);
        say(c, h.who.letters, x - w / 2, y + s * .36f, 200, s, Scene.semi, 0xFFFFFFFF, a);
      }
      for (int n = 0; n < 2; n++)
        if (n == 0 ? h.who.tel != null : writes(h)) {
          knob(b, n, u);
          white(.17f * a);
          float kx = u.centerX();
          c.drawCircle(kx, y, KNOB / 2, p);
          to = u.left - 24;
          sign(c, n == 0 ? Signs.CALL : Signs.BUBBLE, kx, y, 54, 0xFFFFFFFF, a);
        }
    } else {
      tile(c, r, h.tile, a);
      float on = live && h.known && h.m.lit != h.sign ? Scene.cl(h.at.x) : 0;
      sign(c, h.sign, x, y, z, 0xFFFFFFFF, a * (1 - on));
      if (on > .004f) sign(c, h.m.lit, x, y, z, 0xFFFFFFFF, a * on);
    }
    if (h.kind == Hit.SUM) {
      knob(b, 0, u);
      float kx = u.centerX(), w = u.left - 24 - from, k = Scene.cl(copied.x), size = 84;
      white(.17f * a);
      c.drawCircle(kx, y, KNOB / 2, p);
      sign(c, Signs.COPY, kx, y, 56, 0xFFFFFFFF, a * (1 - k));
      sign(c, Signs.CHECK, kx, y, 56, 0xFFFFFFFF, a * k);
      while (size > 46 && tp(size, Scene.semi).measureText(h.name) > w)
        size -= 4;
      String up = h.sum.ask + " =";
      say(c, up, from, y - 32, w, 40, Scene.med, WARM, a * .66f * (1 - k));
      say(c, "Copied", from, y - 32, w, 40, Scene.med, WARM, a * .66f * k);
      say(c, h.name, from, y + 50, w, size, Scene.semi, WARM, a);
      return;
    }
    if (live) {
      flipper(b, u);
      to = u.left - 28;
      if (h.known) flipper(c, h, a);
    } else if (h.kind == Hit.SET) {
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(5.2f);
      p.setColor(WARM);
      p.setAlpha(Math.round(120 * a));
      float k = to - 8;
      c.drawLine(k - 11, y - 13, k + 2, y, p);
      c.drawLine(k + 2, y, k - 11, y + 13, p);
      p.setStyle(Paint.Style.FILL);
      to -= 44;
    }
    say(c, h.name, from, y + (big ? 18 : 16.5f), to - from, big ? 52 : 46, big ? Scene.semi : Scene.med, WARM, a);
  }

  /**
   * A symbol the way the settings of iOS have them: white on a colour of its own, a little lighter at the top, with
   * the corners of an app icon. What is on is said by the switch alone.
   */
  private static final Map<Integer, LinearGradient> tiles = new HashMap<>();
  private static final Path corners = new Path(), corner = new Path();
  private static final Matrix fit = new Matrix();

  private static void tile(Canvas c, RectF o, int col, float a) {
    LinearGradient g = tiles.computeIfAbsent(col,
        k
        -> new LinearGradient(
            0, 0, 0, 1, mixed(k, 0xFFFFFFFF, .16f), mixed(k, 0xFF000000, .07f), Shader.TileMode.CLAMP));
    lay.setScale(1, o.height());
    lay.postTranslate(0, o.top);
    g.setLocalMatrix(lay);
    if (corners.isEmpty()) corners.set(Scene.squircle(182));
    fit.setScale(o.width() / 182, o.height() / 182);
    fit.postTranslate(o.left, o.top);
    corners.transform(fit, corner);
    p.setStyle(Paint.Style.FILL);
    p.setColor(0xFFFFFFFF);
    p.setAlpha(Math.round(255 * Math.min(1, a)));
    p.setShader(g);
    c.drawPath(corner, p);
    p.setShader(null);
  }

  private static int mixed(int a, int b, float k) {
    return Color.rgb((int) Scene.mix(Color.red(a), Color.red(b), k), (int) Scene.mix(Color.green(a), Color.green(b), k),
        (int) Scene.mix(Color.blue(a), Color.blue(b), k));
  }

  /**
   * The switch of iOS 26 (UISwitch, 63 x 28 points): the knob is longer than it is high, nearly fills the track, and
   * stretches a little on its way. In u.
   */
  private static void flipper(Canvas c, Hit h, float a) {
    float l = u.left, y = u.top, d = u.height() / 2, on = Scene.cl(h.at.x),
          x = Math.max(-.02f, Math.min(1.02f, h.at.x)), more = Math.min(13, Math.abs(h.at.v) * 1.6f),
          z = l + SI + (SW - 2 * SI - SK) * x - more / 2;
    z = Math.max(l + SI, Math.min(u.right - SI - SK - more, z));
    white(.26f * a * (1 - on));
    c.drawRoundRect(u, d, d, p);
    if (on > .004f) {
      p.setColor(GREEN);
      p.setAlpha(Math.round(255 * a * on));
      c.drawRoundRect(u, d, d, p);
    }
    for (int i = 3; i > 0; i--) {
      p.setColor(0xFF000000);
      p.setAlpha(Math.round((i == 1 ? 24 : i == 2 ? 14 : 8) * a));
      float g = i * 1.8f - 1;
      c.drawRoundRect(z - g, y + SI - g + 2, z + SK + more + g, u.bottom - SI + g + 2, d, d, p);
    } /* not a shadow layer: Android draws that at full strength even when the knob cannot be seen yet */
    white(a);
    c.drawRoundRect(z, y + SI, z + SK + more, u.bottom - SI, d - SI, d - SI, p);
  }

  /** A shortcut of the app that was found, below its name. */
  private static void chip(Canvas c, Block b, int n, float a) {
    chip(b, n, r);
    Menu.Row w = rows.get(n);
    float k = n == held ? chip.x : 0, y = r.centerY();
    if (k > .001f) {
      c.save();
      c.scale(1 - .04f * k, 1 - .04f * k, r.centerX(), y);
    }
    white((.15f + .09f * k) * a);
    c.drawRoundRect(r, CHIP / 2, CHIP / 2, p);
    if (w.icon != null) {
      u.set(r.left + 26, y - 23, r.left + 72, y + 23);
      white(a);
      c.drawBitmap(w.icon, null, u, p);
    } else sign(c, Signs.AWAY, r.left + 49, y, 50, 0xFFFFFFFF, a);
    say(c, w.text, r.left + 82, y + 13.5f, 900, 38, Scene.med, WARM, a);
    if (k > .001f) c.restore();
  }

  private Find() {}
}

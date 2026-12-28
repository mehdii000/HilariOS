package io.github.mehdii000.hilarios;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.util.Log;
import java.util.*;

/**
 * Arranging the home screen. The icons shake, can be picked up, and the others make room before you let go.
 * The icon in the hand always has a place in the lists too (the last one that worked), it is only drawn elsewhere. So
 * whatever happens in the middle, nothing gets lost. Everything here needs Scene's lock and belongs to the main thread,
 * except drawing.
 */
final class Edit {
  static final int COLS = 4, ROWS = 7;
  static volatile boolean on;

  /** the list of apps changed meanwhile, so it has to be read again afterwards */
  static volatile boolean stale;

  /**
   * 0 = normal, 1 = shaking; how far the icon in the hand is lifted. Measured from a film of iOS 26: 1.7 degrees, four
   * times a second.
   */
  static final Spring amount = new Spring(.30f, 1), lift = new Spring(.24f, .80f), glow = new Spring(.26f, .85f);
  private static float clock;
  static volatile Scene.Item held, landing, into;
  private static Home.Pad pad;

  static void shake(Canvas c, Scene.Item i, RectF r) {
    double w = 2 * Math.PI * clock;
    float s = amount.x * Scene.IC / Math.max(r.width(), r.height());
    c.rotate((float) (1.7f * s * Math.sin(w * (3.75f + .4f * i.phase) + i.phase * 40)), r.centerX(), r.centerY());
    c.translate(0, (float) (1.3f * amount.x * Math.sin(w * (3.6f + .5f * i.phase) + i.phase * 70)));
  }

  /** Drawn by itself, above everything. */
  static boolean out(Scene.Item i) { return i == held || i == landing; }

  // ---- in and out ---------------------------------------------------------------------------------------------
  /** The status bar is away while arranging, and our own buttons are up there. */
  private static void edges() {
    Gestures g = Gestures.self;
    if (g != null) g.ui.post(g::edges);
  }

  static void start(Home.Pad p) {
    pad = p;
    if (on) return;
    on = true;
    edges();
    clock = 0;
    amount.to = 1;
    Scene.pill.to = 0;
    p.editing(true);
    Log.i("HilariOS", "arranging");
    p.run();
  }

  static void finish() {
    if (!on) return;
    if (held != null) drop();
    on = false;
    edges();
    amount.to = 0;
    int here = page();
    if (Scene.pages.get(here).isEmpty() && Scene.pages.size() > 1) pad.turn(here > 0 ? here - 1 : 1);
    save();
    pad.editing(false);
    Log.i("HilariOS", "arranged");
    pad.run();
  }

  private static int page() { return Math.max(0, Math.min(Scene.pages.size() - 1, Math.round(Scene.pageX / Scene.W))); }

  private static void save() {
    for (List<Scene.Item> l : Scene.pages)
      l.removeIf(i -> i.type == Scene.FOLDER && i.kids.isEmpty() && i != Scene.open);
    Scene.stamp++;
    Scene.built++;
    Layout.save(pad.getContext());
  }

  /**
   * Once the pages stand still: takes empty ones away and has the glass repainted. True if a page before this one
   * went, so the view has to move along.
   */
  static int tidy() {
    if (on || amount.x != 0 || !dirty && !stale) return 0;
    dirty = false;
    int here = page(), before = 0;
    for (int p = Scene.pages.size() - 1; p >= 0; p--)
      if (p != here && Scene.pages.get(p).isEmpty()) {
        Scene.pages.remove(p);
        if (p < here) before++;
      }
    for (List<Scene.Item> l : Scene.pages)
      for (Scene.Item i : l)
        Scene.pane(i, true);
    Scene.stamp++;
    Scene.glaze();
    if (stale) {
      stale = false;
      Context c = Gestures.real(pad.getContext());
      Library.work.execute(() -> Scene.changed(c, null));
    }
    return before;
  }

  private static boolean dirty;

  // ---- places -------------------------------------------------------------------------------------------------
  private static final int CELL = 1, DOCK = 2, KID = 3, INTO = 4;

  private static final class Spot {
    int kind, page, col, row, n;
    Scene.Item at;

    Spot(int kind) { this.kind = kind; }

    boolean same(Spot o) {
      return o != null && kind == o.kind && page == o.page && col == o.col && row == o.row && n == o.n && at == o.at;
    }
  }

  static int cols(Scene.Item i) { return i.type == Scene.APP ? 1 : i.type == Scene.MONTH ? 4 : 2; }

  static int rows(Scene.Item i) { return i.type == Scene.APP ? 1 : 2; }

  private static boolean hits(Scene.Item i, int c, int r, int w, int h) {
    return i.col < c + w && i.col + cols(i) > c && i.row < r + h && i.row + rows(i) > r;
  }

  private static boolean free(List<Scene.Item> page, int c, int r, int w, int h) {
    if (c < 0 || r < 0 || c + w > COLS || r + h > ROWS) return false;
    for (Scene.Item i : page)
      if (hits(i, c, r, w, h)) return false;
    return true;
  }

  /** The free place nearest to here for something this big. Null if there is none. */
  private static int[] near(List<Scene.Item> page, int c, int r, int w, int h) {
    int[] best = null;
    int d = 999;
    for (int y = 0; y + h <= ROWS; y++)
      for (int x = 0; x + w <= COLS; x++) {
        int e = (x - c) * (x - c) + (y - r) * (y - r);
        if (e < d && free(page, x, y, w, h)) {
          d = e;
          best = new int[] {x, y};
        }
      }
    return best;
  }

  /**
   * Puts h at this place of the page and makes room for it. Small icons move up one after the other, like beads,
   * towards the nearest gap; the gap it came from counts as very near. Around something big, everything in the way goes
   * to the nearest free place. False, and nothing changed, if it does not fit. With a list for it, whatever finds no
   * place around something big goes in there instead.
   */
  private static boolean fit(List<Scene.Item> page, Scene.Item h, int c, int r, int gap, List<Scene.Item> over) {
    int w = cols(h), t = rows(h);
    if (c < 0 || r < 0 || c + w > COLS || r + t > ROWS) return false;
    List<Scene.Item> way = new ArrayList<>();
    for (Scene.Item i : page)
      if (hits(i, c, r, w, t)) way.add(i);
    if (!way.isEmpty() && w == 1) {
      if (way.get(0).type != Scene.APP) return false;
      Scene.Item[] in = new Scene.Item[COLS * ROWS];
      boolean[] big = new boolean[COLS * ROWS];
      for (Scene.Item i : page)
        if (i.type == Scene.APP) in[i.row * COLS + i.col] = i;
        else
          for (int y = 0; y < rows(i); y++)
            for (int x = 0; x < cols(i); x++)
              if ((i.row + y) * COLS + i.col + x < big.length) big[(i.row + y) * COLS + i.col + x] = true;
      List<Integer> way2 = new ArrayList<>();
      for (int n = 0; n < big.length; n++)
        if (!big[n]) way2.add(n);
      int me = way2.indexOf(r * COLS + c), to = -1;
      float d = 1e9f;
      for (int n = 0; n < way2.size(); n++)
        if (in[way2.get(n)] == null) {
          float e = Math.abs(n - me) * (way2.get(n) == gap ? .3f : 1) + (n < me ? .1f : 0);
          if (e < d) {
            d = e;
            to = n;
          }
        }
      if (to < 0) return false;
      for (int k = to < me ? -1 : 1, n = me + k; n != to; n += k)
        if (in[way2.get(n)] == null) {
          to = n;
          break;
        }
      for (int n = to; n != me; n += to < me ? 1 : -1) {
        Scene.Item i = in[way2.get(n + (to < me ? 1 : -1))];
        i.col = way2.get(n) % COLS;
        i.row = way2.get(n) / COLS;
      }
    } else if (!way.isEmpty()) {
      List<Scene.Item> now = new ArrayList<>(page);
      now.removeAll(way);
      int hc = h.col, hr = h.row;
      h.col = c;
      h.row = r;
      now.add(h);
      way.sort((p, q) -> cols(q) != cols(p) ? cols(q) - cols(p) : (p.row - q.row) * COLS + p.col - q.col);
      Map<Scene.Item, int[]> to = new LinkedHashMap<>();
      Map<Scene.Item, int[]> was = new HashMap<>();
      boolean ok = true;
      for (Scene.Item i : way) {
        int[] s = near(now, i.col, i.row, cols(i), rows(i));
        if (s == null && over != null) {
          over.add(i);
          continue;
        }
        if (s == null) {
          ok = false;
          break;
        }
        was.put(i, new int[] {i.col, i.row});
        i.col = s[0];
        i.row = s[1];
        now.add(i);
      }
      if (!ok) {
        was.forEach((i, s) -> {
          i.col = s[0];
          i.row = s[1];
        });
        h.col = hc;
        h.row = hr;
        return false;
      }
    }
    h.col = c;
    h.row = r;
    return true;
  }

  /** Puts h on this page for good. On a full page the last icon moves on to the next one, as on an iPhone. */
  private static boolean seat(int p, Scene.Item h, int c, int r, int gap) {
    List<Scene.Item> l = Scene.pages.get(p), over = new ArrayList<>();
    if (fit(l, h, c, r, gap, null)) {
      l.add(h);
      return true;
    }
    if (cols(h) == 1) {
      Scene.Item last = null;
      for (Scene.Item i : l)
        if (i.type == Scene.APP && (last == null || i.row * COLS + i.col > last.row * COLS + last.col)) last = i;
      if (last == null) return false;
      l.remove(last);
      if (!fit(l, h, c, r, -1, null)) {
        l.add(last);
        return false;
      }
      over.add(last);
    } else {
      if (!fit(l, h, c, r, -1, over)) return false;
      l.removeAll(over);
    }
    l.add(h);
    for (Scene.Item i : over)
      for (int q = p + 1;; q++) {
        if (q >= Scene.pages.size()) Scene.pages.add(new ArrayList<>());
        int[] s = near(Scene.pages.get(q), 0, 0, cols(i), rows(i));
        if (s == null) continue;
        i.col = s[0];
        i.row = s[1];
        Scene.pages.get(q).add(i);
        break;
      }
    return true;
  }

  /** Everything where it was when the icon was picked up, without that icon. */
  private static List<List<Scene.Item>> pages;
  private static List<Scene.Item> dock, kids;
  private static Scene.Item from;
  private static final Map<Scene.Item, int[]> cells = new IdentityHashMap<>();
  private static Spot home, at, want;
  private static long since, edge;
  private static int gap, gapPage;

  private static void remember() {
    pages = new ArrayList<>();
    cells.clear();
    for (List<Scene.Item> l : Scene.pages) {
      List<Scene.Item> k = new ArrayList<>(l);
      k.remove(held);
      pages.add(k);
      for (Scene.Item i : k)
        cells.put(i, new int[] {i.col, i.row});
    }
    dock = new ArrayList<>(Scene.dock);
    dock.remove(held);
    kids = from == null ? null : new ArrayList<>(from.kids);
    if (kids != null) kids.remove(held);
  }

  private static void restore() {
    while (pages.size() < Scene.pages.size())
      pages.add(new ArrayList<>());
    for (int p = 0; p < pages.size(); p++) {
      Scene.pages.get(p).clear();
      Scene.pages.get(p).addAll(pages.get(p));
    }
    cells.forEach((i, s) -> {
      i.col = s[0];
      i.row = s[1];
    });
    Scene.dock.clear();
    Scene.dock.addAll(dock);
    if (from != null) {
      from.kids.clear();
      from.kids.addAll(kids);
    }
    held.dock = false;
    count();
  }

  private static void count() {
    for (int n = 0; n < Scene.dock.size(); n++) {
      Scene.dock.get(n).col = n;
      Scene.dock.get(n).row = 0;
      Scene.dock.get(n).dock = true;
    }
  }

  private static boolean put(Spot s) {
    switch (s.kind) {
      case CELL:
        return seat(s.page, held, s.col, s.row, s.page == gapPage ? gap : -1);
      case DOCK:
        if (Scene.dock.size() >= 4) return false;
        Scene.dock.add(Math.min(s.n, Scene.dock.size()), held);
        count();
        return true;
      case KID:
        from.kids.add(Math.min(s.n, from.kids.size()), held);
        return true;
      default:
        return put(home);
    } // over a folder or another app: it waits at home while the hand holds it there
  }

  private static boolean apply(Spot s) {
    boolean[] ok = {true};
    moving(() -> {
      restore();
      if (!put(s)) {
        ok[0] = false;
        restore();
        put(at);
      }
    });
    into = ok[0] && s.kind == INTO ? s.at : null;
    if (into != null) {
      glow.set(0);
      glow.to = 1;
      pad.tick();
    }
    if (ok[0]) at = s;
    return ok[0];
  }

  /** Changes something and lets everything glide from where it was. */
  private static void moving(Runnable change) {
    Map<Scene.Item, float[]> was = spots(true);
    change.run();
    Map<Scene.Item, float[]> now = spots(false);
    now.forEach((i, b) -> {
      float[] a = was.get(i);
      if (i == held || i == landing || a == null) return;
      float x = a[0] - b[0], y = a[1] - b[1];
      if (x == 0 && y == 0) return;
      if (i.mx == null) {
        i.mx = new Spring(.36f, .86f);
        i.my = new Spring(.36f, .86f);
        going.add(i);
      }
      i.mx.x = x;
      i.my.x = y;
      Scene.pane(i, false);
    });
    dirty = true;
    Scene.stamp++;
  }

  private static Map<Scene.Item, float[]> spots(boolean seen) {
    Map<Scene.Item, float[]> m = new IdentityHashMap<>();
    RectF r = new RectF();
    for (int p = 0; p < Scene.pages.size(); p++)
      for (Scene.Item i : Scene.pages.get(p)) {
        Scene.place(i, p, r);
        m.put(i, spot(i, r, seen));
      }
    for (Scene.Item i : Scene.dock) {
      Scene.place(i, 0, r);
      m.put(i, spot(i, r, seen));
    }
    Scene.Item f = Scene.open;
    if (f != null && !f.lib)
      for (int n = 0; n < f.kids.size(); n++) {
        Scene.inSheet(f, n, r);
        m.put(f.kids.get(n), spot(f.kids.get(n), r, seen));
      }
    return m;
  }

  private static float[] spot(Scene.Item i, RectF r, boolean seen) {
    return new float[] {r.left + (seen && i.mx != null ? i.mx.x : 0), r.top + (seen && i.my != null ? i.my.x : 0)};
  }

  private static final List<Scene.Item> going = new ArrayList<>();

  // ---- the icon in the hand -------------------------------------------------------------------------------------
  private static float fx, fy, gx, gy;
  private static final Spring lx = new Spring(.32f, .86f), ly = new Spring(.32f, .86f), ls = new Spring(.32f, .9f);

  /** r = where it is drawn now. x, y = the finger. */
  static void take(Scene.Item i, RectF r, float x, float y) {
    if (held != null) return;
    landing = null;
    from = null;
    home = null;
    for (int p = 0; p < Scene.pages.size(); p++) {
      if (Scene.pages.get(p).contains(i)) {
        home = new Spot(CELL);
        home.page = p;
        home.col = i.col;
        home.row = i.row;
      }
      for (Scene.Item f : Scene.pages.get(p)) {
        int n = f.kids.indexOf(i);
        if (n >= 0) {
          home = new Spot(KID);
          home.n = n;
          from = f;
        }
      }
    }
    int d = Scene.dock.indexOf(i);
    if (d >= 0) {
      home = new Spot(DOCK);
      home.n = d;
    }
    if (home == null) return;
    held = i;
    gapPage = home.kind == CELL ? home.page : -1;
    gap = home.kind == CELL ? home.row * COLS + home.col : -1;
    at = home;
    want = null;
    edge = 0;
    i.press.set(0);
    if (i.mx != null) {
      i.mx = i.my = null;
    }
    fx = x;
    fy = y;
    gx = r.centerX() - x;
    gy = r.centerY() - y;
    ls.set(r.width() / Scene.wide(i));
    ls.to = 1;
    lift.set(0);
    lift.to = 1;
    dirty = true;
    remember();
    Scene.stamp++;
    pad.run();
  }

  static void drag(float x, float y) {
    fx = x;
    fy = y;
  }

  private static float cx() { return fx + gx; }

  private static float cy() { return fy + gy; }

  private static boolean inside() { return Scene.open != null && Scene.open == from && Scene.fold.to > 0; }

  /** What letting go here would mean. Null = nothing new. */
  private static Spot aim() {
    float x = cx(), y = cy();
    RectF r = new RectF();
    if (inside()) {
      Scene.sheet(from, r);
      r.inset(-30, -30);
      if (!r.contains(x, y)) return null;
      Spot s = new Spot(KID);
      float d = 1e9f;
      for (int n = 0; n < from.kids.size(); n++) {
        Scene.inSheet(from, n, r);
        float e = (float) Math.hypot(r.centerX() - x, r.centerY() - y);
        if (e < d) {
          d = e;
          s.n = n;
        }
      }
      return s;
    }
    if (Scene.open != null) return null;
    int full = dock.size() + 1;
    if (y > Scene.DOCK_T - 50) {
      if (held.type != Scene.APP || full > 4) return null;
      Spot s = new Spot(DOCK);
      s.n = Math.max(
          0, Math.min(full - 1, Math.round((x - Scene.IC / 2f - Scene.DOCK_X) / Scene.DOCK_P - (4 - full) / 2f)));
      return s;
    }
    int p = Math.round(Scene.pageX / Scene.W);
    if (p < 0 || p >= Scene.pages.size() || Math.abs(Scene.pageX - p * Scene.W) > 40) return null;
    int c = Math.max(0, Math.min(COLS - cols(held), Math.round((x - Scene.wide(held) / 2f - Scene.X0) / Scene.P))),
        l = Math.max(0, Math.min(ROWS - rows(held), Math.round((y - Scene.big(held) / 2f - Scene.Y0) / Scene.P)));
    if (held.type == Scene.APP)
      for (Scene.Item i : p < pages.size() ? pages.get(p) : List.<Scene.Item>of()) {
        int[] b = cells.get(i);
        if (c < b[0] || c >= b[0] + cols(i) || l < b[1] || l >= b[1] + rows(i)) continue;
        Spot s = new Spot(INTO);
        s.page = p;
        s.at = i;
        if (i.type == Scene.FOLDER) return s;
        if (i.type != Scene.APP) return null;
        boolean made = at.kind == CELL && at.page == p && at.col == c && at.row == l;
        if (!made
            && Math.hypot(Scene.X0 + Scene.P * c + Scene.IC / 2f - x, Scene.Y0 + Scene.P * l + Scene.IC / 2f - y) < 58)
          return s;
      } // right on top of another app = both into a folder; once the others have made room it is simply this place
    Spot s = new Spot(CELL);
    s.page = p;
    s.col = c;
    s.row = l;
    return s;
  }

  private static void hover() {
    long t = SystemClock.uptimeMillis();
    if (inside()) {
      RectF r = new RectF();
      Scene.sheet(from, r);
      r.inset(-40, -40);
      if (r.contains(cx(), cy())) edge = 0;
      else if (edge == 0) edge = t;
      else if (t - edge > 260) {
        edge = 0;
        want = null;
        pad.close();
      }
    } // out of the folder
    else if (Scene.open == null) {
      int p = page(), to = fx < 42 ? p - 1 : fx > Scene.W - 42 ? p + 1 : p;
      if (to == p || to < 0) edge = 0;
      else if (edge == 0) edge = t;
      else if (t - edge > 620) {
        edge = t + 250;
        if (to < Scene.pages.size() || !alone(p) && Scene.pages.size() < 9) {
          if (to >= Scene.pages.size()) {
            Scene.pages.add(new ArrayList<>());
            Scene.stamp++;
          }
          pad.turn(to);
          want = null;
        }
      }
    }
    Spot s = aim();
    if (s == null) {
      want = null;
      if (into != null) {
        into = null;
        at = home;
      }
      return;
    }
    if (s.same(at)) {
      want = null;
      return;
    }
    if (!s.same(want)) {
      if (into != null) {
        into = null;
        at = home;
      }
      want = s;
      since = t;
      return;
    }
    boolean taken =
        s.kind == CELL && !free(s.page < pages.size() ? rest(s.page) : List.of(), s.col, s.row, cols(held), rows(held));
    if (t - since > (s.kind == INTO ? s.at.type == Scene.APP ? 330 : 140 : taken ? 170 : 40)) {
      if (!apply(s)) since = t + 100000;
      else want = null;
    }
  }

  private static List<Scene.Item> rest(int p) {
    List<Scene.Item> l = new ArrayList<>(Scene.pages.get(p));
    l.remove(held);
    return l;
  }

  private static boolean alone(int p) { return rest(p).isEmpty(); }

  /** The touch was cut off, by a second finger or a call: back to where it was. */
  static void cancel() {
    if (held == null) return;
    into = null;
    want = null;
    if (!home.same(at)) apply(home);
    drop();
  }

  static void drop() {
    if (held == null) return;
    if (want != null && want.kind != INTO && since < SystemClock.uptimeMillis()) apply(want);
    Scene.Item h = held, f = into;
    RectF r = new RectF();
    hand(r);
    if (f != null) join(f, h);
    boolean kid = at.kind == KID || f != null && f.type == Scene.FOLDER;
    if (h.type == Scene.APP) h.text = Scene.text(h.label, holder(h) != null ? Scene.INSIDE : 250);
    into = null;
    held = null;
    from = null;
    want = null;
    landing = h;
    lx.set(r.centerX());
    ly.set(r.centerY());
    ls.set(r.width() / Scene.wide(h));
    lift.to = 0;
    if (Scene.open != null && Scene.open.kids.isEmpty()) pad.close();
    save();
    pad.tap();
    Log.i("HilariOS",
        "dropped "
            + (f != null              ? "into a folder"
                    : at.kind == DOCK ? "in the dock at " + h.col
                    : kid             ? "in the folder"
                                      : "at " + at.page + " " + h.col + " " + h.row));
    pages = null;
    dock = kids = null;
    cells.clear();
    home = at = null;
    pad.run();
  }

  /** Two apps make a folder; it needs four places. */
  private static void join(Scene.Item f, Scene.Item h) {
    if (f.type == Scene.FOLDER) {
      moving(() -> {
        restore();
        f.kids.add(h);
      });
      return;
    }
    moving(() -> {
      restore();
      for (int q = 0; q < Scene.pages.size(); q++)
        if (Scene.pages.get(q).remove(f)) {
          List<Scene.Item> l = Scene.pages.get(q);
          Scene.Item n = new Scene.Item();
          n.type = Scene.FOLDER;
          n.label = Library.kind(f, h);
          n.text = Scene.text(n.label);
          int c = Math.min(f.col, COLS - 2), r = Math.min(f.row, ROWS - 2);
          if (!seat(q, n, c, r, -1)) {
            l.add(f);
            put(home);
            return;
          }
          f.text = Scene.text(f.label, Scene.INSIDE);
          n.kids.add(f);
          n.kids.add(h);
          return;
        }
    });
  }

  private static Scene.Item holder(Scene.Item k) {
    for (List<Scene.Item> l : Scene.pages)
      for (Scene.Item i : l)
        if (i.kids.contains(k)) return i;
    return null;
  }

  // ---- taking away, adding ----------------------------------------------------------------------------------------
  static void remove(Scene.Item i) {
    if (held != null) drop();
    landing = null;
    moving(() -> {
      for (List<Scene.Item> l : Scene.pages) {
        l.remove(i);
        for (Scene.Item f : l)
          f.kids.remove(i);
      }
      Scene.dock.remove(i);
      count();
    });
    if (Scene.open != null && (Scene.open == i || !Scene.open.lib && Scene.open.kids.isEmpty())) pad.close();
    save();
    pad.run();
  }

  /** An app was removed from the phone while everything shakes. */
  static void gone(String pkg) {
    stale = true;
    List<Scene.Item> l = new ArrayList<>();
    for (List<Scene.Item> p : Scene.pages)
      for (Scene.Item i : p) {
        l.add(i);
        l.addAll(i.kids);
      }
    l.addAll(Scene.dock);
    for (Scene.Item i : l)
      if (i.cn != null && i.type == Scene.APP && i.cn.getPackageName().equals(pkg)) remove(i);
  }

  static boolean has(int type) {
    for (List<Scene.Item> l : Scene.pages)
      for (Scene.Item i : l)
        if (i.type == type) return true;
    return false;
  }

  static boolean hasLamp() {
    for (Scene.Item i : Scene.dock)
      if (Scene.isLamp(i)) return true;
    for (List<Scene.Item> l : Scene.pages)
      for (Scene.Item i : l) {
        if (Scene.isLamp(i)) return true;
        for (Scene.Item k : i.kids)
          if (Scene.isLamp(k)) return true;
      }
    return false;
  }

  /** Puts something new on the page in view, or on the next one that has room, or on a new page. Returns that page. */
  static int add(Home.Pad p, Scene.Item i) {
    pad = p;
    int start = Math.min(page(), Scene.pages.size() - 1);
    if (Library.here()) start = Scene.pages.size() - 1;
    int[] s = null;
    int to = start;
    for (; to < Scene.pages.size(); to++)
      if ((s = near(Scene.pages.get(to), 0, 0, cols(i), rows(i))) != null) break;
    if (s == null) {
      Scene.pages.add(new ArrayList<>());
      s = new int[] {0, 0};
    }
    i.col = s[0];
    i.row = s[1];
    Scene.pages.get(to).add(i);
    i.press.set(-9);
    i.press.to = 0;
    fresh.add(i);
    dirty = true;
    Scene.unread();
    save();
    p.run();
    return to;
  }

  private static final List<Scene.Item> fresh = new ArrayList<>();

  static void rename(Scene.Item f, String name) {
    name = name.replaceAll("\\s+", " ").trim();
    if (name.isEmpty() || name.equals(f.label)) return;
    f.label = name;
    f.text = Scene.text(name);
    dirty = true;
    save();
  }

  // ---- motion and drawing -------------------------------------------------------------------------------------------
  static boolean step(float dt) {
    boolean busy = on;
    if (on && Scene.open == null && held == null)
      for (List<Scene.Item> l : Scene.pages)
        l.removeIf(i -> i.type == Scene.FOLDER && i.kids.isEmpty());
    if (on || amount.x != 0) {
      clock += dt;
      amount.step(dt);
      busy |= !amount.rest(.002f);
    }
    if (held != null) {
      hover();
      lift.step(dt);
      ls.step(dt);
      glow.step(dt);
    }
    if (!going.isEmpty()) {
      busy = true;
      going.removeIf(i -> {
        if (i.mx == null) return true;
        i.mx.step(dt);
        i.my.step(dt);
        if (!(i.mx.rest(.3f) & i.my.rest(.3f))) return false;
        i.mx = i.my = null;
        Scene.pane(i, true);
        return true;
      });
    }
    if (!fresh.isEmpty()) {
      busy = true;
      fresh.removeIf(i -> {
        i.press.step(dt);
        return i.press.rest(.02f);
      });
    }
    if (landing != null) {
      busy = true;
      RectF r = new RectF();
      if (!seat(landing, r)) landing = null;
      else {
        lx.to = r.centerX();
        ly.to = r.centerY();
        ls.to = r.width() / Scene.wide(landing);
        lx.step(dt);
        ly.step(dt);
        ls.step(dt);
        lift.step(dt);
        if (lx.rest(.4f) & ly.rest(.4f) & ls.rest(.002f) & lift.rest(.01f)) {
          Scene.pane(landing, true);
          landing = null;
        }
      }
    }
    return busy;
  }

  /** Where something belongs now. */
  private static boolean seat(Scene.Item i, RectF o) {
    if (Scene.dock.contains(i)) {
      Scene.place(i, 0, o);
      return true;
    }
    for (int p = 0; p < Scene.pages.size(); p++)
      for (Scene.Item f : Scene.pages.get(p)) {
        if (f == i) {
          Scene.place(i, p, o);
          return true;
        }
        int n = f.kids.indexOf(i);
        if (n < 0) continue;
        if (Scene.open == f && Scene.fold.to > 0) {
          Scene.inSheet(f, n, o);
          return true;
        }
        RectF t = new RectF();
        Scene.place(f, p, t);
        Scene.inTile(t, Math.min(n, 6), f.kids.size(), o);
        return true;
      }
    return false;
  }

  private static void hand(RectF o) {
    Scene.Item i = held != null ? held : landing;
    float s = ls.x * (1 + (i.type == Scene.APP ? .11f : .035f) * lift.x), x = held != null ? cx() : lx.x,
          y = held != null ? cy() : ly.x, w = Scene.wide(i) * s / 2, h = Scene.big(i) * s / 2;
    o.set(x - w, y - h, x + w, y + h);
  }

  /** Behind an app that is about to become a folder, and around a folder that is about to get one more. */
  static void ring(Canvas c, RectF r, float a) {
    float g = Scene.cl(glow.x);
    if (into.type == Scene.APP) {
      RectF o = new RectF(r);
      o.inset(-30 * g, -30 * g);
      Glass.panel(c, o, 58, Glass.CLEAR, a * g);
    } else {
      r.inset(-14 * g, -14 * g);
    }
  }

  private static final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
  private static final RectF box = new RectF(), pill = new RectF();

  /** The button that takes it away. */
  static void minus(Canvas c, RectF r, float a) {
    float s = Scene.cl(amount.x) * a;
    if (s < .02f) return;
    float x = r.left + 8, y = r.top + 10, k = .4f + .6f * s;
    p.setStyle(Paint.Style.FILL);
    p.setColor(0xFFDCDAE0);
    p.setAlpha(Math.round(235 * s));
    c.drawCircle(x, y, 34 * k, p);
    p.setColor(0xFF24252C);
    p.setAlpha(Math.round(255 * s));
    c.drawRoundRect(x - 16 * k, y - 2.4f * k, x + 16 * k, y + 2.4f * k, 2.4f, 2.4f, p);
  }

  /** What the minus under this finger belongs to. */
  static Scene.Item minusAt(float x, float y) {
    RectF r = new RectF();
    if (Scene.open != null) {
      for (int n = 0; n < Scene.open.kids.size(); n++) {
        Scene.inSheet(Scene.open, n, r);
        if (Math.hypot(x - r.left - 8, y - r.top - 10) < 52) return Scene.open.kids.get(n);
      }
      return null;
    }
    int q = page();
    for (Scene.Item i : Scene.pages.get(q)) {
      Scene.place(i, q, r);
      if (Math.hypot(x - r.left - 8, y - r.top - 10) < 52) return i;
    }
    for (Scene.Item i : Scene.dock) {
      Scene.place(i, 0, r);
      if (Math.hypot(x - r.left - 8, y - r.top - 10) < 52) return i;
    }
    return null;
  }

  /** 0 = none, 1 = Edit at the left, 2 = Done at the right. */
  static int button(float x, float y) {
    return y > Scene.Y0 - 18 || Scene.open != null ? 0 : x < 330 ? 1 : x > Scene.W - 330 ? 2 : 0;
  }

  static void button(int n, RectF o) {
    float t = Math.max(10, Math.min(38, Scene.Y0 - 110)); /* the first row begins higher on a short screen */
    if (n == 1) o.set(Scene.X0, t, Scene.X0 + 178, t + 76);
    else o.set(Scene.W - Scene.X0 - 178, t, Scene.W - Scene.X0, t + 76);
  }

  /** Around the name of an open folder, to show that it can be changed. */
  static void titleBox(Canvas c, float w, float y, float a) {
    float s = Scene.cl(amount.x) * a;
    w = Math.max(w, 300) / 2 + 54;
    box.set(Scene.W / 2f - w, y - 88, Scene.W / 2f + w, y + 36);
    if (s > .01f) Glass.panel(c, box, 62, Glass.CLEAR, s, .8f);
  }

  static boolean onTitle(float x, float y) {
    if (Scene.open == null || Scene.open.lib) return false;
    float t = Scene.titleY(Scene.open);
    return y > t - 110 && y < t + 60 && Math.abs(x - Scene.W / 2f) < 420;
  }

  /** Above everything on the home screen: the buttons at the top and the icon in the hand. */
  static void over(Canvas c) {
    float a = Scene.cl(amount.x) * (1 - Scene.cl(Scene.fold.x * 2)) * (1 - Library.near());
    if (a > .01f)
      for (int n = 1; n < 3; n++) {
        button(n, pill);
        Glass.panel(c, pill, 38, Glass.REGULAR, a);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Scene.semi);
        p.setTextSize(43);
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(0xFFFFF7EC);
        p.setAlpha(Math.round(255 * a));
        c.drawText(n == 1 ? "Edit" : "Done", pill.centerX(), pill.centerY() + 15.5f, p);
      }
    Scene.Item i = held != null ? held : landing;
    if (i == null) return;
    hand(box);
    if (box.right < -60 || box.left > Scene.W + 60) return;
    Scene.body(c, i, box, 1, i.dock || held != null || holder(i) != null ? 0 : 1 - Scene.cl(lift.x), null, false);
  }

  /** Nothing shakes any more, at once: a picture is taken. */
  static void rest() {
    if (!on) amount.set(0);
  }

  /** That home screen is gone for good. */
  static void forget(Home.Pad p) {
    if (pad == p) {
      on = false;
      amount.set(0);
      held = landing = into = null;
      pad = null;
    }
  }

  private Edit() {}
}

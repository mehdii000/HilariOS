package io.github.mehdii000.hilarios;

import android.util.Log;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * Where everything in the control centre is: four columns, eight rows, gaps allowed. Only numbers, no drawing;
 * Arrange.java changes it, Control.java shows it, Module.java says what there is. Kept in the file "control": one line
 * each, "name column row width height". What this version does not know is left out, so an older or newer build can
 * read it too.
 */
final class Grid {
  static final int COLS = 4, ROWS = 8;

  /** m = what is there, c and r = its upper left cell. */
  static final class Place {
    final Module m;
    int c, r, w, h;

    Place(Module m, int c, int r, int w, int h) {
      this.m = m;
      this.c = c;
      this.r = r;
      this.w = w;
      this.h = h;
    }

    Place copy() { return new Place(m, c, r, w, h); }

    boolean meets(int c, int r, int w, int h) {
      return this.c < c + w && c < this.c + this.w && this.r < r + h && r < this.r + this.h;
    }
  }

  /** As it comes, measured on Apple's own first page. */
  private static final String FIRST =
      "links 0 0 2 2\nmusic 2 0 2 2\nturn 0 2 1 1\nbell 1 2 1 1\nlight 2 2 1 2\nsound 3 2 1 2\nmoon 0 3 2 1\ntorch 0 4 "
      + "1 1\ntimer 1 4 1 1\ncalc 2 4 1 1\ncamera 3 4 1 1\ncalls 0 5 2 1\nsaver 2 5 1 1\nscan 3 5 1 1";

  /** Changed on the motion thread. Never in place, always replaced. */
  volatile List<Place> all = read(FIRST);

  Place of(int n) {
    for (Place p : all)
      if (p.m.n == n) return p;
    return null;
  }

  boolean has(int n) { return of(n) != null; }

  static Place at(List<Place> l, Module m) {
    for (Place p : l)
      if (p.m == m) return p;
    return null;
  }

  static boolean free(List<Place> l, Module but, int c, int r, int w, int h) {
    if (c < 0 || r < 0 || c > COLS - w || r > ROWS - h) return false;
    for (Place p : l)
      if (p.m != but && p.meets(c, r, w, h)) return false;
    return true;
  }

  /**
   * The nearest free cell for something of this size. To the right and down counts as nearer than up, the way one
   * reads. null = there is no room.
   */
  static int[] near(List<Place> l, Module but, int c, int r, int w, int h) {
    int[] best = null;
    float d = 1e9f;
    for (int y = 0; y + h <= ROWS; y++)
      for (int x = 0; x + w <= COLS; x++) {
        float e = Math.abs(x - c) + Math.abs(y - r) + (y < r || y == r && x < c ? .5f : 0);
        if (e < d && free(l, but, x, y, w, h)) {
          d = e;
          best = new int[] {x, y};
        }
      }
    return best;
  }

  /**
   * The same arrangement with this one there, and whatever was in its way moved to the nearest free cells. Always
   * worked out from how it was before the finger came, so everything goes back when the finger does. null = there is no
   * room.
   */
  static List<Place> with(List<Place> old, Module m, int c, int r, int w, int h) {
    c = Math.max(0, Math.min(COLS - w, c));
    r = Math.max(0, Math.min(ROWS - h, r));
    List<Place> l = new ArrayList<>(), move = new ArrayList<>();
    for (Place p : old) {
      if (p.m == m) continue;
      if (p.meets(c, r, w, h)) move.add(p);
      else l.add(p);
    }
    Place mine = new Place(m, c, r, w, h);
    l.add(mine);
    move.sort((a, b)
                  -> b.w * b.h != a.w * a.h ? b.w * b.h - a.w * a.h
            : a.r != b.r                    ? a.r - b.r
                                            : a.c - b.c); /* the big ones first, they are harder to place */
    for (Place p : move) {
      int[] x = near(l, null, p.c, p.r, p.w, p.h);
      if (x == null) return null;
      l.add(new Place(p.m, x[0], x[1], p.w, p.h));
    }
    return l;
  }

  static List<Place> without(List<Place> old, Module m) {
    List<Place> l = new ArrayList<>(old);
    l.removeIf(p -> p.m == m);
    return l;
  }

  /** The block with the first four, or each of them alone: never both, they are the same buttons. */
  private static boolean twice(Module a, Module b) {
    return a.n == Control.LINKS && b.n <= Control.BLUE || b.n == Control.LINKS && a.n <= Control.BLUE;
  }

  /** Something new, at the first place it fits; small if there is no room for its usual size. */
  static List<Place> plus(List<Place> all, Module m) {
    List<Place> old = new ArrayList<>(all);
    old.removeIf(p -> twice(p.m, m));
    for (int k = 0; k < 2; k++) {
      int w = k == 0 ? m.w : 1, h = k == 0 ? m.h : 1;
      if (k == 1 && (m.kind != Module.BUTTON || m.w * m.h == 1)) break;
      for (int r = 0; r + h <= ROWS; r++)
        for (int c = 0; c + w <= COLS; c++)
          if (free(old, m, c, r, w, h)) {
            List<Place> l = without(old, m);
            l.add(new Place(m, c, r, w, h));
            return l;
          }
    }
    return null;
  }

  /**
   * Sideways the first four rows are on the left and the others beside them. What lies across that line goes to a free
   * place on one of the two sides; if there is none, everything moves up.
   */
  List<Place> wide() {
    List<Place> l = new ArrayList<>(), over = new ArrayList<>();
    for (Place p : all)
      if (across(p.r, p.h)) over.add(p);
      else l.add(p);
    if (over.isEmpty()) return all;
    for (Place p : over)
      if (!side(l, p)) {
        l.clear();
        break;
      }
    if (!l.isEmpty()) return l;
    List<Place> best = l;
    for (int way = 0; way < 2; way++) {
      int v = way;
      over = new ArrayList<>(all);
      over.sort((a, b) -> {
        int x = v == 0 ? b.w * b.h - a.w * a.h : b.h != a.h ? b.h - a.h : b.w - a.w;
        return x != 0 ? x : a.r != b.r ? a.r - b.r : a.c - b.c;
      });
      l = new ArrayList<>();
      for (Place p : over)
        if (!side(l, p) && p.m.kind == Module.BUTTON) side(l, new Place(p.m, p.c, p.r, 1, 1));
      if (l.size() > best.size()) best = l;
      if (best.size() == all.size()) break;
    }
    return best; /* the big ones first, or the high ones; what still finds no place gets small */
  }

  private static boolean across(int r, int h) { return r < 4 && r + h > 4; }

  private static boolean side(List<Place> l, Place p) {
    for (int r = 0; r + p.h <= ROWS; r++)
      if (!across(r, p.h))
        for (int c = 0; c + p.w <= COLS; c++)
          if (free(l, null, c, r, p.w, p.h)) {
            l.add(new Place(p.m, c, r, p.w, p.h));
            return true;
          }
    return false;
  }

  static List<Place> first() { return read(FIRST); }

  /**
   * Motion thread, because apps get their numbers here. Lines that make no sense are left out, nothing at all in it
   * means nothing at all.
   */
  static List<Place> read(String s) {
    List<Place> l = new ArrayList<>();
    Module.tidy(s);
    for (String x : s.split("\n"))
      try {
        String[] v = x.trim().split(" ");
        if (v.length != 5) continue;
        int c = Integer.parseInt(v[1]), r = Integer.parseInt(v[2]), w = Integer.parseInt(v[3]),
            h = Integer.parseInt(v[4]);
        if (!free(l, null, c, r, 1, 1)) continue;
        Module m = Module.of(v[0]);
        if (m == null || at(l, m) != null || l.stream().anyMatch(p -> twice(p.m, m))) continue;
        if (!m.fits(w, h)) {
          w = m.w;
          h = m.h;
        }
        if (free(l, null, c, r, w, h)) l.add(new Place(m, c, r, w, h));
      } catch (NumberFormatException e) {
      }
    return l.isEmpty() && !s.isBlank() ? first() : l;
  }

  private volatile File kept;
  private volatile long seen;
  private long at;

  /** Slow thread. null = nothing new since the last one that was taken. */
  String load(File dir) {
    if (dir == null) return null;
    File f = kept = new File(dir, "control");
    long t = f.exists() ? f.lastModified() : 1;
    if (t == seen) return null;
    at = t;
    if (t == 1) return FIRST;
    try {
      return new String(Files.readAllBytes(f.toPath()));
    } catch (IOException e) {
      Log.w("HilariOS", "arrangement of the control centre", e);
      return null;
    }
  }

  /** Slow thread: that one is on the panel now. */
  void taken() { seen = at; }

  /** Slow thread. Written beside it and then moved, so that it is never half there. */
  void save(List<Place> l) {
    File to = kept;
    if (to == null) return;
    StringBuilder s = new StringBuilder();
    for (Place p : l)
      s.append(p.m.key)
          .append(' ')
          .append(p.c)
          .append(' ')
          .append(p.r)
          .append(' ')
          .append(p.w)
          .append(' ')
          .append(p.h)
          .append('\n');
    File f = new File(to.getPath() + ".new");
    try {
      Files.write(f.toPath(), s.toString().getBytes());
      Files.move(f.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
      seen = to.lastModified();
    } catch (IOException e) {
      Log.w("HilariOS", "arrangement not kept", e);
    }
  }
}

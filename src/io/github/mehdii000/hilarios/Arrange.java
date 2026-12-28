package io.github.mehdii000.hilarios;

import android.graphics.*;
import android.os.SystemClock;
import android.util.Log;
import java.util.*;

/**
 * Arranging the control centre: with the plus at the top, or a longer touch on a free place (never next to a button,
 * see Control.meant). The minus takes something away, a finger moves it, the arc in its corner makes it bigger or
 * smaller, and "Add a Control" shows everything else there is (Module.java) and all apps. Measured on Apple's pictures.
 * Everything on the motion thread, like Control, which owns the window; where things are is worked out in Grid.java.
 * Every change is kept at once.
 */
final class Arrange {
  private final Control c;
  private final Gestures g;
  /** 0..1, how far the panel is in being arranged */
  final Spring on = new Spring(.30f, 1);
  private final Spring sheet = new Spring(.44f, .88f), lifted = new Spring(.26f, .66f), add = new Spring(.24f, .6f),
                       note = new Spring(.24f, 1);

  Arrange(Control c) {
    this.c = c;
    g = c.g;
  }

  boolean up() { return on.to > .5f; }

  private boolean gallery() { return sheet.to > .5f; }

  void open() {
    if (up()) return;
    on.to = 1;
    finger = NONE;
    g.tap(Buzz.FIRM);
    g.stage.cool();
    Log.i("HilariOS", "control centre: arranging");
    c.go();
  }

  /** The finger that opened it is still down, and means nothing more. */
  void carry() { finger = SPENT; }

  void close() {
    put();
    on.to = sheet.to = 0;
    c.go();
  }

  void reset() {
    boolean was = trying();
    undo();
    held = -1;
    List<Grid.Place> l = c.grid.all;
    for (Grid.Place p : l)
      if (c.tiles[p.m.n].here.to == 0) l = Grid.without(l, p.m);
    if (was || l != c.grid.all) {
      c.grid.all = l;
      keep();
    } /* taken away, but it was still shrinking */
    free(l);
    g.ui.removeCallbacks(quiet);
    on.set(0);
    sheet.set(0);
    lifted.set(0);
    note.set(0);
    finger = NONE;
    which = null;
    hit = null;
    things.clear();
  }

  boolean step(float dt) {
    boolean more = false;
    for (Spring s : springs) {
      s.step(dt);
      more |= !s.rest(.0012f);
    }
    more |= sc.step(dt);
    for (Thing t : things) {
      t.press.step(dt);
      more |= !t.press.rest(.004f);
    }
    List<Grid.Place> gone = null;
    for (Grid.Place p : c.grid.all) {
      Control.Tile t = c.tiles[p.m.n];
      if (t.here.x == t.here.to) continue;
      t.here.step(dt);
      more |= !t.here.rest(.004f);
      if (t.here.to == 0 && t.here.x < .04f) {
        if (gone == null) gone = new ArrayList<>();
        gone.add(p);
      }
    }
    if (gone != null) {
      List<Grid.Place> l = c.grid.all;
      for (Grid.Place p : gone) {
        l = Grid.without(l, p.m);
        c.tiles[p.m.n].here.set(1);
      }
      set(l);
      keep();
    }
    if (sheet.to == 0 && sheet.x < .003f && !things.isEmpty()) things.clear();
    return more;
  }

  private final Spring[] springs = {on, sheet, lifted, add, note};

  private void set(List<Grid.Place> l) {
    c.grid.all = l;
    Module.tidy(l);
    c.spread(false);
    c.go();
  }

  /** Something is in the air: what is on the panel is only how it would be. */
  private boolean trying() { return base != null && (finger == MOVE || finger == SIZE); }

  /** As it was before the finger came. */
  private void undo() {
    if (trying()) {
      c.grid.all = base;
      c.spread(false);
    }
    base = null;
  }

  private void keep() {
    List<Grid.Place> l = trying() ? base : c.grid.all;
    g.later(() -> c.grid.save(l));
  }

  // ---- the finger
  // --------------------------------------------------------------------------------------------------------
  private static final int NONE = 0;

  /** on something, it may still be only a touch */
  private static final int PICK = 1, MOVE = 2, SIZE = 3, MINUS = 4, ADD = 5;

  /** beside everything */
  private static final int OUT = 6, SPENT = 7;

  /** on the sheet */
  private static final int THING = 8, ROLL = 9, PULL = 10;
  private int finger, held = -1;
  private float x0, y0, dx, dy;
  private Grid.Place which;
  private int tc, tr, tw, th;
  private List<Grid.Place> base;

  /** What is in the air right now, -1 = nothing. */
  int held() { return held; }

  float lift(Control.Tile t) {
    return held >= 0 && t == c.tiles[held] || which != null && t == c.tiles[which.m.n] && lifted.x > 0
        ? 1 + .07f * lifted.x
        : 1;
  }

  private static final int BADGE = 26;
  private final RectF label = new RectF();

  private RectF label() {
    float y = Math.max(c.H - 138, 2241); /* on a short screen the lowest row (it ends at 2169) comes close */
    label.set(c.W / 2f - 230, y - 62, c.W / 2f + 230, y + 62);
    return label;
  }

  void down(float x, float y) {
    x0 = x;
    y0 = y;
    finger = OUT;
    if (on.x < .5f || sheet.x > .02f && !gallery()) {
      finger = SPENT;
      return;
    }
    if (gallery()) {
      touch(x, y);
      return;
    }
    if (label().contains(x, y)) {
      finger = ADD;
      add.to = 1;
      return;
    }
    List<Grid.Place> l = new ArrayList<>(c.grid.all);
    l.removeIf(p -> c.tiles[p.m.n].here.to == 0); /* on its way out already */
    float best = 54;
    for (Grid.Place p : l) {
      RectF r = c.tiles[p.m.n].at;
      float d = (float) Math.hypot(x - r.left - BADGE, y - r.top - BADGE);
      if (d < best) {
        best = d;
        which = p;
        finger = MINUS;
      }
      if (p.m.kind == Module.BUTTON && (d = (float) Math.hypot(x - r.right + 26, y - r.bottom + 26)) < best) {
        best = d;
        which = p;
        finger = SIZE;
      }
    }
    if (finger == OUT)
      for (Grid.Place p : l)
        if (c.tiles[p.m.n].at.contains(x, y)) {
          which = p;
          finger = PICK;
        }
    if (finger == OUT) return;
    Control.Tile t = c.tiles[which.m.n];
    if (finger != MINUS) t.press.to = 1;
    base = l;
    tc = which.c;
    tr = which.r;
    tw = which.w;
    th = which.h;
    dx = x - t.at.left;
    dy = y - t.at.top;
    if (finger == SIZE) {
      lifted.to = .5f;
      g.tap(Buzz.TICK);
    }
  }

  void move(float x, float y) {
    switch (finger) {
      case PICK:
        if (Math.hypot(x - x0, y - y0) < 14) return;
        finger = MOVE;
        held = which.m.n;
        lifted.to = 1;
        g.tap(Buzz.GRIP); // and on
      case MOVE: {
        Control.Tile t = c.tiles[held];
        t.x.set(x - dx);
        t.y.set(y - dy);
        int a = Math.round((x - dx - c.X0) / Control.STEP), b = Math.round((y - dy - c.Y0) / Control.STEP);
        a = Math.max(0, Math.min(Grid.COLS - tw, a));
        b = Math.max(0, Math.min(Grid.ROWS - th, b));
        if (a != tc || b != tr) to(a, b, tw, th);
        c.go();
        return;
      }
      case SIZE: {
        Control.Tile t = c.tiles[which.m.n];
        int w = x - t.x.to > 1.45f * Control.S ? 2 : 1, h = y - t.y.to > 1.45f * Control.S ? 2 : 1;
        if (h == 2) w = 2;
        if (w != tw || h != th) to(Math.min(which.c, Grid.COLS - w), Math.min(which.r, Grid.ROWS - h), w, h);
        return;
      }
      case MINUS:
      case ADD:
      case OUT:
        if (Math.hypot(x - x0, y - y0) > 60) {
          finger = SPENT;
          add.to = 0;
        }
        return;
      case THING:
      case ROLL:
      case PULL:
        roll(x, y);
    }
  }

  /** If there is no room for it there, everything stays as it is. */
  private void to(int a, int b, int w, int h) {
    List<Grid.Place> l = Grid.with(base, which.m, a, b, w, h);
    if (l == null) return;
    tc = a;
    tr = b;
    tw = w;
    th = h;
    c.grid.all = l;
    c.spread(false);
    g.tap(Buzz.TICK);
    c.go();
  }

  /** Whatever is in the air goes to its cell. */
  private void put() {
    if (which != null) c.tiles[which.m.n].press.to = 0;
    boolean had = held >= 0 || finger == SIZE;
    held = -1;
    lifted.to = 0;
    add.to = 0;
    if (had) {
      finger = NONE;
      c.spread(false);
      keep();
      free(c.grid.all);
    }
    base = null;
  }

  /** What is not on the panel (any more) can come again, and gives its place back if it is an app. */
  private void free(List<Grid.Place> l) {
    Module.tidy(l);
    for (int n = 0; n < c.tiles.length; n++)
      if (c.tiles[n].here.to == 0 && Grid.at(l, Module.ALL[n]) == null) c.tiles[n].here.set(1);
  }

  void up(float x, float y) {
    int f = finger;
    Grid.Place w = which;
    if (f >= THING) {
      finger = NONE;
      let(f, x, y);
      return;
    }
    put();
    finger = NONE;
    if (f == MOVE || f == SIZE) g.tap(Buzz.TAP);
    if (f == MINUS) {
      g.tap(Buzz.TAP);
      Control.Tile t = c.tiles[w.m.n];
      t.here.tune(.20f, 1);
      t.here.to = 0;
    }
    if (f == ADD) {
      g.tap(Buzz.TAP);
      show();
    }
    if (f == OUT) {
      g.tap(Buzz.TAP);
      close();
    }
    c.go();
  }

  /** Android has taken the finger away: as if it had never been there. */
  void cancel() {
    if (finger >= THING) {
      if (hit != null) hit.press.to = 0;
      hit = null;
      back = false;
      sc.fling(0);
      if (gallery()) {
        sheet.tune(.38f, 1);
        sheet.to = 1;
      }
    } else undo();
    finger = NONE;
    put();
    c.go();
  }

  // ---- everything there is
  // ------------------------------------------------------------------------------------------------
  /**
   * One of them on the sheet: a module, or an app that is not one yet. x, y = its middle, counted from where the list
   * begins.
   */
  private static final class Thing {
    Module m;
    Scene.Item app;
    float x, y;
    String one = "", two = "";
    final Spring press = new Spring(.24f, .6f);
  }

  private final List<Thing> things = new ArrayList<>();
  private Thing hit;
  private final Scroll sc = new Scroll();
  private final Control.Pace pace = new Control.Pace();
  private float ly, line, reset;
  private static final int TOP = 176, HEAD = 96, ROWH = 262, R = 80;

  private float top() { return Scene.mix(c.H + 40, TOP, sheet.x); }

  private void show() {
    things.clear();
    boolean links = c.grid.has(Control.LINKS);
    int i = 0;
    float y = HEAD;
    for (Module m : Module.ALL) {
      if (m == null || m.n >= Control.COUNT || c.grid.has(m.n) || !c.exists[m.n] || links && m.n <= Control.BLUE)
        continue;
      thing(m, null, m.name, i++, y);
    }
    if (i > 0) y += (i + 3) / 4 * ROWH;
    line = i > 0 ? y - 6 : -1;
    y += 100;
    List<Scene.Item> apps;
    synchronized (Scene.class) { apps = new ArrayList<>(Library.all); }
    i = 0;
    for (Scene.Item a : apps) {
      if (a.cn == null || a.icon == null || a.type != Scene.APP) continue;
      String key = "app:" + a.cn.flattenToShortString();
      if (c.grid.all.stream().anyMatch(p -> p.m.key.equals(key))) continue;
      thing(null, a, a.label == null ? "" : a.label, i++, y);
    }
    y += (i + 3) / 4 * ROWH;
    reset = y + 34;
    sc.max = Math.max(0, reset + 150 - (c.H - TOP));
    sc.to(0);
    hit = null;
    sheet.tune(.44f, .88f);
    sheet.to = 1;
    c.go();
  }

  private void thing(Module m, Scene.Item a, String name, int i, float y) {
    Thing t = new Thing();
    t.m = m;
    t.app = a;
    t.x = c.X0 + i % 4 * Control.STEP + Control.S / 2f;
    t.y = y + i / 4 * ROWH + R;
    c.font(Scene.med, 31);
    if (c.tp.measureText(name) <= 214) t.one = name;
    else {
      int k = m == null ? -1 : name.lastIndexOf(' ');
      if (k > 0) {
        t.one = c.cut(name.substring(0, k), 214);
        t.two = name.substring(k + 1);
      } else t.one = c.cut(name, 214);
    }
    things.add(t);
  }

  private void touch(float x, float y) {
    float t = top();
    pace.start(y, SystemClock.uptimeMillis());
    ly = y;
    hit = null;
    back = false;
    if (y < t - 10) {
      finger = PULL;
      dy = -1;
      return;
    }
    dy = 0;
    boolean moving = sc.moving();
    sc.grab();
    finger = THING;
    if (moving) return;
    for (Thing o : things)
      if (Math.hypot(x - o.x, y - t + sc.y - o.y) < 100) {
        hit = o;
        o.press.to = 1;
      }
    back = hit == null && again(x, y);
  }

  /** On the line that brings the first arrangement back. */
  private boolean back;

  private boolean again(float x, float y) {
    return Math.abs(x - c.W / 2f) < 320 && Math.abs(y - top() + sc.y - reset) < 56;
  }

  private void roll(float x, float y) {
    pace.mark(y, SystemClock.uptimeMillis());
    if (finger == THING) {
      if (Math.abs(y - y0) < 20) return;
      if (hit != null) hit.press.to = 0;
      hit = null;
      back = false;
      finger = sc.y <= 0 && y > y0 && sc.top ? PULL : ROLL;
      ly = y;
      y0 = y;
    }
    if (finger == ROLL) sc.drag(y - ly);
    else if (dy == 0) {
      sheet.tune(.09f, 1);
      sheet.to = 1 - Math.max(0, y - y0) / (c.H - TOP);
      if (sheet.to <= .5f) sheet.to = .501f;
    }
    ly = y;
    c.go();
  }

  private void let(int f, float x, float y) {
    long now = SystemClock.uptimeMillis();
    float v = pace.at(y, now);
    sheet.tune(.44f, .88f);
    if (f == ROLL) sc.fling(v);
    else sc.fling(0);
    if (f == PULL) {
      boolean away = dy < 0 || v > 700 || y - y0 > 420 && v > -200;
      sheet.tune(.38f, 1);
      sheet.to = away ? 0 : 1;
    }
    if (f == THING) {
      Thing o = hit;
      if (o != null) {
        o.press.to = 0;
        g.tap(choose(o) ? Buzz.TAP : Buzz.NO);
      } else if (back && again(x, y)) {
        g.tap(Buzz.TAP);
        set(Grid.first());
        keep();
        sheet.to = 0;
      }
    }
    hit = null;
    c.go();
  }

  /** false: there is no room for it. */
  private boolean choose(Thing o) {
    Module m = o.m != null ? o.m : Module.app(o.app);
    List<Grid.Place> l = m == null ? null : Grid.plus(c.grid.all, m);
    sheet.tune(.38f, 1);
    sheet.to = 0;
    if (l == null) {
      Module.tidy(c.grid.all);
      note.to = 1;
      g.ui.removeCallbacks(quiet);
      g.ui.postDelayed(quiet, 2200);
      return false;
    }
    c.grid.all = l;
    Control.Tile t = c.tiles[m.n];
    Grid.Place p = c.grid.of(m.n);
    if (m.n <= Control.BLUE) t.press.to = 0;
    RectF r = new RectF();
    c.place(r, p.c, p.r, p.w, p.h);
    t.go(r, true);
    t.press.set(0);
    t.here.set(0);
    t.here.tune(.42f, .70f);
    t.here.to = 1;
    set(l);
    keep();
    c.ask();
    return true;
  }

  private final Runnable quiet = this::hush;

  private void hush() {
    note.to = 0;
    c.go();
  }

  // ---- drawing
  // --------------------------------------------------------------------------------------------------------------
  private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private final RectF r = new RectF();
  private final Path shape = new Path();
  private static final int WHITE = 0xFFFFFFFF;

  private void ink(int col, float a) {
    q.setStyle(Paint.Style.FILL);
    q.setColor(col);
    q.setAlpha(Math.round(Color.alpha(col) * Scene.cl(a)));
  }

  /** The free places, as faint circles. */
  void under(Canvas k, float a) {
    ink(0x17FFFFFF, a);
    Module air = held >= 0 ? Module.ALL[held] : null;
    for (int y = 0; y < Grid.ROWS; y++)
      for (int x = 0; x < Grid.COLS; x++)
        if (Grid.free(c.grid.all, air, x, y, 1, 1)) {
          c.place(r, x, y, 1, 1);
          k.drawCircle(r.centerX(), r.centerY(), Control.S * .47f, q);
        }
  }

  /** The minus and the arc of one of them. */
  void marks(Canvas k, Grid.Place p, RectF at, float a) {
    float x = at.left + BADGE, y = at.top + BADGE, z = finger == MINUS && which == p ? 1.12f : 1,
          s = 31 * z * (.5f + .5f * on.x);
    ink(0xD9757B82, a);
    k.drawCircle(x, y, s, q);
    q.setStyle(Paint.Style.STROKE);
    q.setStrokeWidth(2);
    q.setColor(WHITE);
    q.setAlpha(Math.round(90 * a));
    k.drawCircle(x, y, s - 1, q);
    ink(WHITE, a);
    k.drawRoundRect(x - 13 * z, y - 2.4f, x + 13 * z, y + 2.4f, 2.4f, 2.4f, q);
    if (p.m.kind != Module.BUTTON) return;
    float rad = Math.min(Math.min(at.width(), at.height()) / 2,
              Scene.mix(Control.S / 2f, 112, Scene.cl((at.height() - Control.S) / Control.STEP))),
          e = rad - 3;
    r.set(at.right - rad - e, at.bottom - rad - e, at.right - rad + e, at.bottom - rad + e);
    q.setStyle(Paint.Style.STROKE);
    q.setStrokeCap(Paint.Cap.ROUND);
    q.setColor(WHITE);
    float sweep = 42 * (Control.S / 2f) / rad;
    boolean mine = finger == SIZE && which != null && which.m == p.m;
    q.setStrokeWidth(mine ? 30 : 25);
    q.setAlpha(Math.round((mine ? 120 : 84) * a));
    k.drawArc(r, 45 - sweep / 2, sweep, false, q);
    q.setStrokeWidth(mine ? 23 : 19);
    q.setAlpha(Math.round((mine ? 90 : 46) * a));
    k.drawArc(r, 45 - sweep / 2, sweep, false, q);
    q.setStrokeCap(Paint.Cap.BUTT);
  }

  /** Below the panel the way to more, and the sheet above everything. */
  void over(Canvas k, float a) {
    RectF l = label();
    float s = 1 - .05f * add.x, b = a * (1 - Scene.cl(sheet.x * 3)), n = Scene.cl(note.x), y = l.centerY();
    if (b > .01f) {
      k.save();
      k.scale(s, s, l.centerX(), y);
      if (n < .99f) {
        c.font(Scene.semi, 40);
        float w = c.tp.measureText("Add a Control") + 54, x = l.centerX() - w / 2,
              v = b * (1 - n) * (1 - .35f * Scene.cl(add.x));
        ink(WHITE, v);
        k.drawCircle(x + 19, y, 19, q);
        ink(0xFF3A3C42, v);
        k.drawRoundRect(x + 9, y - 2.5f, x + 29, y + 2.5f, 2, 2, q);
        k.drawRoundRect(x + 16.5f, y - 10, x + 21.5f, y + 10, 2, 2, q);
        c.say(k, "Add a Control", x + 54, y + 14, 40, Scene.semi, WHITE, v, Paint.Align.LEFT);
      }
      if (n > .01f) c.say(k, "No Room Left", l.centerX(), y + 14, 40, Scene.semi, WHITE, b * n, Paint.Align.CENTER);
      k.restore();
    }
    if (sheet.x < .003f || things.isEmpty() && sheet.to == 0) return;
    float t = top();
    ink(0x66000000, a * sheet.x);
    k.drawRect(0, 0, c.W, c.H, q);
    ink(0xFA252726, a);
    k.drawRoundRect(0, t, c.W, c.H + 300, 112, 112, q);
    ink(0x5CFFFFFF, a);
    k.drawRoundRect(c.W / 2f - 66, t + 26, c.W / 2f + 66, t + 36, 5, 5, q);
    k.save();
    shape.rewind();
    shape.addRoundRect(0, t + 52, c.W, c.H + 300, 60, 60, Path.Direction.CW);
    k.clipPath(shape);
    k.translate(0, t - sc.y);
    float from = sc.y - 60, to = sc.y + c.H - t + 60;
    for (Thing o : things) {
      if (o.y + 170 < from || o.y - R > to) continue;
      float z = 1 + .07f * o.press.x;
      ink(0x24FFFFFF, a * (1 + .8f * Scene.cl(o.press.x)));
      k.drawCircle(o.x, o.y, R * z, q);
      if (o.m != null) Signs.draw(k, o.m.sign, o.x, o.y, o.m.size * .84f * z, WHITE, a);
      else {
        r.set(o.x - 52 * z, o.y - 52 * z, o.x + 52 * z, o.y + 52 * z);
        if (o.app.icon != null) {
          ink(WHITE, a);
          k.save();
          k.translate(0, sc.y - t);
          r.offset(0, t - sc.y);
          Style.icon(k, o.app.icon, r, q, 0);
          k.restore(); /* the plate shows what is at this place of the screen */
        }
      }
      c.say(k, o.one, o.x, o.y + R + 44, 31, Scene.med, 0xBFFFFFFF, a, Paint.Align.CENTER);
      if (!o.two.isEmpty()) c.say(k, o.two, o.x, o.y + R + 81, 31, Scene.med, 0xBFFFFFFF, a, Paint.Align.CENTER);
    }
    if (line > 0) {
      ink(0x26FFFFFF, a);
      k.drawRect(c.X0, line, c.W - c.X0, line + 2, q);
    }
    c.say(k, "Open an App", c.X0 + 4, (line > 0 ? line : HEAD - 6) + 68, 40, Scene.semi, WHITE, a, Paint.Align.LEFT);
    c.say(k, "Reset to Default Layout", c.W / 2f, reset + 14, 38, Scene.med, Control.SKY, a, Paint.Align.CENTER);
    k.restore();
  }
}

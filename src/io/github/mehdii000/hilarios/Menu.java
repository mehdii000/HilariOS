package io.github.mehdii000.hilarios;

import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.os.*;
import android.os.Process;
import android.text.*;
import android.util.Log;
import java.util.*;
import java.util.function.Supplier;

/**
 * What opens when an icon is held: a glass sheet with the app's own shortcuts and what can be done with the icon. Also
 * the question before something is taken away. Sizes and motion measured from a film of iOS 26: everything behind gets
 * darker but not blurred, the icon grows a little, and the sheet comes out of it. Rows closest to the finger matter
 * most, so above the icon they run the other way round.
 */
final class Menu {
  static final int W = 678, ROW = 109, PAD = 27, GAP = 25, RAD = 80;
  static final int EDIT = 1, SHARE = 2, REMOVE = 3, DELETE = 4, RENAME = 5, ADD = 6, WALL = 7, LOOK = 8, STOP = 9,
                   ALL = 10;

  static final class Row {
    final String text;
    final int sign;
    final boolean red;
    final Runnable go;
    Bitmap icon;

    Row(String text, int sign, boolean red, Runnable go) {
      this.text = text;
      this.sign = sign;
      this.red = red;
      this.go = go;
    }
  }

  /** grow = the icon, open = the sheet, ask = the question in the middle of the screen. */
  static final Spring grow = new Spring(.24f, .9f), open = new Spring(.25f, 1), ask = new Spring(.30f, .92f);
  private static Scene.Item item;
  private static final RectF icon = new RectF(), sheet = new RectF(), now = new RectF(), t = new RectF();
  private static List<Row> rows = List.of(), answers = List.of();
  private static int line, pressed = -1;
  private static boolean above, buttons;
  private static String title = "";

  static boolean up() { return open.to > 0 || ask.to > 0; }

  static Scene.Item of() { return item; }

  // ---- the app's own shortcuts -----------------------------------------------------------------------------------
  private static volatile List<Row> found = List.of();
  private static volatile Scene.Item foundFor;

  /**
   * Looks them up while the finger is still resting. Only the home app may ask for them. None for apps you have
   * locked: they can carry names of people.
   */
  static void look(Home h, Scene.Item i) {
    found = List.of();
    foundFor = i;
    if (i.type != Scene.APP || i.cn == null) return;
    Gestures g = Gestures.self;
    if (g == null || g.secret(i.cn.getPackageName())) return;
    Library.work.execute(() -> {
      if (foundFor != i) return;
      List<Row> r = shortcuts(h, i, 4, () -> new RectF(icon));
      if (foundFor == i) found = r;
    });
  }

  /** Slow. at = where the app grows out of. */
  static List<Row> shortcuts(Home h, Scene.Item i, int most, Supplier<RectF> at) {
    List<Row> r = new ArrayList<>();
    Gestures g = Gestures.self;
    if (i.cn == null || g == null || g.secret(i.cn.getPackageName())) return r;
    try {
      LauncherApps la = h.getSystemService(LauncherApps.class);
      if (!la.hasShortcutHostPermission()) return r;
      List<ShortcutInfo> l = la.getShortcuts(new LauncherApps.ShortcutQuery()
                                                 .setPackage(i.cn.getPackageName())
                                                 .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                                                     | LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC),
          Process.myUserHandle());
      if (l == null) return r;
      l = new ArrayList<>(l);
      l.removeIf(s -> !s.isEnabled() || s.getActivity() != null && !s.getActivity().equals(i.cn));
      l.sort((a, b)
                 -> a.isDeclaredInManifest() != b.isDeclaredInManifest() ? a.isDeclaredInManifest() ? -1 : 1
                                                                         : a.getRank() - b.getRank());
      for (ShortcutInfo s : l.subList(0, Math.min(most, l.size()))) {
        CharSequence n = s.getShortLabel();
        if (n == null || n.length() == 0) n = s.getLongLabel();
        if (n == null) continue;
        Row w = new Row(n.toString(), 0, false, () -> h.shortcut(i, s, at.get()));
        Drawable d = la.getShortcutIconDrawable(s, 480);
        if (d != null) w.icon = round(d);
        r.add(w);
      }
    } catch (RuntimeException e) {
      Log.w("HilariOS", "no shortcuts", e);
    }
    return r;
  }

  /**
   * A shortcut that comes with a plain drawing gets it in the colour of the words and as large as our own symbols.
   * Only real pictures, such as the face of a contact, stay round. Null = it is a picture.
   */
  private static Bitmap glyph(Drawable d) {
    boolean two = d instanceof AdaptiveIconDrawable;
    AdaptiveIconDrawable w = two ? (AdaptiveIconDrawable) d : null;
    Drawable f = !two ? d : w.getMonochrome() != null ? w.getMonochrome() : w.getForeground();
    if (f == null) return null;
    int s = 144, e = two ? s / 4 : 0;
    Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
    f.setBounds(-e, -e, s + e, s + e);
    f.draw(new Canvas(b));
    int[] px = new int[s * s];
    b.getPixels(px, 0, s, 0, 0, s, s);
    int l = s, t = s, r = 0, u = 0, n = 0, off = 0;
    long R = 0, G = 0, B = 0;
    int[] much = new int[256];
    int plate = 0, full = 0;
    for (int v : px) {
      much[v >>> 24]++;
      if (v >>> 24 > 200) full++;
    }
    for (int i = 20; i <= 200; i++)
      if (much[i] > much[plate] || plate == 0) plate = i;
    if (much[plate] * 2 > full && full > 80) {
      for (int i = 0; i < px.length; i++)
        px[i] = px[i] & 0xFFFFFF | Math.max(0, ((px[i] >>> 24) - plate) * 255 / (255 - plate)) << 24;
      b.setPixels(px, 0, s, 0, 0, s, s);
    } // HyperOS puts a see-through disc behind its drawings: off it comes
    for (int i = 0; i < px.length; i++) {
      int v = px[i];
      if (v >>> 24 < 40) continue;
      l = Math.min(l, i % s);
      r = Math.max(r, i % s);
      t = Math.min(t, i / s);
      u = Math.max(u, i / s);
      if (v >>> 24 > 200) {
        n++;
        R += v >> 16 & 255;
        G += v >> 8 & 255;
        B += v & 255;
      }
    }
    if (n < 80) return null;
    for (int v : px)
      if (v >>> 24 > 200
          && Math.abs((v >> 16 & 255) - R / n) + Math.abs((v >> 8 & 255) - G / n) + Math.abs((v & 255) - B / n) > 90)
        off++;
    if (off > n * .04f) return null; // several colours: a picture, not a drawing
    int o = 96;
    float k = 80f / Math.max(r - l + 1, u - t + 1), x = (r - l + 1) * k / 2, y = (u - t + 1) * k / 2;
    Bitmap a = Bitmap.createBitmap(o, o, Bitmap.Config.ARGB_8888);
    Paint q = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    q.setColorFilter(new PorterDuffColorFilter(WARM, PorterDuff.Mode.SRC_IN));
    new Canvas(a).drawBitmap(
        b, new Rect(l, t, r + 1, u + 1), new RectF(o / 2f - x, o / 2f - y, o / 2f + x, o / 2f + y), q);
    a.prepareToDraw();
    return a;
  }

  private static Bitmap round(Drawable d) {
    Bitmap g = glyph(d);
    if (g != null) return g;
    int s = 96;
    Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
    Canvas k = new Canvas(b);
    if (d instanceof AdaptiveIconDrawable) {
      Path q = new Path();
      q.addCircle(s / 2f, s / 2f, s / 2f, Path.Direction.CW);
      k.clipPath(q);
      AdaptiveIconDrawable a = (AdaptiveIconDrawable) d;
      int e = s / 4;
      for (Drawable l : new Drawable[] {a.getBackground(), a.getForeground()})
        if (l != null) {
          l.setBounds(-e, -e, s + e, s + e);
          l.draw(k);
        }
    } else {
      d.setBounds(0, 0, s, s);
      d.draw(k);
    }
    b.prepareToDraw();
    return b;
  }

  // ---- opening and closing ----------------------------------------------------------------------------------------
  /** The finger has rested long enough to say so: the icon comes up a little before the sheet does. */
  static void rise(Scene.Item i, RectF r) {
    item = i;
    icon.set(r);
    grow.tune(.24f, .9f);
    grow.to = 1;
  }

  static void sink() {
    if (open.to == 0) grow.to = 0;
  }

  static void show(Scene.Item i, RectF r, List<Row> own) {
    if (i != null) rise(i, r);
    else {
      item = null;
      icon.set(r);
    }
    List<Row> l = new ArrayList<>();
    if (i != null && foundFor == i) l.addAll(found);
    line = l.size();
    l.addAll(own);
    float h = tall(l.size(), line > 0 && !own.isEmpty()), low = big().bottom + GAP;
    above = low + h > Scene.H - 130 && big().top - GAP - h > 90;
    if (above) {
      Collections.reverse(l);
      line = line == 0 ? 0 : l.size() - line;
    }
    if (own.isEmpty()) line = 0;
    rows = l;
    pressed = -1;
    RectF b = big();
    float x = icon.centerX() < Scene.W / 2f ? b.left : b.right - W;
    x = Math.max(24, Math.min(Scene.W - 24 - W, x));
    float y = above ? b.top - GAP - h : Math.min(low, Scene.H - 130 - h);
    sheet.set(x, y, x + W, y + h);
    open.tune(.25f, 1);
    open.to = 1;
  }

  private static float tall(int n, boolean split) { return n * ROW + 2 * PAD + (split ? 26 : 0); }

  static void question(String title, String text, List<Row> l) {
    Menu.title = title;
    said = broken(text);
    answers = l;
    pressed = -1;
    ask.set(0);
    ask.to = 1;
    open.to = 0;
    grow.to = 0;
  }

  static void close() {
    open.tune(.20f, 1);
    open.to = 0;
    ask.to = 0;
    grow.to = 0;
    pressed = -1;
  }

  /** An app takes over: gone at once. */
  static void clear() {
    open.set(0);
    ask.set(0);
    grow.set(0);
    item = null;
    pressed = -1;
    foundFor = null;
    rows = answers = found = List.of();
  }

  static boolean step(float dt) {
    boolean busy = false;
    for (Spring s : new Spring[] {grow, open, ask})
      if (s.x != s.to || s.v != 0) {
        s.step(dt);
        busy |= !s.rest(.002f);
      }
    if (!busy && grow.to == 0 && open.to == 0) item = null;
    return busy;
  }

  // ---- touch
  // ---------------------------------------------------------------------------------------------------------
  static float top(int n) { return sheet.top + PAD + n * ROW + (line > 0 && n >= line ? 26 : 0); }

  private static int at(float x, float y) {
    if (ask.to > 0) {
      for (int n = 0; n < answers.size(); n++) {
        button(n, t);
        if (t.contains(x, y)) return n;
      }
      return -1;
    }
    if (x < sheet.left || x > sheet.right) return -1;
    for (int n = 0; n < rows.size(); n++)
      if (y >= top(n) && y < top(n) + ROW) return n;
    return -1;
  }

  /** True if the finger has come to another row. */
  static boolean touch(float x, float y) {
    int n = at(x, y);
    boolean on = n != pressed && n >= 0;
    pressed = n;
    return on;
  }

  /** The finger has lifted. Null = nothing to do. Tapping beside it closes it; the question wants an answer. */
  static Runnable let(float x, float y) {
    int n = at(x, y);
    boolean asking = ask.to > 0;
    pressed = -1;
    if (n < 0) {
      if (!asking && !sheet.contains(x, y)) close();
      return null;
    }
    Runnable go = (asking ? answers : rows).get(n).go;
    close();
    return go;
  }

  static void lift() { pressed = -1; }

  // ---- drawing
  // ---------------------------------------------------------------------------------------------------------
  private static final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private static final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
  private static final int WARM = 0xFFFFF7EC, RED = 0xFFFF6961;

  private static float more() { return item == null ? 0 : item.type == Scene.APP ? .15f : .025f; }

  /** The icon at its full size, without the spring. */
  private static RectF big() {
    RectF o = new RectF(icon);
    float m = more();
    o.inset(-icon.width() * m / 2, -icon.height() * m / 2);
    return o;
  }

  /** The icon as it is on screen right now. */
  static RectF risen() {
    RectF o = new RectF(icon);
    float m = more() * grow.x / 2;
    o.inset(-icon.width() * m, -icon.height() * m);
    return o;
  }

  static void draw(Canvas c) {
    float g = grow.x, k = open.x, q = Scene.cl(ask.x);
    if (g <= .002f && k <= .002f && q <= .002f) return;
    float dim = Math.max(.24f * Scene.cl(k), .30f * q);
    if (dim > .004f) c.drawColor(Math.round(255 * dim) << 24 | 0x04050A);
    if (item != null && g > .002f && !Edit.out(item)) {
      float m = more() * g / 2;
      t.set(icon);
      t.inset(-icon.width() * m, -icon.height() * m);
      Scene.body(c, item, t, 1, 0, null, false);
    }
    if (k > .004f) {
      // Starts as a small square at the edge of the icon and grows out of it.
      float cx = Math.max(sheet.left + 110, Math.min(sheet.right - 110, icon.centerX())),
            y = above ? icon.top : icon.bottom, e = Math.min(1, k);
      now.set(Scene.mix(cx - 105, sheet.left, e), Scene.mix(above ? y - 150 : y - 40, sheet.top, e),
          Scene.mix(cx + 105, sheet.right, e), Scene.mix(above ? y + 40 : y + 150, sheet.bottom, e));
      float a = Scene.cl(k * 4), in = Soft.smooth((k - .30f) / .5f), s = now.width() / W;
      Soft b = Soft.now;
      Glass.over(c, now, Scene.mix(46, RAD, e), Glass.TINTED, a, b != null && b.fits() ? b : null, 1, .12f);
      if (in > .01f) {
        c.save();
        c.clipRect(now);
        c.translate(now.left, now.top);
        c.scale(s, now.height() / sheet.height());
        c.translate(-sheet.left, -sheet.top);
        for (int n = 0; n < rows.size(); n++)
          row(c, rows.get(n), sheet, top(n), n == pressed, in);
        if (line > 0) {
          p.setColor(0xFFFFFFFF);
          p.setAlpha(Math.round(38 * in));
          float l = top(line) - 13;
          c.drawRect(sheet.left + 48, l - 1.2f, sheet.right - 48, l + 1.2f, p);
        }
        c.restore();
      }
    }
    if (q > .004f) question(c, q);
  }

  /** Also for the menu of a card (Hold). Only while holding Scene.class. */
  static void row(Canvas c, Row r, RectF sheet, float y, boolean on, float a) {
    float m = y + ROW / 2f;
    if (on) {
      p.setStyle(Paint.Style.FILL);
      p.setColor(0xFFFFFFFF);
      p.setAlpha(Math.round(34 * a));
      c.drawRoundRect(sheet.left + 18, y + 3, sheet.right - 18, y + ROW - 3, 52, 52, p);
    }
    if (r.icon != null) {
      t.set(sheet.left + 66, m - 28, sheet.left + 122, m + 28);
      p.setColor(0xFFFFFFFF);
      p.setAlpha(Math.round(255 * a));
      c.drawBitmap(r.icon, null, t, p);
    } else sign(c, r.sign, sheet.left + 94, m, r.red ? RED : WARM, a);
    say(c, r.text, sheet.left + 158, m + 16, W - 158 - 44, 45, Scene.med, r.red ? RED : WARM, a, Paint.Align.LEFT);
  }

  private static void say(
      Canvas c, String s, float x, float y, float w, float size, Typeface f, int col, float a, Paint.Align al) {
    tp.setTypeface(f);
    tp.setTextSize(size);
    tp.setColor(col);
    tp.setAlpha(Math.round(255 * a));
    tp.setTextAlign(al);
    c.drawText(
        tp.measureText(s) <= w ? s : TextUtils.ellipsize(s, tp, w, TextUtils.TruncateAt.END).toString(), x, y, tp);
  }

  /** Small line drawings in front of the rows. */
  private static void sign(Canvas c, int n, float x, float y, int col, float a) {
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(4);
    p.setStrokeCap(Paint.Cap.ROUND);
    p.setStrokeJoin(Paint.Join.ROUND);
    p.setColor(col);
    p.setAlpha(Math.round(255 * a));
    switch (n) {
      case EDIT:
        c.drawRoundRect(x - 14, y - 23, x + 14, y + 23, 7, 7, p);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 6; i++)
          c.drawCircle(x - 6.5f + i % 2 * 13, y - 12 + i / 2 * 11, 2.7f, p);
        break;
      case SHARE:
        c.drawLine(x, y - 23, x, y + 5, p);
        c.drawLine(x, y - 23, x - 9, y - 14, p);
        c.drawLine(x, y - 23, x + 9, y - 14, p);
        c.drawLine(x - 9, y - 6, x - 18, y - 6, p);
        c.drawLine(x + 9, y - 6, x + 18, y - 6, p);
        c.drawLine(x - 18, y - 6, x - 18, y + 22, p);
        c.drawLine(x + 18, y - 6, x + 18, y + 22, p);
        c.drawLine(x - 18, y + 22, x + 18, y + 22, p);
        break;
      case REMOVE:
        c.drawCircle(x, y, 21, p);
        c.drawLine(x - 10, y, x + 10, y, p);
        break;
      case DELETE:
        c.drawLine(x - 19, y - 14, x + 19, y - 14, p);
        c.drawLine(x - 7, y - 21, x + 7, y - 21, p);
        c.drawLine(x - 14, y - 14, x - 12, y + 21, p);
        c.drawLine(x + 14, y - 14, x + 12, y + 21, p);
        c.drawLine(x - 12, y + 21, x + 12, y + 21, p);
        c.drawLine(x, y - 5, x, y + 12, p);
        break;
      case RENAME:
        c.drawLine(x - 18, y + 18, x - 14, y + 5, p);
        c.drawLine(x - 18, y + 18, x - 5, y + 14, p);
        c.drawLine(x - 14, y + 5, x + 9, y - 18, p);
        c.drawLine(x - 5, y + 14, x + 18, y - 9, p);
        c.drawLine(x + 9, y - 18, x + 18, y - 9, p);
        break;
      case WALL:
        c.drawRoundRect(x - 21, y - 18, x + 21, y + 18, 8, 8, p);
        c.drawLine(x - 21, y + 11, x - 8, y - 2, p);
        c.drawLine(x - 8, y - 2, x + 3, y + 9, p);
        c.drawLine(x + 3, y + 9, x + 9, y + 3, p);
        c.drawLine(x + 9, y + 3, x + 21, y + 13, p);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(x + 9, y - 7, 3.6f, p);
        break;
      case LOOK:
        c.drawRoundRect(x - 21, y - 21, x + 21, y + 21, 12, 12, p);
        p.setStyle(Paint.Style.FILL);
        c.save();
        c.clipRect(x, y - 21, x + 21, y + 21);
        c.drawRoundRect(x - 13, y - 13, x + 13, y + 13, 6, 6, p);
        c.restore();
        break;
      case STOP: {
        Path o = new Path();
        for (int i = 0; i < 8; i++) {
          double w = Math.PI * (i + .5) / 4;
          float ex = x + 23 * (float) Math.cos(w), ey = y + 23 * (float) Math.sin(w);
          if (i == 0) o.moveTo(ex, ey);
          else o.lineTo(ex, ey);
        }
        o.close();
        c.drawPath(o, p);
        c.drawLine(x - 7, y - 7, x + 7, y + 7, p);
        c.drawLine(x + 7, y - 7, x - 7, y + 7, p);
        break;
      }
      case ALL:
        c.drawRoundRect(x - 21, y - 14, x + 9, y + 22, 7, 7, p);
        c.drawLine(x - 11, y - 1, x - 1, y + 9, p);
        c.drawLine(x - 1, y - 1, x - 11, y + 9, p);
        c.drawPath(back(x, y), p);
        break;
      case ADD:
        c.drawRoundRect(x - 20, y - 20, x + 20, y + 20, 10, 10, p);
        c.drawLine(x - 9, y, x + 9, y, p);
        c.drawLine(x, y - 9, x, y + 9, p);
        break;
    }
    p.setStyle(Paint.Style.FILL);
  }

  /** The edge of a second card behind the first. */
  private static Path back(float x, float y) {
    Path o = new Path();
    o.moveTo(x - 8, y - 22);
    o.lineTo(x + 13, y - 22);
    o.arcTo(x + 6, y - 22, x + 20, y - 8, 270, 90, false);
    o.lineTo(x + 20, y + 12);
    return o;
  }

  private static final float AW = 760, AB = 112;

  private static float askTall() { return 214 + lines() * 50 + answers.size() * (AB + 20); }

  private static int lines() { return said.size(); }

  /** What the question says, in lines as wide as the card. */
  private static List<String> said = List.of();
  private static final float SAID = 41;

  private static List<String> broken(String text) {
    List<String> l = new ArrayList<>();
    tp.setTypeface(Scene.med);
    tp.setTextSize(SAID);
    String line = "";
    for (String w : text.split(" ")) {
      String longer = line.isEmpty() ? w : line + " " + w;
      if (!line.isEmpty() && tp.measureText(longer) > AW - 120) {
        l.add(line);
        line = w;
      } else line = longer;
    }
    if (!line.isEmpty()) l.add(line);
    return l;
  }

  private static void button(int n, RectF o) {
    float h = askTall(), y = Scene.H / 2f + h / 2 - 44 - (answers.size() - n) * (AB + 20) + 20;
    o.set((Scene.W - AW) / 2 + 44, y, (Scene.W + AW) / 2 - 44, y + AB);
  }

  private static void question(Canvas c, float a) {
    float h = askTall(), x = (Scene.W - AW) / 2, y = (Scene.H - h) / 2, z = 1.12f - .12f * ask.x;
    c.save();
    if (ask.to > 0) c.scale(z, z, Scene.W / 2f, Scene.H / 2f);
    now.set(x, y, x + AW, y + h);
    Soft b = Soft.now;
    Glass.over(c, now, 92, Glass.TINTED, a, b != null && b.fits() ? b : null, 1, .12f);
    say(c, title, x + 60, y + 98, AW - 120, 48, Scene.semi, WARM, a, Paint.Align.LEFT);
    for (int n = 0; n < said.size(); n++)
      say(c, said.get(n), x + 60, y + 164 + n * 50, AW - 110, SAID, Scene.med, 0xFFD6D0C8, a, Paint.Align.LEFT);
    for (int n = 0; n < answers.size(); n++) {
      button(n, t);
      p.setStyle(Paint.Style.FILL);
      p.setColor(0xFFFFFFFF);
      p.setAlpha(Math.round((n == pressed ? 66 : 34) * a));
      c.drawRoundRect(t, AB / 2, AB / 2, p);
      Row r = answers.get(n);
      say(c, r.text, t.centerX(), t.centerY() + 16, t.width() - 60, 45, Scene.med, r.red ? RED : WARM, a,
          Paint.Align.CENTER);
    }
    c.restore();
  }

  private Menu() {}
}

package io.github.mehdii000.hilarios;

import android.graphics.*;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * The two icons that are never finished: the clock shows the time and the calendar the day, as on an iPhone. Painted
 * here, no app has to run for it: one small picture a minute, and only while the screen is on.
 */
final class Live {
  private static final Set<String> CLOCKS = Set.of("com.android.deskclock", "com.google.android.deskclock"),
                                   DAYS = Set.of("com.google.android.calendar", "com.android.calendar");
  private static final int S = 192, INK = 0xFF111214, RED = 0xFFFF3B30;
  private static final Bitmap[] clock = new Bitmap[3], day = new Bitmap[3];
  private static long minute = -1;
  private static int date = -1;

  /** Null = an ordinary icon. */
  static Bitmap icon(String pkg) {
    boolean c = CLOCKS.contains(pkg);
    return c || DAYS.contains(pkg) ? icon(c) : null;
  }

  private static synchronized Bitmap icon(boolean c) {
    int k = Store.use;
    make(k);
    return c ? clock[k] : day[k];
  }

  /** The edition that will be needed next. */
  static synchronized void ready(int kind) { make(kind); }

  /** The clock was set, or we are in another country. */
  static synchronized void reset() { minute = date = -1; }

  /**
   * Once a minute and whenever we come to the front: gives every such icon its picture, also those that were read in
   * just before the minute was over.
   */
  static void tick() {
    if (!Scene.ready) return;
    synchronized (Live.class) { make(Store.use); }
    synchronized (Scene.class) {
      Scene.each(i -> {
        if (i.type != Scene.APP || i.cn == null) return;
        Bitmap b = icon(i.cn.getPackageName());
        if (b != null) i.icon = b;
      });
    }
    Gestures g = Gestures.self;
    if (g != null) g.ui.post(g.stage.deck::dressed);
  }

  private static void make(int kind) {
    long t = System.currentTimeMillis() / 60000;
    Calendar c = Calendar.getInstance();
    if (t != minute) {
      minute = t;
      Arrays.fill(clock, null);
      int d = c.get(Calendar.YEAR) * 400 + c.get(Calendar.DAY_OF_YEAR);
      if (d != date) {
        date = d;
        Arrays.fill(day, null);
      }
    }
    if (clock[kind] == null) {
      clock[kind] = Style.mark(clock(c.get(Calendar.HOUR), c.get(Calendar.MINUTE), kind), kind);
      clock[kind].prepareToDraw();
    }
    if (day[kind] == null) {
      day[kind] = Style.mark(day(c, kind), kind);
      day[kind].prepareToDraw();
    }
  }

  private static void plate(Canvas k) {
    Paint p = new Paint();
    for (int y = 0; y < S; y++) {
      p.setColor(Parts.plate(y));
      k.drawRect(0, y, S, y + 1, p);
    }
  }

  /**
   * By day a white face on black, in the dark a black one with white numbers, as a figure alone only a breath of a
   * face.
   */
  private static Bitmap clock(int h, int m, int kind) {
    Bitmap b = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
    Canvas k = new Canvas(b);
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    float o = S / 2f;
    int ink = kind == Parts.FULL ? INK : 0xFFF6F6F8;
    if (kind == Parts.FULL) k.drawColor(INK);
    else if (kind == Parts.NIGHT) plate(k);
    p.setColor(kind == Parts.FULL ? 0xFFFFFFFF : kind == Parts.NIGHT ? 0xFF050506 : 0x30FFFFFF);
    k.drawCircle(o, o, 80, p);
    p.setColor(ink);
    p.setTypeface(Scene.semi);
    p.setTextSize(24);
    p.setTextAlign(Paint.Align.CENTER);
    for (int i = 1; i <= 12; i++) {
      double a = Math.toRadians(i * 30 - 90);
      k.drawText("" + i, o + (float) Math.cos(a) * 64, o + (float) Math.sin(a) * 64 + 8.6f, p);
    }
    p.setStrokeCap(Paint.Cap.ROUND);
    hand(k, p, o, o, h * 30 + m / 2f, 13, 38, 3.4f, 8.5f);
    hand(k, p, o, o, m * 6, 13, 62, 3.4f, 7);
    k.drawCircle(o, o, 6.5f, p);
    if (kind == Parts.BARE) p.setBlendMode(BlendMode.CLEAR);
    p.setColor(0xFFFF9500);
    k.drawCircle(o, o, 3.6f, p);
    return Scene.finish(b, kind);
  }

  /**
   * A hand as on Apple's clocks: a thin neck first, then the thick part. That way two of them that lie close together
   * can still be told apart.
   */
  static void hand(Canvas c, Paint p, float x, float y, float deg, float neck, float len, float thin, float thick) {
    double a = Math.toRadians(deg - 90);
    float u = (float) Math.cos(a), v = (float) Math.sin(a), n = neck + thick / 2;
    p.setStrokeWidth(thin);
    c.drawLine(x, y, x + u * n, y + v * n, p);
    p.setStrokeWidth(thick);
    c.drawLine(x + u * n, y + v * n, x + u * len, y + v * len, p);
  }

  private static Bitmap day(Calendar c, int kind) {
    Bitmap b = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
    Canvas k = new Canvas(b);
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    if (kind == Parts.FULL) k.drawColor(0xFFFFFFFF);
    else if (kind == Parts.NIGHT) plate(k);
    p.setTextAlign(Paint.Align.CENTER);
    p.setTypeface(Scene.semi);
    p.setColor(kind == Parts.BARE ? 0xC8FFFFFF : kind == Parts.NIGHT ? 0xFFFF453A : RED);
    p.setTextSize(33);
    p.setLetterSpacing(.02f);
    k.drawText(new SimpleDateFormat("EEE", Locale.UK).format(c.getTime()).toUpperCase(Locale.UK), S / 2f, 53, p);
    p.setTypeface(Scene.med);
    p.setColor(kind == Parts.FULL ? INK : 0xFFF6F6F8);
    p.setTextSize(112);
    p.setLetterSpacing(-.04f);
    k.drawText("" + c.get(Calendar.DAY_OF_MONTH), S / 2f - 2, 151, p);
    return Scene.finish(b, kind);
  }

  private Live() {}
}

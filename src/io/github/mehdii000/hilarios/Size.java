package io.github.mehdii000.hilarios;

import android.graphics.*;
import android.util.Log;
import android.view.*;

/**
 * The only place that knows how large the screen really is. Everything else is drawn on a sheet that is always 1080
 * wide and as tall as the screen is in that measure (2400 where it all began). So a length anywhere in this app means
 * the same on every phone. Only at the borders, where Android speaks of real pixels, it is translated, with what
 * stands here: raw touches, windows and the regions in them, pictures of the screen, the keyboard, the bars of the
 * system. On a screen 1080 wide nothing is translated at all.
 */
final class Size {
  static final int W = 1080, H;

  /** real pixels for one of the sheet */
  static final float K;

  /**
   * How much further down the lower edge is than on a sheet of 2400. Whatever belongs to the lower edge (dock, home
   * bar, capsule) stands that much lower.
   */
  static final int LOWER;

  /**
   * The same for the rows of icons. A tall screen has half of it above and half below them, a short one takes it all
   * from above: below them is no room to give away.
   */
  static final int DOWN;

  /** height of the status bar */
  static final int BAR;

  /** For our own pictures as large as the screen: nothing, unless they have to be enlarged. */
  static final Paint P;

  static {
    Point p = App.screen == null ? new Point(W, 2400) : App.screen;
    K = p.x / (float) W;
    H = (int) Math.ceil(p.y / K - .01f);
    LOWER = H - 2400;
    DOWN = LOWER < 0 ? LOWER : LOWER / 2;
    BAR = Math.round(App.bar / K);
    P = K == 1 ? null : new Paint(Paint.FILTER_BITMAP_FLAG);
    Log.i("HilariOS", "screen " + p.x + " x " + p.y + ", sheet " + W + " x " + H + ", status bar " + BAR);
  }

  // ---- from the sheet to the screen ----
  static int px(float v) { return Math.round(v * K); }

  static Rect px(Rect r) { return K == 1 ? r : new Rect(px(r.left), px(r.top), px(r.right), px(r.bottom)); }

  static Rect px(float l, float t, float r, float b) { return new Rect(px(l), px(t), px(r), px(b)); }

  static Region region(float l, float t, float r, float b) { return new Region(px(l, t, r, b)); }

  /** One row of pixels in a picture of the screen, there also where a pixel of the sheet is less than one. */
  static Rect row(float l, float t, float r) { return new Rect(px(l), px(t), px(r), px(t) + 1); }

  /** The first thing whoever draws straight into a window does. */
  static void on(Canvas c) {
    if (K != 1) c.scale(K, K);
  }

  /** A view that is as large as the sheet and shows, and hears, all of it in the size of the screen. */
  static <V extends View> V fit(V v) {
    if (K == 1) return v;
    v.setPivotX(0);
    v.setPivotY(0);
    v.setScaleX(K);
    v.setScaleY(K);
    return v;
  }

  // ---- pictures painted once and drawn often: as fine as the screen, or names and thin lines would be soft ----
  /** An empty one that covers w x h of the sheet. */
  static Bitmap picture(int w, int h) { return Bitmap.createBitmap(px(w), px(h), Bitmap.Config.ARGB_8888); }

  /** To paint it with the lengths of the sheet. */
  static Canvas canvas(Bitmap b) {
    Canvas c = new Canvas(b);
    on(c);
    return c;
  }

  /** Puts it on the sheet. */
  static void draw(Canvas c, Bitmap b, float x, float y, Paint p) {
    if (K == 1) {
      c.drawBitmap(b, x, y, p);
      return;
    }
    c.save();
    c.translate(x, y);
    c.scale(1 / K, 1 / K);
    c.drawBitmap(b, 0, 0, p);
    c.restore();
  }

  // ---- from the screen to the sheet ----
  static float in(float px) { return px / K; }

  /** A length that must not be lost: rounded up. */
  static int up(int px) { return (int) Math.ceil(px / K - .01f); }

  static float x(MotionEvent e) { return e.getRawX() / K; }

  static float y(MotionEvent e) { return e.getRawY() / K; }

  /** A copy with its places, all of them, on the sheet and not in the window: to measure speeds with. */
  static MotionEvent copy(MotionEvent e) {
    MotionEvent c = MotionEvent.obtain(e);
    c.setLocation(e.getRawX(), e.getRawY());
    if (K != 1) {
      Matrix m = new Matrix();
      m.setScale(1 / K, 1 / K);
      c.transform(m);
    }
    return c;
  }

  /** A picture of the whole screen, and not the small one of a card. */
  static boolean whole(Bitmap b) { return b.getWidth() == px(W); }

  private Size() {}
}

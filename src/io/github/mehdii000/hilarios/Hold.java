package io.github.mehdii000.hilarios;

import android.graphics.*;
import java.util.*;

/**
 * The small glass menu under a card of the app switcher that is being held. The same sheet, rows and signs as on the
 * home screen (Menu), but it lives on the motion thread, like the cards. An iPhone has no such menu. It is here because
 * there has to be a way to close everything without a button that is always in the way.
 */
final class Hold {
  /** Where the sheet begins: right below a card that has made room (Deck.LEAN). */
  private static final float TOP = 1808 + Size.LOWER, X = (Scene.W - Menu.W) / 2f;
  final Spring open = new Spring(.25f, 1);
  /** The card it belongs to, also while it is closing. */
  Deck.Card card;
  private final RectF sheet = new RectF(), now = new RectF();
  private List<Menu.Row> rows = List.of();
  private int pressed = -1;

  boolean up() { return open.to > 0; }

  boolean seen() { return card != null; }

  void show(Deck deck, Deck.Card c, List<Menu.Row> l) {
    if (card != null && card != c) card.lean.set(0);
    card = c;
    deck.hold(c);
    rows = l;
    pressed = -1;
    sheet.set(X, TOP, X + Menu.W, TOP + l.size() * Menu.ROW + 2 * Menu.PAD);
    open.tune(.25f, 1);
    open.to = 1;
    c.press.to = 0;
    c.lean.tune(.34f, .88f);
    c.lean.to = 1;
  }

  void close() {
    if (open.to == 0) return;
    open.tune(.20f, 1);
    open.to = 0;
    pressed = -1;
    back();
  }

  /** Only the sheet goes, the cards stay as they are: they are about to fly away. */
  void fold() {
    if (open.to == 0) return;
    open.tune(.16f, 1);
    open.to = 0;
    pressed = -1;
  }

  /** The cards come together again. */
  void back() {
    if (card != null) {
      card.lean.tune(.36f, .9f);
      card.lean.to = 0;
    }
  }

  void clear() {
    open.set(0);
    if (card != null) card.lean.set(0);
    card = null;
    rows = List.of();
    pressed = -1;
  }

  boolean step(float dt) {
    if (card == null) return false;
    open.step(dt);
    boolean go = !open.rest(.002f);
    if (!go && open.x == 0 && card.lean.x == 0) card = null;
    return go;
  }

  private float top(int n) { return sheet.top + Menu.PAD + n * Menu.ROW; }

  private int at(float x, float y) {
    if (x < sheet.left || x > sheet.right) return -1;
    for (int n = 0; n < rows.size(); n++)
      if (y >= top(n) && y < top(n) + Menu.ROW) return n;
    return -1;
  }

  /** True if the finger has come to another row. */
  boolean touch(float x, float y) {
    int n = at(x, y);
    boolean on = n != pressed && n >= 0;
    pressed = n;
    return on;
  }

  /** The finger has lifted: what is to be done, or null. */
  Runnable let(float x, float y) {
    int n = at(x, y);
    pressed = -1;
    return n < 0 ? null : rows.get(n).go;
  }

  boolean on(float x, float y) { return sheet.contains(x, y); }

  /** behind = the home screen out of focus, which is what lies there. */
  void draw(Canvas c, Soft behind) {
    float k = open.x;
    if (k <= .004f) return;
    float e = Math.min(1, k),
          a = Scene.cl(open.to > 0 ? (k - .22f) * 2.6f
                                   : (k - .25f)
                      * 2) /* small it would be an empty pill on top of the card, which is only just making room */,
          in = Soft.smooth((k - .30f) / .5f), x = sheet.centerX();
    now.set(Scene.mix(x - 150, sheet.left, e), Scene.mix(sheet.top - 60, sheet.top, e),
        Scene.mix(x + 150, sheet.right, e), Scene.mix(sheet.top + 60, sheet.bottom, e));
    synchronized (Scene.class) { // the paints and the glass are shared with the home screen
      Glass.over(c, now, Scene.mix(46, Menu.RAD, e), Glass.TINTED, a, behind, 1, .12f);
      if (in <= .01f) return;
      c.save();
      c.clipRect(now);
      c.translate(now.left, now.top);
      c.scale(now.width() / sheet.width(), now.height() / sheet.height());
      c.translate(-sheet.left, -sheet.top);
      for (int n = 0; n < rows.size(); n++)
        Menu.row(c, rows.get(n), sheet, top(n), n == pressed, in);
      c.restore();
    }
  }
}

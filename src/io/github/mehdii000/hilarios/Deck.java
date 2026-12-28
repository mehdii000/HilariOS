package io.github.mehdii000.hilarios;

import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.text.*;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;

/**
 * The app switcher: your last apps as a stack of cards, newest on the right. All of it lives on the motion thread (see
 * Gestures); only slow look-ups go elsewhere. One card, the hero, is moved by the Stage's springs. The others keep
 * their place next to it, so when the hero grows the whole stack grows with it, like a camera moving closer. The list
 * holds app names only (in this app's private storage). The pictures stay in memory and are never written anywhere. Two
 * ways through it: the stack (stack = 1, one card in focus) and side by side at full size (stack = 0), while a finger
 * moves along the home bar from app to app.
 */
final class Deck {
  static final int W = Scene.W, H = Scene.H, MOST = 14, PICTURES = 9, PW = 756, PH = Math.round(.7f * H);

  /** between two apps that lie side by side */
  static final int GAP = 66;

  /** Card size against the screen and height of its centre, as on an iPhone. */
  static final float K = .70f, CY = H * .49f;
  /** The same for a card that has its menu open: it steps back and makes room below. */
  private static final float LEAN = 1050 + .7f * Size.LOWER;

  static final class Card {
    /** what a card without a picture is painted with, and what it was made from */
    Shader glow;
    Bitmap glowOf;
    int glowBack;
    final String pkg;
    Scene.Item item;
    Bitmap title, pic;
    BitmapShader sh;
    /** The picture still shows the clock and the home bar. */
    boolean raw, tossed;

    /** past the right edge when the stack left: it must not travel through the picture */
    boolean away;

    /** a finger is on it */
    boolean hand;

    /** pushed up, or on its way back down */
    boolean lift;

    /**
     * While a finger pushes it up and after it was thrown away it stays at this distance from the focus: it moves
     * straight up, whatever the row does.
     */
    float hold;

    /**
     * Its place in the row, how far a finger pushed it up, how firmly it is pressed, how far it has made room for its
     * menu.
     */
    final Spring slot = new Spring(.42f, .92f), up = new Spring(.34f, .86f), press = new Spring(.35f, .975f),
                 lean = new Spring(.34f, .9f);

    Card(String p) { pkg = p; }

    boolean app() { return item != null && item.cn != null; }

    void picture(Bitmap b, boolean raw) {
      pic = b;
      this.raw = raw;
      frost = null;
      sh = shader(b);
    }

    private static BitmapShader shader(Bitmap b) {
      if (b == null) return null;
      BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
      s.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
      return s;
    }

    /** The app is locked: this is what is shown of it, and pic only the plain part. */
    Frost frost;

    void frost(Frost f) {
      if (mist > 0 && f != null) f.thaw(); /* it came too late, the other way out has begun */
      picture(f == null ? null : f.plain, false);
      frost = f;
    }

    /** the newest order for such a glass, older ones do not count any more */
    int job;

    /**
     * What a locked app really looks like, only while it is in the hand. Once it is let go the glass forms over it,
     * or, if there is none, it fades into the plain card with its icon.
     */
    private Bitmap bare;
    private BitmapShader bareS;
    private float mist, waited;
    private boolean misty;
    /** its glass is being made */
    boolean due;

    void bare(Bitmap b) {
      bare = b;
      bareS = shader(b);
      mist = waited = 0;
      misty = false;
      if (b == null) {
        ice.set(1);
        if (frost != null) frost.thaw();
      } else ice.set(0);
    }

    /** in the hand, or the glass is still forming */
    boolean bare() { return bare != null; }

    /** 0 = no glass yet, 1 = all of it. */
    final Spring ice = new Spring(.54f, 1);
    {
      ice.set(1);
    }
    /** How much of it has cleared up already, on the way back into the app; where on the card it began to form. */
    float clear;

    /** and how far its picture has moved to where the app is */
    float still, atX = PW / 2f, atY = PH / 2f;

    void at(float x, float y) {
      atX = x;
      atY = y;
    }

    void let(float x, float y) {
      if (bare == null) return;
      at(x, y);
      misty = true;
    }

    private boolean step(float dt) {
      if (!misty) return false;
      if (frost != null && frost.sharp()) {
        ice.to = 1;
        ice.step(dt);
        if (ice.x > .985f) bare(null);
        return true;
      }
      if (!due || (waited += dt) > .3f) {
        mist += dt / .26f;
        if (mist >= 1) bare(null);
      }
      return true;
    }
  }

  final ArrayList<Card> cards = new ArrayList<>();
  private final Gestures g;
  private final Set<String> none = new HashSet<>(), asked = new HashSet<>();
  private String waiting;
  private boolean shown;

  /**
   * The finger went along the home bar to another app: the row stays in the order it had, so the next swipe goes on
   * from there and one back returns. here = the app it stopped at. It only becomes the newest once somebody touches it,
   * or stays (Gestures.settled).
   */
  private Card here;

  boolean fixed() { return here != null; }

  void stay(Card c) { here = c != null && !cards.isEmpty() && cards.get(0) != c ? c : null; }

  void here(Card c) { here = c; }

  /** That app is in use now. */
  void settled() {
    Card c = here;
    if (c == null) return;
    here = null;
    if (shown) {
      waiting = c.pkg;
      return;
    }
    if (cards.remove(c)) cards.add(0, c);
    places();
    save();
  }

  /**
   * pos: which place in the row has the focus. enter: the neighbours come in. stack: 0 = side by side while the finger
   * is down, 1 = stacked. out: 1 = the whole stack has left for the home screen. rise: pulled up by the home bar.
   * alone: a single card sits in the middle. apart: a card is being opened, so the others make way to both sides.
   */
  final Spring pos = new Spring(.50f, 1), enter = new Spring(.30f, .845f), stack = new Spring(.531f, .94f),
               out = new Spring(.40f, 1), rise = new Spring(.30f, .9f), alone = new Spring(.5f, 1),
               apart = new Spring(.25f, 1);
  private final Spring[] springs = {pos, enter, stack, out, alone, apart};
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG),
                      bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private final Matrix m = new Matrix();
  private final RectF r = new RectF(), q = new RectF();
  private final Rect one = Size.row(316, 2362 + Size.LOWER, 764);
  private final float[] a = new float[2], b = new float[2];
  private Bitmap shadow;

  Deck(Gestures g) { this.g = g; }

  // ---- which apps --------------------------------------------------------------------------------------------
  Card find(String pkg) {
    for (Card c : cards)
      if (c.pkg.equals(pkg)) return c;
    return null;
  }

  /**
   * This app is in front now. opening = after a card was chosen, so it is not just the thrown away one, still there
   * behind the cards. While the cards are on screen their order must not change under your finger, so it waits.
   */
  void used(String pkg, boolean opening) {
    g.later(this::look);
    if (shown) {
      if (opening) g.afresh.remove(pkg);
      if (!g.afresh.contains(pkg)) waiting = pkg;
      return;
    }
    if (!Home.front) g.afresh.remove(pkg);
    if (here != null) {
      if (here.pkg.equals(pkg)) return;
      settled();
    }
    Card c = find(pkg);
    if (c != null) {
      if (cards.get(0) != c) {
        cards.remove(c);
        cards.add(0, c);
        places();
        save();
      }
      return;
    }
    if (!Scene.ready || none.contains(pkg) || !asked.add(pkg)) return;
    g.later(() -> {
      Card n = make(pkg);
      g.ui.post(() -> {
        if (!asked.remove(pkg)) return;
        if (n == null) {
          none.add(pkg);
          return;
        }
        if (find(pkg) != null) return;
        if (shown) waiting = pkg;
        else {
          cards.add(0, n);
          trim();
          places();
          save();
        }
      });
    });
  }

  /** An app was updated: its card gets the new icon, name and way in. */
  void renew(String pkg) {
    g.later(() -> {
      Card n = make(pkg);
      g.ui.post(() -> {
        none.remove(pkg);
        Card c = find(pkg);
        if (c == null) return;
        if (n == null) {
          gone(pkg);
          return;
        }
        c.item = n.item;
        c.title = n.title;
        g.stage.poke();
      });
    });
  }

  /** The icons are other ones now, or the clock has gone on. */
  void dressed() {
    boolean some = false;
    Map<Card, Scene.Item> lack = new HashMap<>();
    synchronized (Scene.class) {
      for (Card c : cards)
        if (c.item != null && c.item.cn != null) {
          Bitmap b = Scene.kept(c.item.cn);
          if (b == null) lack.put(c, c.item);
          else if (b != c.item.icon) {
            c.item.icon = b;
            some = true;
          }
        }
    }
    if (some) g.stage.poke();
    if (lack.isEmpty()) return;
    g.later(() -> {
      Map<Card, Bitmap> made = new HashMap<>();
      lack.forEach((c, i) -> {
        Bitmap b = Scene.art(g, i.cn);
        b.prepareToDraw();
        made.put(c, b);
      });
      g.ui.post(() -> {
        synchronized (Scene.class) {
          made.forEach((c, b) -> {
            Scene.Item i = lack.get(c);
            if (c.item != i) return; /* updated meanwhile */
            Bitmap n = Scene.kept(i.cn);
            if (n != null || Style.worn(b)) i.icon = n != null ? n : b;
          });
        }
        g.stage.poke();
      });
    });
  }

  /**
   * Slow. For films and tests: only the apps named in the file "cards" are shown, as long as it is younger than 20
   * minutes, so nobody's own apps end up in a picture.
   */
  private volatile Set<String> only;
  private final List<Card> aside = new ArrayList<>(), order = new ArrayList<>();

  /**
   * For tests: a line "locked io.github.mehdii000.hilarios.bell" in that file treats it like an app its owner has
   * locked.
   */
  boolean locked(String p) {
    Set<String> o = only;
    return o != null && o.contains("locked " + p);
  }

  boolean may(Card c) {
    Set<String> o = only;
    return o == null || o.contains(c.pkg);
  }

  private File dir() { return g.getExternalFilesDir(null); }

  private void look() {
    try {
      File f = new File(dir(), "cards");
      only = System.currentTimeMillis() - f.lastModified() > 1200000 ? null
                                                                     : new HashSet<>(Files.readAllLines(f.toPath()));
    } catch (IOException | RuntimeException e) {
      only = null;
    }
  }

  private void trim() {
    while (cards.size() > MOST)
      cards.remove(cards.size() - 1);
    for (int i = PICTURES; i < cards.size(); i++)
      cards.get(i).picture(null, false);
  }

  private void places() {
    for (int i = 0; i < cards.size(); i++)
      cards.get(i).slot.set(i);
  }

  /** Slow: looks the app up. Null when it is nothing you could open yourself, such as a permission question. */
  private Card make(String pkg) {
    PackageManager pm = g.getPackageManager();
    Scene.Item i = Scene.any(pkg);
    if (i == null) {
      List<ResolveInfo> l = pm.queryIntentActivities(
          new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg), 0);
      if (l.isEmpty()) return null;
      i = new Scene.Item();
      i.cn = new ComponentName(pkg, l.get(0).activityInfo.name);
      i.label = String.valueOf(l.get(0).loadLabel(pm));
      i.icon = Scene.art(g, i.cn);
      i.icon.prepareToDraw();
    }
    Card c = new Card(pkg);
    c.item = i;
    c.title = title(i.label);
    return c;
  }

  private static Bitmap title(String s) {
    TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    t.setTypeface(Scene.med);
    t.setTextSize(44);
    t.setColor(0xFFFFFFFF);
    t.setShadowLayer(8, 0, 1.5f, 0x66000000);
    String e = TextUtils.ellipsize(s, t, 520, TextUtils.TruncateAt.END).toString();
    Bitmap o = Size.picture((int) t.measureText(e) + 24, 77);
    Size.canvas(o).drawText(e, 10, 54, t);
    o.prepareToDraw();
    return o;
  }

  /** Apps removed from the phone before the saved list was read. */
  private final Set<String> dead = new HashSet<>();
  private boolean loaded;

  void gone(String pkg) {
    if (!loaded) dead.add(pkg);
    none.remove(pkg);
    asked.remove(pkg);
    if (pkg.equals(waiting)) waiting = null;
    Card c = find(pkg);
    if (c == null) return;
    if (c == here) here = null;
    if (shown) {
      if (!c.tossed) toss(c, 0);
      g.stage.lost(c);
    } else {
      cards.remove(c);
      places();
      save();
    }
  }

  private String saved = "";

  private void save() {
    StringBuilder s = new StringBuilder();
    for (Card c : cards)
      if (c.app()) s.append(c.pkg).append('\n');
    String o = s.toString();
    if (o.equals(saved)) return;
    saved = o;
    g.later(() -> {
      try {
        Files.write(g.getFileStreamPath("recent").toPath(), o.getBytes());
      } catch (Exception e) {
      }
    });
  }

  /** Slow: the list from before the last restart. */
  void load() {
    look();
    if (shadow == null) shadow = bake();
    List<Card> l = new ArrayList<>();
    StringBuilder o = new StringBuilder();
    try {
      for (String s : Files.readAllLines(g.getFileStreamPath("recent").toPath())) {
        o.append(s).append('\n');
      }
      for (String s : o.toString().split("\n")) {
        Card c = s.isEmpty() ? null : make(s);
        if (c != null) l.add(c);
      }
    } catch (IOException e) {
    }
    String disk = o.toString();
    g.ui.post(() -> {
      if (saved.isEmpty()) saved = disk;
      for (Card c : l)
        if (find(c.pkg) == null && !dead.contains(c.pkg)) cards.add(c);
      loaded = true;
      dead.clear();
      if (!shown) {
        trim();
        places();
      }
    });
  }

  // ---- showing -----------------------------------------------------------------------------------------------
  /**
   * Gets the row ready. pkg = the app in front, which gets the first place even when it is not one you could open
   * yourself; null = coming from the home screen.
   */
  Card begin(String pkg, boolean along) {
    Card f = null;
    if (pkg != null) {
      f = find(pkg);
      if (f == null) f = new Card(pkg);
      if (!along || f != here) {
        here = null;
        cards.remove(f);
        cards.add(0, f);
      }
    }
    Set<String> o = only;
    order.clear();
    if (o != null) {
      Card k = f;
      order.addAll(cards);
      cards.removeIf(c -> {
        boolean no = c != k && !o.contains(c.pkg);
        if (no) aside.add(c);
        return no;
      });
    }
    shown = true;
    places();
    for (Card c : cards) {
      c.up.set(0);
      c.press.set(0);
      c.lean.set(0);
      c.tossed = c.away = c.hand = c.lift = false;
    }
    rise.set(0);
    out.set(0);
    enter.set(along ? 1 : 0);
    apart.set(0);
    alone.set(cards.size() < 2 ? 1 : 0);
    return cards.isEmpty() ? null : f != null ? f : cards.get(0);
  }

  /** Nothing is in the hand any more: nothing sharp of a locked app stays. */
  void thaw() {
    for (Card c : cards) {
      c.bare(null);
      c.clear = c.still = 0;
    }
    tell();
  }

  /** For tests/pane.sh. */
  private void tell() {
    int n = 0;
    boolean some = false;
    for (Card c : cards)
      if (g.guarded(c.pkg)) {
        some = true;
        if (c.bare() || (c.frost == null ? c.pic != null : c.frost.sharp())) n++;
      }
    if (some) Log.i("HilariOS", "sharp pictures of locked apps: " + n);
  }

  void end() {
    if (!shown) return;
    shown = false;
    held = null;
    thaw();
    cards.removeIf(c -> c.tossed || !c.app());
    if (!aside.isEmpty()) {
      order.removeIf(c -> !aside.contains(c) && !cards.contains(c));
      cards.clear();
      cards.addAll(order);
      aside.clear();
    }
    order.clear();
    if (here != null && !cards.contains(here)) here = null;
    trim();
    places();
    save();
    if (waiting != null) {
      String w = waiting;
      waiting = null;
      used(w, false);
    }
  }

  boolean step(float dt) {
    boolean go = false;
    for (Spring s : springs)
      if (s.x != s.to || s.v != 0) {
        s.step(dt);
        go |= !s.rest(.0012f);
      }
    if (rise.x != rise.to || rise.v != 0) {
      rise.step(dt);
      go |= !rise.rest(.4f);
    }
    boolean far = false;
    for (Card c : cards) {
      if (c.slot.x != c.slot.to || c.slot.v != 0) {
        c.slot.step(dt);
        go |= !c.slot.rest(.0012f);
      }
      if (c.up.x != c.up.to || c.up.v != 0) {
        c.up.step(dt);
        go |= !c.up.rest(.4f);
      }
      if (c.press.x != c.press.to || c.press.v != 0) {
        c.press.step(dt);
        go |= !c.press.rest(.004f);
      }
      if (c.lean.x != c.lean.to || c.lean.v != 0) {
        c.lean.step(dt);
        go |= !c.lean.rest(.002f);
      }
      if (c.misty) {
        go |= c.step(dt);
        if (!c.misty) tell();
      }
      if (c.lift && !c.hand && !c.tossed) {
        float w = slot(c) - focus();
        c.hold += (w - c.hold) * (1 - (float) Math.exp(-dt * 16));
        if (c.up.x == 0 && c.up.to == 0 && Math.abs(w - c.hold) < .002f) c.lift = false;
        go = true;
      } /* the row may have moved on meanwhile: it comes down in its new place */
      far |= c.tossed && c.up.x < -PH - 400;
    }
    if (far) {
      for (Card c : cards)
        if (c.tossed && c.up.x < -PH - 400) c.bare(null);
      cards.removeIf(c -> c.tossed && c.up.x < -PH - 400);
      if (left() == cards.size()) {
        alone.to = left() < 2 ? 1 : 0;
        go |= alone.x != alone.to;
      }
    } /* only now, or the card would drift sideways while it flies */
    return go;
  }

  /**
   * Throws a card away; the others close the gap at once, starting from where the finger already moved them. Any
   * others in hand stay where they are.
   */
  void toss(Card c, float v) {
    float h = d(c), f = focus();
    Map<Card, Float> was = new HashMap<>();
    for (Card k : cards)
      if (k != c && !k.tossed) was.put(k, k.lift ? k.slot.x : slot(k));
    if (c.pkg.equals(waiting)) waiting = null;
    if (c == here) here = null;
    c.hold = h;
    c.tossed = true;
    c.hand = false;
    c.press.to = 0;
    c.lean.to = 0;
    c.up.tune(.40f, 1);
    c.up.v = Math.min(v, -2500);
    c.up.to = -PH - 700;
    float at = Math.round(pos.to);
    if (c.slot.to < at) at--;
    int n = 0;
    for (Card k : cards)
      if (!k.tossed) k.slot.to = n++;
    pos.tune(.42f, .92f);
    pos.to = Math.max(0, Math.min(n - 1, at));
    was.forEach((k, x) -> {
      if (!k.lift) k.slot.x += x - slot(k);
    });
    pos.x += f - focus();
  }

  /** Only up and away, the row stays as it is: all of them go. */
  void up(Card c) {
    c.hold = d(c);
    c.tossed = true;
    c.hand = c.lift = false;
    c.press.to = 0;
    c.up.tune(.42f, 1);
    c.up.v = -2200;
    c.up.to = -PH - 700;
    if (c == here) here = null;
    if (c.pkg.equals(waiting)) waiting = null;
  }

  int left() {
    int n = 0;
    for (Card c : cards)
      if (!c.tossed) n++;
    return n;
  }

  /** How far the older cards have already moved into the place of one that is being pushed up. */
  private static float pull(Card c) {
    if (!c.lift || c.tossed) return 0;
    float u = Scene.cl(-c.up.x / 1500);
    return u * (float) Math.sqrt(u);
  } /* gently at first: a card that is only lifted a little must not stir the others */

  /** Takes a card out of the row, so a finger can push it up. */
  void lift(Card c) {
    if (!c.lift) c.hold = d(c);
    c.lift = c.hand = true;
  }

  /**
   * Pushing away a card that is newer than the one in focus must not move the focused one: both its place and the
   * focus slide along.
   */
  private float focus() {
    float f = pos.x, t = Math.round(pos.to);
    for (Card l : cards)
      if (l.lift && l.slot.to < t) f -= pull(l);
    return f;
  }

  /** How many places a card is from the focus right now. */
  private float d(Card c) { return c.lift || c.tossed ? c.hold : slot(c) - focus(); }

  private float slot(Card c) {
    float x = c.slot.x;
    for (Card l : cards)
      if (l.lift && l != c && l.slot.x < c.slot.x) x -= pull(l);
    return x;
  }

  /**
   * From an iPhone recording: the card in focus is in the middle, the next newer one begins at 55 % of the width, the
   * older ones at 2 % and less.
   */
  private static final float NEAR = 229;

  /**
   * Left edge and size of a card d places older than the one in focus. Older ones huddle together towards the left
   * edge, newer ones leave to the right.
   */
  private void at(float d, float[] o) {
    d = Math.max(-2.2f, Math.min(9, d));
    o[0] = Scene.mix(-56 + NEAR * (float) Math.exp(-1.044 * d), W * (1 - K) / 2, alone.x);
    o[1] = K * (1 - .0148f * (Math.max(-1, d) + 1));
  }

  /** The other way round: how many places from the focus is a card whose left edge is here. */
  private static float places(float left) { return (float) (-Math.log(Math.max(left + 56, 40) / NEAR) / 1.044); }

  /** Where a card rests with the row as it is now. */
  void rest(Card c, RectF o) {
    at(d(c), a);
    float w = W * a[1], h = H * a[1];
    o.set(a[0], CY - h / 2, a[0] + w, CY + h / 2);
  }

  /** Where a card is right now, given where the hero is. */
  void now(Card c, Card hero, RectF at, RectF o) {
    float d = d(c);
    if (c == hero) o.set(at);
    else {
      at(d(hero), a);
      at(d, b);
      float z = at.width() / (W * a[1]), k = stack.x, w = at.width() * (.8f + .2f * enter.x),
            x = at.centerX() + (hero.slot.x - c.slot.x) * (at.width() + GAP) - w / 2;
      x = Scene.mix(x, at.left + (b[0] - a[0]) * z, k) - (1 - enter.x) * 420
          + apart.x * (c.slot.x < hero.slot.x ? W * 1.05f : -W * .5f);
      w = Scene.mix(w, W * b[1] * z, k);
      float h = w * H / W;
      o.set(x, at.centerY() - h / 2, x + w, at.centerY() + h / 2);
    }
    if (c.press.x != 0) o.inset(o.width() * .014f * c.press.x, o.height() * .014f * c.press.x);
    if (c.lean.x != 0) {
      float k = 1 - .13f * c.lean.x, w = o.width() * k / 2, h = o.height() * k / 2,
            x = Scene.mix(o.centerX(), W / 2f, Scene.cl(c.lean.x)), y = Scene.mix(o.centerY(), LEAN, c.lean.x);
      o.set(x - w, y - h, x + w, y + h);
    }
    o.offset(c.away ? W * 4 : (c.tossed ? 0 : -out.x * far) + aside(c), c.up.x + rise.x);
  }

  /**
   * The card whose menu is open (Hold). The others make way for it, so that nothing but the home screen lies behind
   * the glass; they go to the side they are on, and it comes out from under the newer one instead of jumping in front.
   */
  private Card held;
  private float left, right;

  void hold(Card c) {
    held = c;
    if (c == null) return;
    at(d(c) + 1, a);
    left = Math.max(0, a[0] + W * a[1] - 150);
    at(d(c) - 1, a);
    right = Math.max(0, 930 - a[0]);
  }

  private float aside(Card c) {
    return held == null || c == held ? 0 : held.lean.x * (c.slot.x > held.slot.x ? -left : right);
  }

  /** How far to the left the whole stack is right now. */
  float slid() { return out.x * far; }

  /** How far the stack has to move until its last card is off the screen. */
  private float far = W * 1.1f;

  void farewell(Card hero, RectF at) {
    float x = 0, o = out.x;
    out.x = 0;
    for (Card c : cards)
      if (!c.tossed) {
        c.away = false;
        now(c, hero, at, r);
        c.away = r.left >= W;
        if (!c.away) x = Math.max(x, r.right);
      }
    out.x = o;
    float n = Math.max(W * .5f, x + 90);
    if (o > 0) out.x = o * far / n;
    far = n;
  }

  /**
   * From the home screen, while the finger is still down: only the newest card looks in from the left, up to 40 % of
   * the width.
   */
  void peek(RectF at) { out.to = Scene.cl((at.right - .40f * W) / far); }

  /** The card under a finger; the newer one lies on top. */
  Card hit(float x, float y, Card hero, RectF at) {
    for (Card c : cards) {
      if (c.tossed) continue;
      now(c, hero, at, r);
      if (r.contains(x, y)) return c;
    }
    return null;
  }

  // ---- scrolling --------------------------------------------------------------------------------------------
  private float from, edge;

  /** A finger takes hold of this card (or of the one in focus). */
  void grip(Card c) {
    float d = c == null ? 0 : Math.max(-1, Math.min(.35f, c.slot.x - pos.x));
    from = pos.x + d;
    at(d, a);
    edge = a[0];
    pos.set(pos.x);
  }

  void drag(float dx) {
    float x = from - places(edge + dx), n = Math.max(0, left() - 1);
    pos.set(x < 0 ? -band(-x) : x > n ? n + band(x - n) : x);
  }

  private static float band(float o) { return .5f * o / (1 + o); }

  /**
   * Let go: the row runs on with the finger's speed and stops with a card in focus, never against the direction of the
   * flick.
   */
  void fling(float dx, float vx) {
    float n = Math.max(0, left() - 1), l = edge + dx, x = from - places(l), t = from - places(l + vx * .142f);
    t = Math.abs(vx) < 350 ? Math.round(t)
        : vx > 0           ? (float) Math.ceil(Math.max(t, x) - .15f)
                           : (float) Math.floor(Math.min(t, x) + .15f);
    boolean past = pos.x < 0 || pos.x > n;
    pos.tune(past ? .35f : .48f, past ? .85f : 1);
    pos.v = past ? 0 : Math.max(-22, Math.min(22, vx / (1.044f * Math.max(l + 56, 60))));
    pos.to = Math.max(0, Math.min(n, t));
  }

  // ---- drawing ----------------------------------------------------------------------------------------------
  private static Bitmap bake() {
    int s = 6, e = 110;
    Bitmap o = Bitmap.createBitmap((PW + 2 * e) / s, (PH + 2 * e) / s, Bitmap.Config.ARGB_8888);
    Paint k = new Paint(Paint.ANTI_ALIAS_FLAG);
    k.setColor(0x73000000);
    k.setMaskFilter(new BlurMaskFilter(48f / s * 2, BlurMaskFilter.Blur.NORMAL));
    new Canvas(o).drawRoundRect(e / s, e / s, (float) (PW + e) / s, (float) (PH + e) / s, 20, 20, k);
    o.prepareToDraw();
    return o;
  }

  private final RectF[] spot = new RectF[MOST + 4];
  {
    for (int i = 0; i < spot.length; i++)
      spot[i] = new RectF();
  }

  private float solid(Card k, Card hero) { return k == hero ? 1 : Scene.cl(3.3f - d(k) * stack.x); }

  /**
   * Works out where every card is for this frame. cover = the part of the screen that solid cards hide completely, so
   * nothing has to be painted there; empty when there is none.
   */
  void place(Card hero, RectF at, Card not, RectF cover) {
    cover.setEmpty();
    boolean open = true;
    for (int i = 0; i < cards.size() && i < spot.length; i++) {
      Card k = cards.get(i);
      RectF o = spot[i];
      now(k, hero, at, o);
      if (!open || k == not || k.tossed || k.lift || k.lean.x != 0 || o.right <= 0 || o.left >= W) continue;
      if (solid(k, hero) < 1) {
        open = false;
        continue;
      }
      if (cover.isEmpty()) cover.set(o);
      else if (o.right >= cover.left + Stage.round(cover.width()) && o.left < cover.left) {
        cover.left = o.left;
        cover.top = Math.max(cover.top, o.top);
        cover.bottom = Math.min(cover.bottom, o.bottom);
      } else open = false;
    }
    if (!cover.isEmpty()) cover.inset(38, 38);
  }

  /**
   * Paints every card, oldest first, except the one given in not. al = how solid the hero is; the others are gone once
   * it covers the screen. Uses the places from place().
   */
  void draw(Canvas c, Card hero, Card not, float al, int back) {
    for (int i = Math.min(cards.size(), spot.length) - 1; i >= 0; i--) {
      Card k = cards.get(i);
      if (k == not || al < 1 && k != hero) continue;
      r.set(spot[i]);
      if (r.right <= 0 || r.left >= W || r.bottom <= -40 || r.top >= H) continue;
      float d = d(k), f = al * solid(k, hero);
      if (f <= .004f) continue;
      float z = r.width() / PW;
      if (shadow != null && z < 1.4f && f > .3f) shadow(c, r, z, f);
      // The next card lies over most of this one. What nobody can see is not painted.
      float end = W;
      Card n = i > 0 ? cards.get(i - 1) : null;
      if (n != null && al >= 1 && n != not && !n.tossed && !n.lift && n.lean.x == 0 && k.lean.x == 0 && n.press.x < .01f
          && k.press.x < .01f && spot[i - 1].top <= r.top + 1 && spot[i - 1].bottom >= r.bottom - 1)
        end = spot[i - 1].left + Stage.round(spot[i - 1].width()) + 2;
      boolean cut = end < Math.min(W, r.right);
      if (cut && end <= 0) continue;
      if (cut) {
        c.save();
        c.clipRect(0, 0, end, H);
      }
      float calm = held == null ? 0 : Scene.cl(held.lean.x);
      if (k == held) d *= 1 - calm;
      face(c, k, r, f, Math.max(Scene.cl(d * .42f) * stack.x * Scene.cl(1 - (z - 1) * 3), k == held ? 0 : calm), back,
          d < 0 ? 1 : Scene.cl(1.25f - d * 1.9f));
      if (cut) c.restore();
      head(c, k, r, (k == held ? f : f * (1 - .55f * calm)) * clear(i), d, z,
          i > 0 && !cards.get(i - 1).tossed && !cards.get(i - 1).lift ? spot[i - 1].left - 6 : W + 40);
    }
  }

  /** The card next to this one: 1 = the one used before it, -1 = the one after it. Null at the end of the row. */
  Card next(Card c, int by) {
    int i = cards.indexOf(c) + by;
    return i < 0 || i >= cards.size() ? null : cards.get(i);
  }

  /** The row still runs: a finger that comes down now wants to stop it, not to open what happens to be there. */
  boolean racing() { return Math.abs(pos.v) > 1.6f; }

  private final Rect piece = new Rect();

  /** Only the rim of the shadow: its middle is always under the card. */
  private void shadow(Canvas c, RectF r, float z, float al) {
    float e = 110 * z, x = r.left - e, y = r.top - e + 14, kx = (r.width() + 2 * e) / shadow.getWidth(),
          ky = (r.height() + 2 * e) / shadow.getHeight();
    int w = shadow.getWidth(), h = shadow.getHeight(), t = 40, s = 20;
    bp.setAlpha(Math.round(255 * al));
    rim(c, 0, 0, w, s, x, y, kx, ky);
    rim(c, 0, h - 23, w, h, x, y, kx, ky);
    rim(c, 0, s, s, h - 23, x, y, kx, ky);
    rim(c, w - s, s, w, h - 23, x, y, kx, ky);
    rim(c, s, s, t, t, x, y, kx, ky);
    rim(c, w - t, s, w - s, t, x, y, kx, ky);
    rim(c, s, h - t - 3, t, h - 23, x, y, kx, ky);
    rim(c, w - t, h - t - 3, w - s, h - 23, x, y, kx, ky);
  }

  private void rim(Canvas c, int l, int t, int rr, int b, float x, float y, float kx, float ky) {
    piece.set(l, t, rr, b);
    q.set(x + l * kx, y + t * ky, x + rr * kx, y + b * ky);
    if (q.right > 0 && q.left < W) c.drawBitmap(shadow, piece, q, bp);
  }

  /**
   * An app without a picture (locked ones, and all of them after a restart): its own colour, very quietly, from above.
   * Plain black slabs looked dead.
   */
  private static Shader plain(Card k, int back) {
    Bitmap i = k.item == null ? null : k.item.icon;
    if (k.glow != null && k.glowBack == back && k.glowOf == i) return k.glow;
    int t = back;
    if (i != null && i.getConfig() != Bitmap.Config.HARDWARE) {
      Bitmap s = Bitmap.createScaledBitmap(i, 4, 4, true);
      long rr = 0, gg = 0, bb = 0, n = 0;
      for (int y = 0; y < 4; y++)
        for (int x = 0; x < 4; x++) {
          int q = s.getPixel(x, y), w = Color.alpha(q);
          rr += Color.red(q) * w;
          gg += Color.green(q) * w;
          bb += Color.blue(q) * w;
          n += w;
        }
      if (n > 0) t = Color.rgb((int) (rr / n), (int) (gg / n), (int) (bb / n));
    }
    k.glowOf = i;
    k.glowBack = back;
    return k.glow = new LinearGradient(0, 0, 0, 1,
               new int[] {Style.mix(back, t, .22f), Style.mix(back, t, .09f), Style.mix(back, t, .03f)},
               new float[] {0, .5f, 1}, Shader.TileMode.CLAMP);
  }

  /** sign = how much of the lock on a locked one shows: only on the card in front. */
  private void face(Canvas c, Card k, RectF r, float al, float dark, int back, float sign) {
    float rad = Stage.round(r.width());
    p.setColorFilter(Scene.shade(dark));
    boolean forms = k.misty && k.frost != null && k.frost.sharp();
    if (k.bare != null && !forms && k.clear <= 0) {
      photo(c, k.bare, k.bareS, Size.whole(k.bare), r, rad, al);
      p.setShader(null);
      if (k.mist <= 0) {
        p.setShader(null);
        line(c, r, rad, r.width() / PW, al);
        return;
      }
      al *= Soft.smooth(k.mist);
    }
    if (k.frost != null) {
      k.frost.draw(c, r, rad, al, p.getColorFilter(), forms ? k.ice.x : 1, k.clear, k.still, k.atX, k.atY, sign);
      p.setColorFilter(null);
      return;
    }
    if (k.pic == null) {
      Shader g0 = plain(k, back);
      m.setScale(1, r.height());
      m.postTranslate(0, r.top);
      g0.setLocalMatrix(m);
      p.setShader(g0);
      p.setAlpha(Math.round(255 * al));
      c.drawRoundRect(r, rad, rad, p);
      p.setShader(null);
      if (k.item != null) {
        float e = Math.min(138, 96 * r.width() / PW);
        q.set(r.centerX() - e, r.centerY() - e, r.centerX() + e, r.centerY() + e);
        bp.setAlpha(Math.round(255 * al));
        Style.icon(c, k.item.icon, q, bp, 0);
      }
      line(c, r, rad, r.width() / PW, al);
      return;
    }
    photo(c, k.pic, k.sh, k.raw, r, rad, al);
    p.setShader(null);
    line(c, r, rad, r.width() / PW, al);
  }

  private void photo(Canvas c, Bitmap pic, BitmapShader sh, boolean raw, RectF r, float rad, float al) {
    float z = r.width() / pic.getWidth(), s = r.width() / W;
    m.setScale(z, z);
    m.postTranslate(r.left, r.top);
    sh.setLocalMatrix(m);
    p.setShader(sh);
    p.setAlpha(Math.round(255 * al));
    c.drawRoundRect(r, rad, rad, p);
    if (raw) {
      int top = g.stage.top;
      m.setScale(z, 4000);
      m.postTranslate(r.left, r.top - (Size.px(top) + 1.5f) * 4000);
      sh.setLocalMatrix(m);
      c.save();
      c.clipRect(r.left, r.top, r.right, r.top + top * s);
      c.drawRoundRect(r, rad, rad, p);
      c.restore();
      q.set(r.left + 316 * s, r.top + (2364 + Size.LOWER) * s, r.left + 764 * s, r.top + (2390 + Size.LOWER) * s);
      bp.setAlpha(p.getAlpha());
      bp.setColorFilter(p.getColorFilter());
      c.drawBitmap(pic, one, q, bp);
      bp.setColorFilter(null);
    } // the real clock and home bar stay on screen
  }

  /** A hairline keeps two dark apps apart. */
  private void line(Canvas c, RectF r, float rad, float z, float al) {
    p.setColorFilter(null);
    float edge = Scene.cl((1.3f - z) * 5) * al;
    if (edge > 0) {
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(2);
      p.setColor(0xFFFFFFFF);
      p.setAlpha(Math.round(30 * edge));
      r.inset(1, 1);
      c.drawRoundRect(r, rad, rad, p);
      r.inset(-1, -1);
      p.setStyle(Paint.Style.FILL);
    }
  }

  /**
   * A card on its way up passes behind the icon and name of the newer one next to it: they make way until it has gone
   * by, or they would float on top of it.
   */
  private float clear(int i) {
    RectF o = spot[i];
    float z = o.width() / PW, x = o.left + 12 * z, y = o.top - 99 * z, f = 1;
    for (int n = i + 1; n < cards.size() && n < spot.length; n++) {
      Card l = cards.get(n);
      if (!l.lift && !l.tossed) continue;
      RectF u = spot[n];
      f = Math.min(f,
          1
              - Scene.cl((u.right - x + 30) / 60) * Scene.cl((y + 77 * z - u.top + 60) / 90)
                  * Scene.cl((u.bottom - y + 20) / 90));
    }
    return f;
  }

  /**
   * Small icon and name above the card. Only there while the cards are stacked and at their normal size; the name goes
   * first when a card slides under the next one.
   */
  private void head(Canvas c, Card k, RectF r, float al, float d, float z, float to) {
    if (k.item == null || k.title == null) return;
    float f = al * Scene.cl(stack.x * 1.8f - .8f) * Scene.cl(1 - Math.abs(z / (1 - .13f * k.lean.x) - 1) * 5)
        * Scene.cl(1 + k.up.x / 260) * Scene.cl(1 - out.x * 2.5f),
          i = f * Scene.cl(2.1f - d), n = f * Scene.cl(1 - d * 2.2f);
    if (i <= .01f) return;
    float x = r.left + 12 * z, y = r.top - 99 * z, e = 77 * z;
    q.set(x, y, x + e, y + e);
    bp.setAlpha(Math.round(255 * i));
    Style.icon(c, k.item.icon, q, bp, 0);
    if (n <= .01f) return;
    to = Math.min(to, W + 20);
    float l = x + e + 12 * z, w = Size.in(k.title.getWidth()) * z;
    q.set(l, y, l + w, y + e);
    if (to <= l + 8) return;
    bp.setAlpha(Math.round(255 * n));
    if (l + w <= to) {
      c.drawBitmap(k.title, null, q, bp);
      return;
    }
    // A name that has no room ends softly in front of the next icon, instead of running under it
    float soft = Math.min(66, to - l);
    c.save();
    c.clipRect(l, y, to - soft, y + e);
    c.drawBitmap(k.title, null, q, bp);
    c.restore();
    for (int i1 = 0; i1 < 6; i1++) {
      bp.setAlpha(Math.round(255 * n * (5.5f - i1) / 6));
      c.save();
      c.clipRect(to - soft + soft * i1 / 6, y, to - soft + soft * (i1 + 1) / 6, y + e);
      c.drawBitmap(k.title, null, q, bp);
      c.restore();
    }
  }
}

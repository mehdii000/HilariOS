package io.github.mehdii000.hilarios;

import android.app.*;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.service.notification.StatusBarNotification;
import android.text.*;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import java.util.ArrayList;
import java.util.List;

/**
 * One message, call or alarm for the island. Made on the thread of Notices, shown for a few seconds or for as long as
 * someone reads it, then forgotten. What it says is never written down and never logged. Afterwards it belongs to the
 * motion thread.
 */
final class Note {
  /**
   * full = it rings until someone reacts (a call, an alarm), so it stays until the app takes it back; call = with a
   * green and a red button.
   */
  String key, pkg;
  boolean full, call, round, done, shown;

  /** pulled open */
  boolean more;
  long born = SystemClock.uptimeMillis();
  PendingIntent open;
  PendingIntent[] acts = {};
  private String[] says = {};
  private Bitmap face, badge;
  private StaticLayout head, body;

  /** the whole text, null if there is nothing more to say */
  private StaticLayout all;

  /** it begins like the short one */
  private boolean flows;
  private float first;
  private int low;
  int height;

  /** pulled open */
  int tall;

  private static final int W = Island.BIG, IN = 44, FACE = 122, TEXT = IN + FACE + 30, CHIP = 88;
  private static final int GREEN = 0xFF30D158, RED = 0xFFFF453A;

  /**
   * Locked apps say everything too, that is on purpose. On the lock screen HyperOS decides, there is no island there.
   * Slow.
   */
  static Note read(Context c, StatusBarNotification s) {
    Notification n = s.getNotification();
    Bundle e = n.extras;
    Note o = new Note();
    o.key = s.getKey();
    o.pkg = s.getPackageName();
    o.done = (n.flags & Notification.FLAG_AUTO_CANCEL) != 0;
    o.full = rings(n);
    o.open = n.contentIntent != null ? n.contentIntent : n.fullScreenIntent;
    String app;
    try {
      app = c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(o.pkg, 0)).toString();
    } catch (PackageManager.NameNotFoundException x) {
      app = o.pkg;
    }
    PendingIntent yes = e.getParcelable(Notification.EXTRA_ANSWER_INTENT, PendingIntent.class),
                  no = e.getParcelable(Notification.EXTRA_DECLINE_INTENT, PendingIntent.class);
    o.call = o.full && yes != null && no != null;
    if (o.call) o.acts = new PendingIntent[] {no, yes};
    else if (n.actions != null) {
      ArrayList<PendingIntent> a = new ArrayList<>();
      ArrayList<String> t = new ArrayList<>();
      for (Notification.Action x : n.actions)
        if (x.actionIntent != null && x.title != null && (o.full || plain(x)) && a.size() < (o.full ? 2 : 3)) {
          a.add(x.actionIntent);
          t.add(x.title.toString());
        }
      o.acts = a.toArray(o.acts);
      o.says = t.toArray(o.says);
    }
    String title = line(e.getCharSequence(Notification.EXTRA_TITLE)),
           text = line(e.getCharSequence(Notification.EXTRA_TEXT));
    Icon who = null;
    boolean many = false;
    Parcelable[] all = e.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable.class);
    List<Notification.MessagingStyle.Message> l =
        all == null ? List.of() : Notification.MessagingStyle.Message.getMessagesFromBundleArray(all);
    if (!l.isEmpty()) {
      Notification.MessagingStyle.Message m = l.get(l.size() - 1);
      Person p = m.getSenderPerson();
      String group = line(e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)), says = line(m.getText());
      if (p != null) who = p.getIcon();
      if (!says.isEmpty()) text = says;
      if (!group.isEmpty()) {
        title = group;
        many = e.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, true);
        if (p != null && p.getName() != null && many) text = line(p.getName()) + ": " + text;
      }
    }
    if (o.call) {
      Person p = e.getParcelable(Notification.EXTRA_CALL_PERSON, Person.class);
      if (p != null) {
        if (p.getName() != null) title = line(p.getName());
        who = p.getIcon();
      }
    }
    boolean person = o.call || !l.isEmpty() || Notification.CATEGORY_MESSAGE.equals(n.category)
        || Notification.CATEGORY_CALL.equals(n.category);
    if (title.isEmpty()) {
      title = app;
    } else if (text.isEmpty()) text = app;
    Bitmap icon = null;
    Scene.Item i = Scene.any(o.pkg);
    if (i != null) icon = Style.whole(i.icon);
    if (icon == null) try {
        icon = picture(c.getPackageManager().getApplicationIcon(o.pkg));
      } catch (PackageManager.NameNotFoundException x) {
      }
    if (person) {
      Icon large = n.getLargeIcon();
      if (large != null) o.face = load(c, large);
      if (o.face == null && who != null) o.face = load(c, who);
    }
    o.round = o.face != null;
    if (o.round) o.badge = icon;
    else o.face = icon;
    int room = W - TEXT - IN - (o.call ? 280 : 0);
    o.head = lay(title, Scene.semi, 44, 0xFFFFFFFF, o.call ? room : room - 100, 1);
    o.body = lay(text, Scene.med, 41, o.call ? 0xB3FFFFFF : 0xEBFFFFFF, room, o.call ? 1 : 2);
    int h = o.head.getHeight() + o.body.getHeight(), chips = o.says.length > 0 ? CHIP + 26 : 0;
    o.low = Math.max(212, 62 + h + 44);
    o.first = Math.max(60, (o.low - h) / 2f + 10);
    o.height = o.tall = o.low + (o.full ? chips : 0);
    if (o.full) return o;
    int most = Math.min(700, (int) Size.in(c.getResources().getDisplayMetrics().heightPixels) - 480),
        end = o.body.getLineCount() - 1;
    StaticLayout w = l.isEmpty() ? lay(para(longest(e, text)), Scene.med, 41, 0xEBFFFFFF, room, most / 50)
                                 : talk(l, many, room, most);
    if (chips == 0 && l.size() < 2 && w.getLineCount() <= end + 1 && o.body.getEllipsisCount(end) == 0) return o;
    o.all = w;
    o.flows =
        w.getText().toString().startsWith(text.substring(0, Math.min(text.length(), o.body.getLineEnd(0))).trim());
    o.tall = Math.max(o.low, Math.round(o.first) + o.head.getHeight() + w.getHeight() + 44) + chips;
    return o;
  }

  /** Shows everything there is. false = there is nothing more, or it is open already. */
  boolean expand() {
    if (more || all == null) return false;
    more = true;
    height = tall;
    return true;
  }

  /** A button that works without typing. An answer is typed in the app: a tap on the message opens the chat. */
  private static boolean plain(Notification.Action x) {
    return (x.getRemoteInputs() == null || x.getRemoteInputs().length == 0) && !x.isContextual()
        && x.title.length() > 0;
  }

  private static CharSequence longest(Bundle e, String text) {
    CharSequence b = e.getCharSequence(Notification.EXTRA_BIG_TEXT), t = e.getCharSequence(Notification.EXTRA_TEXT);
    CharSequence[] l = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
    return b != null && b.length() > 0 ? b
        : l != null && l.length > 0    ? TextUtils.join("\n", l)
        : t != null && t.length() > 0  ? t
                                       : text;
  }

  /**
   * The last messages of a chat, the newest at the bottom, with names where it is not clear who speaks. As many as
   * fit.
   */
  private static StaticLayout talk(List<Notification.MessagingStyle.Message> l, boolean many, int room, int most) {
    for (int from = Math.max(0, l.size() - 8);; from++) {
      SpannableStringBuilder b = new SpannableStringBuilder();
      String before = null;
      for (Notification.MessagingStyle.Message m : l.subList(from, l.size())) {
        String t = para(m.getText());
        if (t.isEmpty()) continue;
        Person p = m.getSenderPerson();
        String who = p == null || p.getName() == null ? "You" : line(p.getName());
        if (b.length() > 0) {
          b.append('\n');
          int g = b.length();
          b.append('\n');
          b.setSpan(new AbsoluteSizeSpan(14), g, g + 1, 0);
        }
        if ((many || p == null || before != null) && !who.equals(before)) {
          int g = b.length();
          b.append(who).append('\n');
          b.setSpan(new ForegroundColorSpan(0x99FFFFFF), g, b.length(), 0);
          b.setSpan(new AbsoluteSizeSpan(35), g, b.length(), 0);
        }
        before = who;
        b.append(t);
      }
      boolean last = from >= l.size() - 1;
      StaticLayout a = lay(b, Scene.med, 41, 0xEBFFFFFF, room, last ? most / 50 : 100);
      if (last || a.getHeight() <= most) return a;
    }
  }

  /** Keeps the line breaks. */
  private static String para(CharSequence s) {
    if (s == null) return "";
    if (s.length() > 1500) s = s.subSequence(0, 1500);
    return s.toString().replaceAll("[ \\t\\x0B\\f\\r]+", " ").replaceAll(" ?\\n[ \\n]*", "\n").trim();
  }

  /**
   * Calls, alarms and a timer that has run out: Android would show these on the whole screen if the phone were locked.
   * Not every app says what it is (HyperOS's Clock does not), but all of them stay until someone reacts.
   */
  static boolean rings(Notification n) {
    return n.fullScreenIntent != null
        && ((n.flags & (Notification.FLAG_ONGOING_EVENT | Notification.FLAG_INSISTENT)) != 0
                && n.extras.getInt(Notification.EXTRA_CALL_TYPE, 0) != Notification.CallStyle.CALL_TYPE_ONGOING
            || n.extras.getInt(Notification.EXTRA_CALL_TYPE, 0) == Notification.CallStyle.CALL_TYPE_INCOMING
            || Notification.CATEGORY_CALL.equals(n.category) || Notification.CATEGORY_ALARM.equals(n.category));
  }

  private static String line(CharSequence s) {
    if (s == null) return "";
    if (s.length() > 400) s = s.subSequence(0, 400);
    return s.toString().replaceAll("\\s+", " ").trim();
  }

  private static StaticLayout lay(CharSequence s, Typeface f, float size, int col, int w, int lines) {
    TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    p.setTypeface(f);
    p.setTextSize(size);
    p.setColor(col);
    return StaticLayout.Builder.obtain(s, 0, s.length(), p, w)
        .setMaxLines(lines)
        .setEllipsize(TextUtils.TruncateAt.END)
        .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
        .setIncludePad(false)
        .build();
  }

  private static Bitmap load(Context c, Icon i) {
    try {
      Drawable d = i.loadDrawable(c);
      return d == null ? null : picture(d);
    } catch (RuntimeException | OutOfMemoryError x) {
      return null;
    }
  }

  private static Bitmap picture(Drawable d) {
    int s = 168, w = Math.max(1, d.getIntrinsicWidth()), h = Math.max(1, d.getIntrinsicHeight());
    float k = (float) s / Math.min(w, h);
    Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
    int x = Math.round((s - w * k) / 2), y = Math.round((s - h * k) / 2);
    d.setBounds(x, y, Math.round(x + w * k), Math.round(y + h * k));
    d.draw(new Canvas(b));
    return b;
  }

  // ---- drawing; x counts from the left edge of the pill, y from its top
  // ----------------------------------------------
  private static final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private static final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
  private static final RectF r = new RectF();
  private static final Matrix mx = new Matrix();
  private static final Path path = new Path();
  private BitmapShader art;

  /**
   * a = how visible, pic = the same for the picture: it stays when the same person writes again. high = how tall the
   * pill is at this moment.
   */
  void draw(Canvas c, float a, float pic, int key, float high) {
    int al = Math.round(255 * pic);
    float mid = low / 2f, open = full ? 1 : Scene.cl((high - low - 24) / 160), y = mid - FACE / 2f;
    p.setShader(null);
    p.setColorFilter(null);
    p.setAlpha(al);
    if (face != null && round) {
      if (art == null) art = new BitmapShader(face, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
      mx.setScale(FACE / (float) face.getWidth(), FACE / (float) face.getHeight());
      mx.postTranslate(IN, y);
      art.setLocalMatrix(mx);
      p.setShader(art);
      c.drawCircle(IN + FACE / 2f, mid, FACE / 2f, p);
      p.setShader(null);
      if (badge != null) {
        r.set(IN + FACE - 46, y + FACE - 46, IN + FACE + 6, y + FACE + 6);
        p.setColor(0xFF000000);
        p.setAlpha(al);
        c.drawRoundRect(r.left - 5, r.top - 5, r.right + 5, r.bottom + 5, 17, 17, p);
        c.drawBitmap(badge, null, r, p);
      }
    } else if (face != null) {
      r.set(IN, y, IN + FACE, y + FACE);
      c.drawBitmap(face, null, r, p);
    }
    float t = first, u = t + head.getHeight();
    lay(c, head, TEXT, t, a);
    if (all == null || open == 0) lay(c, body, TEXT, u, a);
    else if (flows) lay(c, all, TEXT, u, a);
    else if (open < .5f) lay(c, body, TEXT, u, a * (1 - 2 * open));
    else lay(c, all, TEXT, u, a * (2 * open - 1));
    al = Math.round(255 * a);
    if (call) {
      button(c, 0, RED, key, al);
      button(c, 1, GREEN, key, al);
      return;
    }
    tp.setTypeface(Scene.med);
    tp.setTextSize(35);
    tp.setColor(0x80FFFFFF);
    tp.setAlpha(Math.round(128 * a));
    tp.setTextAlign(Paint.Align.RIGHT);
    c.drawText("now", W - IN, t + head.getLineBaseline(0), tp);
    if (open > 0)
      for (int i = 0; i < says.length; i++) {
        chip(i);
        p.setColor(0xFFFFFFFF);
        p.setAlpha(Math.round((key == i ? 90 : 46) * a * open));
        c.drawRoundRect(r, CHIP / 2f, CHIP / 2f, p);
        tp.setTextSize(39);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setAlpha(Math.round(al * open));
        c.drawText(TextUtils.ellipsize(says[i], tp, r.width() - 40, TextUtils.TruncateAt.END).toString(), r.centerX(),
            r.centerY() + 14, tp);
      }
  }

  private static void lay(Canvas c, StaticLayout l, float x, float y, float a) {
    int col = l.getPaint().getColor();
    l.getPaint().setAlpha(Math.round(Color.alpha(col) * a));
    c.save();
    c.translate(x, y);
    l.draw(c);
    c.restore();
    l.getPaint().setColor(col);
  }

  private void chip(int i) {
    float w = (W - 2 * IN - 20 * (says.length - 1)) / (float) says.length, x = IN + i * (w + 20), y = tall - CHIP - 30;
    r.set(x, y, x + w, y + CHIP);
  }

  private float at(int i) { return W - IN - 60 - (1 - i) * 146; }

  /** Which button is under the finger, -1 = none. */
  int hit(float x, float y) {
    if (call) {
      for (int i = 0; i < 2; i++)
        if (Math.hypot(x - at(i), y - low / 2f) < 76) return i;
    } else if (full || more)
      for (int i = 0; i < says.length; i++) {
        chip(i);
        if (r.contains(x, y)) return i;
      }
    return -1;
  }

  /** A round button with a telephone receiver: lying on its face to hang up, tilted to answer. */
  private void button(Canvas c, int i, int col, int key, int al) {
    float x = at(i), y = low / 2f, k = key == i ? .9f : 1;
    p.setColor(col);
    p.setAlpha(key == i ? al * 3 / 4 : al);
    c.drawCircle(x, y, 60 * k, p);
    c.save();
    c.translate(x, y);
    c.scale(k, k);
    if (i == 1) c.rotate(-135);
    else c.translate(0, 8);
    p.setColor(0xFFFFFFFF);
    p.setAlpha(al);
    path.rewind();
    path.moveTo(-34, 4);
    path.cubicTo(-34, -20, 34, -20, 34, 4);
    path.lineTo(34, 9);
    path.quadTo(34, 15, 28, 14);
    path.lineTo(17, 11);
    path.quadTo(12, 10, 12, 5);
    path.lineTo(12, -2);
    path.cubicTo(6, -4, -6, -4, -12, -2);
    path.lineTo(-12, 5);
    path.quadTo(-12, 10, -17, 11);
    path.lineTo(-28, 14);
    path.quadTo(-34, 15, -34, 9);
    path.close();
    c.drawPath(path, p);
    c.restore();
  }
}

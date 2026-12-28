package io.github.mehdii000.hilarios;

import android.app.*;
import android.content.ComponentName;
import android.graphics.*;
import android.media.MediaMetadata;
import android.media.VolumeProvider;
import android.media.session.*;
import android.os.*;
import android.os.Parcelable;
import android.os.Process;
import android.service.notification.*;
import android.util.Log;
import java.io.File;
import java.util.*;

/**
 * All that HilariOS knows about notifications: which app, how many, when a countdown ends, the song that is playing,
 * and, for as long as it is in the island, what a new message says. Nothing of this is ever written down or logged.
 * While this listens, HyperOS's own pop-ups are off (Gestures.popups), so messages, calls and alarms have to come from
 * here.
 */
public final class Notices extends NotificationListenerService {
  private static final class One {
    String pkg;
    int n, number;
    /** when a countdown ends; or, if it is paused, how much is left */
    long end, left;

    long rest() { return left > 0 ? left : end - System.currentTimeMillis(); }

    PendingIntent[] acts;
  }

  /** Belongs to the thread below. */
  private final Map<String, One> all = new HashMap<>();
  private static volatile Map<String, Integer> sums = Map.of();
  private static volatile Notices self;

  static int count(String pkg) {
    Integer n = sums.get(pkg);
    return n == null ? 0 : n;
  }

  /** Has the island told everything again, because it has just been set up. */
  static void again() {
    Notices n = self;
    if (n != null)
      n.post(() -> {
        n.timers();
        n.song();
      });
  }

  private HandlerThread t;
  private Handler h;

  private void post(Runnable r) {
    Handler k = h;
    if (k != null) k.post(r);
  }

  @Override
  public void onCreate() {
    super.onCreate();
    t = new HandlerThread("notices", Process.THREAD_PRIORITY_BACKGROUND);
    t.start();
    h = new Handler(t.getLooper());
  }

  @Override
  public void onDestroy() {
    self = null;
    Gestures.popups(this, true);
    Handler k = h;
    h = null;
    k.post(() -> {
      forget();
      t.quitSafely();
    });
    super.onDestroy();
  }

  @Override
  public void onListenerConnected() {
    self = this;
    post(() -> {
      all.clear();
      seen.clear();
      try {
        RankingMap m = getCurrentRanking();
        StatusBarNotification[] now = getActiveNotifications();
        if (now != null)
          for (StatusBarNotification s : now) {
            take(s, m);
            seen.put(s.getKey(), new Seen(s));
          }
      } catch (RuntimeException e) {
        Log.w("HilariOS", "notifications not readable");
      }
      sum();
      timers();
    });
    post(() -> {
      MediaSessionManager m = getSystemService(MediaSessionManager.class);
      ComponentName me = new ComponentName(this, Notices.class);
      try {
        m.removeOnActiveSessionsChangedListener(list);
        m.addOnActiveSessionsChangedListener(list, me, h);
        sessions(m.getActiveSessions(me));
      } catch (SecurityException e) {
        Log.w("HilariOS", "music not readable");
      }
    });
    Gestures g = Gestures.self;
    if (g != null) g.sync();
  }

  static boolean listening() { return self != null; }

  @Override
  public void onListenerDisconnected() {
    self = null;
    Gestures.popups(this, true);
    Gestures g = Gestures.self;
    if (g != null) g.ui.post(g.island::hush);
    post(this::forget);
    requestRebind(new ComponentName(this, Notices.class));
  }

  @Override
  public void onNotificationPosted(StatusBarNotification s, RankingMap m) {
    post(() -> {
      take(s, m);
      sum();
      timers();
      news(s, m);
    });
  }

  @Override
  public void onNotificationRemoved(StatusBarNotification s, RankingMap m, int why) {
    String k = s.getKey();
    Gestures g = Gestures.self;
    if (g != null) g.ui.post(() -> g.island.gone(k));
    post(() -> {
      seen.remove(k);
      if (all.remove(k) != null) {
        sum();
        timers();
      }
    });
  }

  /** Nothing is known any more, so nothing is shown any more. */
  private void forget() {
    try {
      getSystemService(MediaSessionManager.class).removeOnActiveSessionsChangedListener(list);
    } catch (RuntimeException e) {
    }
    players.forEach(MediaController::unregisterCallback);
    players.clear();
    all.clear();
    seen.clear();
    sum();
    timers();
    last = null;
    song();
  }

  private void take(StatusBarNotification s, RankingMap m) {
    Notification n = s.getNotification();
    One o = new One();
    o.pkg = s.getPackageName();
    Bundle e = n.extras;
    String c = n.category;
    Ranking r = new Ranking();
    boolean known = m != null && m.getRanking(s.getKey(), r);
    boolean quiet = !s.isClearable() || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0
        || e.containsKey(Notification.EXTRA_MEDIA_SESSION) || Notification.CATEGORY_TRANSPORT.equals(c)
        || Notification.CATEGORY_PROGRESS.equals(c) || Notification.CATEGORY_SERVICE.equals(c)
        || o.pkg.equals(getPackageName());
    if (!quiet && known && r.canShowBadge() && r.getImportance() >= NotificationManager.IMPORTANCE_DEFAULT) {
      o.n = 1;
      o.number = n.number;
    }
    if (e.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && e.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)
        && n.when > System.currentTimeMillis()) {
      o.end = n.when;
      o.acts = acts(n);
    }
    One old = all.get(s.getKey());
    if (o.end == 0 && old != null && old.end + old.left > 0 && !s.isClearable() && e.containsKey("miui.focus.actions")
        && old.rest() > 700) {
      o.left = old.rest();
      o.acts = acts(n);
    } // paused: it stops counting but keeps its buttons
    if (o.n > 0 || o.end > 0 || o.left > 0) all.put(s.getKey(), o);
    else all.remove(s.getKey());
  }

  /** What the buttons of a timer do. HyperOS keeps its own set for its island, with pause; Android's has only stop. */
  private static PendingIntent[] acts(Notification n) {
    List<PendingIntent> l = new ArrayList<>();
    Bundle f = n.extras.getBundle("miui.focus.actions");
    if (f != null)
      for (String k : new TreeSet<>(f.keySet())) {
        Notification.Action a = f.getParcelable(k, Notification.Action.class);
        if (a != null && a.actionIntent != null) l.add(a.actionIntent);
      }
    if (l.isEmpty() && n.actions != null)
      for (Notification.Action a : n.actions)
        if (a.actionIntent != null) l.add(a.actionIntent);
    return l.toArray(new PendingIntent[0]);
  }

  /**
   * Some apps say how many are unread in each of their notifications, others send one for each. The larger of the two
   * is right.
   */
  private void sum() {
    Map<String, Integer> many = new HashMap<>(), said = new HashMap<>();
    for (One o : all.values())
      if (o.n > 0) {
        many.merge(o.pkg, 1, Integer::sum);
        said.merge(o.pkg, o.number, Math::max);
      }
    said.forEach((p, n) -> many.merge(p, n, Math::max));
    if (many.equals(sums)) return;
    sums = many;
    boolean any;
    synchronized (Scene.class) { any = Scene.ready && Scene.unread(); }
    if (any) Home.counted();
  }

  private Island.Timer sent;
  /** The next one gets its turn when the first has run out. */
  private final Runnable expire = this::timers;

  private void timers() {
    Handler k = h;
    if (k != null) k.removeCallbacks(expire);
    String key = null;
    One o = null;
    for (Map.Entry<String, One> e : all.entrySet())
      if (e.getValue().rest() > 0 && (e.getValue().end > 0 || e.getValue().left > 0)
          && (o == null || e.getValue().rest() < o.rest())) {
        o = e.getValue();
        key = e.getKey();
      }
    if (k != null && o != null && o.left == 0) k.postDelayed(expire, Math.max(1, o.rest()) + 20);
    Island.Timer x = null;
    if (o != null) {
      x = new Island.Timer();
      x.key = key;
      x.pkg = o.pkg;
      x.end = o.end;
      x.left = o.left;
      x.acts = o.acts;
      x.total = o.rest();
      if (sent != null && sent.key.equals(key) && x.total <= sent.rest() + 1500) { /* the same one, not a new one */
        x.total = Math.max(x.total, sent.total);
        x.off = sent.off;
      }
    }
    if (x != null || sent != null) {
      sent = x;
      Island.Timer y = x;
      Gestures g = Gestures.self;
      if (g != null) g.ui.post(() -> g.island.timer(y));
    }
  }

  // ---- new messages, calls and alarms ----------------------------------------------------------------------------
  /** Enough to notice that a notification says something new: a number made from its text, not the text. */
  private static final class Seen {
    final int what;
    final String group;
    final boolean head;

    Seen(StatusBarNotification s) {
      Notification n = s.getNotification();
      Bundle e = n.extras;
      Parcelable[] m = e.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable.class);
      what = Objects.hash(String.valueOf(e.getCharSequence(Notification.EXTRA_TITLE)),
          String.valueOf(e.getCharSequence(Notification.EXTRA_TEXT)), n.when, m == null ? 0 : m.length);
      group = s.getGroupKey();
      head = (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
    }
  }

  /** Belongs to the thread above. */
  private final Map<String, Seen> seen = new HashMap<>();

  /**
   * The same rules by which Android itself decides about a pop-up: the app may, "do not disturb" is not in the way,
   * and it says something new.
   */
  private void news(StatusBarNotification s, RankingMap m) {
    Notification n = s.getNotification();
    String key = s.getKey();
    Seen now = new Seen(s), old = seen.put(key, now);
    boolean once = (n.flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0, rings = Note.rings(n);
    Gestures g = Gestures.self;
    if (g == null || s.getPackageName().equals(getPackageName()) || (n.flags & BUNDLE) != 0) return;
    Ranking r = new Ranking();
    boolean may = m != null && m.getRanking(key, r) && r.getImportance() >= NotificationManager.IMPORTANCE_HIGH
        && r.matchesInterruptionFilter()
        && (r.getSuppressedVisualEffects() & NotificationManager.Policy.SUPPRESSED_EFFECT_PEEK) == 0;
    boolean fresh = old == null || !once && old.what != now.what;
    if (!rings
        && ((n.flags & (Notification.FLAG_ONGOING_EVENT | Notification.FLAG_FOREGROUND_SERVICE))
                != 0 /* something that runs, like a timer or a route: no news */
            || n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)
            || Notification.CATEGORY_TRANSPORT.equals(n.category) || Notification.CATEGORY_PROGRESS.equals(n.category)
            || Notification.CATEGORY_SERVICE.equals(n.category)))
      may = false;
    if (!may || !fresh) {
      boolean text = old != null && old.what != now.what;
      g.ui.post(() -> {
        if (g.island.shows(key) && (text || g.island.ringing() && !rings)) post(() -> tell(g, s, true));
      });
      return;
    }
    if (now.head)
      h.postDelayed(() -> {
        if (seen.get(key) != now) return;
        for (Seen x : seen.values())
          if (!x.head && x.group.equals(now.group)) return;
        tell(g, s, false);
      }, 250); // the heading of a bundle: only if there is nothing in it
    else tell(g, s, false);
  }

  /**
   * Android ties several notifications of one app together by itself and gives them an empty heading
   * (FLAG_AUTOGROUP_SUMMARY). It once hid the end of a timer.
   */
  private static final int BUNDLE = 0x400;

  private void tell(Gestures g, StatusBarNotification s, boolean update) {
    if (!Note.rings(s.getNotification())) {
      File x = getExternalFilesDir(null);
      if (x != null && System.currentTimeMillis() - new File(x, "quiet").lastModified() < 600000) return;
    } // a film is being recorded
    Note o = Note.read(this, s);
    g.ui.post(() -> g.island.note(o, update));
  }

  /** Tapped: apps expect that Android takes the notification away then. */
  static void done(String key) {
    Notices n = self;
    if (n != null)
      n.post(() -> {
        try {
          n.cancelNotification(key);
        } catch (RuntimeException e) {
        }
      });
  }

  // ---- music ---------------------------------------------------------------------------------------------------
  private final Map<MediaController, MediaController.Callback> players = new LinkedHashMap<>();
  private final MediaSessionManager.OnActiveSessionsChangedListener list = this::sessions;
  private final Runnable soon = this::song;

  private void soon() {
    Handler k = h;
    if (k != null && !k.hasCallbacks(soon)) k.postDelayed(soon, 60);
  }

  /**
   * What is playing, if it plays on another device in the network (Cast): the volume keys mean that one then
   * (Sound.java).
   */
  static volatile MediaController far;
  private MediaController last;
  private Bitmap cover;
  private int tint;
  /** The cover has to be read again. */
  private boolean fresh;

  private void sessions(List<MediaController> l) {
    players.forEach(MediaController::unregisterCallback);
    players.clear();
    if (l != null)
      for (MediaController c : l) {
        MediaController.Callback b = new MediaController.Callback() {
          public void onPlaybackStateChanged(PlaybackState s) { soon(); }
          public void onMetadataChanged(MediaMetadata m) {
            if (last != null && c.getSessionToken().equals(last.getSessionToken())) fresh = true;
            soon();
          }
          public void onSessionDestroyed() { soon(); }
          @Override
          public void onAudioInfoChanged(MediaController.PlaybackInfo i) {
            soon();
            Gestures g = Gestures.self;
            if (g != null && g.sound != null) g.sound.ask();
          }
        };
        players.put(c, b);
        Handler k = h;
        if (k != null) c.registerCallback(b, k);
      }
    soon();
  }

  private static boolean plays(MediaController c) {
    PlaybackState s = c.getPlaybackState();
    return s != null && (s.getState() == PlaybackState.STATE_PLAYING || s.getState() == PlaybackState.STATE_BUFFERING);
  }

  private static boolean away(MediaController c) {
    MediaController.PlaybackInfo i = c == null || !plays(c) ? null : c.getPlaybackInfo();
    return i != null && i.getPlaybackType() == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE
        && i.getVolumeControl() == VolumeProvider.VOLUME_CONTROL_ABSOLUTE;
  }

  /**
   * Its card was thrown away: what it plays on this phone stops, as on an iPhone. What it plays on another device goes
   * on.
   */
  static void hush(String pkg) {
    Notices n = self;
    if (n != null)
      n.post(() -> {
        for (MediaController c : n.players.keySet())
          if (c.getPackageName().equals(pkg) && plays(c)) {
            MediaController.PlaybackInfo i = c.getPlaybackInfo();
            if (i != null && i.getPlaybackType() == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE) continue;
            PlaybackState s = c.getPlaybackState();
            c.getTransportControls().pause();
            if (s != null && (s.getActions() & PlaybackState.ACTION_STOP) != 0) c.getTransportControls().stop();
          }
      });
  }

  private void song() {
    MediaController c = null;
    for (MediaController k : players.keySet())
      if (plays(k)) {
        c = k;
        break;
      }
    if (c == null && last != null)
      for (MediaController k : players.keySet())
        if (k.getSessionToken().equals(last.getSessionToken())) c = k;
    Island.Song s = null;
    if (c != null) {
      if (last == null || !last.getSessionToken().equals(c.getSessionToken())) fresh = true;
      last = c;
      MediaMetadata m = c.getMetadata();
      PlaybackState p = c.getPlaybackState();
      CharSequence a = m == null ? null : m.getText(MediaMetadata.METADATA_KEY_TITLE);
      if (m != null && p != null) {
        s = new Island.Song();
        s.pkg = c.getPackageName();
        s.title = a == null ? "" : a.toString();
        a = m.getText(MediaMetadata.METADATA_KEY_ARTIST);
        s.artist = a == null ? "" : a.toString();
        s.playing = plays(c);
        s.length = m.getLong(MediaMetadata.METADATA_KEY_DURATION);
        s.at = p.getPosition();
        s.when = p.getLastPositionUpdateTime();
        s.speed = p.getPlaybackSpeed();
        s.keys = c.getTransportControls();
        if (fresh) {
          fresh = false;
          Bitmap b = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
          if (b == null) b = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
          if (b == null) b = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
          cover = b == null ? null : small(b);
          tint = cover == null ? 0xFFFFFFFF : tint(cover);
        }
        s.art = cover;
        s.tint = tint;
      }
    }
    if (s == null) {
      last = null;
      cover = null;
    }
    MediaController was = far, is = away(c) ? c : null;
    far = is;
    Island.Song x = s;
    Gestures g = Gestures.self;
    if (g != null)
      g.ui.post(() -> {
        g.island.song(x);
        if (was != is) g.sound.changed();
      });
  }

  private static Bitmap small(Bitmap b) {
    int s = Math.min(b.getWidth(), b.getHeight()), x = (b.getWidth() - s) / 2, y = (b.getHeight() - s) / 2;
    Bitmap o = Bitmap.createBitmap(560, 560, Bitmap.Config.ARGB_8888),
           src = b.getConfig() == Bitmap.Config.HARDWARE ? b.copy(Bitmap.Config.ARGB_8888, false) : b;
    new Canvas(o).drawBitmap(
        src, new Rect(x, y, x + s, y + s), new Rect(0, 0, 560, 560), new Paint(Paint.FILTER_BITMAP_FLAG));
    return o;
  }

  /** The colour of the cover, bright enough to be seen on black. Strong colours count more. */
  private static int tint(Bitmap b) {
    Bitmap k = Bitmap.createScaledBitmap(b, 12, 12, true);
    float r = 0, g = 0, l = 0, n = 0;
    float[] v = new float[3];
    for (int i = 0; i < 144; i++) {
      int c = k.getPixel(i % 12, i / 12);
      Color.colorToHSV(c, v);
      float q = .05f + v[1] * v[2];
      r += Color.red(c) * q;
      g += Color.green(c) * q;
      l += Color.blue(c) * q;
      n += q;
    }
    Color.colorToHSV(Color.rgb(Math.round(r / n), Math.round(g / n), Math.round(l / n)), v);
    v[1] = Math.min(.75f, v[1] * 1.15f);
    v[2] = Math.max(.88f, v[2]);
    return Color.HSVToColor(v);
  }
}

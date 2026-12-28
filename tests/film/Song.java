import android.content.Context;
import android.graphics.*;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.*;
import java.lang.reflect.*;

/**
 * A made-up song, so the island can be tested and filmed without touching anybody's music. Makes no sound. As the adb
 * shell user: CLASSPATH=play.jar app_process / Song <seconds> <picture> [where the song is, in seconds]
 */
public class Song {
  static long at = 42000, since = SystemClock.elapsedRealtime();
  static boolean on = true;
  static MediaSession s;
  static int n;
  static final String[] NAMES = {"Night Swim", "Paper Lanterns", "Slow Train"};

  static void state() {
    s.setPlaybackState(new PlaybackState.Builder()
            .setActions(0x37F)
            .setState(on ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, now(), on ? 1 : 0)
            .build());
  }

  static long now() { return at + (on ? SystemClock.elapsedRealtime() - since : 0); }

  static void set(boolean o, long t) {
    at = t;
    since = SystemClock.elapsedRealtime();
    on = o;
    state();
  }

  static void name(Bitmap b) {
    s.setMetadata(new MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, NAMES[Math.floorMod(n, 3)])
            .putString(MediaMetadata.METADATA_KEY_ARTIST, "The Made-Up Band")
            .putLong(MediaMetadata.METADATA_KEY_DURATION, 214000)
            .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, b)
            .build());
  }

  public static void main(String[] a) throws Exception {
    Looper.prepareMainLooper();
    if (a.length > 2) at = Long.parseLong(a[2]) * 1000;
    Class<?> t = Class.forName("android.app.ActivityThread");
    t.getMethod("initializeMainlineModules").invoke(null);
    Object th = t.getMethod("systemMain").invoke(null);
    Context sys = (Context) t.getMethod("getSystemContext").invoke(th),
            c = sys.createPackageContext("com.android.shell", 0);
    try {
      Field f = t.getDeclaredField("mInitialApplication");
      f.setAccessible(true);
      android.app.Application app = new android.app.Application();
      Method m = android.content.ContextWrapper.class.getDeclaredMethod("attachBaseContext", Context.class);
      m.setAccessible(true);
      m.invoke(app, c);
      f.set(th, app);
    } catch (Exception e) {
    }
    Bitmap b = BitmapFactory.decodeFile(a[1]);
    s = new MediaSession(c, "test song");
    s.setCallback(new MediaSession.Callback() {
      public void onPlay() {
        System.out.println("play");
        set(true, now());
      }
      public void onPause() {
        System.out.println("pause");
        set(false, now());
      }
      public void onSkipToNext() {
        System.out.println("next");
        n++;
        name(b);
        set(on, 0);
      }
      public void onSkipToPrevious() {
        System.out.println("previous");
        n--;
        name(b);
        set(on, 0);
      }
      public void onSeekTo(long p) {
        System.out.println("seek " + p / 1000);
        set(on, p);
      }
    }, new Handler(Looper.getMainLooper()));
    name(b);
    state();
    s.setActive(true);
    System.out.println("playing");
    new Handler(Looper.getMainLooper()).postDelayed(() -> {
      s.release();
      System.exit(0);
    }, Integer.parseInt(a[0]) * 1000L);
    Looper.loop();
  }
}

import android.content.*;
import android.media.*;
import android.os.*;

/**
 * For some seconds everything that plays goes to another "device": the one Android has for recording what the phone
 * plays (REMOTE_SUBMIX, what scrcpy uses too). It has a volume of its own, so this is what connecting headphones looks
 * like, without headphones. What arrives here is thrown away. Runs as the adb shell user: CLASSPATH=route.jar
 * app_process / Route <milliseconds>
 */
public class Route {
  public static void main(String[] a) throws Exception {
    Looper.prepareMainLooper();
    Class<?> t = Class.forName("android.app.ActivityThread");
    Context sys = (Context) t.getMethod("getSystemContext").invoke(t.getMethod("systemMain").invoke(null));
    Context c = new ContextWrapper(sys) {
      @Override
      public String getPackageName() {
        return "com.android.shell";
      }
      @Override
      public String getOpPackageName() {
        return "com.android.shell";
      }
      @Override
      public AttributionSource getAttributionSource() {
        return new AttributionSource.Builder(2000).setPackageName("com.android.shell").build();
      }
      @Override
      public Context getApplicationContext() {
        return this;
      }
    };
    AudioFormat f = new AudioFormat.Builder()
                        .setSampleRate(48000)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                        .build();
    AudioRecord r = new AudioRecord.Builder()
                        .setContext(c)
                        .setAudioSource(MediaRecorder.AudioSource.REMOTE_SUBMIX)
                        .setAudioFormat(f)
                        .setBufferSizeInBytes(64000)
                        .build();
    r.startRecording();
    System.out.println("goes elsewhere");
    long end = SystemClock.uptimeMillis() + Integer.parseInt(a[0]);
    byte[] b = new byte[9600];
    while (SystemClock.uptimeMillis() < end)
      if (r.read(b, 0, b.length) < 0) break;
    r.stop();
    r.release();
    System.out.println("back");
    System.exit(0);
  }
}

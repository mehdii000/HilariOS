import android.app.WallpaperManager;
import android.content.Context;
import android.os.Looper;
import java.io.FileInputStream;

public class Wallpaper {
  public static void main(String[] a) throws Exception {
    Looper.prepareMainLooper();
    Class<?> k = Class.forName("android.app.ActivityThread");
    Object t = k.getMethod("systemMain").invoke(null);
    Context c = (Context) k.getMethod("getSystemContext").invoke(t);
    System.out.println("id "
        + WallpaperManager.getInstance(c).setStream(
            new FileInputStream(a[0]), null, false, WallpaperManager.FLAG_SYSTEM));
    System.exit(0);
  }
}

package io.github.mehdii000.hilarios.demo;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import java.util.Random;

/** One made-up page for every made-up app, in the colours of its icon. */
public class Page extends Activity {
  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    int top = 0xFF4FB4FF, low = 0xFF1C5FDB;
    String name = "Demo";
    try {
      ActivityInfo i = getPackageManager().getActivityInfo(getIntent().getComponent(), PackageManager.GET_META_DATA);
      name = i.loadLabel(getPackageManager()).toString();
      if (i.metaData != null) {
        top = i.metaData.getInt("top", top);
        low = i.metaData.getInt("low", low);
      }
    } catch (PackageManager.NameNotFoundException | RuntimeException e) { // the page itself, without a name
    }
    getWindow().setDecorFitsSystemWindows(false);
    getWindow().setStatusBarColor(Color.TRANSPARENT);
    getWindow().setNavigationBarColor(Color.TRANSPARENT);
    View v = new Sheet(this, name, top, low);
    setContentView(v);
    boolean bright = Color.luminance(top) > .6f || name.equals("Mail");
    v.getWindowInsetsController().setSystemBarsAppearance(bright ? 24 : 0, 24);
  }

  /** A title, one large number and a few cards. */
  private static final class Sheet extends View {
    private final String name;
    private final int top, low, ink;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float u = getResources().getDisplayMetrics().widthPixels / 1080f;

    Sheet(Page c, String name, int top, int low) {
      super(c);
      this.name = name;
      this.top = top;
      this.low = low;
      ink = Color.luminance(top) > .6f ? 0xFF1B1B1F : 0xFFFFFFFF;
    }

    private void text(Canvas c, String s, float x, float y, float size, int weight, int alpha) {
      p.setShader(null);
      p.setColor(ink);
      p.setAlpha(alpha);
      p.setTextSize(size);
      p.setTypeface(Typeface.create(Typeface.SANS_SERIF, weight, false));
      c.drawText(s, x, y, p);
    }

    private void card(Canvas c, float x, float y, float w, float h) {
      p.setShader(null);
      p.setColor(ink);
      p.setAlpha(34);
      c.drawRoundRect(x, y, x + w, y + h, 56, 56, p);
    }

    @Override
    protected void onDraw(Canvas c) {
      c.save();
      c.scale(u, u);
      boolean own = new Art(c, getHeight() / u).draw(name);
      c.restore();
      if (own) return;
      p.setAlpha(255);
      p.setShader(new LinearGradient(0, 0, 0, getHeight(), top, low, Shader.TileMode.CLAMP));
      c.drawPaint(p);
      c.scale(u, u);
      text(c, name, 72, 300, 100, 800, 255);
      if (name.equals("Weather")) {
        text(c, "Harbour Town", 72, 372, 44, 500, 190);
        text(c, "21°", 60, 700, 300, 200, 255);
        text(c, "Clear until the evening", 72, 790, 48, 500, 220);
        card(c, 60, 860, 960, 300);
        String[] when = {"Now", "15", "16", "17", "18", "19"}, warm = {"21°", "22°", "22°", "20°", "18°", "17°"};
        for (int i = 0; i < 6; i++) {
          text(c, when[i], 110 + i * 152, 940, 38, 600, 190);
          disc(c, 142 + i * 152, 1005, 26, i > 3 ? 0xFFFFFFFF : 0xFFFFD54A, 255);
          text(c, warm[i], 110 + i * 152, 1110, 46, 600, 255);
        }
        for (int i = 0; i < 4; i++) {
          float x = i % 2 == 0 ? 60 : 555, y = 1220 + i / 2 * 420;
          card(c, x, y, 465, 360);
          text(c, new String[] {"Wind", "Sunset", "Water", "Air"}[i], x + 48, y + 84, 40, 600, 190);
          text(c, new String[] {"9 km/h", "20:41", "17°", "Good"}[i], x + 48, y + 190, 84, 600, 255);
        }
        return;
      }
      // every app its own pattern, always the same one
      Random r = new Random(name.hashCode());
      int look = r.nextInt(3);
      card(c, 60, 400, 960, 560);
      for (int i = 0; i < 9; i++) {
        float h = 90 + 300 * r.nextFloat(), x = 120 + i * 96;
        if (look == 0) bar(c, x, 890 - h, 52, h, 120 + 14 * i);
        if (look == 1)
          disc(c, x + 26, 700 + 150 * (float) Math.sin(i * .9), 20 + 24 * r.nextFloat(), ink, 120 + 14 * i);
        if (look == 2 && i < 5) bar(c, 120, 510 + i * 82, 840 - 90 * i - 120 * r.nextFloat(), 44, 230 - 30 * i);
      }
      for (int i = 0; i < 5; i++) {
        float y = 1020 + i * 232;
        card(c, 60, y, 960, 200);
        disc(c, 170, y + 100, 52, ink, 90 + 30 * r.nextInt(5));
        bar(c, 266, y + 58, 300 + 300 * r.nextFloat(), 34, 235);
        bar(c, 266, y + 112, 200 + 400 * r.nextFloat(), 26, 120);
      }
    }

    private void bar(Canvas c, float x, float y, float w, float h, int alpha) {
      p.setShader(null);
      p.setColor(ink);
      p.setAlpha(alpha);
      float r = Math.min(w, h) / 2;
      c.drawRoundRect(x, y, x + w, y + h, r, r, p);
    }

    private void disc(Canvas c, float x, float y, float r, int colour, int alpha) {
      p.setShader(null);
      p.setColor(colour);
      p.setAlpha(alpha);
      c.drawCircle(x, y, r, p);
    }
  }
}

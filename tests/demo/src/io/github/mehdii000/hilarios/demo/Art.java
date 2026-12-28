package io.github.mehdii000.hilarios.demo;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;

/** What the made-up apps show, 1080 units wide. Every name, place and message in here is invented. */
final class Art {
  private static final int WHITE = 0xFFFFFFFF;
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Canvas c;
  private final float high;

  Art(Canvas c, float high) {
    this.c = c;
    this.high = high;
  }

  /** Draws the page of that app. False = it has none of its own. */
  boolean draw(String name) {
    switch (name) {
      case "Maps" -> maps();
      case "Books" -> books();
      case "Radio" -> radio();
      case "Mail" -> mail();
      case "Translate" -> talk();
      case "Plants" -> plants();
      case "Music" -> music();
      case "Compass" -> compass();
      default -> {
        return false;
      }
    }
    return true;
  }

  private void fill(int colour) {
    p.setStyle(Paint.Style.FILL);
    p.setShader(null);
    p.setColor(colour);
  }

  private void fade(float x, float y, float x2, float y2, int a, int b) {
    fill(WHITE);
    p.setShader(new LinearGradient(x, y, x2, y2, a, b, Shader.TileMode.CLAMP));
  }

  private void line(float width, int colour) {
    fill(colour);
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(width);
    p.setStrokeCap(Paint.Cap.ROUND);
    p.setStrokeJoin(Paint.Join.ROUND);
  }

  private void box(float x, float y, float w, float h, float r) { c.drawRoundRect(x, y, x + w, y + h, r, r, p); }

  private void text(String s, float x, float y, float size, int weight, int colour, Paint.Align at) {
    fill(colour);
    p.setTextSize(size);
    p.setTextAlign(at);
    p.setTypeface(Typeface.create(Typeface.SANS_SERIF, weight, false));
    c.drawText(s, x, y, p);
  }

  private void text(String s, float x, float y, float size, int weight, int colour) {
    text(s, x, y, size, weight, colour, Paint.Align.LEFT);
  }

  private void maps() {
    c.drawColor(0xFF13302B);
    fill(0xFF1F5B43);
    box(-80, 380, 470, 420, 90);
    box(640, 1290, 560, 330, 110);
    c.save();
    c.rotate(-17, 540, 1000);
    for (int i = 0; i < 13; i++) {
      line(i % 4 == 1 ? 30 : 13, i % 4 == 1 ? 0xFF3F6B60 : 0xFF28504A);
      c.drawLine(-500, -300 + i * 215, 1600, -300 + i * 215, p);
      c.drawLine(-420 + i * 178, -500, -420 + i * 178, 2700, p);
    }
    c.restore();
    Path river = new Path();
    river.moveTo(-100, 1180);
    river.cubicTo(300, 1040, 420, 1420, 700, 1130);
    river.cubicTo(860, 960, 900, 700, 1200, 640);
    line(170, 0xFF1B5E86);
    c.drawPath(river, p);
    line(24, 0xFF4A776B);
    c.drawLine(560, 1420, 440, 1010, p);
    Path way = new Path();
    way.moveTo(690, 1640);
    way.lineTo(560, 1420);
    way.lineTo(395, 870);
    way.lineTo(735, 760);
    way.lineTo(660, 520);
    line(34, 0xFF0B1F2C);
    c.drawPath(way, p);
    line(22, 0xFF55C2FF);
    c.drawPath(way, p);
    fill(0x5555C2FF);
    c.drawCircle(690, 1640, 74, p);
    fill(WHITE);
    c.drawCircle(690, 1640, 34, p);
    fill(0xFF2B9BFF);
    c.drawCircle(690, 1640, 24, p);
    Path pin = new Path();
    pin.moveTo(606, 452);
    pin.lineTo(660, 530);
    pin.lineTo(714, 452);
    pin.close();
    fill(0xFFFF6B5A);
    c.drawPath(pin, p);
    c.drawCircle(660, 420, 62, p);
    fill(WHITE);
    c.drawCircle(660, 420, 23, p);
    text("OLD HARBOUR", 120, 1160, 34, 600, 0xCC9CD6F2);
    text("Lantern Park", 90, 610, 36, 600, 0xCC9FE0BE);
    text("Kite Hill", 850, 1470, 36, 600, 0xCC9FE0BE);
    fill(0xF01A2624);
    box(48, 160, 984, 124, 62);
    text("Lantern Pier", 160, 239, 46, 500, WHITE);
    line(9, 0xFFB9C9C4);
    c.drawCircle(108, 216, 19, p);
    c.drawLine(122, 231, 134, 244, p);
    fill(0xF01A2624);
    box(48, high - 560, 984, 400, 76);
    text("12 min", 108, high - 440, 92, 700, WHITE);
    text("850 m along the water", 108, high - 372, 44, 500, 0xFFB9C9C4);
    fill(0xFF32C46C);
    box(108, high - 320, 864, 112, 56);
    text("Go", 540, high - 246, 50, 700, WHITE, Paint.Align.CENTER);
  }

  /** The front of a book: two colours and one shape of its own. */
  private void cover(int no, float x, float y, float w) {
    int[][] k = {{0xFFFF9A5A, 0xFFD9385E}, {0xFF27407A, 0xFF101B3F}, {0xFFF4E3BE, 0xFFE7B867}, {0xFF59C3A5, 0xFF14635F},
        {0xFF8D7BFF, 0xFF45308F}, {0xFFE9EEF4, 0xFFA9BACB}, {0xFFFFC94D, 0xFFF2803B}};
    float h = w * 1.5f;
    fade(x, y, x + w, y + h, k[no][0], k[no][1]);
    box(x, y, w, h, 16);
    c.save();
    c.clipRect(x, y, x + w, y + h);
    int ink = no == 2 || no == 5 ? 0xFF22303F : WHITE;
    for (int i = 0; i < 5; i++) {
      float cx = x + w / 2, cy = y + h * .62f, r = w * (.44f - .08f * i);
      if (no % 3 == 0) {
        line(w * .022f, ink & 0xFFFFFF | 0x99000000);
        c.drawCircle(cx, cy, r, p);
      } else if (no % 3 == 1) {
        fill(ink & 0xFFFFFF | (50 + 22 * i) << 24);
        c.drawCircle(cx, y + h * 1.06f, w * (.86f - .15f * i), p);
      } else {
        fill(ink & 0xFFFFFF | (70 + 25 * i) << 24);
        box(x + w * .14f + i * w * .15f, y + h * (.50f + .06f * (i * 3 % 5)), w * .09f, h * .6f, w * .045f);
      }
    }
    c.restore();
    String[][] t = {{"Low", "Tide"}, {"Salt", "& Stars"}, {"Paper", "Boats"}, {"North", "bound"},
        {"The Quiet", "Engine"}, {"Field", "Notes"}, {"Two", "Suns"}};
    text(t[no][0], x + w * .09f, y + h * .13f, w * .13f, 800, ink);
    text(t[no][1], x + w * .09f, y + h * .13f + w * .145f, w * .13f, 800, ink);
  }

  private void books() {
    fade(0, 0, 0, high, 0xFF12806F, 0xFF072F33);
    c.drawPaint(p);
    text("Books", 72, 290, 100, 800, WHITE);
    fill(0x26FFFFFF);
    box(48, 360, 984, 620, 72);
    cover(4, 100, 412, 344);
    text("READING NOW", 500, 480, 34, 700, 0xB3FFFFFF);
    text("The Quiet Engine", 500, 556, 56, 700, WHITE);
    text("Ida Northwind", 500, 622, 42, 500, 0xC8FFFFFF);
    fill(0x40FFFFFF);
    box(500, 720, 470, 16, 8);
    fill(WHITE);
    box(500, 720, 306, 16, 8);
    text("65%, 2 hours left", 500, 800, 38, 500, 0xC8FFFFFF);
    text("Shelf", 72, 1100, 60, 700, WHITE);
    for (int i = 0; i < 6; i++) {
      float x = 60 + i % 3 * 336, y = 1160 + i / 3 * 500;
      cover(new int[] {0, 1, 2, 3, 6, 5}[i], x, y, 288);
    }
  }

  private void radio() {
    fade(0, 0, 0, high, 0xFFF0486E, 0xFF5E1038);
    c.drawPaint(p);
    text("Radio", 72, 290, 100, 800, WHITE);
    for (int i = 6; i >= 0; i--) {
      fill((22 + 10 * (6 - i)) << 24 | 0xFFFFFF);
      c.drawCircle(540, 790, 110 + i * 52, p);
    }
    fill(WHITE);
    for (int i = -3; i < 4; i++) {
      float h = new float[] {54, 104, 76, 150, 92, 120, 60}[i + 3];
      box(540 + i * 34 - 10, 790 - h / 2, 20, h, 10);
    }
    text("98.4", 540, 1370, 170, 700, WHITE, Paint.Align.CENTER);
    text("Night Harbour", 540, 1440, 50, 500, 0xD9FFFFFF, Paint.Align.CENTER);
    for (int i = 0; i < 49; i++) {
      line(6, i == 24 ? WHITE : 0x73FFFFFF);
      c.drawLine(60 + i * 20, 1520, 60 + i * 20, i % 6 == 0 ? 1600 : 1565, p);
    }
    fill(WHITE);
    c.drawCircle(540, 1640, 14, p);
    String[] who = {"Slow Morning", "Blue Hour", "Tape Club"}, at = {"91.2", "102.7", "105.1"};
    int[] k = {0xFFFFC24B, 0xFF5B8CFF, 0xFF2FD0A5};
    for (int i = 0; i < 3; i++) {
      float y = 1720 + i * 172;
      fill(0x26FFFFFF);
      box(48, y, 984, 150, 48);
      fill(k[i]);
      box(76, y + 27, 96, 96, 28);
      text(who[i], 212, y + 90, 48, 600, WHITE);
      text(at[i], 980, y + 90, 44, 500, 0xC8FFFFFF, Paint.Align.RIGHT);
    }
  }

  private void mail() {
    fade(0, 0, 0, high, 0xFFFFFFFF, 0xFFFFF1E6);
    c.drawPaint(p);
    text("Inbox", 72, 290, 100, 800, 0xFF1B1B1F);
    text("3 new", 72, 356, 42, 600, 0xFFF2682A);
    String[][] m = {{"Lina", "Rooftop tonight?", "Bring the good speakers, we start at eight.", "9:38"},
        {"Harbour Library", "Your book is here", "The Quiet Engine is waiting at the desk.", "9:02"},
        {"Omar", "Photos from the pier", "The one with the lanterns is my favourite.", "8:47"},
        {"Print Club", "Posters are dry", "Come by any time after lunch.", "Sun"},
        {"Tram 4", "New stops from January", "Kite Hill gets a stop of its own.", "Sun"},
        {"Nora", "Re: Sunday", "Yes! I will bring the soup.", "Sat"},
        {"Garden Shop", "Your seeds have left", "Tomatoes, basil and one surprise.", "Sat"},
        {"Kite School", "Wind for Thursday", "Looks perfect, bring gloves.", "Fri"}};
    int[] k = {0xFFFF7A3D, 0xFF3D7BFF, 0xFF20B27C, 0xFF8A5CF6, 0xFFE8475F, 0xFF12A5C4, 0xFF62A83B, 0xFFF0A21E};
    for (int i = 0; i < m.length; i++) {
      float y = 420 + i * 236;
      fill(k[i]);
      c.drawCircle(136, y + 100, 62, p);
      text(m[i][0].substring(0, 1), 136, y + 121, 58, 700, WHITE, Paint.Align.CENTER);
      text(m[i][0], 240, y + 66, 48, 700, 0xFF1B1B1F);
      text(m[i][3], 1010, y + 66, 38, 500, 0xFF8B8B93, Paint.Align.RIGHT);
      text(m[i][1], 240, y + 124, 42, 600, 0xFF3A3A42);
      text(m[i][2], 240, y + 178, 38, 400, 0xFF85858E);
      if (i < 3) {
        fill(0xFFF2682A);
        c.drawCircle(38, y + 100, 13, p);
      }
      fill(0x14000000);
      c.drawRect(240, y + 222, 1080, y + 225, p);
    }
  }

  private void talk() {
    fade(0, 0, 0, high, 0xFF6C7BFF, 0xFF28257F);
    c.drawPaint(p);
    text("Translate", 72, 290, 100, 800, WHITE);
    String[][] t = {{"ENGLISH", "Where is the", "old harbour?"}, {"GERMAN", "Wo ist der", "alte Hafen?"}};
    for (int i = 0; i < 2; i++) {
      float y = 370 + i * 640;
      fill(i == 0 ? 0x2EFFFFFF : WHITE);
      box(48, y, 984, 590, 80);
      int ink = i == 0 ? WHITE : 0xFF26256F;
      text(t[i][0], 112, y + 104, 36, 700, ink & 0xFFFFFF | 0xB3000000);
      text(t[i][1], 112, y + 236, 104, 700, ink);
      text(t[i][2], 112, y + 356, 104, 700, ink);
      for (int j = 0; j < 30; j++) {
        fill(ink & 0xFFFFFF | (j < 19 ? 0xFF000000 : 0x55000000));
        float h = 18 + 62 * Math.abs((float) Math.sin(j * 1.7 + i) * (float) Math.cos(j * .43));
        box(112 + j * 28, y + 480 - h / 2, 14, h, 7);
      }
    }
    fill(0x33FFFFFF);
    c.drawCircle(540, 1870, 190, p);
    fill(WHITE);
    c.drawCircle(540, 1870, 134, p);
    fill(0xFF4A50D8);
    box(508, 1796, 64, 104, 32);
    line(13, 0xFF4A50D8);
    c.drawArc(482, 1816, 598, 1932, 10, 160, false, p);
    c.drawLine(540, 1932, 540, 1954, p);
  }

  private void leaf(float x, float y, float long_, float turn, int colour) {
    c.save();
    c.translate(x, y);
    c.rotate(turn);
    Path l = new Path();
    l.moveTo(0, 0);
    l.cubicTo(-long_ * .42f, -long_ * .30f, -long_ * .30f, -long_ * .84f, 0, -long_);
    l.cubicTo(long_ * .30f, -long_ * .84f, long_ * .42f, -long_ * .30f, 0, 0);
    fill(colour);
    c.drawPath(l, p);
    line(7, 0x40FFFFFF);
    c.drawLine(0, -long_ * .06f, 0, -long_ * .84f, p);
    c.restore();
  }

  private void plants() {
    fade(0, 0, 0, high, 0xFFDDF3C6, 0xFF8CCB76);
    c.drawPaint(p);
    int ink = 0xFF17361E;
    text("Plants", 72, 290, 100, 800, ink);
    text("Two are thirsty today", 72, 356, 44, 500, 0xCC17361E);
    fill(0x66FFFFFF);
    box(48, 420, 984, 850, 80);
    int[] g = {0xFF2F8F4E, 0xFF3FAE5F, 0xFF23703C, 0xFF56C274, 0xFF2F8F4E, 0xFF1F6536, 0xFF46B568};
    for (int i = 0; i < 7; i++)
      leaf(540, 1000, 330 + 60 * (i % 3), new float[] {-72, 70, -44, 46, -20, 22, 1}[i], g[i]);
    fill(0xFFE07A4C);
    Path pot = new Path();
    pot.moveTo(400, 960);
    pot.lineTo(680, 960);
    pot.lineTo(640, 1190);
    pot.lineTo(440, 1190);
    pot.close();
    c.drawPath(pot, p);
    fill(0xFFC9653A);
    box(380, 930, 320, 70, 18);
    String[] who = {"Big Bertha", "Basil the Second", "Fern", "Tiny"},
             what = {"Water today", "Water today", "In 3 days", "In 5 days"};
    for (int i = 0; i < 4; i++) {
      float y = 1320 + i * 208;
      fill(0x80FFFFFF);
      box(48, y, 984, 184, 56);
      leaf(140, y + 146, 112, i * 14 - 20, g[i]);
      text(who[i], 240, y + 84, 48, 700, ink);
      text(what[i], 240, y + 138, 40, 500, i < 2 ? 0xFF1C78C8 : 0xB317361E);
    }
  }

  private void music() {
    fade(0, 0, 0, high, 0xFF5B1FA8, 0xFF140A33);
    c.drawPaint(p);
    fade(90, 300, 90, 1200, 0xFFFF5F8F, 0xFF3A1C8C);
    box(90, 300, 900, 900, 64);
    c.save();
    Path in = new Path();
    in.addRoundRect(90, 300, 990, 1200, 64, 64, Path.Direction.CW);
    c.clipPath(in);
    fill(0xFFFFD08A);
    c.drawCircle(600, 760, 190, p);
    int[] k = {0xCC8E2F9E, 0xDD4A2BA0, 0xFF1E2C86, 0xFF123E74};
    for (int i = 0; i < 4; i++) {
      Path w = new Path();
      float y = 800 + i * 100;
      w.moveTo(0, y);
      w.cubicTo(300, y - 90 + i * 40, 560, y + 120, 1080, y - 40);
      w.lineTo(1080, 1300);
      w.lineTo(0, 1300);
      fill(k[i]);
      c.drawPath(w, p);
    }
    c.restore();
    text("Night Swim", 90, 1370, 84, 800, WHITE);
    text("The Made-Up Band", 90, 1440, 50, 500, 0xC8FFFFFF);
    fill(0x40FFFFFF);
    box(90, 1530, 900, 14, 7);
    fill(WHITE);
    box(90, 1530, 380, 14, 7);
    text("1:24", 90, 1606, 36, 500, 0xB3FFFFFF);
    text("-1:58", 990, 1606, 36, 500, 0xB3FFFFFF, Paint.Align.RIGHT);
    fill(WHITE);
    box(484, 1720, 42, 170, 14);
    box(554, 1720, 42, 170, 14);
    for (int side = -1; side < 2; side += 2)
      for (int i = 0; i < 2; i++) {
        Path t = new Path();
        float x = 540 + side * (210 + i * 72);
        t.moveTo(x, 1745);
        t.lineTo(x + side * 72, 1805);
        t.lineTo(x, 1865);
        t.close();
        c.drawPath(t, p);
      }
  }

  private void compass() {
    c.drawColor(0xFF0C0D10);
    text("Compass", 72, 290, 100, 800, WHITE);
    for (int i = 0; i < 120; i++) {
      boolean big = i % 10 == 0;
      line(big ? 8 : 4, big ? WHITE : 0x73FFFFFF);
      c.save();
      c.rotate(i * 3 - 24, 540, 1060);
      c.drawLine(540, 660, 540, big ? 720 : 700, p);
      c.restore();
    }
    String[] n = {"N", "E", "S", "W"};
    for (int i = 0; i < 4; i++) {
      double a = Math.toRadians(i * 90 - 24 - 90);
      text(n[i], 540 + 270 * (float) Math.cos(a), 1084 + 270 * (float) Math.sin(a), 72, 700,
          i == 0 ? 0xFFFF4B3E : WHITE, Paint.Align.CENTER);
    }
    fill(0xFFFF4B3E);
    Path t = new Path();
    t.moveTo(540, 560);
    t.lineTo(510, 620);
    t.lineTo(570, 620);
    t.close();
    c.drawPath(t, p);
    text("24°", 560, 1760, 200, 200, WHITE, Paint.Align.CENTER);
    text("North East, towards the sea", 540, 1850, 46, 500, 0xB3FFFFFF, Paint.Align.CENTER);
  }
}

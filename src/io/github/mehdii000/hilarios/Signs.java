package io.github.mehdii000.hilarios;

import android.graphics.*;
import java.nio.ByteBuffer;

/**
 * The symbols of the control centre, drawn by us. Each one is painted once, as a mask that takes any colour. What
 * matters less in a symbol is half see-through, as on an iPhone.
 */
final class Signs {
  static final int PLANE = 0, DATA = 1, WIFI = 2, BLUE = 3, TURN = 4, BELL = 5, MOON = 6, TORCH = 7, TIMER = 8,
                   CALC = 9, CAMERA = 10, CALLS = 11, MORE = 12, SUN = 13;

  /** without, with one, two and three waves */
  static final int SOUND = 14, NOTE = 18, BACK = 19, PLAY = 20, PAUSE = 21, NEXT = 22;

  /** the lock is closed */
  static final int LOCKED = 23;

  /** crossed out */
  static final int SILENT = 24, POWER = 25, DARK = 26, NIGHT = 27, AUTO = 28, SCAN = 29, SAVER = 30, HOT = 31, VPN = 32,
                   ALARM = 33, GEAR = 34, SELFIE = 35, VIDEO = 36, OUT = 37, HOUR = 38, EVENING = 39, MORNING = 40;

  /** up and down: there is a list behind it */
  static final int PICK = 41, CHECK = 42, BOLT = 43;

  /** the sun with short rays */
  static final int LOW = 44, PORTRAIT = 45;

  /** the loudspeaker alone */
  static final int QUIET = 46;

  /** what can be paired */
  static final int HEAD = 47, BOX = 48, PHONE = 49, LAPTOP = 50, WATCH = 51, CAR = 52, KEYS = 53;

  /** a phone that shakes */
  static final int SHAKE = 54;

  /** a fingertip, and what it feels */
  static final int TOUCH = 55, PLUS = 56;

  /** a padlock */
  static final int LOCK = 57;

  /** the corners of a picture */
  static final int SHOT = 58;

  /** an arrow on a map */
  static final int PLACE = 59, NFC = 60;

  /** a cup */
  static final int AWAKE = 61;

  /** an hourglass */
  static final int SLEEP = 62;

  /** a full battery */
  static final int CELL = 63;

  /** a weak network */
  static final int WIFI1 = 64, WIFI2 = 65;

  /** for the search: a message, a receiver, two sheets of paper, off to another app */
  static final int BUBBLE = 66, CALL = 67, COPY = 68, AWAY = 69, COUNT = 70;

  /** Drawn in a box of 96, painted at twice that size so that they stay crisp when they grow. */
  private static final int SIDE = 96, K = 2;
  private static final Bitmap[] all = new Bitmap[COUNT];
  private static final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
  private static final RectF to = new RectF();

  /** s = size of the box on the screen. Motion thread. */
  static void draw(Canvas c, int n, float x, float y, float s, int col, float a) {
    if (a < .004f) return;
    Bitmap b = all[n];
    if (b == null) b = all[n] = make(n);
    p.setColor(col);
    p.setAlpha(Math.round(Color.alpha(col) * Math.min(1, a)));
    to.set(x - s / 2, y - s / 2, x + s / 2, y + s / 2);
    c.drawBitmap(b, null, to, p);
  }

  /** The mask itself, for whoever paints on another thread. */
  static Bitmap mask(int n) {
    Bitmap b = all[n];
    return b != null ? b : (all[n] = make(n));
  }

  /** By the name it has above, for the list of settings. */
  static int named(String s) {
    try {
      return Signs.class.getDeclaredField(s).getInt(null);
    } catch (ReflectiveOperationException e) {
      return GEAR;
    }
  }

  /** How much is empty on its left, of its size: what stands above words begins where they begin. */
  private static final float[] blank = new float[COUNT];

  static float blank(int n) {
    if (blank[n] == 0) {
      Bitmap b = all[n] == null ? all[n] = make(n) : all[n];
      int w = b.getWidth(), h = b.getHeight(), k = b.getRowBytes(), x = 0;
      byte[] a = new byte[k * h];
      b.copyPixelsToBuffer(ByteBuffer.wrap(a));
    scan:
      for (; x < w / 2; x++)
        for (int y = 0; y < h; y++)
          if ((a[y * k + x] & 255) > 127) break scan;
      blank[n] = Math.max(.001f, x / (float) w);
    }
    return blank[n];
  }

  /** Made while nobody waits, so that the first pull does not have to. */
  static void ready() {
    for (int i = 0; i < all.length; i++)
      if (all[i] == null) all[i] = make(i);
  }

  private static Paint line(float w) {
    Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
    q.setStyle(Paint.Style.STROKE);
    q.setStrokeWidth(w);
    q.setStrokeCap(Paint.Cap.ROUND);
    q.setStrokeJoin(Paint.Join.ROUND);
    return q;
  }

  private static void arc(Canvas c, float x, float y, float r, float from, float sweep, Paint q) {
    c.drawArc(x - r, y - r, x + r, y + r, from, sweep, false, q);
  }

  private static Path path(float... v) {
    Path q = new Path();
    q.moveTo(v[0], v[1]);
    for (int i = 2; i < v.length; i += 2)
      q.lineTo(v[i], v[i + 1]);
    return q;
  }

  private static Bitmap make(int n) {
    Bitmap b = Bitmap.createBitmap(SIDE * K, SIDE * K, Bitmap.Config.ALPHA_8);
    Canvas c = new Canvas(b);
    c.scale(K, K);
    Paint f = new Paint(Paint.ANTI_ALIAS_FLAG), l = line(6), pale = line(6), cut = new Paint(Paint.ANTI_ALIAS_FLAG);
    cut.setBlendMode(BlendMode.CLEAR);
    pale.setAlpha(125);
    Path q = new Path();
    switch (n) {
      case PLUS: {
        l.setStrokeWidth(10);
        c.drawLine(48, 16, 48, 80, l);
        c.drawLine(16, 48, 80, 48, l);
        break;
      }
      case LOCK: {
        c.drawRoundRect(22, 42, 74, 84, 10, 10, f);
        l.setStrokeWidth(8);
        q.moveTo(33, 44);
        q.lineTo(33, 29);
        q.arcTo(33, 13, 63, 43, 180, 180, false);
        q.lineTo(63, 44);
        c.drawPath(q, l);
        break;
      }
      case SHOT: {
        l.setStrokeWidth(6.8f);
        for (int i = 0; i < 4; i++) {
          c.save();
          c.rotate(90 * i, 48, 48);
          q = new Path();
          q.moveTo(13, 32);
          q.lineTo(13, 26);
          q.arcTo(13, 13, 39, 39, 180, 90, false);
          q.lineTo(32, 13);
          c.drawPath(q, l);
          c.restore();
        }
        c.drawCircle(48, 48, 15, f);
        break;
      }
      case PLACE: {
        Paint s = new Paint(f);
        s.setStyle(Paint.Style.FILL_AND_STROKE);
        s.setStrokeWidth(5);
        s.setStrokeJoin(Paint.Join.ROUND);
        q = path(80, 16, 52, 80, 47, 49, 16, 44);
        q.close();
        c.drawPath(q, s);
        break;
      }
      case NFC: {
        l.setStrokeWidth(7);
        for (int i = 0; i < 4; i++) {
          float x = 26 + i * 6, r = 14 + i * 13;
          if (i == 0) {
            c.drawCircle(25, 48, 6.4f, f);
            continue;
          }
          arc(c, 17, 48, 10 + i * 17, -38, 76, l);
        }
        break;
      }
      case AWAKE: {
        c.translate(0, -3); /* the cup weighs more than its steam */
        pale.setAlpha(155);
        q.moveTo(18, 42);
        q.lineTo(68, 42);
        q.lineTo(68, 60);
        q.cubicTo(68, 76, 60, 82, 50, 82);
        q.lineTo(36, 82);
        q.cubicTo(26, 82, 18, 76, 18, 60);
        q.close();
        Paint s = new Paint(f);
        s.setStyle(Paint.Style.FILL_AND_STROKE);
        s.setStrokeWidth(4);
        s.setStrokeJoin(Paint.Join.ROUND);
        c.drawPath(q, s);
        l.setStrokeWidth(6);
        arc(c, 70, 57, 11, -90, 180, l);
        pale.setStrokeWidth(5.4f);
        for (int i = 0; i < 3; i++) {
          float x = 30 + i * 13;
          q = new Path();
          q.moveTo(x, 32);
          q.cubicTo(x - 6, 26, x + 6, 20, x, 13);
          c.drawPath(q, pale);
        }
        break;
      }
      case SLEEP: {
        l.setStrokeWidth(6.4f);
        c.drawLine(25, 13, 71, 13, l);
        c.drawLine(25, 83, 71, 83, l);
        q.moveTo(31, 14);
        q.lineTo(31, 27);
        q.cubicTo(31, 38, 44, 42, 44, 48);
        q.cubicTo(44, 54, 31, 58, 31, 69);
        q.lineTo(31, 82);
        q.moveTo(65, 14);
        q.lineTo(65, 27);
        q.cubicTo(65, 38, 52, 42, 52, 48);
        q.cubicTo(52, 54, 65, 58, 65, 69);
        q.lineTo(65, 82);
        c.drawPath(q, l);
        q = path(38, 79, 40, 71, 48, 64, 56, 71, 58, 79);
        q.close();
        c.drawPath(q, f);
        q = path(39, 30, 57, 30, 48, 41);
        q.close();
        c.drawPath(q, f);
        break;
      }
      case CELL: {
        l.setStrokeWidth(5.6f);
        c.drawRoundRect(10, 30, 78, 66, 11, 11, l);
        c.drawRoundRect(18, 38, 70, 58, 5, 5, f);
        c.drawArc(77, 41, 91, 55, -90, 180, true, f);
        break;
      }
      case PLANE: {
        q.moveTo(48, 9);
        q.cubicTo(52.5f, 9, 55, 15, 55, 23);
        q.lineTo(55, 37);
        q.lineTo(86, 56);
        q.quadTo(88, 57.4f, 88, 60);
        q.lineTo(88, 63);
        q.quadTo(88, 65, 86, 64.4f);
        q.lineTo(55, 55);
        q.lineTo(54, 73);
        q.lineTo(63.5f, 80.5f);
        q.quadTo(65, 82, 65, 84);
        q.lineTo(65, 85.4f);
        q.quadTo(65, 87.4f, 63, 86.8f);
        q.lineTo(48, 82.6f);
        Path m = new Path(q);
        Matrix x = new Matrix();
        x.setScale(-1, 1, 48, 48);
        m.transform(x);
        q.close();
        m.close();
        q.op(m, Path.Op.UNION);
        x.setRotate(90, 48, 48);
        q.transform(x);
        c.drawPath(q, f);
        break;
      }
      case DATA: {
        l.setStrokeWidth(6.4f);
        c.drawCircle(48, 36, 7.6f, f);
        c.drawPath(path(45.6f, 40, 50.4f, 40, 52.6f, 84, 43.4f, 84), f);
        for (int s = 0; s < 2; s++)
          for (int i = 0; i < 2; i++)
            arc(c, 48, 36, 20 + i * 14, s * 180 - 42, 84, l);
        break;
      }
      case WIFI:
      case WIFI1:
      case WIFI2: {
        l.setStrokeWidth(9.4f);
        l.setStrokeCap(Paint.Cap.BUTT);
        Path w = path(48, 78, -40, -10, 136, -10);
        w.close();
        c.save();
        c.clipPath(w);
        pale.setStrokeWidth(9.4f);
        pale.setStrokeCap(Paint.Cap.BUTT);
        pale.setAlpha(80);
        arc(c, 48, 78, 54, 200, 140, n == WIFI ? l : pale);
        arc(c, 48, 78, 36, 200, 140, n == WIFI1 ? pale : l);
        c.drawCircle(48, 78, 22, f);
        c.restore();
        break;
      }
      case BLUE: {
        l.setStrokeWidth(6.2f);
        c.drawPath(path(30, 31, 66, 65, 48, 82, 48, 14, 66, 31, 30, 65), l);
        break;
      }
      case TURN:
      case LOCKED: {
        pale.setStrokeWidth(7.4f);
        arc(c, 48, 48, 36, 22, 312, pale);
        q = path(71.5f, 44, 96, 44, 84, 60.5f);
        q.close();
        Paint s = new Paint(f);
        s.setAlpha(125);
        s.setBlendMode(BlendMode.SRC);
        c.drawPath(q, s);
        c.drawRoundRect(34, 47, 62, 67, 4.6f, 4.6f, f);
        l.setStrokeWidth(5);
        q = new Path();
        if (n == LOCKED) {
          q.moveTo(40, 48);
          q.lineTo(40, 41);
          q.arcTo(40, 32.5f, 56, 48.5f, 180, 180, false);
          q.lineTo(56, 48);
        } else {
          q.moveTo(56, 48);
          q.lineTo(56, 38);
          q.arcTo(56, 29.5f, 71, 45, 180, 160, false);
        }
        c.drawPath(q, l);
        break;
      }
      case BELL:
      case SILENT: {
        q.moveTo(48, 13);
        q.cubicTo(62, 13, 70, 23, 70, 37);
        q.cubicTo(70, 54, 73, 57, 80, 64);
        q.quadTo(83, 70, 76.5f, 70);
        q.lineTo(19.5f, 70);
        q.quadTo(13, 70, 16, 64);
        q.cubicTo(23, 57, 26, 54, 26, 37);
        q.cubicTo(26, 23, 34, 13, 48, 13);
        q.close();
        c.drawPath(q, f);
        c.drawArc(38, 66, 58, 86, 0, 180, true, f);
        if (n == BELL) break;
        Paint w = line(17);
        w.setBlendMode(BlendMode.CLEAR);
        c.drawLine(16, 14, 80, 84, w);
        c.drawLine(16, 14, 80, 84, line(6));
        break;
      }
      case POWER: {
        l.setStrokeWidth(8);
        arc(c, 48, 50, 32, -58, 296, l);
        c.drawLine(48, 12, 48, 46, l);
        break;
      }
      case MOON: {
        q.addCircle(45, 51, 34, Path.Direction.CW);
        Path m = new Path();
        m.addCircle(63, 35, 28.5f, Path.Direction.CW);
        q.op(m, Path.Op.DIFFERENCE);
        c.drawPath(q, f);
        break;
      }
      case TORCH: {
        c.drawRoundRect(30, 9, 66, 19, 4, 4, f);
        q = path(30, 24, 66, 24, 66, 28, 57.5f, 43, 57.5f, 82, 38.5f, 82, 38.5f, 43, 30, 28);
        q.close();
        Paint s = new Paint(f);
        s.setStyle(Paint.Style.FILL_AND_STROKE);
        s.setStrokeWidth(4);
        s.setStrokeJoin(Paint.Join.ROUND);
        c.save();
        c.scale(.93f, .96f, 48, 53);
        c.drawPath(q, s);
        c.restore();
        c.drawRoundRect(44, 47, 52, 62, 4, 4, cut);
        break;
      }
      case TIMER: {
        pale.setStrokeWidth(8.4f);
        arc(c, 48, 50, 34, -88, 308, pale);
        q = path(31, 30, 53.5f, 46.5f, 44.5f, 55.5f);
        q.close();
        Paint s = new Paint(f);
        s.setStyle(Paint.Style.FILL_AND_STROKE);
        s.setStrokeWidth(5);
        s.setStrokeJoin(Paint.Join.ROUND);
        c.drawPath(q, s);
        break;
      }
      case CALC: {
        c.drawRoundRect(22, 9, 74, 87, 11, 11, f);
        c.drawRoundRect(31, 18, 65, 33, 4, 4, cut);
        for (int i = 0; i < 9; i++) {
          float x = 36 + i % 3 * 12, y = 45 + i / 3 * 14.6f;
          c.drawCircle(x, y, 4.3f, cut);
        }
        break;
      }
      case CAMERA: {
        q.addRoundRect(9, 25, 87, 80, 13, 13, Path.Direction.CW);
        Path m = new Path();
        m.moveTo(29, 27);
        m.lineTo(34.5f, 18.5f);
        m.quadTo(36.5f, 15.5f, 40, 15.5f);
        m.lineTo(56, 15.5f);
        m.quadTo(59.5f, 15.5f, 61.5f, 18.5f);
        m.lineTo(67, 27);
        m.close();
        q.op(m, Path.Op.UNION);
        c.drawPath(q, f);
        c.drawCircle(48, 52, 19.5f, cut);
        c.drawCircle(48, 52, 13.8f, f);
        c.drawCircle(75.4f, 37, 3.6f, cut);
        break;
      }
      case CALLS: {
        l.setStrokeWidth(5.6f);
        c.drawRoundRect(26, 8, 70, 88, 12, 12, l);
        c.drawCircle(48, 48, 7.6f, f);
        l.setStrokeWidth(4.4f);
        for (int i = 0; i < 8; i++) {
          double t = i * Math.PI / 4;
          float u = (float) Math.cos(t), v = (float) Math.sin(t);
          c.drawLine(48 + u * 12.6f, 48 + v * 12.6f, 48 + u * 15.2f, 48 + v * 15.2f, l);
        }
        break;
      }
      case MORE: {
        l.setStrokeWidth(5.6f);
        c.drawRoundRect(12, 16, 84, 44, 14, 14, l);
        c.drawCircle(26, 30, 9.4f, f);
        c.drawRoundRect(9.2f, 52, 86.8f, 85.6f, 16.8f, 16.8f, f);
        c.drawCircle(70, 68.8f, 10.6f, cut);
        break;
      }
      case SUN: {
        c.drawCircle(48, 48, 15.5f, f);
        for (int i = 0; i < 8; i++) {
          double t = i * Math.PI / 4;
          float u = (float) Math.cos(t), v = (float) Math.sin(t);
          c.drawLine(48 + u * 26, 48 + v * 26, 48 + u * 34, 48 + v * 34, l);
        }
        break;
      }
      case QUIET:
      case SOUND:
      case SOUND + 1:
      case SOUND + 2:
      case SOUND + 3: {
        q = path(12, 38, 25, 38, 43, 23, 43, 73, 25, 58, 12, 58);
        q.close();
        Paint s = new Paint(f);
        s.setStyle(Paint.Style.FILL_AND_STROKE);
        s.setStrokeWidth(5);
        s.setStrokeJoin(Paint.Join.ROUND);
        c.drawPath(q, s);
        int k = n == QUIET ? -1 : n - SOUND;
        if (k == 0) {
          c.drawLine(58, 39, 76, 57, l);
          c.drawLine(76, 39, 58, 57, l);
        }
        for (int i = 0; i < k; i++)
          arc(c, 40, 48, 18 + i * 13, -36, 72, l);
        break;
      }
      case NOTE: {
        l.setStrokeWidth(5.6f);
        c.drawLine(38, 70, 38, 24, l);
        c.drawLine(74, 62, 74, 16, l);
        q = path(38, 22, 74, 14, 74, 26, 38, 34);
        q.close();
        c.drawPath(q, f);
        c.save();
        c.rotate(-16, 29, 71);
        c.drawOval(18, 63, 41, 80, f);
        c.restore();
        c.save();
        c.rotate(-16, 65, 63);
        c.drawOval(54, 55, 77, 72, f);
        c.restore();
        break;
      }
      case DARK: {
        l.setStrokeWidth(6.4f);
        c.drawCircle(48, 48, 33, l);
        c.drawArc(24, 24, 72, 72, -90, 180, true, f);
        break;
      }
      case NIGHT:
      case LOW: {
        boolean m = n == NIGHT;
        float r = m ? 17 : 14, a = m ? 27 : 23, z = m ? 35 : 27;
        if (m) {
          q.addCircle(48, 48, r, Path.Direction.CW);
          Path o = new Path();
          o.addCircle(56, 41, r * .86f, Path.Direction.CW);
          q.op(o, Path.Op.DIFFERENCE);
          c.drawPath(q, f);
          l.setStrokeWidth(5.4f);
        } else c.drawCircle(48, 48, r, f);
        for (int i = 0; i < 8; i++) {
          double t = i * Math.PI / 4;
          float u = (float) Math.cos(t), v = (float) Math.sin(t);
          c.drawLine(48 + u * a, 48 + v * a, 48 + u * z, 48 + v * z, l);
        }
        break;
      }
      case AUTO: {
        c.drawCircle(48, 48, 23, f);
        for (int i = 0; i < 8; i++) {
          double t = i * Math.PI / 4;
          float u = (float) Math.cos(t), v = (float) Math.sin(t);
          c.drawLine(48 + u * 31, 48 + v * 31, 48 + u * 37, 48 + v * 37, l);
        }
        Paint k = line(5);
        k.setBlendMode(BlendMode.CLEAR);
        c.drawPath(path(39.5f, 59, 48, 36, 56.5f, 59), k);
        c.drawLine(42.5f, 52, 53.5f, 52, k);
        break;
      }
      case SCAN: {
        l.setStrokeWidth(6.4f);
        for (int i = 0; i < 4; i++) {
          c.save();
          c.rotate(90 * i, 48, 48);
          q = new Path();
          q.moveTo(12, 31);
          q.lineTo(12, 22);
          q.arcTo(12, 12, 32, 32, 180, 90, false);
          q.lineTo(31, 12);
          c.drawPath(q, l);
          c.restore();
        }
        l.setStrokeWidth(4.6f);
        c.drawRoundRect(29, 29, 43, 43, 3, 3, l);
        c.drawRoundRect(53, 29, 67, 43, 3, 3, l);
        c.drawRoundRect(29, 53, 43, 67, 3, 3, l);
        for (float[] v : new float[][] {{53, 53}, {63, 53}, {58, 58}, {53, 63}, {63, 63}})
          c.drawRect(v[0], v[1], v[0] + 5, v[1] + 5, f);
        break;
      }
      case SAVER: {
        l.setStrokeWidth(5.6f);
        c.drawRoundRect(10, 30, 78, 66, 11, 11, l);
        c.drawRoundRect(18, 38, 40, 58, 5, 5, f);
        c.drawArc(77, 41, 91, 55, -90, 180, true, f);
        break;
      }
      case HOT: {
        l.setStrokeWidth(7.4f);
        for (int i = 0; i < 2; i++) {
          c.save();
          c.rotate(180 * i, 48, 48);
          c.rotate(-45, 48, 48);
          q = new Path();
          q.moveTo(52, 35);
          q.lineTo(68, 35);
          q.arcTo(57, 35, 83, 61, -90, 180, false);
          q.lineTo(60, 61);
          c.drawPath(q, l);
          c.restore();
        }
        break;
      }
      case VPN: {
        l.setStrokeWidth(5);
        c.drawCircle(48, 38, 27, l);
        c.drawOval(36, 11, 60, 65, l);
        c.drawLine(21, 38, 75, 38, l);
        c.drawLine(48, 66, 48, 82, l);
        c.drawLine(26, 83, 70, 83, l);
        c.drawCircle(48, 83, 7, f);
        break;
      }
      case ALARM: {
        l.setStrokeWidth(6);
        c.drawCircle(48, 51, 28, l);
        c.drawPath(path(48, 36, 48, 52, 59, 58), l);
        arc(c, 26, 25, 12, 150, 150, l);
        arc(c, 70, 25, 12, -120, 150, l);
        c.drawLine(29, 72, 23, 80, l);
        c.drawLine(67, 72, 73, 80, l);
        break;
      }
      case GEAR: {
        c.drawCircle(48, 48, 27, f);
        Paint k = line(11);
        for (int i = 0; i < 8; i++) {
          double t = i * Math.PI / 4;
          float u = (float) Math.cos(t), v = (float) Math.sin(t);
          c.drawLine(48 + u * 26, 48 + v * 26, 48 + u * 32, 48 + v * 32, k);
        }
        c.drawCircle(48, 48, 12, cut);
        break;
      }
      case SELFIE:
      case PORTRAIT: {
        l.setStrokeWidth(6);
        if (n == SELFIE) c.drawCircle(48, 48, 36, l);
        else
          for (int i = 0; i < 4; i++) {
            c.save();
            c.rotate(90 * i, 48, 48);
            q = new Path();
            q.moveTo(13, 30);
            q.lineTo(13, 22);
            q.arcTo(13, 13, 31, 31, 180, 90, false);
            q.lineTo(30, 13);
            c.drawPath(q, l);
            c.restore();
          }
        c.drawCircle(48, 39, 11.5f, f);
        c.drawArc(27, 55, 69, 95, 180, 180, true, f);
        break;
      }
      case VIDEO: {
        c.drawRoundRect(8, 26, 62, 70, 11, 11, f);
        Paint k = line(7);
        k.setStyle(Paint.Style.FILL_AND_STROKE);
        q = path(71, 43, 84, 33.5f, 84, 62.5f, 71, 53);
        q.close();
        c.drawPath(q, k);
        break;
      }
      case OUT: {
        Path w = path(48, 52, 4, 130, 92, 130);
        w.close();
        l.setStrokeWidth(5.8f);
        c.save();
        c.clipOutPath(w);
        for (int i = 0; i < 3; i++)
          c.drawCircle(48, 46, 12 + i * 12, l);
        c.restore();
        q = path(48, 57, 66, 82, 30, 82);
        q.close();
        Paint k = line(5);
        k.setStyle(Paint.Style.FILL_AND_STROKE);
        c.drawPath(q, k);
        break;
      }
      case HOUR: {
        l.setStrokeWidth(6.4f);
        c.drawCircle(48, 48, 34, l);
        c.drawPath(path(48, 28, 48, 49, 62, 57), l);
        break;
      }
      case EVENING:
      case MORNING: {
        l.setStrokeWidth(6);
        c.drawArc(29, 40, 67, 78, 180, 180, true, f);
        c.drawLine(10, 68, 86, 68, l);
        for (int i = 0; i < 5; i++) {
          double t = Math.PI + i * Math.PI / 4;
          float u = (float) Math.cos(t), v = (float) Math.sin(t);
          if (i == 2) continue;
          c.drawLine(48 + u * 28, 59 + v * 28, 48 + u * 34, 59 + v * 34, l);
        }
        boolean m = n == MORNING;
        c.drawLine(48, 8, 48, 27, l);
        c.drawPath(m ? path(40, 15, 48, 7, 56, 15) : path(40, 20, 48, 28, 56, 20), l);
        break;
      }
      case PICK: {
        l.setStrokeWidth(8);
        c.drawPath(path(32, 37, 48, 21, 64, 37), l);
        c.drawPath(path(32, 59, 48, 75, 64, 59), l);
        break;
      }
      case CHECK: {
        l.setStrokeWidth(9);
        c.drawPath(path(22, 50, 41, 69, 75, 28), l);
        break;
      }
      case BOLT: {
        q = path(55, 10, 24, 54, 45, 54, 41, 86, 72, 42, 51, 42);
        q.close();
        Paint k = line(4);
        k.setStyle(Paint.Style.FILL_AND_STROKE);
        c.drawPath(q, k);
        break;
      }
      case HEAD: {
        l.setStrokeWidth(7);
        q.moveTo(17, 62);
        q.lineTo(17, 48);
        q.arcTo(17, 17, 79, 79, 180, 180, false);
        q.lineTo(79, 62);
        c.drawPath(q, l);
        c.drawRoundRect(13, 52, 32, 82, 8, 8, f);
        c.drawRoundRect(64, 52, 83, 82, 8, 8, f);
        break;
      }
      case BOX: {
        c.drawRoundRect(24, 9, 72, 87, 11, 11, f);
        c.drawCircle(48, 27, 7.4f, cut);
        c.drawCircle(48, 58, 16.5f, cut);
        c.drawCircle(48, 58, 9.6f, f);
        break;
      }
      case TOUCH: {
        c.drawCircle(48, 48, 13, f);
        c.drawCircle(48, 48, 25, l);
        pale.setStrokeWidth(5);
        c.drawCircle(48, 48, 38, pale);
        break;
      }
      case PHONE:
      case SHAKE: {
        l.setStrokeWidth(6);
        boolean s = n == SHAKE;
        if (s) {
          c.save();
          c.scale(.80f, .80f, 48, 48);
        }
        c.drawRoundRect(27, 9, 69, 87, 11, 11, l);
        c.drawLine(41, 77, 55, 77, line(4.6f));
        if (s) {
          c.restore();
          for (int i = 0; i < 2; i++) {
            float k = i == 0 ? 1 : -1, x = i == 0 ? 0 : 96;
            c.drawPath(path(x + 19 * k, 34, x + 15 * k, 41, x + 20 * k, 48, x + 15 * k, 55, x + 19 * k, 62), l);
            c.drawPath(path(x + 6 * k, 40, x + 4 * k, 48, x + 6 * k, 56), l);
          }
        }
        break;
      }
      case LAPTOP: {
        l.setStrokeWidth(6);
        c.drawRoundRect(19, 21, 77, 64, 7, 7, l);
        c.drawRoundRect(7, 70, 89, 78, 4, 4, f);
        break;
      }
      case WATCH: {
        l.setStrokeWidth(6);
        c.drawRoundRect(26, 25, 70, 71, 13, 13, l);
        q = path(34, 20, 37, 8, 59, 8, 62, 20);
        q.close();
        c.drawPath(q, f);
        q = path(34, 76, 37, 88, 59, 88, 62, 76);
        q.close();
        c.drawPath(q, f);
        c.drawPath(path(48, 38, 48, 49, 56, 54), line(5));
        break;
      }
      case CAR: {
        q = path(24, 25, 72, 25, 81, 46, 15, 46);
        q.close();
        Paint s = new Paint(f);
        s.setStyle(Paint.Style.FILL_AND_STROKE);
        s.setStrokeWidth(6);
        s.setStrokeJoin(Paint.Join.ROUND);
        c.drawPath(q, s);
        c.drawRoundRect(9, 43, 87, 72, 10, 10, f);
        c.drawRoundRect(14, 66, 30, 82, 5, 5, f);
        c.drawRoundRect(66, 66, 82, 82, 5, 5, f);
        q = path(29, 31, 67, 31, 72, 43, 24, 43);
        q.close();
        c.drawPath(q, cut);
        c.drawCircle(24, 57, 5.4f, cut);
        c.drawCircle(72, 57, 5.4f, cut);
        break;
      }
      case KEYS: {
        c.drawRoundRect(7, 25, 89, 73, 10, 10, f);
        for (int i = 0; i < 12; i++)
          c.drawRoundRect(17 + i % 6 * 11, 34 + i / 6 * 11, 24 + i % 6 * 11, 41 + i / 6 * 11, 2, 2, cut);
        c.drawRoundRect(28, 57, 68, 64, 2.4f, 2.4f, cut);
        break;
      }
      case BUBBLE: {
        q.addOval(9, 15, 87, 77, Path.Direction.CW);
        Path m = path(22, 62, 40, 72, 17, 85);
        m.close();
        q.op(m, Path.Op.UNION);
        Paint s = new Paint(f);
        s.setStyle(Paint.Style.FILL_AND_STROKE);
        s.setStrokeWidth(3);
        s.setStrokeJoin(Paint.Join.ROUND);
        c.drawPath(q, s);
        break;
      }
      case CALL: {
        q.moveTo(22, 18);
        q.cubicTo(27, 12, 32, 12, 36, 17);
        q.lineTo(43, 27);
        q.cubicTo(46, 32, 45, 36, 41, 40);
        q.lineTo(37, 44);
        q.cubicTo(41, 52, 45, 56, 53, 60);
        q.lineTo(57, 55.5f);
        q.cubicTo(61, 51.5f, 65, 51, 70, 54);
        q.lineTo(80, 61);
        q.cubicTo(85, 65, 85, 70, 79, 75);
        q.cubicTo(72, 82, 63, 84, 51, 78);
        q.cubicTo(36, 70, 26, 60, 18, 45);
        q.cubicTo(12, 34, 15, 25, 22, 18);
        q.close();
        c.drawPath(q, f);
        break;
      }
      case COPY: {
        l.setStrokeWidth(6.4f);
        c.drawRoundRect(35, 32, 77, 84, 10, 10, l);
        q.moveTo(24, 65);
        q.quadTo(19, 63, 19, 55);
        q.lineTo(19, 24);
        q.quadTo(19, 13, 30, 13);
        q.lineTo(50, 13);
        q.quadTo(59, 13, 61, 20);
        c.drawPath(q, l);
        break;
      }
      case AWAY: {
        l.setStrokeWidth(6.4f);
        c.drawLine(23, 73, 71, 25, l);
        c.drawPath(path(33, 23, 73, 23, 73, 63), l);
        break;
      }
      case PLAY:
        c.translate(6, 0);
        triangle(c, 41, 48, 30, 1);
        break;
      case PAUSE:
        c.drawRoundRect(26, 20, 41, 76, 5, 5, f);
        c.drawRoundRect(55, 20, 70, 76, 5, 5, f);
        break;
      case BACK:
      case NEXT: {
        int d = n == BACK ? -1 : 1;
        triangle(c, 48 - 17 * d, 48, 23, d);
        triangle(c, 48 + 18 * d, 48, 23, d);
        break;
      }
    }
    b.prepareToDraw();
    return b;
  }

  /** A triangle with soft corners: h = half its height, d = 1 to the right, -1 to the left. */
  private static void triangle(Canvas c, float x, float y, float h, int d) {
    Paint s = line(6);
    s.setStyle(Paint.Style.FILL_AND_STROKE);
    Path q = path(x - h * .72f * d, y - h, x + h * .86f * d, y, x - h * .72f * d, y + h);
    q.close();
    c.drawPath(q, s);
  }

  private Signs() {}
}

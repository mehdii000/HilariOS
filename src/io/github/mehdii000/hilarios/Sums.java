package io.github.mehdii000.hilarios;

import java.math.*;
import java.util.*;
import java.util.regex.*;

/**
 * Sums and units for the search: "12*7", "20% of 150", "5 km in miles", "5 ft 11 in to cm". No Android in here, so
 * tests/Sums.java can try it on the PC. It must stay quiet unless it is sure: a phone number, a date or the name of an
 * app is no sum.
 */
final class Sums {
  /** ask = what was understood, say = the answer as it is shown, copy = the bare number */
  static final class Answer {
    final String ask, say, copy;

    Answer(String ask, String say, String copy) {
      this.ask = ask;
      this.say = say;
      this.copy = copy;
    }
  }

  /** Null = this is no sum. dot, comma = how this phone writes 1,234.5 */
  static Answer of(String typed, char dot, char comma) {
    String s = typed.trim();
    if (s.isEmpty() || s.length() > 120) return null;
    try {
      Answer u = units(s, dot, comma);
      return u != null ? u : sum(s, dot, comma);
    } catch (RuntimeException e) {
      return null;
    }
  }

  // ---- sums ------------------------------------------------------------------------------------------------------
  private static final Pattern CLOCK = Pattern.compile("(?i)\\d{1,2}:\\d{2}(:\\d{2})?\\s*([ap]\\.?m\\.?)?"),
                               DATE = Pattern.compile("\\d{1,4}([/.-])\\d{1,2}\\1\\d{1,4}"),
                               PHONE = Pattern.compile("[+0][\\d ()/-]{6,}|\\d{3}-\\d{3,4}(-\\d{4})?");

  private static Answer sum(String s, char dot, char comma) {
    if (CLOCK.matcher(s).matches() || DATE.matcher(s).matches() || PHONE.matcher(s).matches()) return null;
    String t = s.toLowerCase(Locale.ROOT)
                   .replaceAll("\\bsquare root( of)?\\b|√", "sqrt ")
                   .replaceAll("\\bdivided by\\b|\\bover\\b", "/")
                   .replaceAll("\\bplus\\b", "+")
                   .replaceAll("\\bminus\\b", "-")
                   .replaceAll("\\btimes\\b|\\bof\\b", "*")
                   .replace("**", "^");
    t = done(t); // still typing: the part before it already is a sum
    P p = new P(t, dot, comma);
    double v = p.sum();
    if (p.at < p.s.length() || p.ops == 0 || Double.isNaN(v) || Double.isInfinite(v)) return null;
    return new Answer(
        pretty(done(s.toLowerCase(Locale.ROOT))), write(v, dot, comma, true), write(v, dot, comma, false));
  }

  private static String done(String t) { return t.replaceAll("[=\\s]+$", "").replaceAll("[-+*/^×÷·x(,.\\s]+$", ""); }

  private static final class P {
    final String s;
    final char dot, comma;
    int at, ops;
    /** what was just read ended in % */
    private boolean part;

    P(String s, char dot, char comma) {
      this.s = s;
      this.dot = dot;
      this.comma = comma;
    }

    private void gap() {
      while (at < s.length() && Character.isWhitespace(s.charAt(at)))
        at++;
    }

    private char next() {
      gap();
      return at < s.length() ? s.charAt(at) : 0;
    }

    double sum() {
      double a = product();
      while (true) {
        char c = next();
        if (c != '+' && c != '-' && c != '−') return a;
        at++;
        ops++;
        part = false;
        double b = product();
        if (part) b = a * b; /* 80 + 10% = 88 */
        part = false;
        a = c == '+' ? a + b : a - b;
      }
    }

    private double product() {
      double a = power();
      while (true) {
        char c = next();
        if (c == '*' || c == '×' || c == '·' || c == 'x') {
          at++;
          ops++;
          a *= power();
          part = false;
        } else if (c == '/' || c == '÷' || c == ':') {
          at++;
          ops++;
          a /= power();
          part = false;
        } else if (c == '(' || c == 'π' || s.startsWith("pi", at) || s.startsWith("sqrt", at)) {
          ops++;
          a *= power();
          part = false;
        } else return a;
      }
    }

    private double power() {
      char c = next();
      if (c == '-' || c == '−') {
        at++;
        double v = -power();
        return v;
      }
      if (c == '+') {
        at++;
        return power();
      }
      double a = tail(one());
      if (next() == '^') {
        at++;
        ops++;
        a = Math.pow(a, power());
      }
      return a;
    }

    private double tail(double v) {
      while (true) {
        char c = next();
        if (c == '%') {
          at++;
          v /= 100;
          part = true;
          char n = next();
          if (n == '*' || n == '×') ops++;
        } else if (c == '!' && v >= 0 && v <= 170 && v == Math.rint(v)) {
          at++;
          ops++;
          double f = 1;
          for (int i = 2; i <= v; i++)
            f *= i;
          v = f;
        } else if (c == '²' || c == '³') {
          at++;
          ops++;
          v = Math.pow(v, c == '²' ? 2 : 3);
        } else return v;
      }
    }

    private double one() {
      char c = next();
      if (c == '(') {
        at++;
        double v = sum();
        part = false;
        if (next() == ')') at++;
        else if (at < s.length()) throw new IllegalArgumentException();
        return v;
      }
      if (c == 'π') {
        at++;
        return Math.PI;
      }
      if (s.startsWith("pi", at)) {
        at += 2;
        return Math.PI;
      }
      for (String f : FUN)
        if (s.startsWith(f, at)) {
          at += f.length();
          ops++;
          double v = next() == '(' ? one() : tail(one()); /* sin(30)² is the square of the sine */
          switch (f) {
            case "sqrt":
              return Math.sqrt(v);
            case "sin":
              return Math.sin(Math.toRadians(v));
            case "cos":
              return Math.cos(Math.toRadians(v));
            case "tan":
              return Math.tan(Math.toRadians(v));
            case "ln":
              return Math.log(v);
            default:
              return Math.log10(v);
          }
        }
      int from = at;
      while (at < s.length()
          && (Character.isDigit(s.charAt(at)) || s.charAt(at) == '.'
              || s.charAt(at) == ',' && at + 1 < s.length() && Character.isDigit(s.charAt(at + 1))))
        at++;
      if (at == from) throw new IllegalArgumentException();
      return number(s.substring(from, at), dot, comma);
    }

    private static final String[] FUN = {"sqrt", "sin", "cos", "tan", "ln", "log"};
  }

  /**
   * 1,234.5 and 1.234,5 and 1,5: whoever types it means the usual thing. Only "1,234" can be both, then the phone's
   * own way counts.
   */
  static double number(String s, char dot, char comma) {
    int a = s.lastIndexOf('.'), b = s.lastIndexOf(',');
    if (a >= 0 && b >= 0) {
      char point = a > b ? '.' : ',', group = a > b ? ',' : '.';
      return Double.parseDouble(s.replace("" + group, "").replace(point, '.'));
    }
    if (a < 0 && b < 0) return Double.parseDouble(s);
    char only = a >= 0 ? '.' : ',';
    boolean many = s.indexOf(only) != s.lastIndexOf(only), threes = s.matches("\\d{1,3}(\\Q" + only + "\\E\\d{3})+");
    if (many && !threes) throw new IllegalArgumentException();
    return Double.parseDouble(many || threes && only == comma ? s.replace("" + only, "") : s.replace(only, '.'));
  }

  /** Twelve digits are more than anyone reads, and hide that 0.1 + 0.2 is not quite 0.3 for a computer. */
  static String write(double v, char dot, char comma, boolean groups) {
    if (v == 0 || Math.abs(v) < 1e-14) return "0";
    BigDecimal d = new BigDecimal(v).round(new MathContext(12)).stripTrailingZeros();
    double a = Math.abs(v);
    if (a >= 1e15 || a < 1e-6) {
      d = d.round(new MathContext(7)).stripTrailingZeros();
      String m = d.unscaledValue().toString();
      boolean neg = m.startsWith("-");
      if (neg) m = m.substring(1);
      int e = m.length() - 1 - d.scale();
      return (neg ? "-" : "") + m.charAt(0) + (m.length() > 1 ? dot + m.substring(1) : "") + (groups ? " × 10^" : "e")
          + e;
    }
    String s = d.toPlainString(), sign = s.startsWith("-") ? "-" : "";
    if (!sign.isEmpty()) s = s.substring(1);
    int p = s.indexOf('.');
    String whole = p < 0 ? s : s.substring(0, p), rest = p < 0 ? "" : dot + s.substring(p + 1);
    if (groups) whole = grouped(whole, comma);
    return sign + whole + rest;
  }

  private static String grouped(String s, char comma) {
    if (s.length() < 5) return s;
    StringBuilder o = new StringBuilder();
    for (int i = 0; i < s.length(); i++) {
      if (i > 0 && (s.length() - i) % 3 == 0) o.append(comma);
      o.append(s.charAt(i));
    }
    return o.toString();
  }

  /** The way it would be written by hand. */
  private static String pretty(String s) {
    s = s.replace("sqrt", "√")
            .replaceAll("√\\s+", "√")
            .replaceAll("\\s*[*·×]\\s*|(?<=[\\d)%])\\s*x\\s*(?=[\\d(π√])", " × ")
            .replaceAll("\\s*[/÷:]\\s*", " ÷ ")
            .replace("−", "-")
            .replace("pi", "π");
    return s.replaceAll("(?<=[\\d)%!²³π])\\s*([-+])\\s*", " $1 ").trim();
  }

  // ---- units -----------------------------------------------------------------------------------------------------
  /**
   * kind, how much of the first one of its kind, how it is written, what it is turned into if nobody says, and every
   * name it goes by
   */
  private static final Map<String, Unit> UNITS = new HashMap<>();

  private static final class Unit {
    final String kind, sign, to;
    final double much, off;

    Unit(String kind, double much, double off, String sign, String to) {
      this.kind = kind;
      this.much = much;
      this.off = off;
      this.sign = sign;
      this.to = to;
    }
  }

  private static void unit(String kind, double much, String sign, String to, String names) {
    unit(kind, much, 0, sign, to, names);
  }

  private static void unit(String kind, double much, double off, String sign, String to, String names) {
    Unit u = new Unit(kind, much, off, sign, to);
    for (String n : names.split(","))
      UNITS.put(n, u);
  }

  static {
    unit("long", 1, "m", "ft", "m,meter,meters,metre,metres");
    unit("long", 1000, "km", "mi", "km,kms,kilometer,kilometers,kilometre,kilometres");
    unit("long", .01, "cm", "in", "cm,centimeter,centimeters,centimetre,centimetres");
    unit("long", .001, "mm", "in", "mm,millimeter,millimeters,millimetre,millimetres");
    unit("long", 1609.344, "mi", "km", "mi,mile,miles");
    unit("long", .9144, "yd", "m", "yd,yds,yard,yards");
    unit("long", .3048, "ft", "m", "ft,foot,feet");
    unit("long", .0254, "in", "cm", "in,inch,inches");
    unit("long", 1852, "nmi", "km", "nmi,nautical mile,nautical miles");
    unit("heavy", 1, "g", "oz", "g,gr,gram,grams,gramme,grammes");
    unit("heavy", 1000, "kg", "lb", "kg,kgs,kilo,kilos,kilogram,kilograms");
    unit("heavy", .001, "mg", "g", "mg,milligram,milligrams");
    unit("heavy", 1e6, "t", "lb", "t,ton,tons,tonne,tonnes");
    unit("heavy", 453.59237, "lb", "kg", "lb,lbs,pound,pounds");
    unit("heavy", 28.349523125, "oz", "g", "oz,ounce,ounces");
    unit("heavy", 6350.29318, "st", "kg", "st,stone,stones");
    unit("warm", 1, 0, "°C", "°F", "c,°c,celsius,degrees c,degrees celsius");
    unit("warm", 5 / 9., -32, "°F", "°C", "f,°f,fahrenheit,degrees f,degrees fahrenheit");
    unit("warm", 1, -273.15, "K", "°C", "k,kelvin");
    unit("wet", 1, "L", "gal", "l,liter,liters,litre,litres");
    unit("wet", .001, "ml", "fl oz", "ml,milliliter,milliliters,millilitre,millilitres");
    unit("wet", .01, "cl", "ml", "cl,centiliter,centiliters,centilitre,centilitres");
    unit("wet", 3.785411784, "gal", "L", "gal,gallon,gallons");
    unit("wet", .473176473, "pt", "ml", "pt,pint,pints");
    unit("wet", .2365882365, "cups", "ml", "cup,cups");
    unit("wet", .0295735295625, "fl oz", "ml", "fl oz,floz,fluid ounce,fluid ounces");
    unit("wet", .01478676478125, "tbsp", "ml", "tbsp,tablespoon,tablespoons");
    unit("wet", .00492892159375, "tsp", "ml", "tsp,teaspoon,teaspoons");
    unit("wet", 1000, "m³", "L", "m3,m³,cubic meter,cubic meters,cubic metre,cubic metres");
    unit("fast", 1, "km/h", "mph", "km/h,kmh,kph,kmph");
    unit("fast", 1.609344, "mph", "km/h", "mph,mi/h,miles per hour");
    unit("fast", 3.6, "m/s", "km/h", "m/s,meters per second,metres per second");
    unit("fast", 1.852, "kn", "km/h", "kn,knot,knots");
    unit("wide", 1, "m²", "ft²", "m2,m²,sqm,square meter,square meters,square metre,square metres");
    unit("wide", 1e6, "km²", "mi²", "km2,km²,square kilometer,square kilometers,square kilometre,square kilometres");
    unit("wide", .09290304, "ft²", "m²", "ft2,ft²,sqft,sq ft,square foot,square feet");
    unit("wide", 4046.8564224, "acres", "ha", "acre,acres");
    unit("wide", 1e4, "ha", "acres", "ha,hectare,hectares");
    unit("wide", 2589988.110336, "mi²", "km²", "mi2,mi²,square mile,square miles");
    unit("time", 1, "s", "min", "s,sec,secs,second,seconds");
    unit("time", 60, "min", "h", "min,mins,minute,minutes");
    unit("time", 3600, "h", "min", "h,hr,hrs,hour,hours");
    unit("time", 86400, "days", "h", "d,day,days");
    unit("time", 604800, "weeks", "days", "week,weeks");
    unit("time", .001, "ms", "s", "ms,millisecond,milliseconds");
    unit("time", 31556952, "years", "days", "year,years");
    unit("data", 1, "bytes", "KB", "b,byte,bytes");
    unit("data", 1e3, "KB", "MB", "kb,kilobyte,kilobytes");
    unit("data", 1e6, "MB", "GB", "mb,megabyte,megabytes");
    unit("data", 1e9, "GB", "MB", "gb,gigabyte,gigabytes");
    unit("data", 1e12, "TB", "GB", "tb,terabyte,terabytes");
    unit("data", 1048576, "MiB", "MB", "mib");
    unit("data", 1073741824, "GiB", "GB", "gib");
    unit("work", 1, "kJ", "kcal", "kj,kilojoule,kilojoules");
    unit("work", 4.184, "kcal", "kJ", "kcal,cal,calorie,calories,kilocalorie,kilocalories");
    unit("work", 3600, "kWh", "kJ", "kwh");
    unit("press", 1, "bar", "psi", "bar");
    unit("press", .0689475729, "psi", "bar", "psi");
    unit("power", 1, "kW", "hp", "kw,kilowatt,kilowatts");
    unit("power", .745699872, "hp", "kW", "hp,horsepower");
  }

  private static Unit named(String n) { return UNITS.get(n.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ")); }

  private static Unit signed(String sign) {
    for (Unit u : UNITS.values())
      if (u.sign.equals(sign)) return u;
    return null;
  }

  private static final Pattern
      PIECE = Pattern.compile("\\s*(-?[\\d.,]*\\d)\\s*([^\\d\\s-][^\\d]*?)\\s*(?=$|(?<=\\s)\\d|(?<=\\p{L})\\d(?!$))"),
      LINK = Pattern.compile("(?i)\\s+(?:in|to|into|as)\\s+|\\s*(?:=|->|→)\\s*");

  private static Answer units(String s, char dot, char comma) {
    if (!Character.isDigit(s.charAt(0)) && s.charAt(0) != '-' && s.charAt(0) != '.') return null;
    Matcher feet = Pattern.compile("(\\d+)\\s*['’′]\\s*(\\d+(?:[.,]\\d+)?)?\\s*[\"”″]?(.*)").matcher(s);
    s = s.replaceAll("(?i)(?<=[\\d\\s])(km|m|ft|mi|cm)2(?!\\d)", "$1²").replaceAll("(?i)(?<=[\\d\\s])m3(?!\\d)", "m³");
    feet.reset(s);
    if (feet.matches())
      s = feet.group(1) + " ft " + (feet.group(2) == null ? "" : feet.group(2) + " in ") + feet.group(3);
    Matcher l = LINK.matcher(s);
    int from = 0;
    while (l.find(from)) {
      Unit to = named(s.substring(l.end()));
      Answer a = to == null ? null : turned(s.substring(0, l.start()), to, dot, comma);
      if (a != null || to != null && turned(s.substring(0, l.start()), null, dot, comma) != null)
        return a; /* kilos in kilometres */
      from = l.start() + 1;
    }
    String open = s.replaceAll("(?i)\\s+(?:in|to|into|as)(\\s+\\p{L}*)?$|\\s*(?:=|->|→)\\s*\\p{L}*$", "");
    Answer a = turned(s, null, dot, comma);
    return a != null || open.equals(s) ? a : turned(open, null, dot, comma); // "5 km in mil": not finished yet
  }

  private static Answer turned(String s, Unit to, char dot, char comma) {
    Matcher m = PIECE.matcher(s);
    int at = 0, n = 0;
    boolean minus = false;
    double all = 0;
    Unit first = null;
    StringBuilder ask = new StringBuilder();
    while (at < s.length()) {
      if (!m.find(at) || m.start() != at) return null;
      Unit u = named(m.group(2));
      if (u == null || first != null && (!u.kind.equals(first.kind) || u.kind.equals("warm"))) return null;
      double v = number(m.group(1).replaceFirst("^-", ""), dot, comma) * (m.group(1).startsWith("-") ? -1 : 1);
      double shown = v;
      if (n == 0) minus = v < 0;
      else if (minus && v > 0) {
        all -= v * u.much;
        v = 0;
      } /* -5 ft 11 in is less than -5 ft */
      all += (v + u.off) * u.much;
      if (first == null) first = u;
      ask.append(n++ > 0 ? " " : "").append(write(shown, dot, comma, true)).append(gap(u)).append(u.sign);
      if (m.end() == at) return null;
      at = m.end();
    }
    if (first == null) return null;
    if (to == null) to = n > 1 && first.kind.equals("long") ? signed("cm") : signed(first.to);
    if (to == null || !to.kind.equals(first.kind) || to == first && n == 1) return null;
    double v = all / to.much - to.off;
    BigDecimal r = new BigDecimal(v).round(new MathContext(Math.abs(v) >= 1000 ? 8 : 6));
    double x = r.doubleValue();
    return new Answer(ask.toString(), write(x, dot, comma, true) + gap(to) + to.sign, write(x, dot, comma, false));
  }

  private static String gap(Unit u) { return u.sign.startsWith("°") ? "" : " "; }

  private Sums() {}
}

package io.github.mehdii000.hilarios;

/** On the PC: tests/pc/run.sh. Left what is typed, right what must be shown ("-" = nothing at all). */
final class SumsTest {
  static final String[][] ALL = {
      {"12*7", "84"},
      {"12 x 7", "84"},
      {"12×7+", "84"},
      {"12*", "-"},
      {"7", "-"},
      {"-5", "-"},
      {"0.1+0.2", "0.3"},
      {"1/3", "0.333333333333"},
      {"2^10", "1024"},
      {"2^3^2", "512"},
      {"-2^2", "-4"},
      {"(2+3)*4", "20"},
      {"(2+3*4", "14"},
      {"2(3+4)", "14"},
      {"80+10%", "88"},
      {"80-10%", "72"},
      {"20% of 150", "30"},
      {"150*20%", "30"},
      {"5!", "120"},
      {"sqrt 16", "4"},
      {"sqrt(2)*sqrt(2)", "2"},
      {"square root of 81", "9"},
      {"2 pi", "6.28318530718"},
      {"sin 30", "0.5"},
      {"1,000+1", "1001"},
      {"1,5+1", "2.5"},
      {"1,234.5*2", "2469"},
      {"1000000*3", "3,000,000"},
      {"12345+1", "12,346"},
      {"10/0", "-"},
      {"99999999*99999999", "9.999999 × 10^15|1 × 10^16"},
      {"3-5", "-2"},
      {"12 plus 30", "42"},
      {"100 divided by 8", "12.5"},
      {"24/7", "3.42857142857"},
      {"5²+1", "26"},
      {"1+1=", "2"},
      {"1.5.2+1", "-"},
      {"12:30", "-"},
      {"9:05 pm", "-"},
      {"12:4", "3"},
      {"sin(30)^2", "0.25"},
      {"sin(180)", "0"},
      {"10^-13", "1 × 10^-13"},
      {"5 m2 to ft2", "53.8196 ft²"},
      {"2 m3", "2000 L"},
      {"-5 ft 11 in to cm", "-180.34 cm"},
      {"5 ft 11 in to cm", "180.34 cm"},
      {"25/12/2026", "-"},
      {"2026-12-25", "-"},
      {"0612-345-678", "-"},
      {"+1 212 555 0100", "-"},
      {"555-1234", "-"},
      {"7-eleven", "-"},
      {"calculator", "-"},
      {"wifi 5", "-"},
      {"2048", "-"},
      {"x", "-"},
      {"1x", "-"},
      {"8 ball", "-"},
      {"", "-"},
      {"(", "-"},
      {"%", "-"},
      {"100%", "-"},
      {"3 in 1", "-"},
      {"x*2", "-"},
      {"5 km in miles", "3.10686 mi"},
      {"5km", "3.10686 mi"},
      {"5 km in mil", "3.10686 mi"},
      {"5 km in", "3.10686 mi"},
      {"5 km to m", "5000 m"},
      {"100 f", "37.7778°C"},
      {"0 c to f", "32°F"},
      {"-40 c to f", "-40°F"},
      {"20 °C in kelvin", "293.15 K"},
      {"5 ft 11 in to cm", "180.34 cm"},
      {"5'11\"", "180.34 cm"},
      {"5'11 in cm", "180.34 cm"},
      {"6 ft", "1.8288 m"},
      {"10 in in cm", "25.4 cm"},
      {"10 in", "25.4 cm"},
      {"1 h 30 min in min", "90 min"},
      {"70 kg to lbs", "154.324 lb"},
      {"1.5 gb in mb", "1500 MB"},
      {"2 cups in ml", "473.176 ml"},
      {"100 km/h in mph", "62.1371 mph"},
      {"5 kg in km", "-"},
      {"5 km in km", "-"},
      {"3 miles", "4.82803 km"},
      {"1,000 m in km", "1 km"},
      {"8 ounces to grams", "226.796 g"},
      {"12 days", "288 h"},
  };

  public static void main(String[] a) {
    int bad = 0;
    for (String[] t : ALL) {
      Sums.Answer r = Sums.of(t[0], '.', ',');
      String s = r == null ? "-" : r.say;
      if (!java.util.Arrays.asList(t[1].split("\\|")).contains(s)) {
        bad++;
        System.out.println("FAIL \"" + t[0] + "\": " + s + ", not " + t[1]);
      }
    }
    Sums.Answer d = Sums.of("1.234,5*2", ',', '.');
    if (d == null || !d.say.equals("2469")) {
      bad++;
      System.out.println("FAIL German way: " + (d == null ? "-" : d.say));
    }
    d = Sums.of("1.000+1,5", ',', '.');
    if (d == null || !d.say.equals("1001,5")) {
      bad++;
      System.out.println("FAIL German dots: " + (d == null ? "-" : d.say));
    }
    System.out.println(ALL.length + 2 - bad + " of " + (ALL.length + 2) + " sums right");
    for (String s : new String[] {"12*7+3", "sqrt 16", "20% of 150", "5'11\"", "3x(4+1)"})
      System.out.println("  " + Sums.of(s, '.', ',').ask);
    System.exit(bad > 0 ? 1 : 0);
  }
}

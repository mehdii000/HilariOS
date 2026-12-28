package io.github.mehdii000.hilarios;

/** A damped spring. resp = seconds of one swing, z = damping (1 = no overshoot). */
final class Spring {
  float x, v, to, w, z;

  Spring(float resp, float z) { tune(resp, z); }

  Spring tune(float resp, float z) {
    w = (float) (2 * Math.PI / resp);
    this.z = z;
    return this;
  }

  void set(float at) {
    x = to = at;
    v = 0;
  }

  void step(float dt) {
    int n = Math.max(1, (int) Math.ceil(dt / .003f));
    float h = dt / n;
    for (int i = 0; i < n; i++) {
      v += (-w * w * (x - to) - 2 * z * w * v) * h;
      x += v * h;
    }
  }

  boolean rest(float e) {
    if (Math.abs(x - to) < e && Math.abs(v) < e * 25) {
      x = to;
      v = 0;
      return true;
    }
    return false;
  }
}

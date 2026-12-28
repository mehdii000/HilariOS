package io.github.mehdii000.hilarios;

/** Scrolling that feels like an iPhone: it glides on after a flick, stretches past the end and springs back. */
final class Scroll {
  static final float FADE = 2.0f; // an iPhone keeps 0.998 of the speed every millisecond
  float y, v, max;
  private float raw;
  boolean held;

  /** the finger took hold while it was at the very top */
  boolean top;

  private static float band(float d) { return (1 - 1 / (d * .55f / Scene.H + 1)) * Scene.H; }

  private static float unband(float d) { return (1 / (1 - Math.min(.9f, d / Scene.H)) - 1) * Scene.H / .55f; }

  boolean moving() { return !held && (Math.abs(v) > 60 || y < -.5f || y > max + .5f); }

  void grab() {
    held = true;
    v = 0;
    top = y < 4;
    raw = y < 0 ? -unband(-y) : y > max ? max + unband(y - max) : y;
  }

  void drag(float dy) {
    raw -= dy;
    y = raw < 0 ? -band(-raw) : raw > max ? max + band(raw - max) : raw;
  }

  void fling(float vy) {
    held = false;
    v = y < 0 || y > max ? -vy * .3f : -vy;
  }

  void to(float at) {
    held = false;
    v = 0;
    y = Math.max(0, Math.min(max, at));
  }

  /** True while it still moves. */
  boolean step(float dt) {
    if (held) return false;
    float e = y < 0 ? 0 : y > max ? max : y;
    if (e == y && v == 0) return false;
    if (e == y) {
      y += v * dt;
      v *= (float) Math.exp(-FADE * dt);
      if (Math.abs(v) < 12) v = 0;
      return true;
    }
    float w = 13.5f;
    for (int i = 0; i < 4; i++) {
      float h = dt / 4;
      v += (-w * w * (y - e) - 2 * w * v) * h;
      y += v * h;
    }
    if (Math.abs(y - e) < .5f && Math.abs(v) < 12) {
      y = e;
      v = 0;
    }
    return true;
  }
}

// A quiet evening: hills or folds of cloth, with a fine light on some of their edges. Those edges are what one sees bending in the glass.
out vec4 o; uniform vec2 res; uniform float t; uniform int look; uniform vec3 view;   // view: middle and zoom
float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
void main() {
  vec2 p = (gl_FragCoord.xy * 2. - res) / res.y / view.z + view.xy; float x = p.x, y = p.y;
  vec3 deep, high, warm, edge, low;
  if (look == 0) { deep = vec3(.0010, .0016, .0095); high = vec3(.030, .010, .115); warm = vec3(.92, .20, .16); edge = vec3(1., .52, .38); low = vec3(.008, .010, .105); }
  else if (look == 1) { deep = vec3(.0015, .006, .022); high = vec3(.006, .045, .150); warm = vec3(.10, .36, .60); edge = vec3(.42, .70, .90); low = vec3(.002, .030, .080); }
  else { deep = vec3(.006, .003, .026); high = vec3(.085, .016, .170); warm = vec3(.85, .22, .62); edge = vec3(1., .66, .92); low = vec3(.016, .016, .130); }
  float sx = look == 1 ? -.52 : .36, side = exp(-pow((x - sx + .06) * 1.15, 2.));   // the sun never stands behind the words
  vec3 c = mix(high * .75, deep, smoothstep(.10, 1.0, y));
  c += warm * exp(-pow((y - .13) * 5.6, 2.)) * (.05 + .50 * side) + high * 1.1 * exp(-pow((y - .30) * 3.2, 2.)) * side;
  float r = length(p - vec2(sx, .26)), up = smoothstep(-.02, .46, y); c = mix(c, warm * 1.25 + edge * .35 * up, smoothstep(.166, .163, r) * (.30 + .70 * up)); c += warm * .34 * exp(-max(r - .16, 0.) * 8.);
  for (int i = 0; i < 7; i++) {
    float k = float(i), q = k / 6., f = .17 - .185 * k + (.10 + .012 * k) * sin(x * (1.02 + .11 * k) + k * 2.15 + .5 + t * (.10 + .02 * k)) + .05 * sin(x * 2.2 - k * 2.3 - t * .13) + .010 * sin(x * 5.3 + k * 4.);
    float s = f - y; if (s < -.01) continue;
    float lit = pow(.5 + .5 * sin(x * 1.5 + k * 2.6 + t * .15), 2.) * .85 + .5 * side * (1. - q);
    vec3 a = mix(warm * .42, high * 1.5, smoothstep(0., .40, q)); a = mix(a, low * 1.7, smoothstep(.35, 1., q));
    vec3 g = mix(a * (.10 + .95 * lit), deep, 1. - exp(-s * (5.6 + k * .55))); g += edge * (.05 + 1.15 * lit) * exp(-s * 260.) * (1. - q * .35); g += mix(edge, a * 4., .5) * .16 * lit * exp(-s * 26.);
    c = mix(c, g, smoothstep(-.0011, .0011, s));
  }
  o = vec4(max(c, 0.), 1.);
}

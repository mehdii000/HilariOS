// The phone as a thing in a room, with panes of our glass and icons that may leave its screen. One unit is 1000 pixels. The screen of phone 0 lies in the plane z = HZ of its own space.
out vec4 o;
uniform vec2 res, jit; uniform vec3 cam, cr, cu, cf; uniform float lens;
uniform int phones, nItem, nBlob;
uniform vec3 pp[3], rx[3], ry[3], rz[3];
uniform sampler2D scr0, scr1, scr2, base, face, back;
uniform vec4 itA[48], itB[48], itC[48], bl[16];   // A: middle x, y, half width, half height; B: corner, height above the screen, thickness, 1 = glass, 0 = an icon; C: where its picture is, size, how much it is the picture itself
uniform float useBase, backLod, backGain, backSize, keyL, power, fuse, liqZ, liqR, glassy, lw; uniform vec2 backAt; uniform vec3 sun; uniform vec4 bar, tip; uniform vec3 away;   // bar: a capsule the drops flow into
uniform int volI; uniform vec4 volA, volB; uniform vec3 volW, volInk; uniform sampler2D sign; uniform float push;   // the volume bar: which piece it is; edge of the filled part, glow, place of the finger; middle, size and strength of the symbol; its waves; push = how far the key at the side is pressed
float FILL = 0., SHINE = 0.;
const float HZ = .054, R = .119; const vec2 HS = vec2(.54, 1.2);
vec4 cub(float v) { vec4 n = vec4(1, 2, 3, 4) - v, s = n * n * n; float x = s.x, y = s.y - 4. * s.x, z = s.z - 4. * s.y + 6. * s.x; return vec4(x, y, z, 6. - x - y - z) / 6.; }
vec3 one(sampler2D s, vec2 u, float L) { vec2 z = vec2(textureSize(s, int(L))), q = u * z - .5, f = fract(q); q -= f; vec4 x = cub(f.x), y = cub(f.y), c = q.xxyy + vec2(-.5, 1.5).xyxy, w = vec4(x.xz + x.yw, y.xz + y.yw), e = (c + vec4(x.yw, y.yw) / w) / z.xxyy; float m = w.x / (w.x + w.y), n = w.z / (w.z + w.w); return mix(mix(textureLod(s, e.yw, L).rgb, textureLod(s, e.xw, L).rgb, m), mix(textureLod(s, e.yz, L).rgb, textureLod(s, e.xz, L).rgb, m), n); }
vec3 soft(sampler2D s, vec2 u, float l) { if (l < 1.) return textureLod(s, u, l).rgb; float a = floor(l); return mix(one(s, u, a), one(s, u, a + 1.), l - a); }
float smin(float a, float b, float k) { float h = max(k - abs(a - b), 0.) / k; return min(a, b) - h * h * h * k / 6.; }
float rr(vec2 p, vec2 b, float r) { vec2 q = abs(p) - b + r; return length(max(q, 0.)) + min(max(q.x, q.y), 0.) - r; }
vec3 loc(int i, vec3 v) { return vec3(dot(rx[i], v), dot(ry[i], v), dot(rz[i], v)); }
vec3 wor(int i, vec3 v) { return rx[i] * v.x + ry[i] * v.y + rz[i] * v.z; }
/** depth below the edge of a piece with the app's own corners, n = where that edge looks to */
float piece(vec2 c, vec2 hs, float own, out vec2 n) {
  float most = min(hs.x, hs.y), sf = clamp((most / own - 1.) / .21, 0., 1.), cor = own * (1. + .21 * sf), pw = 2. + .5 * sf, d; vec2 q = abs(c) - (hs - cor);
  if (q.x > 0. && q.y > 0.) { vec2 u = pow(q / cor, vec2(pw - 1.)); float l = pow(dot(u, q / cor), 1. / pw), g = length(u); d = cor * (1. - l) * pow(l, pw - 1.) / g; n = u / g; } else if (q.x > q.y) { d = cor - q.x; n = vec2(1, 0); } else { d = cor - q.y; n = vec2(0, 1); }
  n *= vec2(c.x < 0. ? -1. : 1., c.y < 0. ? -1. : 1.); return d;
}
vec3 bg(vec3 p, vec3 d, float blur) { vec2 h = d.z < -.05 ? (p + d * ((-3.2 - p.z) / d.z)).xy : d.xy * 9.; vec2 u = h / backSize * vec2(9. / 16., 1.) + .5 + backAt; u = 1. - abs(fract(u * .5) * 2. - 1.); vec3 c = soft(back, u, max(backLod, blur)); return mix(vec3(dot(c, vec3(.3, .59, .11))), c, .80) * backGain; }
vec3 env(vec3 d, float w) { float a = smoothstep(.55, .97, dot(d, normalize(vec3(-.55, .75, .50)))), b = smoothstep(.90, .985, dot(d, normalize(vec3(.88, .05, .42)))); float s1 = (smoothstep(.13 + w, .05 - w, abs(d.x + .60)) + smoothstep(.10 + w, .03 - w, abs(d.x - .74))) / (1. + 3. * w), s2 = smoothstep(.10 + w, .03 - w, abs(d.y - .62)) / (1. + 3. * w); vec3 strip = (vec3(1., .96, .92) * s1 * smoothstep(1., .5, abs(d.y)) + vec3(.80, .86, 1.) * s2 * .8) * smoothstep(.1, -.1, d.z) * 1.15; return (vec3(1., .97, .94) * a * a * 2.6 + vec3(.72, .76, 1.) * b * 2. + strip) * keyL + soft(back, 1. - abs(fract(d.xy * .22 + .25) * 2. - 1.), 7.) * .8; }
vec3 env(vec3 d) { return env(d, 0.); }
vec3 screen(int i, vec2 p, float lod) { vec2 u = vec2(p.x / 1.08 + .5, .5 - p.y / 2.4); if (i == 0) { if (useBase <= 0.) return soft(scr0, u, lod); vec3 b = soft(base, u, lod); return useBase >= 1. ? b : mix(soft(scr0, u, lod), b, useBase); } return i == 1 ? soft(scr1, u, lod) : soft(scr2, u, lod); }
float liquid(vec2 p) { float d = bar.z > 0. ? rr(p - bar.xy, bar.zw, min(bar.z, bar.w)) : 1e3; for (int i = 0; i < nBlob; i++) if (bl[i].z > .001) { float b = length((p - bl[i].xy) * vec2(1., bl[i].w)) - bl[i].z; d = d > 1e2 ? b : smin(d, b, fuse); } return d; }
float ownR(vec2 p) { float a = 0., b = 1e-6, w; if (bar.z > 0.) { float r = min(bar.z, bar.w); w = exp(-40. * (rr(p - bar.xy, bar.zw, r) + r) / max(r, .02) * .12); a += r * w; b += w; } for (int i = 0; i < nBlob; i++) if (bl[i].z > .001) { w = exp(-40. * length(p - bl[i].xy) / bl[i].z * .12); a += bl[i].z * w; b += w; } return a / b; }
float dark(vec2 h) {   // shadows on the screen
  float a = 0.; vec2 n; for (int i = 0; i < nItem; i++) { float z = itB[i].y; if (z < .004) continue; float w = .015 + z * .32, d; vec2 g = abs(h - itA[i].xy + vec2(-.10, .22) * z) - itA[i].zw; if (max(g.x, g.y) > w) continue; d = piece(h - itA[i].xy + vec2(-.10, .22) * z, itA[i].zw, itB[i].x, n); a = max(a, smoothstep(-w, w, d) * min(1., z * 32.) * .56); }
  if (nBlob > 0) { float w = .02 + liqZ * .32; a = max(a, smoothstep(-w, w, -liquid(h + vec2(-.10, .22) * liqZ)) * .38); } return 1. - a;
}
float body(vec3 p) { vec2 w = vec2(rr(p.xy, HS + .021 - .022, R + .001), abs(p.z) - HZ + .021); float d = min(max(w.x, w.y), 0.) + length(max(w, 0.)) - .022;
  float ky = .48, u = p.y - ky, in_ = push * mix(.25, 1., clamp(u / .36 + .5, 0., 1.)); vec2 g = abs(vec2(u, p.z)) - vec2(.180, 0.); float cap = length(max(g, 0.)) + min(max(g.x, g.y), 0.) - .0125; d = max(d, -max(cap - .0052, abs(p.x - .564) - .008)); d = min(d, max(cap, abs(p.x - .562 + in_ * .006) - .0085) - .0015);
  g = abs(vec2(p.y - .06, p.z)) - vec2(.095, 0.); cap = length(max(g, 0.)) + min(max(g.x, g.y), 0.) - .0125; d = max(d, -max(cap - .0052, abs(p.x - .564) - .008)); return min(d, max(cap, abs(p.x - .562) - .0085) - .0015); }
vec3 bodyN(vec3 p) { vec2 e = vec2(.0008, -.0008); return normalize(e.xyy * body(p + e.xyy) + e.yyx * body(p + e.yyx) + e.yxy * body(p + e.yxy) + e.xxx * body(p + e.xxx)); }
float fine(float s, float z) { return log2(max(1., s / lens / res.y * 2000. / sqrt(max(abs(z), .1)))) - .4; }

vec3 touch(vec3 k, vec2 h) { float z = length(h - tip.xy) - .0225; k *= 1. - tip.z * .20 * smoothstep(.018, -.004, z); return mix(k, vec3(1.), tip.z * (0.17 * smoothstep(.002, -.002, z) + .38 * smoothstep(.0028, .0010, abs(z + .002)))); }
/** how much light the phone in front leaves */
float under(vec3 p) { vec3 a = loc(0, p - pp[0]), d = loc(0, normalize(vec3(-.25, .55, 1.))); float s = -a.z / d.z; return s < 0. ? 1. : 1. - .62 * smoothstep(.22, -.16, rr((a + d * s).xy, HS, R)); }
/** what a ray meets when there is no pane in its way */
vec3 solid(vec3 ro, vec3 rd, float blur, bool full, out float far) {
  vec3 c = bg(ro, rd, blur); far = 1e3; if (phones > 0 && full) { vec3 a = loc(0, ro - pp[0]) - away, d = loc(0, rd); float s = (-.35 - a.z) / d.z; if (s > 0.) { vec2 h = (a + d * s).xy + vec2(-.04, .10); c *= 1. - .50 * smoothstep(.42, -.12, rr(h, HS, R)); } }
  for (int i = 0; i < phones; i++) {
    vec3 a = loc(i, ro - pp[i]) - (i == 0 ? away : vec3(0)), d = loc(i, rd);
    if (d.z < 0.) {
      float s = (HZ - a.z) / d.z; vec2 h = (a + d * s).xy; float e = rr(h, HS, R);
      if (s > -.001 && s < far && e < .010) {
        vec3 k = vec3(.002); if (e < 0.) { k = screen(i, h, max(blur, full ? max(0., fine(s, d.z)) : 0.)) * power; if (i == 0) { if (full) k *= dark(h); if (tip.z > 0. && volI < 0) k = touch(k, h); } k = mix(vec3(.002), k, smoothstep(0., -.0016, e)); }
        if (full) k += env(wor(i, reflect(d, vec3(0, 0, 1)))) * (.006 + .7 * pow(1. + d.z, 5.)) * .6; if (i > 0) k *= under(ro + rd * s); c = k; far = s; continue;
      }
    }
    vec3 m = 1. / d, n = m * a, k = abs(m) * vec3(.585, 1.24, .064); float t0 = max(max(-n.x - k.x, -n.y - k.y), -n.z - k.z), t1 = min(min(-n.x + k.x, -n.y + k.y), -n.z + k.z);
    if (t0 > t1 || t1 < 0. || t0 > far) continue;
    float s = max(t0, 0.); int N = full ? 64 : 24; for (int j = 0; j < N; j++) { float e = body(a + d * s); if (e < .0005) { vec3 p = a + d * s, nn = bodyN(p), r = wor(i, reflect(d, nn)); float f = pow(1. - max(dot(nn, -d), 0.), 4.); bool front = p.z > HZ - .0006; vec3 metal = front ? vec3(.012) : vec3(.50, .48, .52); c = (env(r, .22 * smoothstep(1.3, 3.2, s)) + (vec3(.86, .84, .92) * smoothstep(.15, .95, dot(r, normalize(vec3(.80, .30, .52)))) + vec3(.92, .84, .80) * smoothstep(.30, .95, dot(r, normalize(vec3(-.80, .25, .55))))) * .42) * mix(metal, vec3(1), f * .8) * .60 + metal * (.030 + .045 * max(0., dot(wor(i, nn), normalize(vec3(-.4, .8, .5))))); if (i > 0) c *= under(ro + rd * s); far = s; break; } s += e; if (s > t1 + .01) break; }
  }
  return c;
}
/** a pane: what lies behind it, bent at the rim, in the tones of the app, with the light on its edge */
vec3 pane(vec3 a, vec3 d, vec2 p, float z, float deep, vec2 n, float own, float most, vec2 at, float kd, float grown) {
  Kind k = kind(kd); float x; vec2 b = bend(deep * 1000., n, own * 1000., most * 1000., k, grown) / 1000.; vec3 q = vec3(p - b, z);
  vec3 v = toS(solid(wor(0, q) + pp[0], wor(0, d), 2.2, false, x)); if (k.share > .01) v = mix(v, toS(solid(wor(0, vec3(p, z)) + pp[0], wor(0, d), 6.2, false, x)), k.share);
  v = toned(v, k); v = mix(min(v + SHINE, 1.), vec3(1., .992, .980), .969 * FILL); return toL(min(v + rimlight(deep * 1000., n, at, k, sun, v) * vec3(1.), 1.)) + rimlight(deep * 1000., n, at, k, sun, vec3(0)) * .10;
}
void main() {
  line = lw; vec2 q = ((gl_FragCoord.xy + jit) * 2. - res) / res.y; vec3 rd = normalize(cf * lens + cr * q.x + cu * q.y); float far; vec3 c = solid(cam, rd, 0., true, far);
  vec3 a = loc(0, cam - pp[0]), d = loc(0, rd); float best = far, bd = 0.; int w = -1; bool wall = false; vec2 bp, bn;
  if (d.z < 0.) {
    for (int i = 0; i < nItem; i++) {
      vec2 n; float z = HZ + itB[i].y + .0002, s = (z - a.z) / d.z; if (s < 0. || s >= best) continue; vec2 p = (a + d * s).xy; if (i == volI && p.x > .5395) continue; vec2 g = abs(p - itA[i].xy) - itA[i].zw; float e = max(g.x, g.y) > 0. ? -1. : piece(p - itA[i].xy, itA[i].zw, itB[i].x, n);
      if (e > 0.) { best = s; w = i; bp = p; bn = n; bd = e; wall = false; continue; }
      float th = min(itB[i].z, itB[i].y); if (th < .0005) continue; float s2 = s - th / d.z; if (s2 >= best) continue; vec2 p2 = (a + d * s2).xy, n2; if (i == volI && p2.x > .5395) continue; g = abs(p2 - itA[i].xy) - itA[i].zw; if (max(g.x, g.y) > 0.) continue; float e2 = piece(p2 - itA[i].xy, itA[i].zw, itB[i].x, n2); if (e2 > 0.) { best = s2; w = i; bp = p2; bn = n2; bd = e2; wall = true; }
    }
    if (w >= 0) {
      vec2 u = itC[w].xy + (bp - itA[w].xy) / itC[w].z; u = vec2(u.x / 1.08 + .5, .5 - u.y / 2.4); float L = max(0., fine(best, d.z)), rest = itC[w].w; vec4 f = textureLod(face, u, L); vec3 g;
      if (itB[w].w > .5) {
        if (wall) { float x; vec3 v = toS(solid(wor(0, vec3(bp - bn * .05, HZ + itB[w].y)) + pp[0], rd, 4., false, x)); g = toL(min(v * .9 + .16 + .30 * max(0., dot(bn, normalize(vec2(-.4, .9)))), 1.)); }
        else { if (w == volI) { FILL = smoothstep(.0005, -.0005, bp.y - volA.x); vec2 z = vec2(bp.x - itA[w].x, bp.y - volA.z) / .22; SHINE = .22 * volA.y * (1. - FILL) * max(0., 1. - length(z)); } g = pane(a, d, bp, HZ + itB[w].y, bd, bn, itB[w].x, min(itA[w].z, itA[w].w), (bp - itA[w].xy) / itA[w].zw, itB[w].w > 1.5 ? 0. : glassy, 1.); if (w == volI) { vec2 z = (bp - volB.xy) / volB.z + .5; if (z.x > 0. && z.y > 0. && z.x < 1. && z.y < 1.) { vec4 q = textureLod(sign, vec2(z.x, 1. - z.y), max(0., L - 1.)); g = mix(g, FILL > .5 ? volInk : vec3(1.), volB.w * max(q.r, max(q.g * volW.x, max(q.b * volW.y, q.a * volW.z)))); } } else if (itB[w].w < 1.5) g = mix(g, f.rgb, f.a); }
      } else { vec3 k = textureLod(face, u, L).rgb; g = wall ? k * .38 : k; if (!wall) g += env(wor(0, reflect(d, vec3(0, 0, 1)))) * .03 * min(1., itB[w].y * 8.); if (!wall) { Kind k2 = CLEAR; g += rimlight(bd * 1000., bn, vec2(0), k2, sun, vec3(.5)) * .16 * min(1., itB[w].y * 8.); } }
      if (rest > 0. && !wall) g = mix(g, soft(scr0, u, L), rest); c = g * power;
    }
    if (volI >= 0 && tip.z > 0.) { vec2 h = (a + d * ((HZ + .010 - a.z) / d.z)).xy; c = touch(c, h); }
    if (nBlob > 0 || bar.z > 0.) {
      float s = (HZ + liqZ - a.z) / d.z; if (s > 0. && s < best) {
        vec2 p = (a + d * s).xy; float e = -liquid(p); vec2 h = vec2(.0012, 0), n = normalize(vec2(liquid(p + h) - liquid(p - h), liquid(p + h.yx) - liquid(p - h.yx)) + 1e-7);
        if (e > 0.) { float ow = min(liqR, ownR(p)); c = pane(a, d, p, HZ + liqZ, e, n * smoothstep(0., .35, 1. - e / max(ow, e)), ow, ow * 1.1, p / vec2(.6, .3), 0., 1.); } else { float hair = .40 * n.x * n.x * clamp(1. + e * 600., 0., 1.); c *= 1. - hair; }
      }
    }
  }
  o = vec4(min(c, vec3(24.)), 1.);
}

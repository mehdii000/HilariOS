// The glass of the app (Glass.CORE, Glass.TONE and Glass.KIND), number for number, for shapes that may stand anywhere in a room and flow into each other.
// Lengths are in pixels of the phone. Whoever uses it says what lies behind: vec3 behind(vec2 p, float soft), linear light; soft = 0 sharp, 1 = the small blur, 2 = the wide one.
vec3 toS(vec3 c) { return mix(c * 12.92, 1.055 * pow(max(c, vec3(1e-5)), vec3(1. / 2.4)) - .055, step(.0031308, c)); }
vec3 toL(vec3 c) { return mix(c / 12.92, pow((c + .055) / 1.055, vec3(2.4)), step(.04045, c)); }
struct Kind { float black, slope, hold, colour, share, band, fade, reach, rim, hair, side; };
const Kind CLEAR = Kind(.155, 1.02, .06, 1.26, 0., .633, .347, 1.656, .62, .40, .34), REGULAR = Kind(.1255, 1.001, .401, 1.18, .626, .4513, .28, 1.70, .40, .62, .06);
Kind kind(float k) { Kind a = CLEAR, b = REGULAR; return Kind(mix(a.black, b.black, k), mix(a.slope, b.slope, k), mix(a.hold, b.hold, k), mix(a.colour, b.colour, k), mix(a.share, b.share, k), mix(a.band, b.band, k), mix(a.fade, b.fade, k), mix(a.reach, b.reach, k), mix(a.rim, b.rim, k), mix(a.hair, b.hair, k), mix(a.side, b.side, k)); }
vec3 toned(vec3 v, Kind k) { float l = dot(v, vec3(.3, .59, .11)); return clamp(vec3(k.black + l * (k.slope - k.hold * l)) + (v - l) * k.colour, 0., 1.); }
float line = 1.;   // how wide a pixel of the rim is drawn, for pictures from very near
/** how far the picture behind is pushed at the depth d (inside is more than 0) below an edge that looks towards n. own = the radius of the corner, most = half the smaller side */
vec2 bend(float d, vec2 n, float own, float most, Kind k, float grown) { float band = own * k.band, fade = band * k.fade, end = exp(-band / fade); return n * grown * band * k.reach * sqrt(min(2.4, most / own)) / (1. - end) * max(0., exp(-max(d, 0.) / fade) - end); }
/** the light on the rim, to be added in the space of the screen. at = place in the piece, -1 to 1 */
float rimlight(float d, vec2 n, vec2 at, Kind k, vec3 sun, vec3 f) { float u = max(d, 0.) / line, to = dot(n, sun.xy), e = to * to, z = at.x - sun.x * at.y; return (k.rim * (k.side + (1. - k.side) * e * e) * exp(-u / 1.8) + sun.z * e * e * e * (to < 0. ? 1. : .6) * 1.25 / ((1. + 3. * z * z) * (1. + u * .13) * (1. + u * .13))) * (1. - .55 * dot(f, vec3(.3, .59, .11))); }

from gl import *; from PIL import Image, ImageDraw, ImageFont; import math
import os; A = os.path.dirname(os.path.abspath(__file__)) + '/../../../assets/'
SOFT = 'vec4 cub(float v){vec4 n=vec4(1,2,3,4)-v,s=n*n*n;float x=s.x,y=s.y-4.*s.x,z=s.z-4.*s.y+6.*s.x;return vec4(x,y,z,6.-x-y-z)/6.;}vec4 one(sampler2D s,vec2 u,float L){vec2 z=vec2(textureSize(s,int(L))),q=u*z-.5,f=fract(q);q-=f;vec4 x=cub(f.x),y=cub(f.y),c=q.xxyy+vec2(-.5,1.5).xyxy,w=vec4(x.xz+x.yw,y.xz+y.yw),e=(c+vec4(x.yw,y.yw)/w)/z.xxyy;float m=w.x/(w.x+w.y),n=w.z/(w.z+w.w);return mix(mix(textureLod(s,e.yw,L),textureLod(s,e.xw,L),m),mix(textureLod(s,e.yz,L),textureLod(s,e.xz,L),m),n);}vec4 soft(sampler2D s,vec2 u,float l){if(l<.01)return textureLod(s,u,0.);float a=floor(l);return mix(one(s,u,a),one(s,u,a+1.),l-a);}\n'
DOWN = 'out vec4 o;uniform sampler2D a;uniform vec2 res;uniform float cut;void main(){vec2 u=gl_FragCoord.xy/res,h=.5/res;vec3 c=vec3(0);for(int i=0;i<4;i++){vec3 v=texture(a,u+h*vec2(i%2*2-1,i/2*2-1)).rgb;float m=max(v.r,max(v.g,v.b));if(cut>0.)v*=smoothstep(cut,cut*2.2,m)/(1.+m*.12);c+=v*.25;}o=vec4(c,1);}'
UP = 'out vec4 o;uniform sampler2D a,b;uniform vec2 res;void main(){vec2 u=gl_FragCoord.xy/res,h=1./vec2(textureSize(b,0));vec3 c=vec3(0);for(int x=-1;x<2;x++)for(int y=-1;y<2;y++)c+=texture(b,u+h*vec2(x,y)).rgb*float((2-abs(x))*(2-abs(y)))/16.;o=vec4(texture(a,u).rgb+c*.82,1);}'
# the last step: one shot, or a drop of glass that brings the next one with it
LAST = SOFT + '''out vec4 o;uniform sampler2D a,bl;uniform vec2 res;uniform float seed,fade,glow,vig;
vec3 s(vec3 c){return mix(c*12.92,1.055*pow(max(c,vec3(1e-5)),vec3(1./2.4))-.055,step(.0031308,c));}
void main(){vec2 u=gl_FragCoord.xy/res;vec3 c=texture(a,u).rgb;
 c+=texture(bl,u).rgb*glow;vec2 z=(u-.5)*vec2(1.1,1.);c*=1.-vig*dot(z,z);c=mix(c,.82+.18*(1.-exp(-(c-.82)/.18)),step(.82,c));c=s(max(c*fade,0.));
 float g=fract(sin(dot(gl_FragCoord.xy+seed*91.7,vec2(12.9898,78.233)))*43758.5453)-.5;o=vec4(c+g*1.6/255.,1);}'''
MIX = SOFT + 'out vec4 o;uniform sampler2D a,b;uniform vec2 res,at;uniform float r,seed;void main(){vec2 u=gl_FragCoord.xy/res;vec3 c=texture(a,u).rgb;\n' + ''' if(r>.002){vec2 p=(gl_FragCoord.xy-at*res)/res.y;float an=atan(p.y,p.x),w=1.+.055*sin(an*3.+seed*3.+r*3.)+.035*sin(an*5.-seed*5.);float d=r*w-length(p);vec2 n=normalize(p+1e-6),q=vec2(res.y/res.x,1.);
  float band=min(.16,r*.55),k=exp(-max(d,0.)/(band*.34));vec3 v=texture(b,u-n*q*band*.32*k*step(0.,d)).rgb;float e=dot(n,normalize(vec2(-.5,.87)));v+=(.30+.95*pow(e*e,2.))*exp(-max(d,0.)*res.y/2.6)*.75;v+=vec3(1.)*.05*k;c=mix(c*(1.-.35*exp(min(d,0.)*26.)),v,clamp(d*res.y+.5,0.,1.));}
''' + 'o=vec4(c,1);}'
WORD = SOFT + 'out vec4 o;uniform sampler2D m;uniform vec2 org,size;uniform float a,blur;uniform vec3 ink;void main(){vec2 u=(gl_FragCoord.xy-org)/size;o=vec4(ink,a*soft(m,vec2(u.x,1.-u.y),blur).r);}'
class Post:
    def __init__(s, W, H):
        s.W, s.H = W, H; s.out = Picture(W, H, GL_RGBA8); s.dn, s.up, s.last, s.word = Shader(DOWN), Shader(UP), Shader(LAST), Shader(WORD); s.a = [Picture(W >> i, H >> i) for i in range(1, 8)]; s.b = [Picture(W >> i, H >> i) for i in range(1, 7)]; s.mix = Shader(MIX); s.both = Picture(W, H); s.words = {}
    def finish(s, a, b=None, r=-1., at=(.5, .5), seed=0., fade=1., glow=.10, vig=.55, over=None):
        if b is not None: s.mix.draw(s.both, a=a, b=b, res=(s.W, s.H), at=at, r=float(r), seed=float(seed)); a = s.both
        if over: over(a)
        z = a
        for i, p in enumerate(s.a): s.dn.draw(p, a=z if i == 0 else s.a[i - 1], res=(p.w, p.h), cut=.62 if i == 0 else 0.)
        t = s.a[-1]
        for i in range(5, -1, -1): s.up.draw(s.b[i], a=s.a[i], b=t, res=(s.b[i].w, s.b[i].h)); t = s.b[i]
        s.last.draw(s.out, a=a, bl=t, res=(s.W, s.H), seed=float(seed), fade=float(fade), glow=float(glow), vig=float(vig))
    def text(s, word, x, y, size, a=1., blur=0., bold=True, ink=(1., 1., 1.), anchor=0.):
        """x, y: beginning of the base line, in parts of the height from the top left; anchor .5 = the middle"""
        if a <= .004: return 0
        px = int(size * s.H); k = (word, px, bold)
        if k not in s.words:
            f = ImageFont.truetype(A + ('semibold.ttf' if bold else 'medium.ttf'), px); w = f.getlength(word); pad = px // 2; i = Image.new('L', (int(w) + 2 * pad, 2 * px + 2 * pad)); ImageDraw.Draw(i).text((pad, pad + px * 1.35), word, 255, f, anchor='ls'); m = np.asarray(i)[..., None]
            p = Picture(i.width, i.height, GL_R8, min(8, int(math.log2(max(i.width, i.height))) + 1)); glBindTexture(GL_TEXTURE_2D, p.id); glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, p.w, p.h, GL_RED, GL_UNSIGNED_BYTE, np.ascontiguousarray(m)); glGenerateMipmap(GL_TEXTURE_2D); s.words[k] = (p, w, pad)
        p, w, pad = s.words[k]; X = x * s.H - pad - anchor * w; Y = s.H - (y * s.H - pad - px * 1.35) - p.h
        s.out.bind(); glUseProgram(s.word.id); glEnable(GL_BLEND); glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE)
        glEnable(GL_SCISSOR_TEST); x0, y0 = max(0, int(X)), max(0, int(Y)); glScissor(x0, y0, max(0, min(s.W, int(X) + p.w) - x0), max(0, min(s.H, int(Y) + p.h) - y0)); s.word.draw(s.out, m=p, org=(X, Y), size=(p.w, p.h), a=float(a), blur=float(blur), ink=ink); glDisable(GL_SCISSOR_TEST); glDisable(GL_BLEND); return w / s.H

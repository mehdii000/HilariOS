"""A picture maker on the graphics chip, without a window: one shader per scene, one triangle over the whole picture."""
import os; os.environ.setdefault('INTEL_DEBUG', 'nofc')   # Mesa's fast clear on Intel (26.3) leaves a wrong square in one picture of fifty; other chips ignore this
import ctypes, os
os.environ['PYOPENGL_PLATFORM'] = 'egl'
import numpy as np
from OpenGL import EGL
from OpenGL.GL import *

def start():
    d = EGL.eglGetDisplay(EGL.EGL_DEFAULT_DISPLAY); a, b = ctypes.c_long(), ctypes.c_long(); EGL.eglInitialize(d, a, b)
    c = (EGL.EGLConfig * 1)(); n = ctypes.c_long()
    EGL.eglChooseConfig(d, [EGL.EGL_SURFACE_TYPE, EGL.EGL_PBUFFER_BIT, EGL.EGL_RENDERABLE_TYPE, EGL.EGL_OPENGL_BIT, EGL.EGL_NONE], c, 1, n); EGL.eglBindAPI(EGL.EGL_OPENGL_API)
    x = EGL.eglCreateContext(d, c[0], EGL.EGL_NO_CONTEXT, [EGL.EGL_CONTEXT_MAJOR_VERSION, 4, EGL.EGL_CONTEXT_MINOR_VERSION, 3, EGL.EGL_NONE]); EGL.eglMakeCurrent(d, EGL.EGL_NO_SURFACE, EGL.EGL_NO_SURFACE, x)
    glBindVertexArray(glGenVertexArrays(1)); glPixelStorei(GL_UNPACK_ALIGNMENT, 1); glPixelStorei(GL_PACK_ALIGNMENT, 1)

VERT = '#version 430\nvoid main(){vec2 p=vec2(gl_VertexID==1?3.:-1.,gl_VertexID==2?3.:-1.);gl_Position=vec4(p,0,1);}'
class Shader:
    def __init__(s, frag):
        s.id = glCreateProgram(); s.at = {}
        for kind, text in ((GL_VERTEX_SHADER, VERT), (GL_FRAGMENT_SHADER, '#version 430\n' + frag)):
            i = glCreateShader(kind); glShaderSource(i, text); glCompileShader(i)
            if not glGetShaderiv(i, GL_COMPILE_STATUS): raise SystemExit(glGetShaderInfoLog(i).decode())
            glAttachShader(s.id, i)
        glLinkProgram(s.id)
        if not glGetProgramiv(s.id, GL_LINK_STATUS): raise SystemExit(glGetProgramInfoLog(s.id).decode())
    def draw(s, target, **u):
        glUseProgram(s.id); target.bind(); unit = 0
        for k, v in u.items():
            if k not in s.at: s.at[k] = glGetUniformLocation(s.id, k)
            l = s.at[k]
            if isinstance(v, Picture): glActiveTexture(GL_TEXTURE0 + unit); glBindTexture(GL_TEXTURE_2D, v.id); glUniform1i(l, unit); unit += 1
            elif isinstance(v, np.ndarray): v = np.ascontiguousarray(v, np.float32); (glUniform3fv if v.shape[1] == 3 else glUniform4fv)(l, len(v), v)
            elif isinstance(v, int): glUniform1i(l, v)
            elif isinstance(v, float): glUniform1f(l, v)
            else: (glUniform2f, glUniform3f, glUniform4f)[len(v) - 2](l, *map(float, v))
        glDrawArrays(GL_TRIANGLES, 0, 3)

class Picture:
    def __init__(s, w, h, fmt=GL_RGBA16F, levels=1):
        s.w, s.h, s.levels = w, h, levels; s.id = glGenTextures(1); s.fb = None; glBindTexture(GL_TEXTURE_2D, s.id); glTexStorage2D(GL_TEXTURE_2D, levels, fmt, w, h)
        for k, v in ((GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR if levels > 1 else GL_LINEAR), (GL_TEXTURE_MAG_FILTER, GL_LINEAR), (GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE), (GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)): glTexParameteri(GL_TEXTURE_2D, k, v)
        if levels > 1: glTexParameterf(GL_TEXTURE_2D, 0x84FE, 16.)
    @staticmethod
    def of(a):
        h, w, c = a.shape; p = Picture(w, h, GL_SRGB8_ALPHA8, int(np.log2(max(w, h))) + 1); p.put(a); return p
    def put(s, a):
        glBindTexture(GL_TEXTURE_2D, s.id); glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, s.w, s.h, GL_RGBA if a.shape[2] == 4 else GL_RGB, GL_UNSIGNED_BYTE, a)
        if s.levels > 1: glGenerateMipmap(GL_TEXTURE_2D)
    def bind(s):
        if s.fb is None: s.fb = glGenFramebuffers(1); glBindFramebuffer(GL_FRAMEBUFFER, s.fb); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, s.id, 0)
        glBindFramebuffer(GL_FRAMEBUFFER, s.fb); glViewport(0, 0, s.w, s.h)
    def get(s):
        s.bind(); return np.frombuffer(glReadPixels(0, 0, s.w, s.h, GL_RGB, GL_UNSIGNED_BYTE), np.uint8).reshape(s.h, s.w, 3)[::-1]

package io.github.mehdii000.hilarios;

import android.graphics.*;
import android.hardware.*;
import android.media.*;
import android.os.Build;
import android.util.Log;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicIntegerArray;

/**
 * Lets the graphics chip paint something into a picture that is not on the screen. Android 14 has a tool of its own
 * for that. Android 13 only paints onto surfaces, so there it gets one that nobody sees.
 */
final class Chip {
  /** Waits until it is painted. use = what else the picture is for (HardwareBuffer.USAGE_...). Null if it fails. */
  static HardwareBuffer paint(RenderNode n, int w, int h, long use) throws InterruptedException {
    use |= HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE | HardwareBuffer.USAGE_GPU_COLOR_OUTPUT;
    return Build.VERSION.SDK_INT >= 34 ? New.paint(n, w, h, use) : old(n, w, h, use);
  }

  /**
   * Two pictures that do not need each other. The chip gets both at once, and we wait only once: every wait costs
   * about 20 ms, however small the picture is. Null if one of them fails.
   */
  static HardwareBuffer[] both(RenderNode a, int aw, int ah, RenderNode b, int bw, int bh) throws InterruptedException {
    long use = HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE | HardwareBuffer.USAGE_GPU_COLOR_OUTPUT;
    HardwareBuffer[] r;
    if (Build.VERSION.SDK_INT >= 34)
      r = New.paint(new RenderNode[] {a, b}, new int[] {aw, bw}, new int[] {ah, bh}, use);
    else r = new HardwareBuffer[] {old(a, aw, ah, use), old(b, bw, bh, use)};
    if (r[0] != null && r[1] != null) return r;
    for (HardwareBuffer x : r)
      if (x != null) x.close();
    return null;
  }

  /** On its own, so that Android 13 never has to look at classes it does not know. */
  private static final class New {
    static HardwareBuffer paint(RenderNode n, int w, int h, long use) throws InterruptedException {
      return paint(new RenderNode[] {n}, new int[] {w}, new int[] {h}, use)[0];
    }

    static HardwareBuffer[] paint(RenderNode[] n, int[] w, int[] h, long use) throws InterruptedException {
      int many = n.length;
      HardwareBuffer[] b = new HardwareBuffer[many];
      HardwareBufferRenderer[] r = new HardwareBufferRenderer[many];
      AtomicIntegerArray ok = new AtomicIntegerArray(many);
      CountDownLatch done = new CountDownLatch(many);
      boolean all = false;
      try {
        for (int i = 0; i < many; i++) {
          int k = i;
          b[i] = HardwareBuffer.create(w[i], h[i], HardwareBuffer.RGBA_8888, 1, use);
          r[i] = new HardwareBufferRenderer(b[i]);
          r[i].setContentRoot(clean(n[i], w[i], h[i]));
          r[i].obtainRenderRequest().draw(Runnable::run, x -> {
            try (SyncFence f = x.getFence()) {
              if (x.getStatus() == HardwareBufferRenderer.RenderResult.SUCCESS && f.awaitForever()) ok.set(k, 1);
            } finally {
              done.countDown();
            }
          });
        }
        all = done.await(2, TimeUnit.SECONDS);
      } finally {
        for (int i = 0; i < many; i++) {
          if (r[i] != null) r[i].close();
          if (b[i] != null && (!all || ok.get(i) == 0)) {
            b[i].close();
            b[i] = null;
          }
        }
      }
      return b;
    }

    /**
     * This tool does not wipe the picture first. Not every graphics chip hands out empty memory, and then something
     * painted earlier shows wherever n leaves a gap: another app behind the home screen, for example.
     */
    private static RenderNode clean(RenderNode n, int w, int h) {
      RenderNode all = new RenderNode("clean");
      all.setPosition(0, 0, w, h);
      Canvas c = all.beginRecording();
      c.drawColor(0, BlendMode.CLEAR);
      c.drawRenderNode(n);
      all.endRecording();
      return all;
    }
  }

  private static HardwareBuffer old(RenderNode n, int w, int h, long use) {
    HardwareRenderer r = new HardwareRenderer();
    try (ImageReader in = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 1, use)) {
      r.setOpaque(false);
      r.setSurface(in.getSurface());
      r.setContentRoot(n);
      int s = r.createRenderRequest().setWaitForPresent(true).syncAndDraw();
      if ((s & ~HardwareRenderer.SYNC_REDRAW_REQUESTED) != HardwareRenderer.SYNC_OK) {
        Log.w("HilariOS", "picture not painted: " + s);
        return null;
      }
      try (Image i = in.acquireNextImage()) {
        if (i == null) return null;
        try (SyncFence f = i.getFence()) {
          if (f.isValid() && !f.awaitForever()) return null;
        }
        return i.getHardwareBuffer();
      } /* keeps living when the surface is gone */
    } catch (IOException e) {
      Log.w("HilariOS", "no fence", e);
      return null;
    } finally {
      r.destroy();
    }
  }

  private Chip() {}
}

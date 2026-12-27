package iron.wayfare;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/** One flexible sheet with ink printed on both sides. No mirrored text during a turn. */
final class NoteSurface implements AutoCloseable {
  static final int W = 164, H = 194;
  private static final int ACROSS = 32, DOWN = 8;
  private final TextureTarget print;
  private final Point[] points = new Point[(ACROSS + 1) * (DOWN + 1)];
  private boolean dirty = true;

  NoteSurface() {
    int scale = Math.clamp((int)Math.ceil(Minecraft.getInstance().getWindow().getGuiScale()), 1, 4);
    print = new TextureTarget(2*W*scale, H*scale, true, Minecraft.ON_OSX);
    print.setClearColor(0,0,0,0);
    for (int i = 0; i < points.length; i++) points[i] = new Point();
  }

  @Override public void close() { print.destroyBuffers(); }

  void invalidate() { dirty = true; }

  // Print once at GUI resolution. The paper and the text must always bend together.
  void prepare(GuiGraphics screen, BiConsumer<GuiGraphics, Boolean> ink) {
    if (!dirty) return;
    screen.flush();
    var mc = Minecraft.getInstance();
    var projection = new Matrix4f(RenderSystem.getProjectionMatrix());
    var sorting = RenderSystem.getVertexSorting();
    var model = RenderSystem.getModelViewStack();
    var color = RenderSystem.getShaderColor().clone();
    model.pushMatrix();
    try {
      print.clear(Minecraft.ON_OSX);
      print.bindWrite(true);
      RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0,2*W,H,0,1000,21000),
          VertexSorting.ORTHOGRAPHIC_Z);
      model.translation(0,0,-11000);
      RenderSystem.applyModelViewMatrix();
      RenderSystem.setShaderColor(1,1,1,1);
      var g = new GuiGraphics(mc,mc.renderBuffers().bufferSource());
      ink.accept(g,false);
      g.pose().translate(W,0,0);
      ink.accept(g,true);
      g.flush();
      dirty = false;
    } finally {
      mc.getMainRenderTarget().bindWrite(true);
      model.popMatrix();
      RenderSystem.applyModelViewMatrix();
      RenderSystem.setProjectionMatrix(projection,sorting);
      RenderSystem.setShaderColor(color[0],color[1],color[2],color[3]);
    }
  }

  private static final class Point {
    float x,y,z,u,v;
    int color;

    void vertex(BufferBuilder b, Matrix4f pose, boolean flipped, boolean back, boolean shadow) {
      float tex = flipped ? 1-u : u;
      if (flipped != back) tex++;
      if (shadow) {
        float height = (z+90)*.022f;
        b.addVertex(pose,x+1+height*.35f,y+1+height,1).setUv(tex*.5f,1-v).setColor(0x6a211911);
      } else b.addVertex(pose,x,y,104+z).setUv(tex*.5f,1-v).setColor(color);
    }
  }

  // Bow the middle just a little. The grabbed edge leads and the far corner lags behind.
  private void project(NoteTurn turn, int dx, int dy) {
    double angle = -turn.phase*Math.PI;
    float amount = (float)Math.abs(Math.sin(angle));
    for (int row=0; row<=DOWN; row+=dy) {
      float v = (float)row/DOWN, height = 2*v-1;
      double local = angle + Math.signum(angle)*turn.grip*height*amount*.13;
      float c = (float)Math.cos(local), s = (float)Math.sin(local);
      for (int col=0; col<=ACROSS; col+=dx) {
        var p = points[row*(ACROSS+1)+col];
        p.u = (float)col/ACROSS;
        p.v = v;
        float width = 2*p.u-1;
        float x = width*W*.5f;
        float bow = (1-width*width)*amount*(10+turn.grip*height*3);
        float side = x*c - bow*s;
        p.z = x*s + bow*c;
        float perspective = 640/(640-p.z);
        p.x = side*perspective;
        p.y = (height*H*.5f + amount*(turn.lift - 4 + width*turn.grip*3))*perspective;
        int light = Math.clamp((int)(255-amount*(38-width*s*17)), 0, 255);
        p.color = 0xff000000 | light*0x010101;
      }
    }
  }

  void draw(GuiGraphics g, int cx, int cy, NoteTurn turn) {
    g.flush();
    var pose = g.pose();
    pose.pushPose();
    pose.translate(cx,cy,0);
    RenderSystem.enableBlend();
    RenderSystem.defaultBlendFunc();
    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
    RenderSystem.setShaderTexture(0,print.getColorTextureId());
    try {
      // At rest a single quad per layer is enough.
      boolean flat = turn.phase == 0;
      int dx = flat ? ACROSS : 1, dy = flat ? DOWN : 1;
      project(turn,dx,dy);
      var matrix = pose.last().pose();
      var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
      for (int layer=0; layer<2; layer++) {
        for (int n=0; n<ACROSS; n+=dx) {
          int col = turn.phase > 0 ? ACROSS-dx-n : n;
          for (int row=0; row<DOWN; row+=dy) {
            int at = row*(ACROSS+1)+col, next = at+dy*(ACROSS+1);
            Point a = points[at], bottom = points[next], end = points[next+dx], top = points[at+dx];
            boolean flip = top.x+end.x < a.x+bottom.x;
            // Reverse the winding on the far side, including the UVs of the second print.
            a.vertex(b,matrix,flip,turn.back,layer==0);
            (flip?top:bottom).vertex(b,matrix,flip,turn.back,layer==0);
            end.vertex(b,matrix,flip,turn.back,layer==0);
            (flip?bottom:top).vertex(b,matrix,flip,turn.back,layer==0);
          }
        }
      }
      BufferUploader.drawWithShader(b.buildOrThrow());
    } finally {
      RenderSystem.disableBlend();
      pose.popPose();
    }
  }
}

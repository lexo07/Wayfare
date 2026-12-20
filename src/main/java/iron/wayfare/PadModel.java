package iron.wayfare;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/** One unbound ticket, with the same cut edges in both views. */
final class PadModel {
  static final ResourceLocation LEAF = Wayfare.id("textures/gui/paper.png");
  static final int W = 144, H = 216;
  static final float HINGE = 0;
  static final double RADIUS = 15;
  final float scale, lean, depth;
  final int x, y, h;

  PadModel(int x, int y, float scale, boolean station, boolean folded) {
    this.x = x;
    this.y = y;
    this.scale = scale;
    h = folded ? 58 : H;
    lean = station ? .033f : 0;
    depth = station ? .078f : 0;
  }

  float width(float v) {
    return 1 - depth * (1 - v / h);
  }

  float left(float v) {
    return (1 - width(v)) * 72 + (h / 2f - v) * lean;
  }

  float toY(double my) {
    return (float) (my - y) / scale;
  }

  float toX(double mx, double my) {
    float v = toY(my);
    return ((float) (mx - x) / scale - left(v)) / width(v);
  }

  void begin(GuiGraphics g) {
    g.flush();
    g.pose().pushPose();
    g.pose().translate(x, y, 405);
    g.pose().scale(scale, scale, 1);
  }

  void end(GuiGraphics g) {
    g.flush();
    g.pose().popPose();
  }

  // Ink is tangent to the page at the centre of each line. Keep item lighting in GUI space.
  void ink(GuiGraphics g, int line) {
    g.pose().pushPose();
    g.pose().translate(left(line), 0, 1);
    g.pose().scale(width(line), 1, 1);
  }

  void dry(GuiGraphics g) {
    g.pose().popPose();
  }

  private static void edge(
      BufferBuilder b,
      Matrix4f m,
      float start,
      float end,
      float y,
      float z,
      float v,
      int shade,
      boolean reverse) {
    int tint = 0xff000000 | shade * 0x10101;
    b.addVertex(m, reverse ? end : start, y, z).setUv(reverse ? 1 : 0, v / H).setColor(tint);
    b.addVertex(m, reverse ? start : end, y, z).setUv(reverse ? 0 : 1, v / H).setColor(tint);
  }

  private static BufferBuilder mesh(GuiGraphics g, ResourceLocation texture) {
    g.flush();
    RenderSystem.enableBlend();
    RenderSystem.defaultBlendFunc();
    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
    RenderSystem.setShaderTexture(0, texture);
    return Tesselator.getInstance()
        .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
  }

  private static void draw(BufferBuilder b) {
    var mesh = b.build();
    if (mesh != null) BufferUploader.drawWithShader(mesh);
    RenderSystem.disableBlend();
  }

  void layer(GuiGraphics g, ResourceLocation tex, float bottom, float z, int shade) {
    var b = mesh(g, tex);
    var m = g.pose().last().pose();
    for (float a = 0; a < bottom; ) {
      float d = Math.min(a + 8, bottom);
      if (h < H && a < 42) d = Math.min(d, 42);
      int extra = h < H && a >= 42 ? H - h : 0;
      edge(b, m, left(a), left(a) + W * width(a), a, z, a + extra, shade, true);
      edge(b, m, left(d), left(d) + W * width(d), d, z, d + extra, shade, false);
      a = d;
    }
    draw(b);
  }

  void shadow(GuiGraphics g) {
    g.pose().pushPose();
    g.pose().translate(1, 1, 0);
    layer(g, LEAF, h, 0, 73);
    g.pose().popPose();
  }

  // Roll the free edge toward the top of the slip, then behind the new order.
  record Bend(float hinge, float radius, float end) {
    static Bend at(float crease) {
      float hinge = Math.max(HINGE, crease);
      float r = (float) RADIUS * Math.clamp((crease + 28) / (HINGE + 28), 0, 1);
      return new Bend(hinge, r, Math.min(H, 2 * hinge - HINGE + (float) Math.PI * r));
    }

    double angle(double s) {
      return Math.min(Math.PI, (s - hinge) / radius);
    }

    float rise(double theta) {
      return (float) (radius * (1 - Math.cos(theta)));
    }

    float y(double s, double theta) {
      return (float) (hinge + radius * Math.sin(theta) - Math.max(0, s - hinge - Math.PI * radius));
    }
  }

  private void curledEdge(BufferBuilder b, Matrix4f m, double s, Bend bend, boolean reverse) {
    double radians = bend.angle(s);
    float raise = bend.rise(radians);
    float v = bend.y(s, radians);
    float flare = raise * .23f;
    int shade = (int) (213 + 38 * Math.sin(radians) - 15 * Math.cos(radians));
    edge(
        b,
        m,
        left(v) - flare,
        left(v) + W * width(v) + flare,
        v,
        445 + raise * .25f,
        (float) s,
        shade,
        reverse);
  }

  void roll(GuiGraphics g, float crease) {
    var bend = Bend.at(crease);
    if (bend.radius < .1f) return;
    var b = mesh(g, LEAF);
    var m = g.pose().last().pose();
    double tip = bend.hinge + Math.PI * bend.radius / 2;
    for (double a = bend.hinge; a < bend.end; ) {
      double d = Math.min(a + 2, bend.end);
      if (a < tip) d = Math.min(tip, d);
      curledEdge(b, m, a, bend, a < tip);
      curledEdge(b, m, d, bend, a >= tip);
      a = d;
    }
    draw(b);
  }
}

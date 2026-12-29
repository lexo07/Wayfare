package iron.wayfare;

import static iron.wayfare.PadModel.*;
import static iron.wayfare.TicketScreen.*;

import com.mojang.blaze3d.vertex.*;
import com.pockyl.diegesis.impl.client.book.IconLight;
import com.pockyl.diegesis.platform.ClientPlatform;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Order slip in page units. The lettering, separators and ingredient models share the very same
 * transform and depth buffer as the page they are printed on.
 */
final class PaperMesh implements Ink {
  private static final ResourceLocation WHITE = Wayfare.id("textures/gui/ink.png");
  private final PoseStack pose;
  private final Vector3f position = new Vector3f(), normal;
  private final MultiBufferSource buffers;
  private final int light;
  private final boolean inHand;
  private Geometry batch;
  private static final float PANEL = (float) W / TicketPrint.WIDTH_PX;
  private static final float SWATCH = (2f * W + 2) / TicketPrint.WIDTH_PX;

  // A page is laid out in local coordinates before the hand pass, including the curl
  // during a turn. Reuse the flat mesh as long as the page stays unchanged.
  static final class Geometry {
    private float[] data = new float[5 * 32];
    private int[] colors = new int[32];
    private int size;
    boolean valid;

    void add(float x, float y, float z, float u, float v, int color) {
      if (size == colors.length) {
        colors = java.util.Arrays.copyOf(colors, colors.length * 2);
        data = java.util.Arrays.copyOf(data, data.length * 2);
      }
      int at = size * 5;
      data[at] = x;
      data[at + 1] = y;
      data[at + 2] = z;
      data[at + 3] = u;
      data[at + 4] = v;
      colors[size++] = color;
    }

    void emit(PaperMesh paper, VertexConsumer out) {
      var m = paper.pose.last().pose();
      var p = paper.position;
      var n = paper.normal;
      for (int i = 0, at = 0; i < size; i++, at += 5) {
        m.transformPosition(data[at], data[at + 1], data[at + 2], p);
        out.addVertex(p.x, p.y, p.z, colors[i], data[at + 3], data[at + 4],
            OverlayTexture.NO_OVERLAY, paper.light, n.x, n.y, n.z);
      }
    }
  }

  private static final PaperMesh LAYOUT = new PaperMesh(new PoseStack(), null, 0, true);
  private static final Geometry[] HOVER = new Geometry[SHOWN + 2];

  static void prepare(TicketPrint now, TicketPrint old, float crease) {
    if (HOVER[0] == null) {
      for (int i = 0; i < HOVER.length; i++) {
        LAYOUT.batch = HOVER[i] = new Geometry();
        if (i < SHOWN) {
          LAYOUT.start(0);
          LAYOUT.fill(13, START + i * ROW + 1, 118, ROW - 1, 0xffefdbab);
        } else {
          boolean right = i > SHOWN;
          LAYOUT.inkDepth = .65f;
          pageArrow(LAYOUT, right ? 103 : 41, right, RUST);
        }
      }
      LAYOUT.batch = null;
    }
    if (old == null) {
      if (!now.geometry.valid || now.gold()) LAYOUT.layout(now, H, true, false);
    } else {
      LAYOUT.layout(direction > 0 ? now : old, H, false, false);
      LAYOUT.layout(direction > 0 ? old : now, crease, false, true);
    }
  }

  @Override
  public boolean held() { return inHand; }
  private float base, inkDepth;

  PaperMesh(PoseStack pose, MultiBufferSource buffers, int light) {
    this(pose, buffers, light, false);
  }

  PaperMesh(PoseStack pose, MultiBufferSource buffers, int light, boolean inHand) {
    this.inHand = inHand;
    this.pose = pose;
    normal = pose.last().transformNormal(0, 0, 1, new Vector3f());
    this.buffers = buffers;
    this.light = light;
  }

  private VertexConsumer vertices(ResourceLocation tex) {
    if (batch != null) return null;
    return buffers.getBuffer(RenderType.entityCutoutNoCull(tex));
  }

  private void point(VertexConsumer vc, float x, float y, float z, float u, float v, int tint) {
    if (batch != null) {
      batch.add(x, y, z, u, v, tint);
      return;
    }
    pose.last().pose().transformPosition(x, y, z, position);
    vc.addVertex(position.x, position.y, position.z, tint, u, v, OverlayTexture.NO_OVERLAY,
        light, normal.x, normal.y, normal.z);
  }

  private void quad(
      VertexConsumer vc,
      float x0,
      float x1,
      float y0,
      float y1,
      float z0,
      float z1,
      float t0,
      float t1,
      int tint) {
    float right = 1;
    if (batch != null) {
      right = PANEL;
      t0 = 1 - t0;
      t1 = 1 - t1;
    }
    point(vc, x0, y0, z0, 0, t0, tint);
    point(vc, x0, y1, z1, 0, t1, tint);
    point(vc, x1, y1, z1, right, t1, tint);
    point(vc, x1, y0, z0, right, t0, tint);
  }

  private void layer(ResourceLocation tex, float height, float z, boolean folded, int tint) {
    var v = vertices(tex);
    if (folded) {
      quad(v, 0, W, 0, 42, z, z, 0, 42f / H, tint);
      quad(v, 0, W, 42, height, z, z, (H - height + 42) / H, 1, tint);
    } else quad(v, 0, W, 0, height, z, z, 0, height / H, tint);
  }

  // Curl only the margins. The lettering and picking plane stay flush.
  private void sheet(int h, boolean folded) {
    var v = vertices(LEAF);
    quad(v, 0, W, 0, 6, 2, .5f, 0, 6f / H, 0xffeee9e1);
    quad(v, 0, W, 6, 14, .5f, 0, 6f / H, 14f / H, 0xfffbf9f6);
    if (folded) {
      quad(v, 0, W, 14, 42, 0, 0, 14f / H, 42f / H, -1);
      quad(v, 0, W, 42, h - 12, 0, 0, (H - 16f) / H, (H - 12f) / H, -1);
    } else quad(v, 0, W, 14, h - 12, 0, 0, 14f / H, (H - 12f) / H, -1);
    quad(v, 0, W, h - 12, h - 6, 0, 1, (H - 12f) / H, (H - 6f) / H, 0xfff8f5ef);
    quad(v, 0, W, h - 6, h, 1, 3, (H - 6f) / H, 1, 0xffebe5dc);
  }

  private void roll(float crease) {
    var bend = Bend.at(crease);
    if (bend.radius() < .1f) return;
    var v = vertices(LEAF);
    float priorY = bend.hinge(), priorZ = 2;
    for (float s = bend.hinge(); s < bend.end(); ) {
      float next = Math.min(bend.end(), s + 2);
      double theta = bend.angle(next);
      float y = bend.y(next, theta), z = 2 + bend.rise(theta);
      int tone = (int) (221 + 32 * Math.sin(theta) - 8 * Math.cos(theta));
      quad(v, 0, W, priorY, y, priorZ, z, s / H, next / H, 0xff000000 | tone * 0x10101);
      s = next;
      priorY = y;
      priorZ = z;
    }
  }

  void draw(int height, float crease, int mx, int my) {
    if (inHand && TicketPrint.currentPrint() != null
        && (former == null || TicketPrint.previousPrint() != null)) {
      printed(mx, my);
      return;
    }
    boolean folded = height < H;
    if (former == null || folded) sheet(height, folded);
    else layer(LEAF, height, 0, false, -1);
    var now = current();
    if (former == null || folded) paint(this, now, H, mx, my, tips);
    else {
      paint(this, direction > 0 ? now : former, H, -1, -1, tips);
      if (crease > 10) {
        base = 2;
        layer(LEAF, crease, base, false, -1);
        paint(this, direction > 0 ? former : now, crease, -1, -1, tips);
      }
      roll(crease);
    }
  }

  private void printed(int mx, int my) {
    var now = TicketPrint.currentPrint();
    var out = buffers.getBuffer(now.type);
    now.geometry.emit(this, out);
    if (former != null) {
      var old = TicketPrint.previousPrint();
      if (old.geometry.size > 0) old.geometry.emit(this, buffers.getBuffer(old.type));
    } else if (mx >= 0) {
      int row = rowAt(my), arrow = arrowAt(mx, my);
      if (now.hasRow(row)) HOVER[row].emit(this, out);
      if (arrow != 0 && pageCount() > 1) HOVER[arrow > 0 ? SHOWN + 1 : SHOWN].emit(this, out);
      now.hover(mx, my);
    }
  }

  private void layout(TicketPrint print, float height, boolean flat, boolean top) {
    batch = print.geometry;
    batch.valid = flat;
    batch.size = 0;
    base = top ? 2 : 0;
    if (flat) sheet(H, false);
    else if (height > 10) layer(LEAF, height, base, false, -1);
    if (height >= 21 && print.gold()) {
      start(0);
      Friendship.hearts(this, 48, 12, Regulars.FAVORITE);
    }
    if (height > 10) {
      float z = base + .6f, v = 1 - height / H;
      batch.add(0, 0, z, PANEL, 1, -1);
      batch.add(0, height, z, PANEL, v, -1);
      batch.add(W, height, z, 2 * PANEL, v, -1);
      batch.add(W, 0, z, 2 * PANEL, 1, -1);
    }
    if (top) roll(height);
    batch = null;
    base = 0;
  }

  @Override
  public void start(int y) {
    inkDepth = base + .12f;
  }

  @Override
  public void fill(int x, int y, int w, int h, int color) {
    inkDepth += .012f;
    if (batch != null) {
      batch.add(x, y, inkDepth, SWATCH, .5f, color);
      batch.add(x, y + h, inkDepth, SWATCH, .5f, color);
      batch.add(x + w, y + h, inkDepth, SWATCH, .5f, color);
      batch.add(x + w, y, inkDepth, SWATCH, .5f, color);
      return;
    }
    quad(vertices(WHITE), x, x + w, y, y + h, inkDepth, inkDepth, 0, 1, color);
  }

  @Override
  public void print(String text, int x, int y, int color) {
    Matrix4f m = new Matrix4f(pose.last().pose()).translate(0, 0, base + .6f);
    mc().font.drawInBatch(text, x, y, color, false, m, buffers, Font.DisplayMode.NORMAL, 0, light);
  }

  private void image(ResourceLocation tex, int x, int y, int w, int h,
      float u0, float v0, float u1, float v1, int color) {
    var out = vertices(tex);
    float z = inkDepth += .035f;
    point(out, x, y, z, u0, v0, color);
    point(out, x, y + h, z, u0, v1, color);
    point(out, x + w, y + h, z, u1, v1, color);
    point(out, x + w, y, z, u1, v0, color);
  }

  @Override
  public void crop(ResourceLocation texture, int x, int y, int width, int height,
      int u, int v, int w, int h, int textureWidth, int textureHeight) {
    image(texture, x, y, width, height, (float) u / textureWidth, (float) v / textureHeight,
        (float) (u + w) / textureWidth, (float) (v + h) / textureHeight, -1);
  }

  @Override
  public void sprite(TextureAtlasSprite sprite, int x, int y, int size, int color) {
    image(sprite.atlasLocation(), x, y, size, size, sprite.getU0(), sprite.getV0(),
        sprite.getU1(), sprite.getV1(), color);
  }

  @Override
  public void icon(ItemStack item, int x, int y, int size) {
    var renderer = mc().getItemRenderer();
    var model = renderer.getModel(item, mc().level, null, 0);
    pose.pushPose();
    try {
      pose.translate(x + size * .5f, y + size * .5f, base + .95f);
      var face = new org.joml.Matrix3f(pose.last().normal());
      pose.scale(size, -size, model.isGui3d() ? .5f : 7f);
      pose.last().normal().set(face);
      if (inHand) {
        renderer.render(item, ItemDisplayContext.GUI, false, pose, buffers, light,
            OverlayTexture.NO_OVERLAY, model);
        return;
      }
      var shown = ClientPlatform.INSTANCE.guiModel(model, pose);
      var lit = IconLight.of(buffers, face, model.usesBlockLight());
      renderer.render(
          item, ItemDisplayContext.NONE, false, pose, lit, light, OverlayTexture.NO_OVERLAY, shown);
    } finally {
      pose.popPose();
    }
  }
}

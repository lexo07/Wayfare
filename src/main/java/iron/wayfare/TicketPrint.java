package iron.wayfare;

import static iron.wayfare.PadModel.*;
import static iron.wayfare.TicketScreen.*;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * Reusable prints for the two sides of a page turn. Each texture holds blank paper, transparent
 * lettering and a white swatch. A hand can draw all three without alternating render types
 * between every glyph, separator and item model. The arm transform and light are never baked.
 */
final class TicketPrint extends AbstractTexture {
  static final int WIDTH_PX = 2 * W + 4;
  private static final ResourceLocation A = Wayfare.id("ticket/a"), B = Wayfare.id("ticket/b");
  static final RenderType FIRST = RenderType.entityCutoutNoCull(A);
  static final RenderType SECOND = RenderType.entityCutoutNoCull(B);
  private static final int SCALE = 4;
  private static TicketPrint front, back;
  private static boolean prepared;

  private final ResourceLocation name;
  final RenderType type;
  final PaperMesh.Geometry geometry = new PaperMesh.Geometry();
  private final TextureTarget target;
  private final List<List<Component>> labels = new ArrayList<>();
  private final ItemStack[] icons = new ItemStack[SHOWN];
  private Sheet sheet;
  private int count, available;

  private TicketPrint(ResourceLocation name, RenderType type) {
    this.name = name;
    this.type = type;
    for (int i = 0; i < 4 + SHOWN; i++) labels.add(new ArrayList<>());
    target = new TextureTarget(WIDTH_PX * SCALE, H * SCALE, true, Minecraft.ON_OSX);
    target.setClearColor(0, 0, 0, 0);
    mc().getTextureManager().register(name, this);
  }

  @Override public int getId() { return target.getColorTextureId(); }
  @Override public void load(ResourceManager manager) { sheet = null; }
  @Override public void close() { target.destroyBuffers(); }

  static void release() {
    prepared = false;
    if (front != null) mc().getTextureManager().release(front.name);
    if (back != null) mc().getTextureManager().release(back.name);
    front = back = null;
  }

  static void prepare(boolean held) {
    prepared = false;
    if (!held) return;
    float crease = crease();
    var now = current();
    // On a normal page turn the outgoing side is already printed.
    if (front == null) front = new TicketPrint(A, FIRST);
    if (former != null) {
      if (back == null) back = new TicketPrint(B, SECOND);
      if (front.matches(former) && !front.samePage(now)) {
        var previous = front;
        front = back;
        back = previous;
      }
    }
    if (!front.matches(now)) front.print(now);
    if (former != null && !back.matches(former)) back.print(former);
    PaperMesh.prepare(front, former == null ? null : back, crease);
    prepared = true;
  }

  static TicketPrint currentPrint() { return prepared ? front : null; }
  static TicketPrint previousPrint() { return prepared ? back : null; }

  private boolean samePage(Sheet s) {
    return sheet != null && sheet.page() == s.page() && sheet.order() == s.order()
        && sheet.parent() == s.parent() && sheet.number() == s.number()
        && sheet.offset() == s.offset() && count == pageCount();
  }

  private boolean matches(Sheet s) {
    if (!samePage(s)) return false;
    if (s.page() == null) return true;
    var rows = s.page().rows();
    for (int i = 0; i < SHOWN && i + s.offset() < rows.size(); i++) {
      var line = rows.get(s.offset() + i);
      if (icons[i] != line.options().get(s.variants().getOrDefault(line, 0))
          || ready(line) != ((available & 1 << i) != 0)) return false;
    }
    return true;
  }

  List<Component> hints(int y) {
    return labels.get(y < 21 ? 0 : y < 40 ? 1 : y < 64 ? 2 : y < START ? 3 : 4 + rowAt(y));
  }

  void hover(int x, int y) {
    if (y < 9 || y >= FOOT || (y < 21 && (x < 45 || x > 99))) return;
    var hint = hints(y);
    if (!hint.isEmpty()) tips.addAll(hint);
  }

  boolean gold() { return sheet.order() != null && sheet.order().hearts() == Regulars.FAVORITE; }
  boolean hasRow(int row) {
    if (row < 0 || row >= SHOWN || sheet.page() == null) return false;
    var source = sheet.page().source();
    if (source != null) return row == SHOWN - 1 && source.recipe != null;
    var crop = sheet.page().crop();
    if (crop != null) return row == SHOWN - 1 && crop.recipe != null;
    return row + sheet.offset() < sheet.page().rows().size();
  }

  private void print(Sheet view) {
    geometry.valid = false;
    for (var hint : labels) hint.clear();
    available = 0;
    for (int i = 0; i < SHOWN; i++) {
      icons[i] = null;
      if (view.page() == null || view.offset() + i >= view.page().rows().size()) continue;
      var line = view.page().rows().get(view.offset() + i);
      icons[i] = line.options().get(view.variants().getOrDefault(line, 0));
      if (ready(line)) available |= 1 << i;
    }

    var projection = RenderSystem.getProjectionMatrix();
    var sorting = RenderSystem.getVertexSorting();
    var model = RenderSystem.getModelViewStack();
    var color = RenderSystem.getShaderColor().clone();
    model.pushMatrix();
    try {
      target.clear(Minecraft.ON_OSX);
      target.bindWrite(true);
      RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, WIDTH_PX, H, 0, 1000, 21000),
          VertexSorting.ORTHOGRAPHIC_Z);
      model.translation(0, 0, -11000);
      RenderSystem.applyModelViewMatrix();
      RenderSystem.setShaderColor(1, 1, 1, 1);
      Lighting.setupFor3DItems();
      var g = new GuiGraphics(mc(), mc().renderBuffers().bufferSource());
      g.blit(LEAF, 0, 0, 0f, 0f, W, H, W, H);
      g.fill(2 * W, 0, WIDTH_PX, H, -1);
      g.pose().translate(W, 0, 0);
      paint(new GuiInk(g, this), view, H, -1, -1, List.of());
      g.flush();
      count = pageCount();
      sheet = view;
    } finally {
      mc().getMainRenderTarget().bindWrite(true);
      model.popMatrix();
      RenderSystem.applyModelViewMatrix();
      RenderSystem.setProjectionMatrix(projection, sorting);
      RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
    }
  }
}

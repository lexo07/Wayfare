package iron.wayfare;

import static iron.wayfare.TicketScreen.*;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector4f;

/** Minecraft owns the cursor. The only visible ticket is the one in the player's hand. */
final class TicketFocus extends Screen {
  final InteractionHand hand;
  private final PadProjection plane = new PadProjection();
  private final Matrix4f clip = new Matrix4f();
  private final Vector4f vertex = new Vector4f();
  private final Vector2f a = new Vector2f(), b = new Vector2f(), c = new Vector2f(), d = new Vector2f();
  private boolean projected, drawn, opened;

  TicketFocus(InteractionHand hand) {
    super(Component.translatable("item.wayfare.order_pad"));
    this.hand = hand;
  }

  static boolean canRead(Minecraft mc, InteractionHand hand) {
    var player = mc.player;
    return player != null && player.isAlive() && !player.isSpectator() && !player.isSleeping()
        && mc.getCameraEntity() == player && mc.options.getCameraType().isFirstPerson()
        && !mc.options.hideGui && player.getItemInHand(hand).is(Wayfare.CHIT.get());
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  protected void init() {
    projected = drawn = false;
    tips.clear();
    if (!opened) {
      opened = true;
      PaperSounds.lift();
    }
  }

  @Override
  public void tick() {
    if (!canRead(minecraft, hand)) onClose();
  }

  @Override
  public void removed() {
    tips.clear();
    former = null;
    letter = -1;
    if (!previous.isEmpty()) select(id);
  }

  private boolean corner(Vector2f out, float x, float y) {
    clip.transform(vertex.set(x, y, 0, 1));
    if (!vertex.isFinite() || vertex.w <= .001f) return false;
    out.set((1 + vertex.x / vertex.w) * width * .5f, (1 - vertex.y / vertex.w) * height * .5f);
    return true;
  }

  private Vector2f hit(double x, double y) {
    if (!projected) return null;
    var p = plane.onPage(x, y);
    return p.x >= 0 && p.x < PadModel.W && p.y >= 0 && p.y < PadModel.H ? p : null;
  }

  void draw(PaperMesh paper, Matrix4f pose, float crease) {
    // Capture the hand pass before Minecraft switches to the orthographic GUI projection.
    // This includes view bob, hurt tilt and Punchy's final arm pose.
    clip.set(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).mul(pose);
    projected = corner(a, 0, 0) && corner(b, PadModel.W, 0)
        && corner(c, PadModel.W, PadModel.H) && corner(d, 0, PadModel.H)
        && plane.update(a, b, c, d, PadModel.H);
    drawn = true;
    var window = minecraft.getWindow();
    var mouse = minecraft.mouseHandler;
    var p = hit(mouse.xpos() * width / window.getScreenWidth(),
        mouse.ypos() * height / window.getScreenHeight());
    tips.clear();
    paper.draw(PadModel.H, crease, p == null ? -1 : (int) p.x, p == null ? -1 : (int) p.y);
  }

  @Override
  public void render(GuiGraphics graphics, int mx, int my, float partialTick) {
    if (!drawn) projected = false;
    drawn = false;
    if (projected && !tips.isEmpty())
      tooltip(graphics, this, mx, my, tips, (int) Math.min(a.x, d.x), (int) Math.ceil(Math.max(b.x, c.x)));
  }

  @Override
  public boolean mouseClicked(double x, double y, int button) {
    var p = hit(x, y);
    if (button == 1) {
      if (p == null || !recipeClick(p.y, button)) onClose();
    } else if (button == 0 && projected) {
      if (p == null) onClose();
      else {
        int direction = arrowAt(p.x, p.y);
        if (direction != 0) cycle(direction);
        else recipeClick(p.y, button);
      }
    }
    return true;
  }

  @Override
  public boolean mouseScrolled(double x, double y, double dx, double dy) {
    var p = hit(x, y);
    if (p != null) browseWheel(p.y, dy);
    return true;
  }
}

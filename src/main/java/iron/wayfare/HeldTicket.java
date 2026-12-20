package iron.wayfare;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.joml.Matrix4f;

/** The inventory slip is the station page, gripped at the bottom outside corner. */
@EventBusSubscriber(modid = "wayfare", value = Dist.CLIENT)
public final class HeldTicket {
  private static final Grip LEFT = new Grip(), RIGHT = new Grip();
  static boolean punchy;

  @SubscribeEvent
  public static void prepare(RenderFrameEvent.Pre event) {
    var mc = Minecraft.getInstance();
    var player = mc.player;
    TicketPrint.prepare(player != null && mc.level != null && mc.options.getCameraType().isFirstPerson()
        && (mc.screen == null || mc.screen instanceof TicketFocus)
        && (player.getMainHandItem().is(Wayfare.CHIT.get())
            || player.getOffhandItem().is(Wayfare.CHIT.get())
            || (punchy && (PunchyTicket.holding(true) || PunchyTicket.holding(false)))));
  }

  @SubscribeEvent
  public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
    TicketPrint.release();
  }

  static void focus(InteractionHand hand) {
    var mc = Minecraft.getInstance();
    if (mc.screen == null && TicketFocus.canRead(mc, hand)) mc.setScreen(new TicketFocus(hand));
  }

  @SubscribeEvent
  public static void crosshair(RenderGuiLayerEvent.Pre event) {
    if (event.getName().equals(VanillaGuiLayers.CROSSHAIR)
        && Minecraft.getInstance().screen instanceof TicketFocus) event.setCanceled(true);
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    var mc = Minecraft.getInstance();
    var p = mc.player;
    if (p == null || !p.isAlive() || (mc.screen != null && !(mc.screen instanceof TicketFocus))
        || !mc.options.getCameraType().isFirstPerson()) {
      LEFT.reset();
      RIGHT.reset();
      if (punchy) PunchyTicket.clear();
      return;
    }
    boolean left = p.getMainArm() == HumanoidArm.LEFT;
    // Punchy can still be lowering the old item after the inventory changes.
    if (!p.getMainHandItem().is(Wayfare.CHIT.get()) && !(punchy && PunchyTicket.holding(left)))
      grip(left).reset();
    if (!p.getOffhandItem().is(Wayfare.CHIT.get()) && !(punchy && PunchyTicket.holding(!left)))
      grip(!left).reset();
  }

  static Grip grip(boolean left) {
    return left ? LEFT : RIGHT;
  }

  // This is the pose of the sheet, independent of who supplies the arm.
  static final class Grip {
    final Matrix4f page = new Matrix4f(), palm = new Matrix4f();
    private long last;
    float raised;
    private float velocity, equip;

    void reset() {
      raised = velocity = 0;
      last = 0;
    }

    // Analytic damped spring. A second click changes the target without
    // discarding the speed of the hand, even during a short frame.
    float update(InteractionHand hand, float vanillaEquip) {
      long now = net.minecraft.Util.getMillis();
      float dt = last == 0 ? 0 : Mth.clamp((now - last) * .001f, 0, .5f);
      float target = Minecraft.getInstance().screen instanceof TicketFocus focus
          && focus.hand == hand ? 1 : 0;
      float decay = (float)Math.exp(-12 * dt);
      float c = Mth.cos(12 * dt), s = Mth.sin(12 * dt);
      float error = raised - target;
      raised = target + decay * (error * c + (velocity / 12 + error) * s);
      velocity = decay * (velocity * c - (velocity + 24 * error) * s);
      if (Math.abs(raised - target) < .0005f && Math.abs(velocity) < .01f) {
        raised = target;
        velocity = 0;
      }
      if (last == 0) equip = vanillaEquip;
      else equip += (vanillaEquip - equip) * (1 - (float)Math.exp(-dt * 28));
      last = now;
      return dt;
    }

    void place(int side, float swing, float outward, float rise, float reach,
        float pitch, float yaw, float roll) {
      var win = Minecraft.getInstance().getWindow();
      float width = (float)win.getWidth() / Math.max(1, win.getHeight());
      float x = Mth.clamp(width * .454f - .255f, .205f, .441f);
      float f = raised, sideView = 1 - f;
      float lift = 4 * f * sideView;
      float rad = Mth.DEG_TO_RAD;
      page.translation(side * (x * sideView - .05f * swing + outward),
              .034f + .011f * f + .016f * lift + .028f * swing - equip * 1.12f + rise,
              -.691f + .101f * f - .07f * swing + reach)
          .rotateY(side * (yaw - 4 * sideView) * rad)
          .rotateX((pitch - 2 * sideView) * rad)
          .rotateZ(side * (1.1f * sideView + 1.75f * lift + roll - velocity * .42f) * rad);
      // Page to player arm, before the model's shoulder pivot.
      palm.translation(side * (.239f + .047f * f), -.357f - .025f * f, -.184f)
          .scale(-1, -1, 1).rotateY(-side * (24 + 14 * f) * rad).rotateX(-111 * rad)
          .translate(side * 6f / 16, -11f / 16, 0);
    }
  }

  @SubscribeEvent(priority = EventPriority.LOW)
  public static void render(RenderHandEvent event) {
    var mc = Minecraft.getInstance();
    var p = mc.player;
    if (p == null || !event.getItemStack().is(Wayfare.CHIT.get())) return;
    event.setCanceled(true);
    boolean main = event.getHand() == InteractionHand.MAIN_HAND;
    if (TicketScreen.visible(mc.screen) || (punchy && PunchyTicket.owns(main))) return;
    boolean left = (p.getMainArm() == HumanoidArm.LEFT) == main;
    int side = left ? -1 : 1;
    var pose = event.getPoseStack();
    var buffers = event.getMultiBufferSource();
    int light = event.getPackedLight();
    var grip = grip(left);
    grip.update(event.getHand(), event.getEquipProgress());
    float swing = Mth.sin(Mth.sqrt(event.getSwingProgress()) * Mth.PI) * (1 - grip.raised);
    grip.place(side, swing, 0, 0, 0, 0, 0, 0);
    pose.pushPose();
    try {
      pose.mulPose(grip.page);
      if (!p.isInvisible() && mc.getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer renderer) {
        pose.pushPose();
        try {
          pose.mulPose(grip.palm);
          if (left) renderer.renderLeftHand(pose, buffers, light, p);
          else renderer.renderRightHand(pose, buffers, light, p);
        } finally {
          pose.popPose();
        }
      }
      sheet(pose, buffers, light, event.getHand());
    } finally {
      pose.popPose();
    }
  }

  static void sheet(PoseStack pose, MultiBufferSource buffers, int light, InteractionHand hand) {
    // The hand stays behind the lower corner as the paper comes forward.
    float unit = .668f / PadModel.H;
    pose.scale(unit, -unit, unit);
    pose.translate(-PadModel.W / 2f, -PadModel.H / 2f, 0);
    int lit = LightTexture.pack(Math.max(10, LightTexture.block(light)), Math.max(10, LightTexture.sky(light)));
    var paper = new PaperMesh(pose, buffers, lit, true);
    float crease = TicketPrint.currentPrint() == null ? TicketScreen.crease() : 0;
    if (Minecraft.getInstance().screen instanceof TicketFocus focus && focus.hand == hand)
      focus.draw(paper, pose.last().pose(), crease);
    else paper.draw(PadModel.H, crease, -1, -1);
  }
}

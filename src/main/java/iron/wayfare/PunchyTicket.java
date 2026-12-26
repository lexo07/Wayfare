package iron.wayfare;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import punchy.api.PunchyApi;

/** Punchy draws its own hand, sleeve and equipment. We attach only the paper. */
final class PunchyTicket {
  private static final PunchyTicket LEFT = new PunchyTicket(), RIGHT = new PunchyTicket();
  private final Vector3f wrist = new Vector3f();
  private final Matrix4f pageFromArm = new Matrix4f();
  private final GripInertia travel = new GripInertia();
  private boolean shown, attached;
  private float drive;
  private int pending = -1;

  private static PunchyTicket arm(boolean left) {
    return left ? LEFT : RIGHT;
  }

  static boolean holding(boolean left) {
    return arm(left).attached;
  }

  static void clear() {
    LEFT.shown = RIGHT.shown = LEFT.attached = RIGHT.attached = false;
    LEFT.pending = RIGHT.pending = -1;
  }

  static boolean owns(boolean main) {
    if (!PunchyApi.isActive()) return false;
    String owner = PunchyApi.handOwner(main);
    return "punchy".equals(owner) || "hidden".equals(owner);
  }

  static void register() {
    // The rendered stack changes at the bottom of the equip arc. The inventory
    // can be several ticks ahead, especially when swapping hands.
    PunchyApi.heldItemLook("wayfare", (player, left, stack) -> {
      if (player instanceof LocalPlayer)
        arm(left).shown = stack instanceof ItemStack item && item.is(Wayfare.CHIT.get());
      return null;
    });
    PunchyApi.externalArmPose("wayfare", PunchyTicket::pose);
    PunchyApi.hideLayers("wayfare", (player, left) ->
        arm(left).shown ? PunchyApi.LAYER_ITEM : 0);
    PunchyApi.drawOnArm("wayfare", PunchyTicket::paper);
    HeldTicket.punchy = true;
  }

  private static float pose(Object subject, boolean left, float partial, Matrix4f view) {
    if (!(subject instanceof LocalPlayer player)) return 0;
    return arm(left).move(player, left, view, partial);
  }

  private float move(LocalPlayer player, boolean left, Matrix4f view, float partial) {
    var grip = HeldTicket.grip(left);
    if (!shown || TicketScreen.visible(Minecraft.getInstance().screen)) {
      if (attached) grip.reset();
      attached = false;
      pending = -1;
      return 0;
    }
    boolean main = (player.getMainArm() == HumanoidArm.LEFT) == left;
    String phase = PunchyApi.state().equipPhase(main);
    boolean entering = "in".equals(phase), leaving = "out".equals(phase);
    if (!attached) {
      // Some swaps report the new stack one frame before hand_out starts.
      if (leaving) return 0;
      if (pending < 0) pending = player.tickCount;
      if (!entering && pending == player.tickCount) return 0;
    }
    int side = left ? -1 : 1;
    float dt = grip.update(main ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, 0);

    // Use the current Punchy pose, including equipment, locomotion and resource
    // pack tuning. Sample the centre of the fist ten pixels below the shoulder.
    view.transformPosition(wrist.set(side / 16f, -10f / 16, 0));
    if (!wrist.isFinite()) {
      attached = false;
      return 0;
    }
    float dx = Mth.clamp(side * wrist.x - (main ? .697f : .724f), -.52f, .26f);
    float dy = Mth.clamp(wrist.y + .615f, -1.4f, .18f);
    float dz = Mth.clamp(wrist.z + 1.055f, -.32f, .65f);
    float twist = Mth.clamp(side * view.m01() + .15f, -.55f, .55f);
    // Keep the hand's full scoop, overshoot and rebound. As the ticket comes
    // into focus, steady the page without stopping the equip animation.
    // The phase is discrete. Fade its influence instead of snapping the pose
    // when Punchy finishes settling or begins to stow a focused ticket.
    if (!attached || entering) drive = entering ? 1 : 0;
    else drive += ((leaving ? 1 : 0) - drive) * (1 - (float)Math.exp(-dt * 18));
    float weight = (.20f + .80f * drive) * (1 - Mth.clamp(grip.raised, 0, 1));
    float drop = Mth.clamp(-dy * 2, 0, 1);
    if (leaving) weight = Math.max(weight, drop);
    // Let a loose ticket trail the hand. Keep the page stable for reading.
    travel.sample(player, player.tickCount + (double) partial);
    float follow = (1 - drive) * (1 - Mth.clamp(grip.raised, 0, 1));
    float lean = travel.sideways() * side * follow;
    float dip = travel.dip() * follow;
    grip.place(side, 0, (.41f * dx + .08f * drop) * weight + .025f * lean,
        (.91f * dy - .27f * dz) * weight - .032f * dip,
        (.30f * dz - .08f * drop) * weight + .006f * dip,
        (-23 * drop - 22 * dz) * weight - 2.7f * dip, (12 * drop + 16 * dx) * weight + 2 * lean,
        (22 * twist - 15 * drop - 25 * dz) * weight + 3 * lean);

    // Punchy supplies the arm origin in eye space with X/Y inverted. Store
    // the reverse transform so later arm modifiers move the paper too.
    pageFromArm.set(grip.palm).translate(-side * 5f / 16, 2f / 16, 0);
    view.set(grip.page).mul(pageFromArm).scale(-1, -1, 1);
    pageFromArm.invertAffine();
    attached = true;
    return 1;
  }

  private static void paper(PunchyApi.ArmDraw draw) {
    var arm = arm(draw.leftArm());
    if (!arm.attached || !arm.shown) return;
    var stack = (PoseStack)draw.poseStack();
    stack.pushPose();
    try {
      ((ModelPart)draw.armPart()).translateAndRotate(stack);
      stack.mulPose(arm.pageFromArm);
      boolean main = (Minecraft.getInstance().player.getMainArm() == HumanoidArm.LEFT) == draw.leftArm();
      HeldTicket.sheet(stack, (MultiBufferSource)draw.sink(), draw.light(),
          main ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
    } finally {
      stack.popPose();
    }
  }
}

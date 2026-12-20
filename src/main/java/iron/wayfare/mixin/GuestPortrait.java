package iron.wayfare.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import iron.wayfare.Friendship;
import iron.wayfare.Wayfare;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.pixeldreamstudios.rpgdialogue.client.DialogueScreen;
import net.pixeldreamstudios.rpgdialogue.client.PortraitFit;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DialogueScreen.class, remap = false)
abstract class GuestPortrait {
  @Shadow @Final private ResourceLocation dialogue;
  @Shadow private LivingEntity portrait;
  @Unique private int wayfare$score = -1;

  @Inject(method = "init", at = @At("RETURN"))
  private void wayfare$readScore(CallbackInfo ci) {
    wayfare$score = dialogue.getNamespace().equals(Wayfare.ID) ? Friendship.score(portrait) : -1;
  }

  // RPG Dialogue fits a 72px window and two 8px margins in its 88px minimum.
  @ModifyReturnValue(method = "panelHeightFor", at = @At("RETURN"))
  private int wayfare$roomForCaption(int height) {
    return wayfare$score < 0 ? height : Math.max(height, 88 + Friendship.GAP + Friendship.HEIGHT);
  }

  // Wide quadrupeds have a long snout far ahead of the bounding-box centre.
  // Leave space for the angled pose, and keep RPG Dialogue's smaller fits intact.
  @ModifyReturnValue(method = "framed", at = @At("RETURN"), require = 0)
  private PortraitFit.Framed wayfare$fitLargeAnimal(PortraitFit.Framed fit) {
    if (wayfare$score < 0 || !(portrait instanceof Animal) || portrait.getBbWidth() < .84f)
      return fit;
    float width = portrait.getBbWidth(), height = portrait.getBbHeight();
    float limit = Math.min(58f / height, 37f / width) * portrait.getScale();
    if (fit.scale() <= limit) return fit;
    return new PortraitFit.Framed(
        limit, new Vector3f(0, height * .5f + .0625f * portrait.getScale(), 0));
  }

  @Inject(method = "renderPortrait", at = @At("RETURN"))
  private void wayfare$drawCaption(
      GuiGraphics g, int x, int y, int width, int height, CallbackInfo ci) {
    if (wayfare$score >= 0)
      Friendship.caption(g, x - 1, y + height + 1 + Friendship.GAP, width + 2, wayfare$score);
  }
}

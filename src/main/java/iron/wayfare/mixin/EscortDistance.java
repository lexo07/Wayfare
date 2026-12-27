package iron.wayfare.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import iron.wayfare.GuardTalk;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import tallestegg.guardvillagers.common.entities.Guard;

/** Keep a volunteer within talking distance. Leave ordinary Hero followers alone. */
@Pseudo
@Mixin(targets = "tallestegg.guardvillagers.common.entities.Guard$FollowHeroGoal", remap = false)
abstract class EscortDistance {
  @Shadow @Final private Guard guard;

  @ModifyExpressionValue(method = "canUse", at = @At(value = "FIELD",
      target = "Ltallestegg/guardvillagers/common/entities/Guard$FollowHeroGoal;startDistance:F"))
  private float wayfare$start(float distance) {
    return GuardTalk.escorting(guard) ? Math.min(distance, 4f) : distance;
  }

  @ModifyExpressionValue(method = "canContinueToUse", at = @At(value = "FIELD",
      target = "Ltallestegg/guardvillagers/common/entities/Guard$FollowHeroGoal;stopDistance:F"))
  private float wayfare$stop(float distance) {
    return GuardTalk.escorting(guard) ? Math.min(distance, 2.5f) : distance;
  }
}

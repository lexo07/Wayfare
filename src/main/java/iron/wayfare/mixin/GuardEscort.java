package iron.wayfare.mixin;

import iron.wayfare.GuardTalk;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Let the guard's own follow and defend goals see one explicitly agreed companion. */
@Pseudo
@Mixin(targets = "tallestegg.guardvillagers.common.entities.Guard", remap = false)
abstract class GuardEscort {
  @Inject(method = "getOwner()Lnet/minecraft/world/entity/LivingEntity;", at = @At("RETURN"),
      cancellable = true, remap = false)
  private void wayfare$escort(CallbackInfoReturnable<LivingEntity> result) {
    if (result.getReturnValue() != null) return;
    var owner = GuardTalk.escortOwner((Mob) (Object) this);
    if (owner != null) result.setReturnValue(owner);
  }
}

package iron.wayfare.mixin;

import iron.wayfare.Visits;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Mob.class)
abstract class GuestAI {
  // Restrict the substitution to dedicated visiting entities. No changes to natural spawns or pets.
  @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
  private void wayfare$visit(CallbackInfo ci) {
    Mob self = (Mob) (Object) this;
    if (Visits.guest(self)) {
      Visits.tick(self);
      ci.cancel();
    }
  }

  @Inject(method = "isSunBurnTick", at = @At("HEAD"), cancellable = true)
  private void wayfare$daylight(CallbackInfoReturnable<Boolean> ci) {
    if (Visits.guest((Mob) (Object) this)) ci.setReturnValue(false);
  }
}

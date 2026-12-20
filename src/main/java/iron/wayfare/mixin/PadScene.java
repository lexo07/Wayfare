package iron.wayfare.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.pockyl.diegesis.api.scene.NodeDefinition;
import com.pockyl.diegesis.impl.client.ClientStation;
import iron.wayfare.TicketScreen;
import java.util.ArrayList;
import java.util.List;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Add an independent root to the instantiated kitchen only. Leave the resource pack, the recipe
 * book and its click/drag collider completely alone.
 */
@Pseudo
@Mixin(targets = "com.pockyl.diegesis.impl.client.scene.SceneInstance", remap = false)
abstract class PadScene {
  @ModifyExpressionValue(
      method = "<init>",
      require = 0,
      at =
          @At(
              value = "INVOKE",
              target = "Lcom/pockyl/diegesis/api/scene/SceneDefinition;nodes()Ljava/util/List;"))
  private List<NodeDefinition> wayfare$paper(List<NodeDefinition> roots, ClientStation station) {
    if (!TicketScreen.kitchen(station.type().id()) && !TicketScreen.kitchen(station.type().scene()))
      return roots;
    var copy = new ArrayList<>(roots);
    copy.add(NodeDefinition.builder("wayfare_order_pad").hidden().notPickable().build());
    return copy;
  }
}

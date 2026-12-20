package iron.wayfare;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

@EventBusSubscriber(modid = "wayfare", value = Dist.CLIENT)
public final class PadSetup {
  @SubscribeEvent
  public static void registerTicketBuffers(RegisterRenderBuffersEvent event) {
    // Leave the hand and sleeve in their own batch when Punchy asks us to draw the page.
    event.registerRenderBuffer(TicketPrint.FIRST);
    event.registerRenderBuffer(TicketPrint.SECOND);
  }

  @SubscribeEvent
  public static void setup(FMLClientSetupEvent event) {
    if (ModList.get().isLoaded("punchy")) event.enqueueWork(() -> {
      try {
        PunchyTicket.register();
      } catch (LinkageError missingApi) {
        com.mojang.logging.LogUtils.getLogger().warn(
            "Wayfare could not register the order ticket grip with this version of Punchy.", missingApi);
      }
    });
    if (ModList.get().isLoaded("diegesis")) event.enqueueWork(StationPad::register);
  }
}

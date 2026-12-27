package iron.wayfare;

import static iron.wayfare.TicketScreen.*;

import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGlobalGuiHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;

/** JEI discovers this class only when installed. Hands On uses a non-container screen. */
@JeiPlugin
public final class TicketJeiPlugin implements IModPlugin, IGlobalGuiHandler {
  private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("wayfare", "ticket");
  private List<Rect2i> reserved = List.of();

  @Override
  public ResourceLocation getPluginUid() {
    return ID;
  }

  @Override
  public void registerGuiHandlers(IGuiHandlerRegistration registration) {
    registration.addGlobalGuiHandler(this);
  }

  @Override
  @SuppressWarnings("removal")
  public void onRuntimeAvailable(IJeiRuntime runtime) {
    try {
      itemListVisible = runtime.getGuiRuntime().getIngredientListOverlay()::isListDisplayed;
    } catch (NoSuchMethodError olderJei) {
      itemListVisible = runtime.getIngredientListOverlay()::isListDisplayed;
    }
  }

  @Override
  public void onRuntimeUnavailable() {
    itemListVisible = () -> false;
    reserved = List.of();
  }

  @Override
  public List<Rect2i> getGuiExtraAreas() {
    if (last == null || last != mc().screen || page == null || (pad == null && surface == null)
        || w <= 0 || h <= 0) {
      reserved = List.of();
      return reserved;
    }
    // Use the same projected corners as the ticket's click targets. Allow for
    // hover zoom and sway without moving the ingredient grid every frame.
    int border = surface == null ? 3 : Math.max(5, Math.max(w, h) / 16 + 2);
    if (!reserved.isEmpty()) {
      var area = reserved.getFirst();
      int tolerance = dragging ? 1 : border - 2;
      if (Math.abs(x - area.getX() - border) <= tolerance
          && Math.abs(y - area.getY() - border) <= tolerance
          && Math.abs(x + w + border - (area.getX() + area.getWidth())) <= tolerance
          && Math.abs(y + h + border - (area.getY() + area.getHeight())) <= tolerance)
        return reserved;
    }
    reserved = List.of(new Rect2i(x - border, y - border, w + 2 * border, h + 2 * border));
    return reserved;
  }
}

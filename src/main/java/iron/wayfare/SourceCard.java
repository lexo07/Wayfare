package iron.wayfare;

import static iron.wayfare.TicketScreen.*;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

/** A little field instruction printed in the same space as the recipe rows. */
final class SourceCard {
  private static final ResourceLocation WATER = ResourceLocation.withDefaultNamespace("block/water_still");
  private static final ResourceLocation HIVE =
      ResourceLocation.withDefaultNamespace("textures/block/beehive_front_honey.png");
  static final int LINK = FOOT - ROW;
  final Page recipe;
  private final Gathering source;
  private final ItemStack ham;
  private final ItemStack tool, portrait;
  private final String subject;
  private List<String> text;

  SourceCard(Gathering source, Page recipe) {
    this.source = source;
    // Only offer this shortcut if the server actually supplied a recipe using whole ham.
    ham = recipe == null ? ItemStack.EMPTY : recipe.rows().stream()
        .flatMap(line -> line.options().stream())
        .filter(stack -> Cookbook.key(stack.getItem()).equals("farmersdelight:ham"))
        .findFirst().orElse(ItemStack.EMPTY);
    this.recipe = ham.isEmpty() ? null : recipe;
    portrait = source.portrait().isEmpty() ? ItemStack.EMPTY
        : Cookbook.item(source.portrait()).getDefaultInstance();
    tool = source.tool().isEmpty() ? ItemStack.EMPTY : Cookbook.item(source.tool()).getDefaultInstance();
    subject = switch (source.subject()) {
      case "water" -> "Water";
      case "beehive" -> "Full hive";
      case "koopascritters:giant_african_land_snail" -> "Snail";
      case "smop:salmon" -> "Mangrove Salmon";
      default -> BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse(source.subject()))
          .map(t -> t.getDescription().getString()).orElseGet(() -> source.subject().replace('_', ' '));
    };
  }

  static TextureAtlasSprite waterSprite() {
    return mc().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WATER);
  }

  private static void caption(Ink g, String name, int cx, int room) {
    var font = mc().font;
    if (font.width(name) <= room) {
      g.print(name, cx - font.width(name) / 2, 119, INK);
      return;
    }
    String first = font.plainSubstrByWidth(name, room);
    int cut = first.lastIndexOf(' ');
    if (cut < 1) cut = first.length();
    String a = name.substring(0, cut);
    String b = fit(name.substring(cut).strip(), room);
    g.print(a, cx - font.width(a) / 2, 115, INK);
    g.print(b, cx - font.width(b) / 2, 125, INK);
  }

  private List<String> instructions() {
    if (text != null) return text;
    text = new ArrayList<>();
    String rest = source.hint();
    while (!rest.isEmpty()) {
      String line = mc().font.plainSubstrByWidth(rest, 114);
      int space = line.lastIndexOf(' ');
      if (space > 0 && rest.length() > line.length() && rest.charAt(line.length()) != ' ')
        line = line.substring(0, space);
      if (line.isEmpty()) break;
      text.add(line);
      rest = rest.substring(line.length()).stripLeading();
    }
    return text;
  }

  void paint(Ink g, float stop, int my, List<Component> hover) {
    if (stop < 114) return;
    int cx = tool.isEmpty() ? 72 : 41;
    g.start(98);
    switch (source.subject()) {
      case "water" -> g.water(cx - 12, 86, 24);
      case "beehive" -> g.crop(HIVE, cx - 12, 86, 24, 24, 0, 0, 16, 16, 16, 16);
      default -> {
        if (portrait.isEmpty()) TicketFaces.draw(g, source.subject(), cx, 98);
        else g.icon(portrait, cx - 14, 84, 28);
      }
    }
    if (!tool.isEmpty()) {
      rect(g, 68, 97, 8, 2, BROWN);
      rect(g, 71, 94, 2, 8, BROWN);
      g.icon(tool, 89, 84, 28);
    }
    g.end();
    if (stop < 134) return;
    g.start(122);
    caption(g, subject, cx, tool.isEmpty() ? 114 : 56);
    if (!tool.isEmpty()) caption(g, tool.getHoverName().getString(), 103, 56);
    g.end();
    if (stop < 139) return;
    g.start(137);
    rect(g, 14, 137, 116, 1, 0xffdfcba5);
    g.end();
    var lines = instructions();
    int top = recipe == null ? 141 + Math.max(0, 4 - lines.size()) * 5 : 140;
    for (var line : lines) {
      if (top + 8 >= Math.min(stop, recipe == null ? FOOT : LINK)) break;
      g.start(top + 4);
      centered(g, line, top, BROWN);
      g.end();
      top += 10;
    }
    if (recipe != null && stop >= FOOT) {
      boolean over = my >= LINK && my < FOOT;
      g.start(LINK + 9);
      if (over) rect(g, 13, LINK, 118, ROW, 0xffefdbab);
      g.icon(ham, 14, LINK + 1, 16);
      String link = recipe.station().equals("Cutting Board") ? "Cut ham instead" : "Cook raw ham";
      label(g, link, 33, LINK + 6, 88, BROWN);
      arrow(g, 124, LINK + 6, true, RUST);
      var tips = g.hint(LINK + 6, over, hover);
      if (tips != null) tips.add(Component.literal("Click for " + recipe.station()));
      g.end();
    }
  }
}

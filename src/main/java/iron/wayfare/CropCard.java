package iron.wayfare;

import static iron.wayfare.TicketScreen.*;

import java.util.*;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** One illustration per wild plant. The order arrows still belong to the guest. */
final class CropCard {
  private record Site(WildCrops.Plant plant, List<ResourceLocation> biomes) {}
  private static final Map<Item, List<Site>> sites = new IdentityHashMap<>();
  private static final int DIVIDER = START + 2 * ROW;
  private static final ResourceLocation VINE = ResourceLocation.parse("vinery:block/jungle_grapevine_stage2");

  static void clear() { sites.clear(); }

  static void load(CompoundTag data) {
    clear();
    for (var plant : WildCrops.ALL) {
      if (!data.contains(plant.feature()) ||
          !BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse(plant.block()))) continue;
      var biomes = new ArrayList<ResourceLocation>();
      for (Tag raw : data.getList(plant.feature(), Tag.TAG_STRING)) {
        var biome = ResourceLocation.tryParse(raw.getAsString());
        if (biome != null) biomes.add(biome);
      }
      if (biomes.isEmpty()) continue;
      // Some surface patches share a temperature filter with caves and open ocean.
      // Prefer places where a player can actually find exposed soil.
      if (plant.mod().equals("farmersdelight") && biomes.stream().anyMatch(id -> priority(id) < 3))
        biomes.removeIf(id -> priority(id) == 3);
      biomes.sort(Comparator.comparingInt(CropCard::priority));
      var site = new Site(plant, List.copyOf(biomes));
      for (var key : plant.harvest()) {
        Item item = Cookbook.item(key);
        if (item != Items.AIR) sites.computeIfAbsent(item, k -> new ArrayList<>()).add(site);
      }
    }
  }

  // Put familiar places first, with modded locations ahead of marginal terrain.
  private static int priority(ResourceLocation id) {
    if (!id.getNamespace().equals("minecraft")) return 2;
    return switch (id.getPath()) {
      case "plains", "forest", "swamp", "taiga", "savanna", "jungle", "meadow" -> 0;
      case "deep_dark", "dripstone_caves", "lush_caves" -> 3;
      default -> id.getPath().contains("ocean") ? 3 : 1;
    };
  }

  static CropCard forItem(Item item, Page recipe) {
    var places = sites.get(item);
    return places == null ? null : new CropCard(places, item, recipe);
  }

  private final List<Site> places;
  private final Item ingredient;
  final Page recipe;
  private final List<Panel> panels = new ArrayList<>();
  private final List<Integer> starts = new ArrayList<>();
  private record Panel(int plant, int number, int count, Picture picture, List<String> lines) {}

  private CropCard(List<Site> places, Item ingredient, Page recipe) {
    this.places = places;
    this.ingredient = ingredient;
    this.recipe = recipe;
  }

  private static String name(ResourceLocation id, String kind) {
    String key = id.toLanguageKey(kind);
    if (I18n.exists(key)) return I18n.get(key);
    var words = new StringJoiner(" ");
    for (String word : id.getPath().split("[/_]+"))
      if (!word.isEmpty()) words.add(Character.toUpperCase(word.charAt(0)) + word.substring(1));
    return words.toString();
  }

  private static List<String> wrap(String s, int width) {
    var font = mc().font;
    var lines = new ArrayList<String>();
    while (!s.isEmpty()) {
      String line = font.plainSubstrByWidth(s, width);
      if (line.isEmpty()) break;
      int breakAt = line.lastIndexOf(' ');
      if (line.length() < s.length() && s.charAt(line.length()) != ' ' && breakAt > 0)
        line = line.substring(0, breakAt);
      lines.add(line);
      s = s.substring(line.length()).stripLeading();
    }
    return lines;
  }

  // Break between biome names, so long names can wrap without continuing onto another page.
  private void layout() {
    if (!panels.isEmpty()) return;
    int limit = recipe == null ? 4 : 3;
    for (int i = 0; i < places.size(); i++) {
      Site place = places.get(i);
      starts.add(panels.size());
      var picture = new Picture(place.plant, ingredient);
      var groups = new ArrayList<List<String>>();
      var lines = new ArrayList<String>();
      for (var biome : place.biomes) {
        var parts = wrap(name(biome, "biome"), 108);
        if (!lines.isEmpty() && lines.size() + parts.size() > limit) {
          groups.add(lines);
          lines = new ArrayList<>();
        }
        for (int k = 0; k < parts.size(); k++) {
          if (lines.size() == limit) {
            groups.add(lines);
            lines = new ArrayList<>();
          }
          lines.add(k == 0 ? parts.get(k) : " " + parts.get(k));
        }
      }
      groups.add(lines);
      for (int j = 0; j < groups.size(); j++)
        panels.add(new Panel(i, j, groups.size(), picture, groups.get(j)));
    }
  }

  int move(int offset, float y, int delta, boolean wheel) {
    layout();
    Panel p = panels.get(offset);
    if (y < DIVIDER && starts.size() > 1)
      return starts.get(Math.floorMod(p.plant + delta, starts.size()));
    if (y >= DIVIDER || wheel)
      return starts.get(p.plant) + Math.floorMod(p.number + delta, p.count);
    return offset;
  }

  private static String mod(String id) {
    return switch (id) {
      case "farmersdelight" -> "Farmer's Delight";
      case "farm_and_charm" -> "Farm & Charm";
      case "farmersrespite" -> "Farmer's Respite";
      case "culturaldelights" -> "Cultural Delights";
      case "rusticdelight" -> "Rustic Delight";
      case "beachparty" -> "Beachparty";
      case "herbalbrews" -> "HerbalBrews";
      default -> Character.toUpperCase(id.charAt(0)) + id.substring(1);
    };
  }

  private static String tip(WildCrops.Plant plant, Item ingredient) {
    String item = Cookbook.key(ingredient);
    if (item.equals(plant.block()) && item.contains(":wild_")
        && !item.endsWith("nettle") && !item.endsWith("ribwort")) return "Use shears.";
    return switch (item) {
      case "herbalbrews:tea_blossom" -> plant.block().endsWith("hibiscus") ? "Use shears." : "Rare drop.";
      case "herbalbrews:green_tea_leaf" -> plant.block().endsWith("hibiscus")
          ? "Shear and plant the blossom." : "Grow a rare tea blossom.";
      case "herbalbrews:lavender_blossom" -> "Use shears.";
      case "farmersrespite:tea_seeds" -> "Break by hand.";
      case "culturaldelights:corn_cob" -> "Plant kernels.";
      case "culturaldelights:eggplant", "rusticdelight:bell_pepper_green",
          "rusticdelight:bell_pepper_yellow", "rusticdelight:bell_pepper_blue",
          "rusticdelight:bell_pepper_black", "rusticdelight:bell_pepper_orange",
          "rusticdelight:bell_pepper_white" -> "Plant seeds.";
      default -> plant.tip();
    };
  }

  private static ResourceLocation texture(String mod, String path) {
    var location = ResourceLocation.fromNamespaceAndPath(mod, "textures/block/" + path + ".png");
    return mc().getResourceManager().getResource(location).isPresent() ? location : null;
  }

  private static final class Picture {
    static final int X = 49, WIDTH = 82;
    final String title, clue;
    final List<String> names, hints;
    final ItemStack plant;
    final ResourceLocation top, bottom;
    final boolean vine;

    Picture(WildCrops.Plant source, Item ingredient) {
      var id = ResourceLocation.parse(source.block());
      title = name(id, "block");
      clue = tip(source, ingredient);
      names = wrap(title, WIDTH);
      hints = wrap(clue, WIDTH);
      var item = Cookbook.item(source.block());
      plant = (item == Items.AIR ? ingredient : item).getDefaultInstance();
      boolean tall = source.block().equals("farmersdelight:wild_rice")
          || source.block().equals("farm_and_charm:wild_corn");
      vine = source.texture().startsWith("jungle_grapevine_");
      top = tall ? texture(source.mod(), id.getPath() + "_top") : null;
      bottom = tall ? texture(source.mod(), id.getPath() + "_bottom")
          : source.texture().isEmpty() ? null : texture(source.mod(), source.texture());
    }

    void draw(Ink g) {
      if (top != null && bottom != null) {
        g.crop(top, 22, 77, 17, 17, 0, 0, 16, 16, 16, 16);
        g.crop(bottom, 22, 94, 17, 17, 0, 0, 16, 16, 16, 16);
      } else if (bottom != null) {
        // Vinery stores only the fruit in its ripe texture. The vine has a separate biome tint.
        if (vine) g.sprite(mc().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(VINE), 14, 78, 32, 0xff59c93c);
        g.crop(bottom, 14, 78, 32, 32, 0, 0, 16, 16, 16, 16);
      } else g.icon(plant, 14, 78, 32);
      int n = Math.min(3, names.size());
      int h = Math.min(4 - n, hints.size());
      int spacing = n + h == 4 ? 9 : 10;
      int y = 90 - (n + h - 1) * spacing / 2;
      for (int i = 0; i < n; i++, y += spacing)
        label(g, i == n - 1 && names.size() > n ? String.join(" ", names.subList(i, names.size()))
            : names.get(i), X, y, WIDTH, INK);
      for (int i = 0; i < h; i++, y += spacing)
        label(g, i == h - 1 && hints.size() > h ? String.join(" ", hints.subList(i, hints.size()))
            : hints.get(i), X, y, WIDTH, BROWN);
    }
  }

  private static void count(Ink g, int index, int total, int y) {
    if (total < 2) return;
    String text = (index + 1) + "/" + total;
    g.print(text, 121 - mc().font.width(text), y, BROWN);
    arrow(g, 125, y, true, RUST);
  }

  void paint(Ink g, float stop, int offset, int my, List<Component> hover) {
    layout();
    Panel p = panels.get(offset);
    var place = places.get(p.plant);
    g.start(69);
    label(g, mod(place.plant.mod()), 14, 67, places.size() > 1 ? 88 : 116, RUST);
    count(g, p.plant, places.size(), 67);
    g.end();
    if (stop < DIVIDER) return;
    g.start(94);
    p.picture.draw(g);
    g.end();
    g.start(121);
    rect(g, 14, DIVIDER + 1, 116, 1, 0xffdfcba5);
    g.print("Biomes", 14, 118, GREEN);
    count(g, p.number, p.count, 118);
    g.end();
    int y = 131;
    for (String line : p.lines) {
      if (y + 8 > stop) break;
      g.start(y + 4);
      if (!line.startsWith(" ")) rect(g, 15, y + 3, 3, 1, BROWN);
      label(g, line.stripLeading(), 21, y, 109, INK);
      g.end();
      y += 11;
    }
    if (recipe != null && stop >= FOOT) {
      g.start(SourceCard.LINK + 9);
      var first = recipe.rows().getFirst().options().getFirst();
      if (my >= SourceCard.LINK && my < FOOT) rect(g, 13, SourceCard.LINK, 118, ROW, 0xffefdbab);
      g.icon(first, 14, SourceCard.LINK + 1, 16);
      label(g, recipe.station(), 33, SourceCard.LINK + 6, 89, BROWN);
      arrow(g, 124, SourceCard.LINK + 6, true, RUST);
      g.end();
    }
    for (int row = -1; row < SHOWN; row++) {
      int at = row < 0 ? 69 : START + row * ROW + 9;
      var lines = g.hint(at, rowAt(my) == row && my >= 64 && my < FOOT, hover);
      if (lines == null) continue;
      if (at < DIVIDER) {
        lines.add(Component.literal(p.picture.title + " · " + p.picture.clue));
        if (places.size() > 1) lines.add(Component.literal("Click to switch plants"));
      } else if (recipe != null && at >= SourceCard.LINK) {
        lines.add(Component.literal("Click for " + recipe.station()));
      } else if (p.count > 1) lines.add(Component.literal("Click or scroll for more biomes"));
    }
  }
}

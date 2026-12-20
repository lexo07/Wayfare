package iron.wayfare;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.fml.ModList;

/** Calculate local conditions once per order. Never poll biomes or the calendar on a tick. */
record Specials(String season, String sky) {
  static final Specials PLAIN = new Specials("", "");
  private static final Map<Item, Set<String>> matches = new IdentityHashMap<>();

  static void index(List<Item> menu) {
    matches.clear();
    for (Item item : menu) {
      var dish = Cookbook.key(item).split(":", 2)[1];
      var styles = new HashSet<String>();
      if (has(
          dish, "salad", "egg", "spring_roll", "herb", "vegetable", "honey", "strawberr", "lemon"))
        styles.add("spring");
      if (has(
          dish,
          "salad",
          "ice_cream",
          "berry",
          "berries",
          "melon",
          "tropical",
          "sandwich",
          "roll",
          "taco",
          "barbecue",
          "wrap",
          "poke_bowl")) styles.add("summer");
      if (has(
          dish,
          "apple",
          "pumpkin",
          "mushroom",
          "corn",
          "squash",
          "caramel",
          "potato",
          "cinnamon",
          "pie",
          "barley")) styles.add("autumn");
      if (has(
          dish,
          "soup",
          "stew",
          "hotpot",
          "curry",
          "chili",
          "roast",
          "dumpling",
          "goulash",
          "grits",
          "lasagne",
          "pie")) {
        styles.add("winter");
        styles.add("rain");
      }
      if (has(dish, "noodle", "pasta", "baked", "pancake", "waffle")) styles.add("rain");
      matches.put(item, styles);
    }
  }

  private static boolean has(String dish, String... tokens) {
    for (String token : tokens) if (dish.contains(token)) return true;
    return false;
  }

  private static final class Serene {
    static String season(ServerLevel level, BlockPos pos) {
      var state = sereneseasons.api.season.SeasonHelper.getSeasonState(level);
      if (state == null) return "";
      if (sereneseasons.api.season.SeasonHelper.usesTropicalSeasons(level.getBiome(pos)))
        return state.getTropicalSeason().name().endsWith("_WET") ? "wet" : "dry";
      return state.getSeason().name().toLowerCase(Locale.ROOT);
    }
  }

  static Specials at(ServerPlayer p) {
    var l = p.serverLevel();
    if (!Wayfare.SEASONAL.get() || l.dimension() != Level.OVERWORLD) return PLAIN;
    var pos = Stand.nearby(p);
    if (pos == null) pos = p.blockPosition();
    String season = ModList.get().isLoaded("sereneseasons") ? Serene.season(l, pos) : "";
    String weather = "";
    // A roof above the cook should not make the road outside dry.
    if (l.isRaining()) {
      var precip = l.getBiome(pos).value().getPrecipitationAt(pos);
      if (precip == Biome.Precipitation.SNOW) weather = "snow";
      else if (precip == Biome.Precipitation.RAIN) weather = l.isThundering() ? "storm" : "rain";
    }
    return new Specials(season, weather);
  }

  private static String style(String key) {
    return switch (key) {
      case "snow" -> "winter";
      case "storm", "wet" -> "rain";
      case "dry" -> "summer";
      default -> key;
    };
  }

  int weight(Item item) {
    var liked = matches.get(item);
    if (liked == null) return 1;
    return 1 + (liked.contains(style(season)) ? 3 : 0) + (liked.contains(style(sky)) ? 5 : 0);
  }

  String remark(Item item) {
    var liked = matches.get(item);
    if (liked == null) return "";
    if (liked.contains(style(sky))) return sky;
    return liked.contains(style(season)) ? season : "";
  }

  Item pick(ServerPlayer p, String kind, List<Item> pool, Item except) {
    return pick(p, kind, pool, except, java.util.Set.of());
  }

  Item pick(ServerPlayer p, String kind, List<Item> pool, Item except, java.util.Set<Item> skip) {
    int total = 0;
    Item choice = null;
    for (Item item : pool) {
      if (item == except || skip.contains(item) || !item.isEnabled(p.level().enabledFeatures()) || !Menu.fits(kind, item))
        continue;
      int weight = weight(item);
      total += weight;
      if (p.getRandom().nextInt(total) < weight) choice = item;
    }
    return choice;
  }
}

package iron.wayfare;

import java.util.ArrayList;
import java.util.List;

/** Placed feature, plant to look for, and the ingredients it can supply. Biomes come from the world. */
final class WildCrops {
  record Plant(String feature, String block, String texture, String tip, List<String> harvest) {
    String mod() { return feature.substring(0, feature.indexOf(':')); }
  }

  static final List<Plant> ALL = plants();

  private static final class Catalog {
    final List<Plant> plants = new ArrayList<>();

    void add(String feature, String block, String texture, String tip, String... items) {
      String prefix = feature.substring(0, feature.indexOf(':') + 1);
      var harvest = new ArrayList<String>();
      for (var item : items) harvest.add(item.contains(":") ? item : prefix + item);
      String id = prefix + block;
      if (block.startsWith("wild_") && !harvest.contains(id)) harvest.add(id);
      plants.add(new Plant(feature, id, texture, tip, List.copyOf(harvest)));
    }

    void delight(String name, String tip, String... items) {
      add("farmersdelight:patch_wild_" + name, "wild_" + name, "", tip, items);
    }

    void farm(String name, String tip, String... items) {
      String block = name.equals("strawberry") ? "strawberries" : name;
      add("farm_and_charm:wild_" + name + "_chance", "wild_" + block, "", tip, items);
    }

    void grapes(String color, String region) {
      boolean plain = region.isEmpty();
      String key = plain ? "" : region + "_";
      String block = plain ? color + "_grape_bush" : key + "grape_bush_" + color;
      String texture = switch (region) {
        case "" -> "plains_grape_bush";
        case "jungle" -> "jungle_grapevine";
        default -> region + "_grape_bush";
      };
      add("vinery:" + key + color + "_grape_bush_chance", block, texture + "_stage3_" + color,
          region.equals("jungle") ? "On vines." : "Pick when ripe.",
          plain ? color + "_grape" : key + "grapes_" + color);
    }
  }

  private static List<Plant> plants() {
    Catalog c = new Catalog();
    c.delight("beetroots", "On sand.", "minecraft:beetroot", "minecraft:beetroot_seeds");
    c.delight("cabbages", "On sand.", "cabbage", "cabbage_seeds");
    c.delight("carrots", "By coarse dirt.", "minecraft:carrot");
    c.delight("onions", "Near alliums.", "onion");
    c.delight("potatoes", "Near ferns.", "minecraft:potato");
    c.delight("rice", "In shallow water.", "rice");
    c.delight("tomatoes", "By dead bushes.", "tomato", "tomato_seeds");
    for (String color : List.of("red", "brown")) {
      String colony = color + "_mushroom_colony";
      c.add("farmersdelight:patch_" + colony, colony, "", "Break by hand.", "minecraft:" + color + "_mushroom");
    }

    c.add("culturaldelights:wild_beans_placed", "wild_beans", "", "Break by hand.", "beans");
    c.add("culturaldelights:wild_corn_placed", "wild_corn", "", "Break by hand.", "corn_kernels", "corn_cob");
    c.add("culturaldelights:wild_cucumbers_placed", "wild_cucumbers", "", "Break by hand.",
        "cucumber", "cucumber_seeds");
    c.add("culturaldelights:wild_eggplants_placed", "wild_eggplants", "", "Break by hand.",
        "white_eggplant", "eggplant_seeds", "eggplant");
    c.add("culturaldelights:agave_placed", "agave", "", "Break by hand.", "agave");
    c.add("culturaldelights:mint_placed", "mint", "", "Break by hand.", "mint");
    c.add("culturaldelights:avocado_placed", "fruiting_avocado_leaves", "fruiting_avocado_leaves_4",
        "Pick when ripe.", "avocado");
    c.add("culturaldelights:lemon_placed", "fruiting_lemon_leaves", "fruiting_lemon_leaves_4",
        "Pick when ripe.", "lemon");

    String peppers = "rusticdelight:wild_bell_peppers_placed";
    c.add(peppers, "wild_bell_peppers", "", "By coarse dirt.",
        "bell_pepper_seeds", "bell_pepper_red", "bell_pepper_yellow", "bell_pepper_green");
    c.add(peppers, "wild_dark_bell_peppers", "", "By coarse dirt.",
        "dark_bell_pepper_seeds", "bell_pepper_purple", "bell_pepper_blue", "bell_pepper_black");
    c.add(peppers, "wild_pale_bell_peppers", "", "By coarse dirt.",
        "pale_bell_pepper_seeds", "bell_pepper_pink", "bell_pepper_orange", "bell_pepper_white");
    c.add("rusticdelight:wild_coffee_placed", "wild_coffee", "", "Break by hand.", "coffee_beans");
    c.add("rusticdelight:wild_cotton_placed", "wild_cotton", "", "Break by hand.", "cotton_boll", "cotton_seeds");

    c.farm("barley", "On grass.", "barley", "barley_seeds");
    c.farm("beetroots", "Break by hand.", "minecraft:beetroot", "minecraft:beetroot_seeds");
    c.farm("carrots", "Break by hand.", "minecraft:carrot");
    c.farm("corn", "Break by hand.", "corn", "kernels");
    c.farm("emmer", "On grass.", "minecraft:wheat", "minecraft:wheat_seeds");
    c.farm("lettuce", "Break by hand.", "lettuce", "lettuce_seeds");
    c.farm("nettle", "On grass.");
    c.farm("oat", "On grass.", "oat", "oat_seeds");
    c.farm("onions", "Break by hand.", "onion");
    c.farm("potatoes", "Break by hand.", "minecraft:potato");
    c.farm("ribwort", "On grass.");
    c.farm("strawberry", "Break by hand.", "strawberry", "strawberry_seeds");
    c.farm("tomatoes", "Break by hand.", "tomato", "tomato_seeds");
    c.add("brewery:wild_hops", "wild_hops", "", "On grass.", "hops");
    c.add("candlelight:rose_patch_chance", "rose", "", "On grass.", "rose");

    c.add("herbalbrews:coffee_patch_chance", "wild_coffee_plant", "", "Break by hand.", "coffee_beans");
    c.add("herbalbrews:rooibos_patch_chance", "wild_rooibos_plant", "", "Break by hand.", "rooibos_leaf");
    c.add("herbalbrews:yerba_mate_patch_chance", "wild_yerba_mate_plant", "", "Break by hand.", "yerba_mate_leaf");
    c.add("herbalbrews:hibiscus_flower_patch_chance", "hibiscus", "", "Pick by hand.",
        "hibiscus", "tea_blossom", "green_tea_leaf");
    c.add("herbalbrews:lavender_flower_patch_chance", "lavender", "", "Pick by hand.",
        "lavender", "lavender_blossom", "tea_blossom", "green_tea_leaf");
    c.add("farmersrespite:patch_wild_tea", "wild_tea_bush", "", "Plant the seeds.",
        "tea_seeds", "green_tea_leaves", "yellow_tea_leaves", "black_tea_leaves");
    c.add("farmersrespite:patch_wild_coffee", "wild_coffee_bush", "", "Break by hand.", "coffee_beans");

    for (String region : List.of("", "jungle", "savanna", "taiga"))
      for (String color : List.of("red", "white")) c.grapes(color, region);
    c.add("vinery:tree_apple", "apple_leaves", "apple_leaves_3", "Pick when ripe.", "minecraft:apple");
    c.add("vinery:tree_cherry", "dark_cherry_leaves", "dark_cherry_leaves_3", "Pick when ripe.", "cherry");
    c.add("beachparty:palm_tree", "palm_leaves", "palm_leaves", "Under palms.", "coconut");
    return List.copyOf(c.plants);
  }
}

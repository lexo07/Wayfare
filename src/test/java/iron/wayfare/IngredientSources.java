package iron.wayfare;

import java.util.HashSet;
import java.util.List;

/** The ticket should distinguish gathering, ordinary drops and knife-only drops. */
public final class IngredientSources {
  private static void check(boolean ok, String reason) {
    if (!ok) throw new AssertionError(reason);
  }

  private static void source(String item, String subject, String tool) {
    var guide = Gathering.forItem(item);
    check(guide != null && guide.subject().equals(subject) && guide.tool().equals(tool), item);
  }

  private static void plants(String ingredient, String... expected) {
    var matches = WildCrops.ALL.stream().filter(p -> p.harvest().contains(ingredient))
        .map(WildCrops.Plant::block).toList();
    check(matches.equals(List.of(expected)), ingredient + " has wild sources " + matches);
  }

  private static void wildCrops() {
    var blocks = new HashSet<String>();
    for (var plant : WildCrops.ALL) {
      check(blocks.add(plant.block()), "Duplicate wild plant " + plant.block());
      check(plant.block().startsWith(plant.mod() + ":"), "Wrong mod for " + plant.block());
      check(!plant.harvest().isEmpty() && new HashSet<>(plant.harvest()).size() == plant.harvest().size(),
          "Missing or repeated harvest for " + plant.block());
    }
    plants("minecraft:carrot", "farmersdelight:wild_carrots", "farm_and_charm:wild_carrots");
    plants("minecraft:wheat", "farm_and_charm:wild_emmer");
    plants("farmersdelight:cabbage_seeds", "farmersdelight:wild_cabbages");
    plants("farmersdelight:rice", "farmersdelight:wild_rice");
    plants("farm_and_charm:strawberry", "farm_and_charm:wild_strawberries");
    plants("farm_and_charm:kernels", "farm_and_charm:wild_corn");
    plants("culturaldelights:corn_cob", "culturaldelights:wild_corn");
    plants("rusticdelight:bell_pepper_blue", "rusticdelight:wild_dark_bell_peppers");
    plants("vinery:jungle_grapes_red", "vinery:jungle_grape_bush_red");
    plants("herbalbrews:green_tea_leaf", "herbalbrews:hibiscus", "herbalbrews:lavender");
    plants("othermod:tomato");
    plants("farmersdelight:tomato_sauce");
    plants("minecraft:cooked_beef");
  }

  public static void main(String[] args) {
    wildCrops();
    source("minecraft:milk_bucket", "cow", "minecraft:bucket");
    source("minecraft:water_bucket", "water", "minecraft:bucket");
    source("minecraft:honey_bottle", "beehive", "minecraft:glass_bottle");
    source("minecraft:honeycomb", "beehive", "minecraft:shears");
    source("minecraft:egg", "chicken", "");
    source("minecraft:beef", "cow", "minecraft:iron_sword");
    source("minecraft:porkchop", "pig", "minecraft:iron_sword");
    source("minecraft:salmon", "salmon", "minecraft:iron_sword");
    source("minecraft:salmon_bucket", "salmon", "minecraft:water_bucket");
    source("farmersdelight:ham", "pig", "farmersdelight:iron_knife");
    source("farmersdelight:smoked_ham", "pig", "farmersdelight:iron_knife");
    check(Gathering.forItem("farmersdelight:minced_beef") == null, "Keep the cutting board");
    check(Gathering.forItem("minecraft:cooked_beef") == null, "Keep the cooking step");
    check(Gathering.forItem("othermod:ham") == null, "Unknown mod items retain their own recipes");
    check(Gathering.forItem("minecraft:salmon_bucket").portrait().equals("minecraft:salmon"),
        "Show the salmon beside the bucket");
    check(Gathering.forItem("minecraft:milk_bucket").portrait().isEmpty(), "Show the cow's face");
    check(Gathering.forItem("minecraft:beef").portrait().isEmpty(), "A cut of beef is not a cow");
    for (String id : new String[] {"minecraft:salmon", "minecraft:tropical_fish", "minecraft:cod",
        "minecraft:pufferfish", "culturaldelights:squid", "culturaldelights:glow_squid",
        "betterend:end_fish_raw", "nomansland:billhook_bass", "smop:raw_salmon",
        "koopascritters:raw_snail_kc"}) {
      check(Gathering.forItem(id).portrait().equals(id), id);
    }
    check(Gathering.fish("tide:guppy").portrait().equals("tide:guppy"), "A whole modded fish");
  }
}

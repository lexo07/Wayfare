package iron.wayfare;

import java.util.HashMap;
import java.util.Map;

/** Ways to obtain an ingredient in the world. These are never recipes or visitor orders. */
record Gathering(String station, String subject, String tool, String hint, String portrait) {
  static final String KNIFE = "farmersdelight:iron_knife";
  private static final Map<String, Gathering> SOURCES = new HashMap<>();

  private static void add(String item, String station, String subject, String tool, String hint) {
    SOURCES.put(item, new Gathering(station, subject, tool, hint, ""));
  }

  // A fish or a whole animal already has a faithful, readable icon in the player's pack.
  private static void whole(String item, String mob, String hint) {
    SOURCES.put(item, new Gathering("Mob drop", mob, "minecraft:iron_sword", hint, item));
  }

  static Gathering fish(String id) {
    return new Gathering("Mob drop", id, "minecraft:iron_sword",
        "Hunt this fish or catch it with a fishing rod.", id);
  }

  private static void catchFish(String fish, String hint) {
    SOURCES.put("minecraft:" + fish + "_bucket", new Gathering(
        "Catch a fish", fish, "minecraft:water_bucket", hint, "minecraft:" + fish));
  }

  private static void drop(String item, String mob, String hint) {
    add(item, "Mob drop", mob, "minecraft:iron_sword", hint);
  }

  static {
    add("minecraft:milk_bucket", "Milking", "cow", "minecraft:bucket",
        "Use an empty bucket on an adult cow.");
    add("minecraft:water_bucket", "Collect water", "water", "minecraft:bucket",
        "Use the bucket on a water source block.");
    add("legendarysurvivaloverhaul:fresh_water_bucket", "Collect water", "water", "minecraft:bucket",
        "Use the bucket on a fresh water source.");
    add("koopascritters:buff_milk", "Milking", "koopascritters:cape_buffalo", "minecraft:bucket",
        "Use an empty bucket on a Cape buffalo.");
    add("minecraft:honey_bottle", "Collect honey", "beehive", "minecraft:glass_bottle",
        "Bottle honey from a full hive or nest. Smoke calms the bees.");
    add("minecraft:honeycomb", "Collect honeycomb", "beehive", "minecraft:shears",
        "Shear a full hive or bee nest. Smoke calms the bees.");
    add("minecraft:egg", "Collect eggs", "chicken", "",
        "Adult chickens lay eggs. Pick them up off the ground.");
    catchFish("cod", "Use a water bucket on a live cod.");
    catchFish("salmon", "Use a water bucket on a live salmon.");
    catchFish("pufferfish", "Use a water bucket on a live pufferfish.");
    catchFish("tropical_fish", "Use a water bucket on a live tropical fish.");

    drop("minecraft:beef", "cow", "Kill an adult cow. Fire cooks the beef.");
    drop("minecraft:porkchop", "pig", "Kill an adult pig for raw pork.");
    drop("minecraft:mutton", "sheep", "Kill an adult sheep. Fire cooks the meat.");
    drop("minecraft:chicken", "chicken", "Kill an adult chicken. Fire cooks the meat.");
    drop("minecraft:rabbit", "rabbit", "Kill an adult rabbit. Fire cooks the meat.");
    drop("minecraft:rabbit_foot", "rabbit", "A rare drop from adult rabbits.");
    drop("minecraft:rabbit_hide", "rabbit", "Adult rabbits can drop hide.");
    drop("minecraft:leather", "cow", "Adult cows can drop leather.");
    drop("minecraft:feather", "chicken", "Adult chickens can drop feathers.");
    drop("minecraft:bone", "skeleton", "Skeletons can drop bones.");
    drop("minecraft:rotten_flesh", "zombie", "Zombies can drop rotten flesh.");
    drop("minecraft:string", "spider", "Spiders and cave spiders can drop string.");
    drop("minecraft:spider_eye", "spider", "Kill a spider or cave spider for a chance at an eye.");
    drop("minecraft:gunpowder", "creeper", "Kill a creeper before it explodes.");
    drop("minecraft:blaze_rod", "blaze", "Kill a blaze in a Nether fortress.");
    drop("minecraft:slime_ball", "slime", "Only the smallest slimes drop slimeballs.");
    drop("minecraft:ink_sac", "squid", "Kill a squid in a river or ocean.");
    drop("minecraft:glow_ink_sac", "glow_squid", "Look for glow squid in dark water underground.");
    whole("minecraft:cod", "cod", "Kill a cod or catch one with a fishing rod.");
    whole("minecraft:salmon", "salmon", "Kill a salmon or catch one with a fishing rod.");
    whole("minecraft:tropical_fish", "tropical_fish", "Kill a tropical fish or use a fishing rod.");
    whole("minecraft:pufferfish", "pufferfish", "Kill a pufferfish or catch one with a fishing rod.");

    // Scavenging adds these cuts. Other cuts such as minced beef still need a cutting board.
    add("farmersdelight:ham", "Knife drop", "pig", KNIFE,
        "Use a knife on a pig or hoglin for a chance at ham.");
    add("farmersdelight:smoked_ham", "Knife drop", "pig", KNIFE,
        "Kill a burning pig with a knife.");
    whole("culturaldelights:squid", "squid", "Kill a squid in a river or ocean.");
    whole("culturaldelights:glow_squid", "glow_squid", "Look for glow squid in dark water underground.");
    drop("rusticdelight:calamari", "squid", "Squid and glow squid can drop calamari.");
    drop("alpinewhispers:reindeer", "alpinewhispers:reindeer", "Hunt an adult reindeer. Fire cooks the meat.");
    drop("nomansland:raw_venison", "nomansland:deer", "Hunt a deer or moose. Fire cooks the meat.");
    drop("nomansland:raw_horse", "horse", "Horses can drop raw meat.");
    drop("nomansland:frog_leg", "frog", "Frogs can drop frog legs.");
    whole("nomansland:billhook_bass", "nomansland:billhook_bass", "Hunt a billhook bass.");
    whole("betterend:end_fish_raw", "betterend:end_fish", "Hunt an End fish.");
    whole("smop:raw_salmon", "smop:salmon", "Hunt a salmon for its meat.");
    drop("smop:krifto_meat", "smop:kriftognathus", "Hunt a Kriftognathus for its meat.");
    drop("smop:krifto_wing", "smop:kriftognathus", "A Kriftognathus can drop wings.");
    whole("koopascritters:raw_snail_kc", "koopascritters:giant_african_land_snail",
        "Hunt a giant African land snail.");
    drop("iceandfire:pixie_dust", "iceandfire:pixie", "Pixies can drop dust. You can also keep one in a jar.");
    for (String element : new String[] {"fire", "ice", "lightning"}) {
      String dragon = "iceandfire:" + element + "_dragon";
      drop(dragon + "_flesh", dragon, "After the kill, right-click the body with an empty hand.");
    }
  }

  static Gathering forItem(String key) {
    return SOURCES.get(key);
  }

  static final Gathering WATER_BOTTLE =
      new Gathering("Collect water", "water", "minecraft:glass_bottle",
          "Use an empty glass bottle on water.", "");
}

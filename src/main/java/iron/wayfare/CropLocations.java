package iron.wayfare;

import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/** Clients don't get biome generation settings. Read the final placements on the server. */
final class CropLocations {
  static final String KEY = "wayfare:wild_crops";
  private static CompoundTag locations = new CompoundTag();

  static void clear() {
    locations = new CompoundTag();
  }

  static void index(MinecraftServer server) {
    var known = new HashSet<ResourceLocation>();
    for (var plant : WildCrops.ALL) {
      if (BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse(plant.block())))
        known.add(ResourceLocation.parse(plant.feature()));
    }
    if (known.isEmpty()) {
      clear();
      return;
    }
    var found = new TreeMap<String, Set<String>>();
    var biomes = server.registryAccess().registryOrThrow(Registries.BIOME);
    biomes.holders().forEach(biome -> {
      for (var step : biome.value().getGenerationSettings().features()) {
        for (var holder : step) {
          var key = holder.unwrapKey();
          var id = key.isPresent() ? key.get().location() : replacement(holder);
          if (id == null || !known.contains(id)) continue;
          // Farmer's Delight also applies a placement filter after the biome modifier.
          if (id.getNamespace().equals("farmersdelight") && !biome.is(BiomeTags.IS_OVERWORLD)) continue;
          found.computeIfAbsent(id.toString(), k -> new TreeSet<>())
              .add(biome.key().location().toString());
        }
      }
    });
    var result = new CompoundTag();
    found.forEach((feature, ids) -> {
      var names = new ListTag();
      for (String id : ids) names.add(StringTag.valueOf(id));
      result.put(feature, names);
    });
    locations = result;
  }

  // Let's Do Dynamic Trees replaces a few placed trees with unregistered holders.
  private static ResourceLocation replacement(Holder<PlacedFeature> holder) {
    var config = holder.value().feature().value().config();
    if (!config.getClass().getName().equals("com.letsdo.dynamictrees.worldgen.ExistingTreeFeature$Config"))
      return null;
    return switch (String.valueOf(Cookbook.call(config, "species"))) {
      case "letsdodynamictrees:vinery_apple" -> ResourceLocation.parse("vinery:tree_apple");
      case "letsdodynamictrees:vinery_dark_cherry" -> ResourceLocation.parse("vinery:tree_cherry");
      case "letsdodynamictrees:beachparty_palm" -> ResourceLocation.parse("beachparty:palm_tree");
      default -> null;
    };
  }

  static Chits.Update update() {
    var tag = new CompoundTag();
    tag.put(KEY, locations);
    return new Chits.Update(tag);
  }
}

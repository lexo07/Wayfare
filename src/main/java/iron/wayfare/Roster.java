package iron.wayfare;

import com.mojang.logging.LogUtils;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;

/** The saved entity id is independent of the voice, diet and payment profile. */
final class Roster {
  private Roster() {}

  record Entry(String id, String profile, EntityType<?> type, boolean hostile, boolean nightOnly) {
    boolean eligible(ServerLevel level) {
      return type.isEnabled(level.enabledFeatures())
          && (!hostile || level.getDifficulty() != Difficulty.PEACEFUL)
          && (!nightOnly || Visits.night(level));
    }

    Mob create(ServerLevel level) {
      try {
        if (type.create(level) instanceof Mob mob) return mob;
        reject(id, "entity is not a mob");
      } catch (RuntimeException e) {
        reject(id, e.toString());
      }
      return null;
    }
  }

  static String key(ResourceLocation id) {
    return id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
  }

  private static final Set<String> rejected = new HashSet<>();
  private static List<String> last;
  private static Map<String, Entry> entries = Map.of();

  static void reset() {
    last = null;
    rejected.clear();
  }

  private static void reject(String id, String why) {
    if (rejected.add(id)) LogUtils.getLogger().warn("Wayfare skipped visitor {} ({})", id, why);
  }

  static Map<String, Entry> configured() {
    var config = Wayfare.ROSTER.get();
    if (config.equals(last)) return entries;
    var result = new LinkedHashMap<String, Entry>();
    rejected.clear();
    for (String line : config) {
      String[] pair = line.split("=", 2);
      var id = ResourceLocation.tryParse(pair[0].trim());
      var type = id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
      if (type == null
          || !type.canSummon()
          || !net.minecraft.world.entity.ai.attributes.DefaultAttributes.hasSupplier(type)
          || type == EntityType.ENDER_DRAGON
          || type == EntityType.WITHER) {
        reject(line, "missing or unsupported entity");
        continue;
      }
      String name = key(id);
      boolean monster = type.getCategory() == MobCategory.MONSTER;
      String profile =
          pair.length == 2
              ? pair[1].trim()
              : Visits.KINDS.contains(name) ? name : monster ? "traveler" : "pet";
      if (!Visits.KINDS.contains(profile)
          && !profile.equals("pet")
          && !profile.equals("traveler")) {
        reject(line, "unknown profile");
        continue;
      }
      boolean night =
          Visits.nocturnal(name)
              || Visits.nocturnal(profile)
              || (monster && !Visits.KINDS.contains(name));
      result.putIfAbsent(name, new Entry(name, profile, type, monster, night));
    }
    last = List.copyOf(config);
    entries = Collections.unmodifiableMap(result);
    return entries;
  }

  static Map<String, Entry> available(ServerLevel level) {
    var allowed = new LinkedHashMap<String, Entry>();
    configured()
        .forEach(
            (id, entry) -> {
              if (!rejected.contains(id) && entry.eligible(level)) allowed.put(id, entry);
            });
    return allowed;
  }
}

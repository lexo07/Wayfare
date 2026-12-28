package iron.wayfare;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.*;

/** Small immutable definition table shared by dialogue, loose notes and quest checks. */
final class FavorBook {
  private FavorBook() {}

  static final int LIMIT = 3;
  static final String KEY = "wayfare:errands";
  static final Map<String, Task> ALL = load();

  private static Map<String, Task> load() {
    var tasks = new LinkedHashMap<String, Task>();
    try (var stream = FavorBook.class.getResourceAsStream("/wayfare-favors.txt")) {
      var in = new BufferedReader(new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8));
      for (String line : in.lines().toList()) {
        String[] f = line.split("\\|");
        var task = new Task(f[0], f[1], f[2], f[3], Integer.parseInt(f[4]), Integer.parseInt(f[5]));
        if (tasks.put(task.id, task) != null) throw new IOException(task.id);
      }
      // Old notes use the original ID and payment. Extra requests have a permanent
      // ID of their own, so they also work in follow-ups and on crossed-out notes.
      for (var r : ErrandDeck.REQUESTS.values()) {
        if (r.key().equals(r.base())) continue;
        var task = new Task(r.key(), r.owner(), r.kind(), r.target(), r.min(), r.price(r.min()));
        if (tasks.put(task.id, task) != null) throw new IOException(task.id);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return Collections.unmodifiableMap(tasks);
  }

  static Component text(String suffix, Object... args) {
    return Component.translatable("wayfare.errands." + suffix, args);
  }

  static Task task(CompoundTag job) {
    return ALL.get(job.getString("task"));
  }

  static int day(long time) {
    return (int)Math.floorDiv(time, 24000L);
  }

  static boolean offers(UUID id, int day) {
    return Math.floorMod(id.hashCode() + day, 3) == 0;
  }

  static BlockPos start(CompoundTag job) {
    return BlockPos.of(job.getLong("start"));
  }

  static boolean recipient(CompoundTag job, String id, String profession, String dim, BlockPos at) {
    Task t = task(job);
    if (t == null || !t.letter() || job.getInt("done") > 0 || job.getString("giver").equals(id)
        || !dim.equals(job.getString("dim")) || !Arrays.asList(t.target.split(",")).contains(profession)) return false;
    BlockPos from = start(job);
    double dx = (double)at.getX() - from.getX(), dz = (double)at.getZ() - from.getZ();
    double distance = job.getInt("amount");
    return dx * dx + dz * dz >= distance * distance;
  }

  record Task(String id, String job, String kind, String target, int amount, int emeralds) {
    boolean letter() { return kind.equals("message"); }
    boolean fetch() { return kind.equals("fetch"); }
    boolean hunt() { return kind.equals("hunt"); }

    Component line(String key) {
      String branch = key.equals("title") && !job.startsWith("watch_") ? ErrandDeck.baseOf(id) : id;
      return Component.translatable("wayfare.favor." + branch + "." + key);
    }

    Component destination() {
      var jobs = target.split(",");
      Component out = Component.translatable("entity.minecraft.villager." + jobs[0]);
      for (int i = 1; i < jobs.length; ++i) {
        var next = Component.translatable("entity.minecraft.villager." + jobs[i]);
        out = text(i == jobs.length - 1 ? "or" : "comma", out, next);
      }
      return out;
    }

    Component objective(int count) {
      if (letter()) return text("speak", destination(), count);
      return text(kind, count, line("what"));
    }

    Item icon() {
      if (letter()) return Items.PAPER;
      if (fetch()) return Cookbook.item(target);
      return switch (target) {
        case "creeper" -> Items.GUNPOWDER;
        case "spider" -> Items.SPIDER_EYE;
        case "skeleton" -> Items.BONE;
        case "raiders", "pillager" -> Items.CROSSBOW;
        case "witch" -> Items.GLASS_BOTTLE;
        case "wolf" -> Items.LEATHER;
        default -> Items.ROTTEN_FLESH;
      };
    }

    int need(CompoundTag entry) {
      return letter() ? 1 : entry.getInt("amount");
    }

    int coins(CompoundTag entry) {
      return entry.contains("coins") ? entry.getInt("coins") : emeralds;
    }

    Component pay(CompoundTag entry) {
      int count = coins(entry);
      var gems = count == 1 ? text("one") : text("payment", count);
      var bonus = bonus(entry);
      return bonus.isEmpty() ? gems : text("bonus", gems, bonus.getCount(), bonus.getHoverName());
    }

    ItemStack bonus(CompoundTag entry) {
      if (entry.contains("gift"))
        return new ItemStack(Cookbook.item(entry.getString("gift")), entry.getInt("units"));
      if (!entry.getBoolean("legacy")) return ItemStack.EMPTY;
      return switch (id) {
        case "ink" -> new ItemStack(Items.BOOK, 2);
        case "raiders" -> new ItemStack(Items.IRON_INGOT, 4);
        case "chart" -> new ItemStack(Items.PAPER, 8);
        default -> ItemStack.EMPTY;
      };
    }

    boolean counts(LivingEntity victim) {
      if (!hunt() || Visits.guest(victim) || victim instanceof TamableAnimal a && a.isTame()) return false;
      EntityType<?> type = victim.getType();
      if (target.equals("wolf")) return type == EntityType.WOLF;
      if (!(victim instanceof Enemy)) return false;
      return switch (target) {
        case "undead" -> type.is(EntityTypeTags.UNDEAD) || type.is(COMMON_UNDEAD);
        case "raiders" -> victim instanceof Raider || type.is(EntityTypeTags.RAIDERS);
        case "pillager" -> type == EntityType.PILLAGER;
        case "zombie" -> type == EntityType.ZOMBIE || type == EntityType.HUSK || type == EntityType.DROWNED
            || type == EntityType.ZOMBIE_VILLAGER;
        case "witch" -> type == EntityType.WITCH;
        case "creeper" -> type == EntityType.CREEPER;
        case "spider" -> type == EntityType.SPIDER || type == EntityType.CAVE_SPIDER;
        case "skeleton" -> type.is(EntityTypeTags.SKELETONS);
        default -> false;
      };
    }

    // Only take stock items. A namesake or a piece of customized gear stays with its owner.
    boolean accepts(ItemStack stack) {
      if (!fetch() || stack.isEmpty()
          || !ItemStack.isSameItemSameComponents(stack, stack.getItem().getDefaultInstance())) return false;
      if (stack.is(icon())) return true;
      for (var tag : OPTIONS.getOrDefault(id, List.of())) if (stack.is(tag)) return true;
      return switch (id) {
        case "hide" -> stack.is(Items.RABBIT_HIDE);
        case "seed" -> stack.is(Items.PUMPKIN_SEEDS) || stack.is(Items.MELON_SEEDS);
        case "ink" -> stack.is(Items.GLOW_INK_SAC);
        case "meat" -> stack.is(Items.PORKCHOP) || stack.is(Items.MUTTON)
            || stack.is(Items.CHICKEN) || stack.is(Items.RABBIT);
        case "stone" -> stack.is(Items.STONE) || stack.is(Items.DEEPSLATE)
            || stack.is(Items.ANDESITE) || stack.is(Items.GRANITE)
            || stack.is(Items.DIORITE) || stack.is(Items.TUFF);
        default -> false;
      };
    }

    int count(List<ItemStack> items, int needed) {
      int have = 0;
      for (ItemStack stack : items) {
        if (accepts(stack)) have += stack.getCount();
        if (have >= needed) return needed;
      }
      return have;
    }
  }

  static final TagKey<EntityType<?>> COMMON_UNDEAD =
      TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse("c:undead"));

  private static final Map<String,List<TagKey<Item>>> OPTIONS = new HashMap<>();
  private static void allow(String id, String... keys) {
    OPTIONS.put(id, Arrays.stream(keys).map(s -> TagKey.create(Registries.ITEM, ResourceLocation.parse(s))).toList());
  }
  static {
    allow("copper", "c:ingots/copper");
    allow("iron", "c:ingots/iron");
    allow("seed", "minecraft:villager_plantable_seeds", "c:seeds");
    allow("meat", "c:foods/raw_meat", "c:raw_meats");
    allow("bone", "c:bones");
    allow("bread", "c:foods/bread");
    allow("catch", "minecraft:fishes", "c:foods/raw_fish");
    allow("coal", "minecraft:coals", "c:coals");
    allow("feather", "c:feathers");
    allow("grain", "c:crops/wheat", "c:grains");
    allow("hide", "c:leathers", "c:hides");
    allow("kindling", "minecraft:logs");
    allow("sand", "minecraft:sand", "c:sands");
    allow("stone", "minecraft:stone_crafting_materials", "c:stones", "c:cobblestones");
    allow("string", "c:strings");
    for (String task : List.of("padding", "wool", "bandages")) allow(task, "minecraft:wool", "c:wools");
  }
}

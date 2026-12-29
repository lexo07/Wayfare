package iron.wayfare;

import iron.wayfare.mixin.ContainerLock;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.*;

final class Pantry {
  static final int RADIUS = 16, MAX_CONTAINERS = 64, MAX_BLOCK_ENTITIES = 1024, MAX_SLOTS = 1728;

  record Dish(Item item, Item[][] needs) {}

  record Snapshot(
      long tick, BlockPos origin, BlockPos stand, BlockPos bed, Map<Item, Integer> amounts) {}

  static final Map<UUID, Snapshot> cache = new HashMap<>();
  static final Map<Item, List<Dish>> byIngredient = new IdentityHashMap<>();
  static final Set<Item> foods = Collections.newSetFromMap(new IdentityHashMap<>());
  final Map<Item, Integer> amounts = new IdentityHashMap<>();
  final List<Item> ready = new ArrayList<>(), cookable = new ArrayList<>();

  private static void add(Map<Item, Integer> counts, ItemStack s) {
    if (!s.isEmpty()) counts.merge(s.getItem(), s.getCount(), Integer::sum);
  }

  // Build once with the server's tags. Index a recipe by its narrowest ingredient,
  // so an order only considers recipes with a matching item already in stock.
  static void indexRecipes(MinecraftServer server) {
    cache.clear();
    byIngredient.clear();
    foods.clear();
    Cookbook.clear();
    CropLocations.index(server);
    Cookbook.boards();
    for (var h : server.getRecipeManager().getRecipes()) {
      try {
        Cookbook.index(h, h.value().getResultItem(server.registryAccess()));
      } catch (RuntimeException ex) {
        com.mojang.logging.LogUtils.getLogger()
            .debug("No static Wayfare recipe for {}", h.id(), ex);
      }
    }
  }

  static void indexMenu() {
    foods.addAll(Menu.menu);
    for (Item item : Menu.menu)
      for (var plan : Meals.eligible(item)) {
        var slots = new ArrayList<Item[]>();
        for (var row : plan.rows()) {
          int count = Cookbook.units(row, 1, plan);
          if (count < 1
              || count > 16 - slots.size()
              || row.choices().isEmpty()
              || row.choices().size() > 256) {
            slots.clear();
            break;
          }
          var choices = row.choices().toArray(Item[]::new);
          for (int i = 0; i < count; i++) slots.add(choices);
        }
        if (slots.isEmpty()) continue;
        var vessel = Menu.container(item.getDefaultInstance());
        if (!vessel.isEmpty()
            && plan.rows().stream().noneMatch(n -> n.choices().contains(vessel.getItem()))) {
          if (slots.size() == 16) continue;
          slots.add(new Item[] {vessel.getItem()});
        }
        slots.sort(Comparator.comparingInt(a -> a.length));
        var dish = new Dish(item, slots.toArray(Item[][]::new));
        for (Item key : slots.getFirst())
          byIngredient.computeIfAbsent(key, x -> new ArrayList<>()).add(dish);
      }
  }

  static Map<Item, Integer> storage(ServerPlayer p) {
    var l = p.serverLevel();
    var stand = Stand.nearby(p);
    var pos = p.blockPosition();
    BlockPos bed = l.dimension() == p.getRespawnDimension() ? p.getRespawnPosition() : null;
    if (bed != null && bed.distSqr(pos) > 64 * 64) bed = null;
    long now = l.getGameTime();
    var old = cache.get(p.getUUID());
    if (old != null
        && now >= old.tick
        && now - old.tick < 100
        && old.origin.distSqr(pos) <= 4
        && Objects.equals(stand, old.stand)
        && Objects.equals(bed, old.bed)) return old.amounts;

    // Visit each loaded chunk once, beginning at the three anchors. Never open
    // containers, roll loot or touch data in a chunk that isn't already present.
    var counts = new IdentityHashMap<Item, Integer>();
    var anchors = new BlockPos[] {pos, stand, bed};
    var chunks = new it.unimi.dsi.fastutil.longs.LongOpenHashSet(27);
    int left = MAX_BLOCK_ENTITIES, stores = MAX_CONTAINERS, slots = MAX_SLOTS;
    scan:
    for (int ring = 0; ring <= 1; ring++)
      for (BlockPos anchor : anchors) {
        if (anchor == null) continue;
        for (int dx = -ring; dx <= ring; dx++)
          for (int dz = -ring; dz <= ring; dz++) {
            int x = (anchor.getX() >> 4) + dx, z = (anchor.getZ() >> 4) + dz;
            if (!chunks.add(ChunkPos.asLong(x, z))) continue;
            var chunk = l.getChunkSource().getChunkNow(x, z);
            if (chunk == null) continue;
            for (BlockEntity be : chunk.getBlockEntities().values()) {
              if (left-- <= 0) break scan;
              if (!(be instanceof ChestBlockEntity
                  || be instanceof BarrelBlockEntity
                  || be instanceof ShulkerBoxBlockEntity)) continue;
              if (be.isRemoved()) continue;
              BlockPos at = be.getBlockPos();
              if (at.distSqr(pos) > RADIUS * RADIUS
                  && (stand == null || at.distSqr(stand) > RADIUS * RADIUS)
                  && (bed == null || at.distSqr(bed) > RADIUS * RADIUS)) continue;
              var storage = (RandomizableContainerBlockEntity) be;
              if (storage.getLootTable() != null
                  || !LockCode.NO_LOCK.equals(((ContainerLock) storage).wayfare$lock())) continue;
              if (stores-- <= 0) break scan;
              int size = Math.min(storage.getContainerSize(), slots);
              for (int i = 0; i < size; i++) add(counts, storage.getItem(i));
              if ((slots -= size) <= 0) break scan;
            }
          }
      }
    cache.put(p.getUUID(), new Snapshot(now, pos, stand, bed, counts));
    return counts;
  }

  static Pantry read(ServerPlayer p, String kind) {
    Pantry stock = new Pantry();
    stock.amounts.putAll(storage(p));
    for (var stack : p.getInventory().items) add(stock.amounts, stack);
    add(stock.amounts, p.getOffhandItem());
    var enabled = p.level().enabledFeatures();
    for (Item item : stock.amounts.keySet())
      if (foods.contains(item) && Menu.fits(kind, item) && item.isEnabled(enabled))
        stock.ready.add(item);
    var already = new HashSet<>(stock.ready);
    var checked = Collections.newSetFromMap(new IdentityHashMap<Dish, Boolean>());
    for (Item key : stock.amounts.keySet()) {
      var list = byIngredient.get(key);
      if (list == null) continue;
      for (var dish : list) {
        if (already.contains(dish.item) || !checked.add(dish) || !dish.item.isEnabled(enabled))
          continue;
        if (stock.matches(dish.needs) && Menu.fits(kind, dish.item)) {
          stock.cookable.add(dish.item);
          already.add(dish.item);
        }
      }
    }
    return stock;
  }

  // One scratch slot per recipe input, independent of chest count. Reassign a
  // flexible ingredient when another slot needs the last unit of that item.
  private final Item[] assigned = new Item[16];
  private int visited;

  boolean matches(Item[][] needs) {
    Arrays.fill(assigned, 0, needs.length, null);
    for (int row = 0; row < needs.length; row++) {
      visited = 0;
      if (!match(row, needs)) return false;
    }
    return true;
  }

  private boolean match(int row, Item[][] needs) {
    visited |= 1 << row;
    for (Item item : needs[row]) {
      int units = amounts.getOrDefault(item, 0);
      if (units == 0 || assigned[row] == item) continue;
      for (int i = 0; i < needs.length; i++) if (assigned[i] == item) units--;
      if (units > 0) {
        assigned[row] = item;
        return true;
      }
      for (int i = 0; i < needs.length; i++)
        if (assigned[i] == item && (visited & (1 << i)) == 0 && match(i, needs)) {
          assigned[row] = item;
          return true;
        }
    }
    return false;
  }

  Item pick(ServerPlayer p, String kind, Item except, Specials specials) {
    var r = p.getRandom();
    boolean serve = r.nextInt(100) < 60;
    for (var pool : serve ? List.of(ready, cookable) : List.of(cookable, ready)) {
      Item choice = specials.pick(p, kind, pool, except);
      if (choice != null) return choice;
    }
    return null;
  }
}

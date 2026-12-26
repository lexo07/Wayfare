package iron.wayfare;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.*;
import net.minecraft.server.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;

// One selection per cook, including offline cooks sharing the same cloth.
final class Tables extends SavedData {
  static Tables current;
  private final Map<UUID, GlobalPos> cooks = new HashMap<>();
  private final Map<ChunkPos, Set<GlobalPos>> pending = new HashMap<>();
  private final Map<GlobalPos, Long> speakingUntil = new HashMap<>();
  static final int RANGE = 48;
  // Index only loaded chunks checked by a cook. Weak keys let unloaded chunks disappear.
  private final Map<LevelChunk, List<BlockPos>> placed = new WeakHashMap<>();

  private static List<BlockPos> locate(LevelChunk chunk) {
    var matches = new ArrayList<BlockPos>();
    var block = Wayfare.STAND.get();
    // Vanilla checks the section palette before inspecting individual blocks.
    chunk.findBlocks(state -> state.is(block), (pos, state) -> matches.add(pos.immutable()));
    return List.copyOf(matches);
  }

  void invalidate(ServerLevel level, BlockPos pos) {
    if (!placed.isEmpty())
      placed.remove(level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4));
  }

  boolean nearPlaced(ServerPlayer p) {
    var center = p.blockPosition();
    var source = p.serverLevel().getChunkSource();
    int left = (center.getX() - RANGE) >> 4, right = (center.getX() + RANGE) >> 4;
    int top = (center.getZ() - RANGE) >> 4, bottom = (center.getZ() + RANGE) >> 4;
    for (int x = left; x <= right; x++)
      for (int z = top; z <= bottom; z++) {
        var chunk = source.getChunkNow(x, z);
        if (chunk == null) continue;
        for (var pos : placed.computeIfAbsent(chunk, Tables::locate))
          if (pos.distSqr(center) <= RANGE * RANGE) return true;
      }
    return false;
  }

  static void start(MinecraftServer server) {
    current =
        server
            .overworld()
            .getDataStorage()
            .computeIfAbsent(new Factory<>(Tables::new, Tables::load), "wayfare_tables");
    // Spawn chunks may already have loaded before ServerStartedEvent.
    var refresh = new HashSet<>(current.cooks.values());
    current.pending.values().forEach(refresh::addAll);
    refresh.forEach(pos -> current.refresh(server, pos));
  }

  GlobalPos get(ServerPlayer p) {
    return cooks.get(p.getUUID());
  }

  // Customers at one counter share a turn, even when two players are serving them.
  // Only ambient calls wait. Replies to the player still come straight away.
  boolean canCall(ServerPlayer p, CompoundTag guest, long now) {
    if (!guest.contains("stand")) return true;
    var table = get(p);
    if (table == null || table.pos().asLong() != guest.getLong("stand")) return true;
    long next = speakingUntil.getOrDefault(table, 0L);
    if (next <= now) return true;
    guest.putLong("speak", next);
    return false;
  }

  void spoken(ServerPlayer p, CompoundTag guest, long now, int length) {
    var table = get(p);
    if (table == null || table.pos().asLong() != guest.getLong("stand")) return;
    // RPG Dialogue reveals 0.9 characters a tick, then leaves the words up for 45 ticks.
    // Allow a little extra for the translated meal name and the gap between speakers.
    speakingUntil.put(table, now + 60 + (Math.max(46, length) * 10L + 8) / 9);
  }

  // Shared tables also share a line, including visitors still on their way.
  List<Mob> line(ServerLevel level, BlockPos table) {
    var guests = new ArrayList<Mob>();
    var key = GlobalPos.of(level.dimension(), table);
    cooks.forEach((id, pos) -> {
      if (key.equals(pos) && level.getPlayerByUUID(id) instanceof ServerPlayer cook)
        for (Mob m : Visits.present(cook))
          if (Visits.queued(cook, m, table)) guests.add(m);
    });
    guests.sort(Comparator.comparingLong((Mob m) -> Visits.data(m).getLong("joined"))
        .thenComparingInt(Mob::getId));
    return guests;
  }

  void migrate(ServerPlayer p) {
    var old = p.getPersistentData();
    if (!old.contains("wayfare:stand")) return;
    var dim = ResourceLocation.tryParse(old.getString("wayfare:world"));
    if (dim != null && get(p) == null)
      select(
          p,
          GlobalPos.of(
              ResourceKey.create(Registries.DIMENSION, dim),
              BlockPos.of(old.getLong("wayfare:stand"))));
    old.remove("wayfare:stand");
    old.remove("wayfare:world");
  }

  void select(ServerPlayer p, GlobalPos next) {
    var previous = next == null ? cooks.remove(p.getUUID()) : cooks.put(p.getUUID(), next);
    setDirty();
    if (previous != null && !previous.equals(next)) refresh(p.serverLevel().getServer(), previous);
    if (next != null) refresh(p.serverLevel().getServer(), next);
  }

  void broken(GlobalPos table) {
    speakingUntil.remove(table);
    if (cooks.values().removeIf(table::equals)) setDirty();
    forget(table);
  }

  private void forget(GlobalPos table) {
    if (pending.isEmpty()) return;
    var key = new ChunkPos(table.pos());
    var group = pending.get(key);
    if (group != null && group.remove(table)) {
      if (group.isEmpty()) pending.remove(key);
      setDirty();
    }
  }

  private void refresh(MinecraftServer server, GlobalPos table) {
    if (!cooks.containsValue(table)) speakingUntil.remove(table);
    var level = server.getLevel(table.dimension());
    var pos = table.pos();
    if (level == null || !level.hasChunkAt(pos)) {
      // Switching kitchens must never generate terrain or load a distant table.
      if (pending.computeIfAbsent(new ChunkPos(pos), k -> new HashSet<>()).add(table)) setDirty();
      return;
    }
    forget(table);
    var state = level.getBlockState(pos);
    if (!state.is(Wayfare.STAND.get())) {
      broken(table);
      return;
    }
    boolean cloth = cooks.containsValue(table);
    if (state.getValue(Stand.SET) != cloth)
      level.setBlock(pos, state.setValue(Stand.SET, cloth), Block.UPDATE_CLIENTS);
  }

  void loaded(ServerLevel level, ChunkPos chunk) {
    if (pending.isEmpty() || !pending.containsKey(chunk)) return;
    // NeoForge fires Load before it is safe to look up the chunk through the level.
    var server = level.getServer();
    server.tell(
        new TickTask(
            server.getTickCount(),
            () -> {
              for (var t : List.copyOf(pending.getOrDefault(chunk, Set.of())))
                if (t.dimension() == level.dimension()) refresh(server, t);
            }));
  }

  private static Tables load(CompoundTag tag, HolderLookup.Provider lookup) {
    var tables = new Tables();
    for (Tag raw : tag.getList("tables", Tag.TAG_COMPOUND)) {
      var entry = (CompoundTag) raw;
      var dim = ResourceLocation.tryParse(entry.getString("world"));
      if (dim == null) continue;
      var table =
          GlobalPos.of(
              ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(entry.getLong("pos")));
      if (entry.hasUUID("cook")) tables.cooks.put(entry.getUUID("cook"), table);
      else
        tables.pending.computeIfAbsent(new ChunkPos(table.pos()), k -> new HashSet<>()).add(table);
    }
    return tables;
  }

  private static CompoundTag entry(GlobalPos table) {
    var entry = new CompoundTag();
    entry.putString("world", table.dimension().location().toString());
    entry.putLong("pos", table.pos().asLong());
    return entry;
  }

  @Override
  public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
    var list = new ListTag();
    cooks.forEach(
        (cook, table) -> {
          var e = entry(table);
          e.putUUID("cook", cook);
          list.add(e);
        });
    pending.values().forEach(group -> group.forEach(table -> list.add(entry(table))));
    tag.put("tables", list);
    return tag;
  }
}

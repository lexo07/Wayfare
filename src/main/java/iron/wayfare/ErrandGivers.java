package iron.wayfare;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** The errand stays in the player's save. Only the link to its writer needs to survive a logout. */
final class ErrandGivers extends SavedData {
  private final Map<String, Set<UUID>> readers = new HashMap<>();
  private final Set<String> gone = new HashSet<>();

  static ErrandGivers get(MinecraftServer server) {
    return server.overworld().getDataStorage().computeIfAbsent(
        new Factory<>(ErrandGivers::new, ErrandGivers::load), "wayfare_errand_givers");
  }

  void track(ServerPlayer player, String giver) {
    if (readers.computeIfAbsent(giver, k -> new HashSet<>()).add(player.getUUID())) setDirty();
  }

  void forget(ServerPlayer player, String giver) {
    var owners = readers.get(giver);
    if (owners == null || !owners.remove(player.getUUID())) return;
    if (owners.isEmpty()) {
      readers.remove(giver);
      gone.remove(giver);
    }
    setDirty();
  }

  boolean gone(String giver) {
    return gone.contains(giver);
  }

  void died(MinecraftServer server, String giver) {
    var owners = readers.get(giver);
    if (owners == null || !gone.add(giver)) return;
    setDirty();
    // Closing a note removes its owner from this set. Keep only the offline readers.
    for (var id : List.copyOf(owners)) {
      var player = server.getPlayerList().getPlayer(id);
      if (player != null) Errands.closeForDeath(player, giver);
    }
  }

  private static ErrandGivers load(CompoundTag tag, HolderLookup.Provider lookup) {
    var index = new ErrandGivers();
    for (Tag entry : tag.getList("links", Tag.TAG_COMPOUND)) {
      var link = (CompoundTag) entry;
      String giver = link.getString("giver");
      if (giver.isBlank() || !link.hasUUID("owner")) continue;
      index.readers.computeIfAbsent(giver, k -> new HashSet<>()).add(link.getUUID("owner"));
      if (link.getBoolean("gone")) index.gone.add(giver);
    }
    return index;
  }

  @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
    var links = new ListTag();
    readers.forEach((giver, owners) -> {
      for (UUID owner : owners) {
        var link = new CompoundTag();
        link.putString("giver", giver);
        link.putUUID("owner", owner);
        if (gone.contains(giver)) link.putBoolean("gone", true);
        links.add(link);
      }
    });
    tag.put("links", links);
    return tag;
  }
}

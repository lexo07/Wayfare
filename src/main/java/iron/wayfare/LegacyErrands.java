package iron.wayfare;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.*;

/** Read old player attachments before NeoForge can discard unknown data. No dependency on the old mod. */
final class LegacyErrands {
  private LegacyErrands() {}

  private static Supplier<AttachmentType<CompoundTag>> active;
  static boolean external;

  static void register(IEventBus bus) {
    external = ModList.get().isLoaded("rpg_errands");
    if (external) return;
    var types = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, "rpg_errands");
    active = types.register("errands_in_hand", LegacyErrands::saved);
    // Keep the completion counts intact as well, even though Wayfare doesn't spend them.
    types.register("errands_run", LegacyErrands::saved);
    types.register(bus);
  }

  private static AttachmentType<CompoundTag> saved() {
    return AttachmentType.builder(() -> new CompoundTag()).serialize(CompoundTag.CODEC).copyOnDeath().build();
  }

  private static final Set<String> KNOWN = Set.of(
      "armorer/copper", "butcher/meat", "cartographer/chart", "cartographer/paper", "cleric/bone",
      "farmer/bone_meal", "farmer/seed", "fisherman/catch", "fisherman/string", "fletcher/feather",
      "fletcher/flint", "leatherworker/hide", "librarian/ink", "mason/clay", "mason/sand",
      "shepherd/grain", "shepherd/wolves", "shepherd/wool", "toolsmith/coal", "village/bread",
      "village/creepers", "village/kindling", "village/raiders", "village/stone", "village/undead",
      "village/word", "weaponsmith/iron");

  static CompoundTag convert(String key, CompoundTag old, String dim, BlockPos fallback) {
    String name = old.getString("errand");
    if (old.getBoolean("settled") || !name.startsWith("rpg_errands:")
        || !KNOWN.contains(name.substring("rpg_errands:".length()))) return null;
    var task = FavorBook.ALL.get(name.substring(name.lastIndexOf('/') + 1));
    if (task == null) return null;
    String id;
    try { id = UUID.fromString(key).toString(); }
    catch (IllegalArgumentException invalid) { return null; }
    int[] pos = old.getIntArray("from");
    var start = pos.length == 3 ? new BlockPos(pos[0], pos[1], pos[2]) : fallback;
    var entry = Errands.make(task, id, "", start, dim);
    if (task.letter()) entry.putInt("amount", task.id().equals("chart") ? 256 : 200);
    else if (old.getInt("required") > 0) entry.putInt("amount", old.getInt("required"));
    entry.putInt("done", Math.clamp(old.getInt("tally"), 0, task.need(entry)));
    entry.putBoolean("legacy", true);
    return entry;
  }

  static void migrate(ServerPlayer p) {
    if (active == null || !p.hasData(active.get())) return;
    var old = p.getData(active.get()).copy();
    int count = 0;
    for (String key : List.copyOf(old.getAllKeys())) {
      var entry = convert(key, old.getCompound(key), p.level().dimension().location().toString(), p.blockPosition());
      if (entry == null || !Errands.add(p, entry)) continue;
      old.remove(key);
      count++;
    }
    if (count == 0) return;
    if (old.isEmpty()) p.removeData(active.get());
    else p.setData(active.get(), old);
    p.displayClientMessage(FavorBook.text(count == 1 ? "imported" : "migrated", count), false);
  }
}

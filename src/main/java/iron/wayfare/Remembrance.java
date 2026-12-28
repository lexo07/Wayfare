package iron.wayfare;

import java.util.Comparator;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;

/** Pick a real neighbour once, while the writer is alive. A keepsake never creates a new job. */
final class Remembrance {
  private Remembrance() {}
  private static final Set<String> GUARD = Set.of("padding", "rattling", "iron", "wax");

  static void connect(ServerPlayer p, CompoundTag job) {
    if (job.hasUUID("neighbour") || !job.getString("dim").equals(p.level().dimension().location().toString())) return;
    UUID id;
    try {
      id = UUID.fromString(job.getString("giver"));
    } catch (IllegalArgumentException old) {
      return;
    }
    if (!(p.serverLevel().getEntity(id) instanceof Mob writer) || !writer.isAlive()) return;
    String kind = ErrandDeck.baseOf(job.getString("task"));
    var nearby = p.serverLevel().getEntitiesOfClass(Mob.class, writer.getBoundingBox().inflate(24, 9, 24),
        m -> m != writer && m.isAlive() && !m.isBaby() && !Visits.guest(m)
            && (m instanceof Villager || GuardTalk.handles(m)));
    nearby.stream().min(Comparator.comparingInt((Mob m) -> {
      if (GUARD.contains(kind)) return m instanceof Villager ? 1 : 0;
      if (kind.equals("sand") && m instanceof Villager v && Talk.job(v).equals("shepherd")) return 0;
      return m instanceof Villager ? 1 : 2;
    }).thenComparingDouble(m -> m.distanceToSqr(writer))).ifPresent(m -> {
      job.putUUID("neighbour", m.getUUID());
      if (GUARD.contains(kind) && m instanceof Villager) job.putBoolean("bystander", true);
    });
  }

  static CompoundTag held(ServerPlayer p, Mob m) {
    if (Visits.guest(m) || !(m instanceof Villager || GuardTalk.handles(m))) return null;
    for (ItemStack stack : p.getHandSlots()) {
      if (!(stack.getItem() instanceof ErrandNote)) continue;
      var letter = ErrandNote.letter(p, stack);
      if (letter != null && letter.hasUUID("neighbour") && m.getUUID().equals(letter.getUUID("neighbour")))
        return letter;
    }
    return null;
  }

  static Component line(ServerPlayer p, Mob m, String part) {
    var note = held(p, m);
    if (note == null) return Component.empty();
    String key = ErrandDeck.baseOf(note.getString("task")) + (note.getBoolean("bystander") ? "_other" : "");
    return Component.translatable("wayfare.memory." + key + "." + part);
  }
}

package iron.wayfare;

import java.util.Comparator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/** Local relationships belong to a person, not to their profession, village or reputation. */
final class VillageFriends {
  private VillageFriends() {}

  private static final String KEY = "wayfare:friendships";
  private static final int LIMIT = 64;

  enum Kind { CHAT, CATCH_UP, FAVOR }

  static int rank(ServerPlayer p, Mob m) {
    var data = m.getPersistentData();
    if (!data.contains(KEY)) return 0;
    return rank(data.getCompound(KEY).getCompound(p.getStringUUID()));
  }

  private static int rank(CompoundTag bond) {
    return Math.clamp(bond.getInt("points") / 2, 0, Regulars.FAVORITE);
  }

  static void shared(ServerPlayer p, Mob m, Kind kind) {
    var records = m.getPersistentData().getCompound(KEY);
    String id = p.getStringUUID();
    var bond = records.getCompound(id);
    int before = rank(bond);
    if (before == Regulars.FAVORITE) return;
    long today = Math.floorDiv(p.level().getDayTime(), 24000L);
    String action = kind == Kind.CHAT ? "talked" : "returned";
    // One new conversation and one later check-in can count per day. Finishing real work always counts.
    if (kind != Kind.FAVOR) {
      if (bond.contains(action) && bond.getLong(action) >= today) return;
      bond.putLong(action, today);
    }
    if (!bond.contains("day") || today > bond.getLong("day")) {
      bond.putInt("days", bond.getInt("days") + 1);
      bond.putLong("day", today);
    }
    if (kind != Kind.CHAT) bond.putInt("kept", bond.getInt("kept") + 1);
    boolean close = bond.getInt("days") >= 3 && bond.getInt("kept") >= 2;
    int gain = kind == Kind.FAVOR ? 2 : 1;
    bond.putInt("points", Math.min(close ? 12 : 10, bond.getInt("points") + gain));
    bond.putLong("seen", p.level().getGameTime());
    if (!records.contains(id) && records.size() >= LIMIT)
      records.getAllKeys().stream()
          .min(Comparator.comparingLong(key -> records.getCompound(key).getLong("seen")))
          .ifPresent(records::remove);
    records.put(id, bond);
    m.getPersistentData().put(KEY, records);
    if (rank(bond) != before) {
      Wayfare.mark(p, m);
      Conversation.heart(m);
    }
  }

  // A pet is already a friend when adopted. Keep the tiers used for pets in existing saves.
  static void pet(CompoundTag n) {
    int rank = Math.min(Regulars.FAVORITE, 3 + n.getInt("meals") / 2);
    n.putInt("hearts", Math.min(5, rank));
    n.putBoolean("cherished", rank == Regulars.FAVORITE);
  }
}

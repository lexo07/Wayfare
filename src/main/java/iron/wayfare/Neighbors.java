package iron.wayfare;

import java.util.Comparator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.Villager;

/** Ordinary villagers keep their own threads. No visitor AI or changes to trading. */
final class Neighbors {
  private Neighbors() {}

  private static final String MEM = "wayfare:neighbors";
  private static final int COMMON = 28;

  private static String job(Mob v) {
    if (v instanceof Villager && v.isBaby()) return "young";
    return v instanceof Villager resident ? Talk.job(resident) : "watch." + GuardTalk.voice(v);
  }

  private static int count(Mob v) {
    if (v instanceof Villager && v.isBaby()) return 24;
    return COMMON + (v instanceof Villager ? 3 : 6);
  }

  // The original profession question keeps its translation key for pending 1.7 replies.
  private static String subject(Mob v, int turn) {
    String job = job(v);
    int i = Math.floorMod(turn, count(v));
    if (job.equals("young"))
      return "young." + Math.floorMod(v.getUUID().hashCode() + 7L * i, count(v));
    if (!(v instanceof Villager)) {
      if (i == 0 || i == 2 || i == 4 || i == 6 || i == 8 || i == 10) return job + "." + i / 2;
      int common = i - Math.min(6, (i + 1) / 2);
      return "watch.common." + Math.floorMod(v.getUUID().hashCode() + 11L * common, COMMON);
    }
    if (i == 0) return job;
    if (i == 2) return job + ".1";
    if (i == 5) return job + ".2";
    int shared = i - 1 - (i > 2 ? 1 : 0) - (i > 5 ? 1 : 0);
    return "common." + Math.floorMod(v.getUUID().hashCode() + 11L * shared, COMMON);
  }

  private static CompoundTag read(ServerPlayer p, Mob v) {
    var row = p.getPersistentData().getCompound(MEM).getCompound(v.getStringUUID());
    if (!job(v).equals(row.getString("job"))) return new CompoundTag();
    if (!row.contains("turn") && row.getInt("answer") > 0) {
      var item = new CompoundTag();
      item.putString("key", subject(v, 0) + ".then" + row.getInt("answer"));
      item.putLong("time", row.getLong("when"));
      var list = new ListTag();
      list.add(item);
      row.put("pending", list);
      row.putInt("turn", 1);
    }
    return row;
  }

  private static boolean ready(CompoundTag row, ServerPlayer p, Mob v) {
    var queue = row.getList("pending", Tag.TAG_COMPOUND);
    if (queue.isEmpty()) return false;
    var first = queue.getCompound(0);
    return queue.size() >= count(v) || p.level().getGameTime() - first.getLong("time") >= 2400
        || (first.contains("day") && p.level().getDayTime() / 24000 > first.getLong("day"));
  }

  static Component line(ServerPlayer p, Mob v, String field) {
    var row = read(p, v);
    if (field.equals("topic")) {
      if (v instanceof Villager && v.isBaby() && !ready(row, p, v))
        return Component.translatable("wayfare.local.young");
      if (!(v instanceof Villager) && !ready(row, p, v)) return Component.translatable("wayfare.local.watch");
      String prompt = ready(row, p, v) ? "later" : row.getInt("turn") == 0 ? "ask" : "next";
      return Component.translatable("wayfare.local." + prompt);
    }
    if (field.equals("then")) return Component.translatable("wayfare.neighbor." + row.getString("then"));
    int turn = row.getInt("turn");
    if (field.equals("reply")) {
      turn--;
      field += row.getInt("answer");
    }
    return Component.translatable("wayfare.neighbor." + subject(v, turn) + "." + field);
  }

  static void visit(ServerPlayer p, Mob v, String action) {
    var row = read(p, v);
    var queue = row.getList("pending", Tag.TAG_COMPOUND);
    long now = p.level().getGameTime();
    String page;
    if (action.equals("localchat")) {
      if (ready(row, p, v)) {
        row.putString("then", queue.getCompound(0).getString("key"));
        queue.remove(0);
        row.remove("asking");
        VillageFriends.shared(p, v, VillageFriends.Kind.CATCH_UP);
        page = "followup";
      } else {
        row.putBoolean("asking", true);
        page = "neighbor";
      }
    } else {
      int answer = switch (action) {
        case "local1" -> 1;
        case "local2" -> 2;
        case "local3" -> 3;
        default -> 0;
      };
      if (answer == 0 || !row.getBoolean("asking") || queue.size() >= count(v)) return;
      int turn = row.getInt("turn");
      var item = new CompoundTag();
      item.putString("key", subject(v, turn) + ".then" + answer);
      item.putLong("time", now);
      item.putLong("day", p.level().getDayTime() / 24000);
      queue.add(item);
      row.putInt("turn", turn + 1);
      row.putInt("answer", answer);
      row.remove("asking");
      VillageFriends.shared(p, v, VillageFriends.Kind.CHAT);
      page = "localreply";
    }
    row.put("pending", queue);
    row.putString("job", job(v));
    row.putLong("when", now);
    var memories = p.getPersistentData().getCompound(MEM);
    if (!memories.contains(v.getStringUUID()) && memories.size() >= 32)
      memories.getAllKeys().stream()
          .min(Comparator.comparingLong(k -> memories.getCompound(k).getLong("when")))
          .ifPresent(memories::remove);
    memories.put(v.getStringUUID(), row);
    p.getPersistentData().put(MEM, memories);
    Conversation.page(p, v, v instanceof Villager ? page : "watch_" + page);
  }
}

package iron.wayfare;

import java.util.Comparator;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;

/** A neighbour keeps their promises when they change jobs or grow up. */
final class Neighbors {
  private Neighbors() {}
  private static final String MEM = "wayfare:neighbors";

  static void migrate(ServerPlayer p) {
    var data = p.getPersistentData();
    if (!data.contains(MEM)) return;
    var keep = data.getCompound(Player.PERSISTED_NBT_TAG);
    var rows = keep.getCompound(MEM);
    var old = data.getCompound(MEM);
    for (String id : old.getAllKeys()) if (!rows.contains(id)) rows.put(id, old.get(id));
    keep.put(MEM, rows);
    data.put(Player.PERSISTED_NBT_TAG, keep);
    data.remove(MEM);
  }

  private static String job(Mob v) {
    if (v instanceof Villager && v.isBaby()) return "young";
    return v instanceof Villager resident ? Talk.job(resident) : "watch." + GuardTalk.voice(v);
  }

  private static CompoundTag read(ServerPlayer p, Mob v) {
    var row = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG)
        .getCompound(MEM).getCompound(v.getStringUUID());
    String role = job(v);
    if (!row.contains("turn") && row.getInt("answer") > 0) {
      String first = row.getString("job");
      var list = new ListTag();
      list.add(pending((first.isEmpty() ? role : first) + ".then" + row.getInt("answer"),
          "", row.getLong("when"), -1));
      row.put("pending", list);
      row.putInt("turn", 1);
    }
    if (!role.equals(row.getString("job"))) {
      if (row.contains("job")) row.putInt("turn." + row.getString("job"), row.getInt("turn"));
      row.putInt("turn", row.getInt("turn." + role));
      row.putString("job", role);
    }
    return row;
  }

  private static void save(ServerPlayer p, Mob v, CompoundTag row) {
    var data = p.getPersistentData();
    var keep = data.getCompound(Player.PERSISTED_NBT_TAG);
    var rows = keep.getCompound(MEM);
    String id = v.getStringUUID();
    // Prefer retiring finished visits. Never discard a pending answer for a casual greeting.
    if (!rows.contains(id) && rows.size() >= 128) {
      rows.getAllKeys().stream().filter(k -> rows.size() >= 512 ||
          rows.getCompound(k).getList("pending", Tag.TAG_COMPOUND).isEmpty())
          .min(Comparator.comparingLong(k -> rows.getCompound(k).getLong("when")))
          .ifPresent(rows::remove);
    }
    row.putLong("when", p.level().getGameTime());
    rows.put(id, row);
    keep.put(MEM, rows);
    data.put(Player.PERSISTED_NBT_TAG, keep);
  }

  private static CompoundTag pending(String key, String prompt, long now, long day) {
    var item = new CompoundTag();
    item.putString("key", key);
    if (!prompt.isEmpty()) item.putString("prompt", prompt);
    item.putLong("time", now);
    if (day >= 0) item.putLong("day", day);
    return item;
  }

  private static boolean ready(CompoundTag row, ServerPlayer p) {
    var queue = row.getList("pending", Tag.TAG_COMPOUND);
    if (queue.isEmpty()) return false;
    var first = queue.getCompound(0);
    return p.level().getGameTime() - first.getLong("time") >= 2400
        || (first.contains("day") && p.level().getDayTime() / 24000 > first.getLong("day"));
  }

  private static Component text(String key) {
    return Component.translatable("wayfare.neighbor." + key);
  }

  static Component line(ServerPlayer p, Mob v, String field) {
    var row = read(p, v);
    if (field.equals("topic")) {
      if (ready(row, p)) {
        String label = row.getList("pending", Tag.TAG_COMPOUND).getCompound(0).getString("prompt");
        return label.isEmpty() ? Component.translatable("wayfare.local.later") : text(label);
      }
      if (v instanceof Villager && v.isBaby()) return Component.translatable("wayfare.local.young");
      if (!(v instanceof Villager)) return Component.translatable("wayfare.local.watch");
      return Component.translatable(row.getInt("turn") == 0 ? "wayfare.local.ask" : "wayfare.local.next");
    }
    if (field.equals("then")) return text(row.getString("then"));
    if (field.equals("reply")) field += row.getInt("answer");
    return text(row.getString("subject") + "." + field);
  }

  static void visit(ServerPlayer p, Mob v, String action) {
    var row = read(p, v);
    var queue = row.getList("pending", Tag.TAG_COMPOUND);
    long now = p.level().getGameTime(), day = p.level().getDayTime() / 24000;
    String page;
    if (action.equals("localchat")) {
      if (ready(row, p)) {
        String key = queue.getCompound(0).getString("key");
        queue.removeFirst();
        row.putString("then", key);
        row.remove("asking");
        String next = NeighborTopics.sequel(key);
        if (!next.isEmpty()) queue.add(pending(next + ".end", next + ".ask", now, day));
        VillageFriends.shared(p, v, VillageFriends.Kind.CATCH_UP);
        page = "followup";
      } else {
        if (queue.size() >= 20) {
          Conversation.page(p, v, v instanceof Villager ? "local_rest" : "watch_rest");
          return;
        }
        String subject = NeighborTopics.subject(job(v), v.getUUID().hashCode(), row.getInt("turn"));
        row.putString("subject", subject);
        row.putBoolean("asking", true);
        page = subject.startsWith("street.") ? "street" : "neighbor";
      }
    } else {
      int answer = switch (action) {
        case "local1" -> 1;
        case "local2" -> 2;
        case "local3" -> 3;
        default -> 0;
      };
      String subject = row.getString("subject");
      boolean serial = subject.startsWith("street.");
      if (answer == 0 || !row.getBoolean("asking") || subject.isEmpty() || serial && answer == 3) return;
      String key = subject + ".then" + answer;
      queue.add(pending(key, serial ? key + ".follow" : "", now, day));
      row.putInt("turn", row.getInt("turn") + 1);
      row.putInt("answer", answer);
      row.remove("asking");
      VillageFriends.shared(p, v, VillageFriends.Kind.CHAT);
      page = "localreply";
    }
    row.put("pending", queue);
    save(p, v, row);
    Conversation.page(p, v, v instanceof Villager ? page : "watch_" + page);
  }
}

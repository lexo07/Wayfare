package iron.wayfare;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.pixeldreamstudios.rpgdialogue.dialogue.DialogueCondition;
import net.pixeldreamstudios.rpgdialogue.dialogue.DialogueContext;

/** Keep the question, both replies and the next visit's callback in the same story. */
final class TableTalk {
  private TableTalk() {}

  record Available(String when) implements DialogueCondition {
    static final MapCodec<Available> CODEC =
        Codec.STRING.xmap(Available::new, Available::when).fieldOf("when");

    public MapCodec<Available> codec() {
      return CODEC;
    }

    public boolean test(DialogueContext ctx) {
      if (!(ctx.target() instanceof Mob m) || !Visits.owns(ctx.player(), m) || !Visits.waiting(m))
        return false;
      var n = Visits.data(m);
      return switch (when) {
        case "continue" -> canContinue(n);
        case "chat" -> !n.getBoolean("heard") && !n.getBoolean("apology")
            && (!n.contains("reply") || n.getInt("feeling") < 0 || canContinue(n));
        case "remember" -> n.contains("lastTalk");
        case "story" -> n.getInt("memory") > 0 || !n.getBoolean("tableTalk");
        default -> false;
      };
    }
  }

  private static boolean canContinue(CompoundTag n) {
    int answer = n.getInt("reply");
    return n.getBoolean("tableTalk") && !n.getBoolean("heard") && !n.getBoolean("counterReply")
        && !n.getBoolean("apology") && (answer == 1 || answer == 2);
  }

  static String episode(CompoundTag n) {
    // Each five-visit cycle has two species stories and three personal ones.
    // Orders already in progress keep the original rotation until the guest leaves.
    boolean extended = n.getBoolean("newStories");
    int slot = Voice.draw(n, "table", extended ? 10 : 7, 0);
    boolean personal = extended ? (slot % 5) % 2 == 0 : (slot & 1) != 0;
    int index = extended ? slot / 5 * (personal ? 3 : 2) + slot % 5 / 2 : slot / 2;
    String speaker = n.getString(personal ? "mood" : "kind");
    return "wayfare.talk." + speaker + "." + index + ".";
  }

  static void next(ServerPlayer p, Mob m) {
    var n = Visits.data(m);
    if (!canContinue(n)) {
      Conversation.page(p, m, "order");
      return;
    }
    n.putBoolean("heard", true);
    Conversation.page(p, m, "more");
  }

  static Component part(CompoundTag n, String field) {
    if (field.equals("later") || field.equals("return")) {
      var memory = n.getCompound("lastTalk");
      return Component.translatable(memory.getString("key") + field + memory.getInt("branch"));
    }
    return Component.translatable(episode(n) + field + n.getInt("reply"));
  }

  static void remember(CompoundTag n, CompoundTag record) {
    record.remove("lastTalk");
    if (!n.getBoolean("heard")) return;
    var next = new CompoundTag();
    next.putString("key", episode(n));
    next.putInt("branch", n.getInt("reply"));
    record.put("lastTalk", next);
  }
}

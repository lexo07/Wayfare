package iron.wayfare;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** A name has a repeatable starting point in each deck. Advance once per visit, not per redraw. */
final class Voice {
  private Voice() {}

  static int draw(CompoundTag n, String deck, int size, int advance) {
    int seed = n.getInt("voiceSeed");
    if (seed == 0) seed = 31 * n.getString("name").hashCode() + n.getString("mood").hashCode();
    int hash = seed ^ deck.hashCode();
    hash = (hash ^ (hash >>> 16)) * 0x45d9f3b;
    hash = (hash ^ (hash >>> 16)) * 0x45d9f3b;
    int turn = n.contains("turn") ? n.getInt("turn") : n.getInt("meals");
    return Math.floorMod((hash ^ (hash >>> 16)) + turn + advance, size);
  }

  static String key(CompoundTag n, String event, int step) {
    // Five is coprime to 24, so all lines are used before a repeat.
    return "wayfare.bag." + event + "." + ((draw(n, event, 24, step) * 5) % 24);
  }

  static Component pick(CompoundTag n, String event, Object... args) {
    return Component.translatable(key(n, event, 0), args);
  }

  static boolean personal(CompoundTag n, String event, int step) {
    return draw(n, event + ".tone", 5, step) < 2;
  }

  static String tone(CompoundTag n, String event, int step) {
    String mood = n.getString("mood");
    if (!Visits.MOODS.contains(mood)) mood = "neighborly";
    return "wayfare." + mood + "." + event + "." + draw(n, event + ".mood", 3, step);
  }

  static Component action(CompoundTag n, String event, int step) {
    // Keep direct replies in character. Between reminders leave room for species-specific asides.
    if (step == 0) {
      if (draw(n, event + ".type", 5, 0) == 0) {
        var aside = Rapport.voice(n, event);
        if (aside != null) return aside;
      }
      return Component.translatable(tone(n, event, 0));
    }
    if (step % 8 == 3) {
      var aside = Rapport.voice(n, event);
      if (aside != null) return aside;
    }
    if (step % 4 == 1) return Component.translatable(tone(n, event, step / 4 + 1));
    return Component.translatable(key(n, event, step - (step + 3) / 4));
  }

  static String flavor(CompoundTag n, String phase) {
    String role = n.getString(draw(n, phase + ".who", 7, 0) < 4 ? "mood" : "kind");
    return "wayfare.voice." + role + "." + phase + "." + draw(n, phase + "." + role, 4, 0);
  }

  static Component ask(CompoundTag n, String event, Component dish) {
    return Component.translatable(tone(n, event, 0), dish);
  }

  static Component request(CompoundTag n, Component dish) {
    String mood = n.getString("mood");
    if (!Visits.MOODS.contains(mood)) return pick(n, "ask", dish);
    String key = "wayfare.request." + mood + "." + Regulars.rank(n) + ".";
    return Component.translatable(key + draw(n, key, 5, 0), dish);
  }

  static String chat(CompoundTag n) {
    if (n.getBoolean("tableTalk")) return TableTalk.episode(n);
    int index = draw(n, "episode", 29, 0) * 7 % 29;
    return index < 5
        ? "wayfare.chat." + n.getString("kind") + "." + index + "."
        : "wayfare.bag.chat." + (index - 5) + ".";
  }

  // Only jokes at the guest's expense carry a risk of hurt feelings.
  static boolean teasing(CompoundTag n) {
    return switch (chat(n)) {
      case "wayfare.chat.skeleton.1.",
          "wayfare.chat.creeper.0.",
          "wayfare.chat.sheep.0.",
          "wayfare.bag.chat.13." ->
          true;
      default -> false;
    };
  }

  static String topic(CompoundTag n, boolean label) {
    return key(n, "topic", 0) + (label ? ".label" : ".story");
  }

  static int moment(CompoundTag n) {
    // Missing a visit or skipping the personal question shouldn't skip or repeat a story.
    int visits = n.contains("turn") ? n.getInt("turn") : n.getInt("meals");
    int index = draw(n, "bond", 29, n.getInt("moments") - visits) * 11 % 29;
    return index + 1;
  }

  static String momentKey(CompoundTag n, int scene, String field) {
    if (scene > 5) return "wayfare.bag.moment." + (scene - 6) + "." + field;
    return "wayfare.moment." + n.getString("kind") + "." + scene + "." + field;
  }
}

package iron.wayfare;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.pixeldreamstudios.rpgdialogue.dialogue.DialogueCondition;
import net.pixeldreamstudios.rpgdialogue.dialogue.DialogueContext;

/** All choices, follow-ups and introductions come from the cook's own visit. */
final class Rapport {
  record Bond(int minimum) implements DialogueCondition {
    static final MapCodec<Bond> CODEC =
        Codec.intRange(3, 5).xmap(Bond::new, Bond::minimum).fieldOf("minimum");

    public MapCodec<Bond> codec() {
      return CODEC;
    }

    public boolean test(DialogueContext ctx) {
      return ctx.target() instanceof Mob m
          && Visits.owns(ctx.player(), m)
          && Visits.waiting(m)
          && available(m, minimum);
    }
  }

  static boolean available(Mob m, int minimum) {
    var n = Visits.data(m);
    if (n.getInt("feeling") < 0 || (minimum == 3 && n.getInt("memory") > 0 && !n.getBoolean("memoryRead"))) return false;
    if (n.getBoolean("social")) return false;
    if (!Visits.guest(m))
      return minimum == 3; // Owned pets can share quiet moments but never invite a party.
    return Regulars.rank(n) >= minimum && (minimum != 5 || !n.getBoolean("invited"));
  }

  static boolean animal(CompoundTag n) {
    return !Menu.PEOPLE.contains(n.getString("kind"));
  }

  static Component species(CompoundTag n, String part, Object... args) {
    return Component.translatable("wayfare.visit." + n.getString("kind") + "." + part, args);
  }

  static Component arrival(Mob m) {
    var n = Visits.data(m);
    if (!Voice.personal(n, "greet", 0)) return Talk.voice(m, "greet");
    return Component.translatable("wayfare.arrive." + Regulars.rank(n), n.getString("name"));
  }

  static Component patience(CompoundTag n, int credit, int variant) {
    String mood = n.getString("mood");
    if (!Visits.MOODS.contains(mood)) mood = "curious";
    String key =
        "wayfare.patience."
            + mood
            + "."
            + (Regulars.rank(n) >= 5 ? "close." : "guest.")
            + (credit < 0 ? "late." : "slow.");
    return Component.translatable(key + Voice.draw(n, key, 2, variant));
  }

  static Component order(Mob m) {
    var n = Visits.data(m);
    var dish = Talk.dish(m);
    int rank = Regulars.rank(n);
    if (n.getInt("feeling") < 0)
      return Component.empty().append(Talk.voice(m, "huff")).append("\n").append(dish);
    int credit = Patience.credit(n, m.level().getGameTime());
    if (credit <= 0)
      return Component.empty().append(patience(n, credit, 1)).append("\n").append(dish);
    if (n.getBoolean("quiet"))
      return Component.empty().append(Company.tone(n, "near")).append("\n").append(dish);
    if (n.getBoolean("accepted") || n.getBoolean("changed") || n.getBoolean("greeted")) {
      if (n.getBoolean("apology") || n.getBoolean("heard") || !Voice.personal(n, "remind", 0))
        return Voice.ask(n, "remind", dish);
      if (!n.getBoolean("accepted") && !n.getBoolean("changed"))
        return Component.translatable("wayfare.again." + n.getString("mood"), dish);
      return species(n, "remind", dish);
    }
    if (n.contains("sentBy")) {
      String from = n.getString("sentBy");
      String group = n.contains("company") ? "together" : "solo";
      if (!Voice.personal(n, "recommend", 0))
        return Component.translatable(
            "wayfare.sentby." + group + "." + n.getString("mood"), from, dish);
      return Component.empty()
          .append(Voice.pick(n, "recommend", from))
          .append(" ")
          .append(Voice.ask(n, "ask", dish));
    }
    if (n.getBoolean("brought")) {
      if (Voice.personal(n, "company", 0))
        return Component.translatable(
            "wayfare.brought." + n.getInt("partySize"), n.getString("company"), dish);
      return Component.empty()
          .append(Voice.pick(n, "company", n.getString("company")))
          .append(" ")
          .append(Voice.ask(n, "ask", dish));
    }
    if (!Visits.guest(m))
      return Voice.personal(n, "ask", 0) ? species(n, "home", dish) : Company.tone(n, "request", dish);
    if (rank == Regulars.FAVORITE && n.getString("kind").equals("cat")
        && n.getString("mood").equals("shy") && !n.getBoolean("homecoming")) {
      n.putBoolean("homecoming", true);
      return Component.translatable("wayfare.catHomecoming", dish);
    }
    if (n.getBoolean("recentRequest")) return Tastes.words(n, "fresh", dish);
    if (n.getBoolean("usual") && rank >= 1) return Tastes.words(n, "usual", dish);
    if (n.getBoolean("away") && rank >= 1)
      return Component.empty().append(Company.tone(n, "away")).append("\n").append(dish);
    if (n.getBoolean("quietLast") && rank >= 2)
      return Component.empty().append(Company.tone(n, "again")).append("\n").append(dish);
    int turn = Voice.draw(n, "order", 9, 0);
    if (turn < 3) return Voice.request(n, dish);
    if (turn < 6) {
      String prefix = "wayfare.simple." + n.getString("mood") + ".";
      return Component.empty().append(Component.translatable(
          Voice.flavor(n, rank == 0 ? "new" : rank < 3 ? "known" : "close")))
          .append("\n").append(Component.translatable(prefix + Voice.draw(n, "simple", 4, 0), dish));
    }
    if (rank >= 5 && n.getBoolean("usual") && n.getInt("meals") % 2 == 0)
      return species(n, "usual", dish);
    if (rank >= 5 && n.getInt("meals") % 3 == 0)
      return Component.translatable("wayfare.welcome." + n.getString("mood") + "." + rank, dish);
    return species(n, "hello" + rank, dish);
  }

  static Component thanks(Mob m) {
    var n = Visits.data(m);
    if (!Visits.guest(m))
      return Voice.personal(n, "thanks", 0)
          ? species(n, "petThanks")
          : Component.translatable("wayfare.visit.pet.return" + Voice.draw(n, "petThanks", 3, 0));
    return AfterMeal.thanks(m);
  }

  static Component voice(CompoundTag n, String part) {
    if (animal(n) || Regulars.rank(n) >= 3) {
      switch (part) {
        case "wait", "follow", "stay", "happy", "timeout", "missing", "no", "call" -> {
          return species(n, part);
        }
      }
    }
    return null;
  }

  // The last digit identifies the player's reply. The tens digit selects the scene.
  private static int scene(CompoundTag n) {
    if (n.contains("momentChoice")) return n.getInt("momentChoice") / 10;
    return Voice.moment(n);
  }

  private static Component line(CompoundTag n, int scene, String part) {
    return Component.translatable(Voice.momentKey(n, scene, part));
  }

  static Component moment(Mob m, String field) {
    var n = Visits.data(m);
    if (field.equals("answer")) field = "answer" + n.getInt("momentChoice") % 10;
    if (field.equals("label") && n.contains("momentChoice"))
      return Component.translatable("wayfare.shared");
    return line(n, scene(n), field);
  }

  static Component story(Mob m, boolean label) {
    var n = Visits.data(m);
    int previous = n.getInt("memory");
    if (previous > 0) {
      int scene = previous / 10;
      String part = label ? "later" : "later" + previous % 10;
      // An old save may still be waiting for the other half of a retired story.
      if (n.getBoolean("earlyMemory")) {
        String past = scene <= 5 ? n.getString("kind") + scene : "shared" + (scene - 5);
        switch (past) {
          case "wolf4",
              "villager4",
              "traveler5",
              "shared4",
              "shared7",
              "shared13",
              "shared14",
              "shared16",
              "shared18",
              "shared19",
              "shared21",
              "shared23" -> {
            return Component.translatable("wayfare.earlier." + past + "." + part);
          }
        }
      }
      if (n.getBoolean("priorStory") && scene <= 5) {
        var past = n.getString("kind") + scene;
        if (past.equals("zombie1")
            || past.equals("skeleton1")
            || past.equals("skeleton2")
            || past.equals("creeper2"))
          return Component.translatable("wayfare.prior." + past + "." + part);
      }
      return line(n, scene, part);
    }
    int rank = Regulars.rank(n);
    if (!Visits.guest(m) || !Voice.personal(n, "topic", 0))
      return Component.translatable(Voice.topic(n, label));
    if (label) return Component.translatable("wayfare.topic." + rank);
    if (rank == 0)
      return Component.translatable(
          "wayfare.story." + n.getString("kind") + "." + n.getString("mood"));
    return Component.translatable("wayfare.catchup." + n.getString("mood") + "." + rank);
  }

  static void share(ServerPlayer p, Mob m, int reply) {
    if (!available(m, 3)) {
      Conversation.page(p, m, "order");
      return;
    }
    var n = Visits.data(m);
    if (reply > 0 && !n.contains("momentChoice")) {
      n.putInt("momentChoice", scene(n) * 10 + reply);
      Conversation.heart(m);
    }
    Conversation.page(p, m, n.contains("momentChoice") ? "shared" : "moment");
  }

  static void invite(ServerPlayer p, Mob m) {
    if (!available(m, 5)) {
      Conversation.page(p, m, "order");
      return;
    }
    Visits.data(m).putBoolean("invited", true);
    Conversation.page(p, m, "invited");
  }
}

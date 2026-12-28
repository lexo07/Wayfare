package iron.wayfare;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/** Optional conversation beside the order. The guest can listen as well as talk. */
final class Company {
  private Company() {}

  static final List<String> FEELINGS = List.of("worn", "good", "miss", "worry", "small");

  static Component tone(CompoundTag n, String part, Object... args) {
    String voice = n.getString("mood");
    if (!Visits.MOODS.contains(voice)) voice = "neighborly";
    String key = "wayfare.company." + voice + "." + part + ".";
    return Component.translatable(key + Voice.draw(n, key, 3, 0), args);
  }

  static void prepare(CompoundTag n) {
    // A third companion can have a different story with the leader. Resolve an existing
    // disagreement before starting another one, even if they came back on their own.
    if (n.contains("company") && !n.contains("companion")) {
      var pair = new CompoundTag();
      String other = n.getString("company");
      boolean first = n.getBoolean("leader");
      String key = first ? n.getString("name") + "/" + other : other + "/" + n.getString("name");
      pair.putString("name", other);
      pair.putInt("story", Math.floorMod(key.hashCode() + n.getInt("partyDay"), PairDeck.ORIGINAL));
      pair.putString("side", first ? "a" : "b");
      n.put("companion", pair);
    }
    if (n.contains("companion")) n.putInt("pairStage", n.getCompound("companion").getInt("stage"));
  }

  static boolean available(CompoundTag n, String event) {
    if (n.getInt("feeling") < 0) return false;
    return switch (event) {
      case "passHello" -> n.contains("greeting") && !n.getBoolean("passed");
      case "news" -> n.contains("otherFriend") && !n.contains("heardNews");
      case "newsSeen" -> n.contains("otherFriend") && n.getBoolean("seenFriend") && !n.contains("heardNews");
      case "friend" -> n.contains("companion") && !n.getBoolean("pairRead");
      case "listen" -> !n.contains("disclosed");
      case "check" -> FEELINGS.contains(n.getString("checkBack")) && !n.contains("checkAnswer");
      case "personal" -> n.getBoolean("home") || Regulars.rank(n) >= 3;
      case "peace" -> n.contains("misunderstanding") && !n.getBoolean("madePeace");
      case "absence" -> n.getBoolean("away") && !n.getBoolean("reunion");
      case "frog" -> n.getBoolean("away") && n.getString("oldJoke").equals("frog");
      case "meal" -> n.contains("lastMeal") && !n.getString("lastMeal").equals(n.getString("item"))
          && Cookbook.item(n.getString("lastMeal")) != net.minecraft.world.item.Items.AIR;
      default -> false;
    };
  }

  static Component pairLine(CompoundTag n, String field) {
    var pair = n.getCompound(field.equals("friendLabel") || !n.contains("heardPair") ? "companion" : "heardPair");
    int stage = pair.getInt("stage");
    String part = switch (field) {
      case "friendLabel" -> "topic";
      case "friendStory" -> pair.getString("side");
      case "friendQuestion" -> "question" + pair.getString("side");
      default -> "reply" + pair.getString("side");
    };
    return Component.translatable("wayfare.friends." + pair.getInt("story")
        + "." + stage + "." + part, pair.getString("name"));
  }

  static Component line(Mob m, String field) {
    var n = Visits.data(m);
    return switch (field) {
      case "companyLabel" -> Component.translatable(n.getInt("meals") == 0 && !n.getBoolean("home")
          && !n.contains("sentBy") && !n.contains("company") ? "wayfare.broughtYou" : "wayfare.choice.company");
      case "friendLabel", "friendStory", "friendQuestion", "friendReply" -> pairLine(n, field);
      case "listening" -> tone(n, n.getString("disclosed"));
      case "listen" -> tone(n, "listen");
      case "company" -> {
        if (n.getBoolean("quiet")) yield tone(n, "near");
        if (n.getBoolean("home")) yield tone(n, "pet");
        if (n.getInt("meals") == 0 && !n.contains("sentBy") && !n.contains("company"))
          yield Component.translatable("wayfare.story." + n.getString("kind") + "." + n.getString("mood"));
        yield available(n, "personal") ? tone(n, "close") : tone(n, "hello");
      }
      case "reunion" -> available(n, "frog") ? Component.translatable("wayfare.company.frogReturn")
          : n.getString("kind").equals("traveler") && n.getString("mood").equals("dry")
              ? Component.translatable("wayfare.longWay") : tone(n, "return");
      case "delayed" -> {
        boolean last = Patience.credit(n, m.level().getGameTime()) < 0;
        boolean baker = n.getString("kind").equals("villager") && n.getString("mood").equals("neighborly");
        yield Component.translatable(baker ? "wayfare.late.bread." + (last ? "last" : "slow")
            : "wayfare.late." + n.getString("mood") + "." + (last ? "last" : "slow"));
      }
      case "frog" -> Component.translatable("wayfare.company.frog");
      case "peace" -> tone(n, n.getString("misunderstanding"));
      case "quietReply" -> tone(n, n.getBoolean("quiet") ? "quiet" : "welcome");
      case "check", "check1", "check2", "checking" -> {
        String part = field.equals("checking") ? "answer" + n.getInt("checkAnswer") : field;
        yield Component.translatable("wayfare.check." + n.getString("checkBack") + "."
            + (field.equals("check1") || field.equals("check2") ? "cook" : n.getString("mood")) + "." + part);
      }
      case "mealLabel" -> Component.translatable("wayfare.mealLabel",
          Cookbook.item(n.getString("lastMeal")).getDescription());
      case "meal" -> tone(n, "meal");
      default -> Component.empty();
    };
  }

  static void respond(ServerPlayer p, Mob m, String choice) {
    var n = Visits.data(m);
    if (n.getInt("feeling") < 0 && !choice.equals("silence") && !choice.equals("speak")) {
      Conversation.page(p, m, "order");
      return;
    }
    String page = "company";
    if (FEELINGS.contains(choice)) {
      if (!n.contains("disclosed") && (!Set.of("miss","worry").contains(choice) || available(n, "personal")))
        n.putString("disclosed", choice);
      if (n.contains("disclosed")) page = "listening";
    } else switch (choice) {
      case "silence", "speak" -> {
        n.putBoolean("quiet", choice.equals("silence"));
        n.putLong("speak", m.level().getGameTime() + 200);
        page = "quiet";
      }
      case "check1", "check2" -> {
        if (available(n, "check")) {
          n.putInt("checkAnswer", choice.equals("check1") ? 1 : 2);
          page = "checking";
        }
      }
      case "friend" -> {
        if (available(n, "friend")) {
          Relationships.hear(p, n);
          page = "friend";
        }
      }
      case "passHello" -> {
        if (available(n, choice)) {
          Relationships.deliver(p, n);
          page = "pass_hello";
        }
      }
      case "newsSeen", "newsHello" -> {
        boolean seen = choice.equals("newsSeen");
        if (available(n, seen ? "newsSeen" : "news")) {
          n.putBoolean("heardNews", seen);
          if (!seen) Relationships.sendRegards(p, n);
          page = "news_answer";
        }
      }
      case "reunion" -> {
        n.putBoolean("reunion", true);
        page = "reunion";
      }
      case "delayed" -> {
        if (!n.getBoolean("acknowledged") && Patience.credit(n, m.level().getGameTime()) <= 0) {
          n.putBoolean("acknowledged", true);
          page = "delayed";
        }
      }
      case "peace" -> {
        n.putBoolean("madePeace", true);
        page = "peace";
      }
      case "memory" -> {
        n.putBoolean("memoryRead", true);
        page = "story";
      }
    }
    Conversation.page(p, m, page);
  }

  static void remember(CompoundTag n, CompoundTag record) {
    record.putInt("visits", n.getInt("turn") + 1);
    if (n.getBoolean("homecoming")) record.putBoolean("homecoming", true);
    if (n.getBoolean("memoryRead")) record.remove("memory");
    if (n.contains("momentChoice")) {
      record.putInt("moments", n.getInt("moments") + 1);
      record.putInt("storyVersion", 2);
      record.putInt("memory", n.getInt("momentChoice"));
    }
    if (n.contains("disclosed")) record.putString("checkBack", n.getString("disclosed"));
    else if (n.contains("checkAnswer")) record.remove("checkBack");
    if (n.getBoolean("pairRead") && !n.getCompound("companion").contains("tie")) {
      var pair = n.getCompound("companion").copy();
      int stage = n.getInt("pairStage") + 1;
      if (stage == 3) record.remove("companion");
      else {
        pair.putInt("stage", stage);
        record.put("companion", pair);
      }
    }
    if (n.getBoolean("madePeace") || n.getBoolean("apology")) record.remove("misunderstanding");
    if (n.getInt("feeling") < 0) record.putString("misunderstanding", "hurt");
    else if (n.getBoolean("leftUpset"))
      record.putString("misunderstanding", "sorry");
  }
}

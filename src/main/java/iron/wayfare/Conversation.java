package iron.wayfare;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.*;
import net.pixeldreamstudios.rpgdialogue.dialogue.DialogueManager;

final class Conversation {
  static void page(ServerPlayer p, Mob m, String page) {
    DialogueManager.open(p, Wayfare.id(page), m);
  }

  static void heart(Mob m) {
    if (m.level() instanceof net.minecraft.server.level.ServerLevel l)
      l.sendParticles(
          ParticleTypes.HEART, m.getX(), m.getEyeY() + .12, m.getZ(), 1, .1, .06, .1, .02);
  }

  static boolean gentle(Mob m) {
    return Visits.data(m).getInt("feeling") > 0;
  }

  static boolean touchy(Mob m) {
    var n = Visits.data(m);
    return n.getInt("feeling") < 0 || (!gentle(m) && n.getString("mood").equals("rude"));
  }

  static String tale(Mob m) {
    var n = Visits.data(m);
    return Voice.chat(n);
  }

  static Component reply(Mob m) {
    var n = Visits.data(m);
    int answer = n.getInt("reply");
    var body = Component.empty();
    if (n.getBoolean("counterReply"))
      body.append(Talk.voice(m, n.getBoolean("changed") ? "agree" : "firm"));
    else if (n.getBoolean("apology")) body.append(Talk.voice(m, "forgive"));
    else if (n.getBoolean("heard")) body.append(TableTalk.part(n, "ending"));
    else body.append(Component.translatable(tale(m) + "reply" + answer));
    // Let the visitor finish the story. Order changes have a separate, factual line.
    boolean revised = n.getBoolean("revisedAfterChat");
    if (n.getBoolean("changed")
        || n.getBoolean("counterReply")
        || Talk.servings(m) > 1
        || revised) {
      body.append("\n");
      if (revised)
        body.append(
            Component.translatable(
                n.getBoolean("apology") ? "wayfare.order.confirmed" : "wayfare.order.revised"));
      body.append(Talk.dish(m));
    }
    return body;
  }

  static Item alternative(ServerPlayer p, Mob m) {
    var n = Visits.data(m);
    var id = ResourceLocation.tryParse(n.getString("alternative"));
    if (id != null) {
      var food = BuiltInRegistries.ITEM.get(id);
      if (Pantry.foods.contains(food)
          && food.isEnabled(p.level().enabledFeatures())
          && Menu.fits(n.getString("kind"), food)) return food;
    }
    Item food = Menu.alternative(p, m);
    n.putString("alternative", BuiltInRegistries.ITEM.getKey(food).toString());
    return food;
  }

  static boolean swap(ServerPlayer p, Mob m) {
    var n = Visits.data(m);
    Item other = alternative(p, m);
    if (other == Menu.dish(m)) return false;
    n.putString("item", BuiltInRegistries.ITEM.getKey(other).toString());
    if (Visits.guest(m)) Menu.remember(p, other);
    n.remove("usual");
    n.remove("craving");
    n.putBoolean("changed", true);
    n.putInt("portions", 1);
    return true;
  }

  static boolean offended(Mob m, int answer) {
    var n = Visits.data(m);
    if (answer != 2) return answer == 3;
    if (!Visits.guest(m) || Regulars.rank(n) >= 3 || !Voice.teasing(n)) return false;
    return switch (n.getString("mood")) {
      case "shy", "rude" -> true;
      case "grand" -> m.getRandom().nextBoolean();
      default -> false;
    };
  }

  static void respond(ServerPlayer p, Mob m, int answer) {
    var n = Visits.data(m);
    if (!n.contains("reply")) {
      n.putInt("reply", answer);
      n.remove("counterReply");
      n.putInt("feeling", offended(m, answer) ? -1 : 1);
      if (gentle(m)) heart(m);
      else if (answer == 3
          && Visits.guest(m)
          && n.getString("mood").equals("rude")
          && !Regulars.friends(m)
          && !n.getBoolean("accepted")
          && !n.getBoolean("bargain")
          && !n.getBoolean("changed")
          && m.getRandom().nextInt(4) == 0) {
        // Only a deliberate snub can change an impatient stranger's unaccepted order.
        if (m.getRandom().nextBoolean() || !swap(p, m)) n.putInt("portions", 2);
        n.putBoolean("revisedAfterChat", true);
      }
    }
    reaction(p, m);
  }

  static void reaction(ServerPlayer p, Mob m) {
    Chits.update(p, m);
    page(p, m, Visits.data(m).getInt("feeling") < 0 ? "hurt" : "reaction");
  }

  static void bargain(ServerPlayer p, Mob m) {
    var n = Visits.data(m);
    if (n.getBoolean("accepted")
        || n.getBoolean("bargain")
        || n.getBoolean("changed")
        || Talk.servings(m) > 1) {
      page(p, m, "order");
      return;
    }
    n.putBoolean("bargain", true);
    n.putBoolean("counterReply", true);
    int odds =
        gentle(m)
            ? 100
            : touchy(m)
                ? 25
                : switch (n.getString("mood")) {
                  case "curious", "neighborly" -> 100;
                  case "grand" -> 50;
                  default -> 75;
                };
    if (m.getRandom().nextInt(100) < odds) swap(p, m);
    reaction(p, m);
  }

  static void apologize(ServerPlayer p, Mob m) {
    var n = Visits.data(m);
    if (n.getInt("feeling") < 0) {
      n.remove("counterReply");
      n.putBoolean("apology", true);
      n.putInt("feeling", 1);
      n.putInt("portions", 1);
    }
    reaction(p, m);
  }

  static void decline(ServerPlayer p, Mob m, boolean soldOut) {
    var n = Visits.data(m);
    int risk = Wayfare.RUDE.get();
    boolean canAttack =
        Visits.guest(m)
            && !Regulars.friends(m)
            && !p.isCreative()
            && m.level().getDifficulty() != Difficulty.PEACEFUL;
    if (soldOut) {
      if (gentle(m)) risk = 0;
      else if (touchy(m)) risk = n.getInt("feeling") < 0 ? risk : risk / 2;
      else risk = risk / 12;
    } else if (!touchy(m)) risk = 0;
    int roll = m.getRandom().nextInt(100);
    boolean angry = canAttack && roll < risk;
    boolean friend = Regulars.friends(m);
    Regulars.missed(p, m);
    Visits.finish(p, m, angry);
    if (friend) {
      Visits.say(m, Talk.voice(m, "no"), false);
      return;
    }
    if (!soldOut || angry) {
      Visits.say(m, Talk.voice(m, angry ? "angry" : "no"), angry);
      return;
    }
    String response =
        gentle(m) || !Visits.guest(m)
            ? "kindbye"
            : roll < (touchy(m) ? 72 : 13)
                ? "sourbye"
                : roll < (touchy(m) ? 93 : 43) ? "plainbye" : "kindbye";
    Visits.say(m, Talk.voice(m, response), false);
  }

  // Keep the most recent conversations per player. Never replace the villager's trades
  // or give another player somebody else's answer.
  static final String MEM = "wayfare:neighbors";

  static String key(Villager v) {
    return v.getUUID().toString();
  }

  static int prior(ServerPlayer p, Villager v) {
    var value = p.getPersistentData().getCompound(MEM).getCompound(key(v));
    if (!Talk.job(v).equals(value.getString("job"))) return 0;
    return value.getInt("answer");
  }

  static Component neighbor(ServerPlayer p, Villager v, String field) {
    String path = "wayfare.neighbor." + Talk.job(v) + ".";
    int answer = prior(p, v);
    if (field.equals("topic"))
      return Component.literal(answer == 0 ? "What's on your mind?" : "How did it turn out?");
    if (field.equals("then") || field.equals("reply"))
      return Component.translatable(path + field + answer);
    return Component.translatable(path + field);
  }

  static void visit(ServerPlayer p, Villager v, String action) {
    int last = prior(p, v);
    if (action.equals("localchat")) {
      page(p, v, last == 0 ? "neighbor" : "followup");
      return;
    }
    if (action.equals("localreset")) {
      p.getPersistentData().getCompound(MEM).remove(key(v));
      page(p, v, "neighbor");
      return;
    }
    if (last != 0) {
      page(p, v, "followup");
      return;
    }
    int answer =
        switch (action) {
          case "local1" -> 1;
          case "local2" -> 2;
          case "local3" -> 3;
          default -> 0;
        };
    if (answer == 0) return;
    var memories = p.getPersistentData().getCompound(MEM);
    if (memories.size() >= 32)
      memories.getAllKeys().stream()
          .min(java.util.Comparator.comparingLong(k -> memories.getCompound(k).getLong("when")))
          .ifPresent(memories::remove);
    var val = new CompoundTag();
    val.putInt("answer", answer);
    val.putLong("when", p.level().getGameTime());
    val.putString("job", Talk.job(v));
    memories.put(key(v), val);
    p.getPersistentData().put(MEM, memories);
    if (answer == 1) heart(v);
    page(p, v, "localreply");
  }
}

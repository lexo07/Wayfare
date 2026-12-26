package iron.wayfare;

import com.mojang.serialization.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.*;
import net.pixeldreamstudios.rpgdialogue.dialogue.*;

public final class Talk {
  static void register() {
    DialogueCondition.register(Wayfare.id("bond"), Rapport.Bond.CODEC);
    DialogueCondition.register(Wayfare.id("conversation"), TableTalk.Available.CODEC);
    DialogueValue.register(Wayfare.id("line"), Line.CODEC);
    DialogueAction.register(Wayfare.id("respond"), Answer.CODEC);
  }

  static Component voice(Mob m, String part) {
    var n = Visits.data(m);
    return Voice.action(n, part, 0);
  }

  static int servings(Mob m) {
    return Visits.data(m).getInt("portions") == 2 ? 2 : 1;
  }

  static Component dish(Mob m) {
    return Component.literal(servings(m) == 2 ? "2 × " : "")
        .append(Menu.dish(m).getDescription())
        .withStyle(ChatFormatting.GOLD);
  }

  static Component call(Mob m, int i) {
    var n = Visits.data(m);
    // A greeting or browsing the menu isn't a promise to cook anything yet.
    if (!n.getBoolean("accepted") && !n.getBoolean("guided") && n.getInt("feeling") == 0) {
      if (i % 3 == 0) return i == 0 ? Voice.action(n, "call", 0)
          : Component.translatable(Voice.key(n, "hungry", i / 3), dish(m));
      if (i % 3 == 1) return !discussed(n)
          ? Component.translatable(Voice.tone(n, "ask", i / 3), dish(m))
          : Component.translatable(Voice.tone(n, "remind", i / 3), dish(m));
      String prefix = "wayfare.waiting." + n.getString("kind") + ".";
      return Component.translatable(prefix + Voice.draw(n, "waiting", 3, i / 3));
    }
    String event =
        n.getBoolean("follow")
            ? "follow"
            : n.contains("stay")
                ? "stay"
                : n.getInt("feeling") < 0 ? "huff" : Conversation.gentle(m) ? "happy" : "wait";
    return Voice.action(n, event, Math.max(1, i - n.getInt("answeredAt") + 1));
  }

  static boolean discussed(net.minecraft.nbt.CompoundTag n) {
    return n.getBoolean("greeted")
        || n.getBoolean("accepted")
        || n.getBoolean("guided")
        || n.getBoolean("changed")
        || n.getBoolean("bargain")
        || n.contains("reply");
  }

  static String job(Villager v) {
    var key = BuiltInRegistries.VILLAGER_PROFESSION.getKey(v.getVillagerData().getProfession());
    return key.getNamespace().equals("minecraft") ? key.getPath() : "none";
  }

  static Component order(Mob m) {
    return Rapport.order(m);
  }

  public record Line(String part) implements DialogueValue {
    static final MapCodec<Line> CODEC = Codec.STRING.xmap(Line::new, Line::part).fieldOf("part");

    public MapCodec<Line> codec() {
      return CODEC;
    }

    public Component resolve(DialogueContext ctx) {
      if (!(ctx.target() instanceof Mob m)) return Component.empty();
      var p = ctx.player();
      if (m instanceof Villager v && !Visits.guest(m)) {
        if (part.equals("village")) {
          var mem = v.getPersistentData();
          int i =
              mem.contains("wayfare:story")
                  ? (mem.getInt("wayfare:story") + 1) % 12
                  : v.getRandom().nextInt(12);
          mem.putInt("wayfare:story", i);
          return Component.translatable("wayfare.village." + job(v) + "." + i);
        }
        return Conversation.neighbor(p, v, part);
      }
      if (!Visits.owns(p, m) || (Visits.waiting(m) && !Menu.ensure(p, m))) return Component.empty();
      var n = Visits.data(m);
      boolean pet = !Visits.guest(m);
      return switch (part) {
        case "dish" -> dish(m);
        case "story", "topic" -> Rapport.story(m, part.equals("topic"));
        case "label", "prompt", "pick1", "pick2", "answer" -> Rapport.moment(m, part);
        case "invite" ->
            Voice.personal(n, "invite", 0) ? Rapport.species(n, "invite") : voice(m, "invite");
        case "chat", "choice1", "choice2", "choice3" ->
            Component.translatable(Conversation.tale(m) + part);
        case "chatLabel" -> n.contains("reply") ? Component.translatable("wayfare.resume")
            : n.getBoolean("tableTalk") ? Component.translatable(TableTalk.episode(n) + "topic")
            : Component.literal("How's it going?");
        case "followup", "ending", "later", "return" -> TableTalk.part(n, part);
        case "reply" -> Conversation.reply(m);
        case "pay" ->
            pet
                ? Voice.pick(n, "petpay")
                : Component.empty()
                    .append(
                        Voice.personal(n, "pay", 0)
                            ? Component.translatable("wayfare.gift." + n.getString("kind"))
                            : voice(m, "pay"))
                    .append("\n")
                    .append(Payment.describe(m));
        case "order" -> {
          Component request = order(m);
          n.putBoolean("greeted", true);
          yield request;
        }
        case "taste" -> AfterMeal.taste(m);
        case "parting" -> AfterMeal.sendOff(m, false);
        case "farewell" -> AfterMeal.sendOff(m, true);
        case "goodbye" -> AfterMeal.goodbye(m);
        case "directions" ->
            Component.empty().append(voice(m, "wait")).append("\n").append(dish(m));
        case "trade" ->
            n.getBoolean("accepted")
                    || n.getBoolean("bargain")
                    || n.getBoolean("changed")
                    || servings(m) > 1
                ? Component.literal("Let's stick with that.")
                : Voice.pick(n, "trade", Conversation.alternative(p, m).getDescription());
        case "missing" ->
            Component.empty().append(voice(m, "missing")).append("\n").append(dish(m));
        case "thanks" -> {
          MutableComponent text = Component.empty().append(Rapport.thanks(m));
          if (!pet) text.append("\n").append(Payment.describe(m));
          yield text;
        }
        default -> voice(m, part);
      };
    }
  }

  static void guide(ServerPlayer p, Mob m, boolean stay) {
    var n = Visits.data(m);
    if (Visits.guest(m)) {
      n.remove("repath");
      n.remove("stand");
      n.remove("seat");
      n.remove("stay");
      n.putBoolean("follow", !stay);
      if (stay) {
        n.putBoolean("stay", true);
        n.putDouble("sx", m.getX());
        n.putDouble("sy", m.getY());
        n.putDouble("sz", m.getZ());
      }
      m.getNavigation().stop();
      m.setZza(0);
      if (!n.getBoolean("guided") && !n.getBoolean("accepted")) {
        n.putBoolean("guided", true);
        n.putLong("until", p.level().getGameTime() + Wayfare.WAIT.get() * 20L);
      }
    } else if (m instanceof TamableAnimal pet) {
      pet.setOrderedToSit(stay);
      pet.getNavigation().stop();
    }
    n.putLong("speak", Math.max(n.getLong("speak"), m.level().getGameTime() + 125));
    n.putInt("answeredAt", n.getInt("calls"));
    Chits.issue(p, m);
    Visits.say(m, voice(m, stay ? "stay" : "follow"), false);
  }

  public record Answer(String choice) implements DialogueAction {
    static final MapCodec<Answer> CODEC =
        Codec.STRING.xmap(Answer::new, Answer::choice).fieldOf("choice");

    public MapCodec<Answer> codec() {
      return CODEC;
    }

    public boolean opensScreen() {
      return switch (choice) {
        case "accept", "refuse", "sorry", "follow", "stay", "give" -> false;
        default -> true;
      };
    }

    public void run(DialogueContext ctx) {
      ServerPlayer p = ctx.player();
      if (!(ctx.target() instanceof Mob m)
          || !m.isAlive()
          || !p.isAlive()
          || p.isSpectator()
          || p.level() != m.level()
          || p.distanceToSqr(m) > 36
          || !p.hasLineOfSight(m)) return;
      if (m instanceof Villager v && !Visits.guest(m) && choice.startsWith("local")) {
        Conversation.visit(p, v, choice);
        return;
      }
      if (!Visits.owns(p, m) || !Visits.waiting(m) || !Menu.ensure(p, m)) return;
      var n = Visits.data(m);
      boolean visitor = Visits.guest(m);
      switch (choice) {
        case "more" -> TableTalk.next(p, m);
        case "moment" -> Rapport.share(p, m, 0);
        case "pick1", "pick2" -> Rapport.share(p, m, choice.equals("pick1") ? 1 : 2);
        case "invite" -> Rapport.invite(p, m);
        case "chat" -> {
          if (n.contains("reply")) Conversation.reaction(p, m);
          else Conversation.page(p, m, "chat");
        }
        case "warm", "joke", "brusque" ->
            Conversation.respond(p, m, choice.equals("warm") ? 1 : choice.equals("joke") ? 2 : 3);
        case "apology" -> Conversation.apologize(p, m);
        case "bargain" -> Conversation.bargain(p, m);
        case "follow", "stay" -> guide(p, m, choice.equals("stay"));
        case "accept" -> {
          if (!n.getBoolean("accepted")) {
            n.putBoolean("accepted", true);
            n.putInt("answeredAt", n.getInt("calls"));
            if (visitor) Patience.start(p, m);
            else n.putLong("until", p.level().getGameTime() + Wayfare.WAIT.get() * 20L);
          }
          Chits.issue(p, m);
          int credit = Patience.credit(n, m.level().getGameTime());
          n.putLong("speak", Math.max(n.getLong("speak"), m.level().getGameTime() + 125));
          Visits.say(m, credit <= 0 ? Rapport.patience(n, credit, 0)
              : voice(m, n.getInt("feeling") < 0 ? "huff" : "wait"), false);
          p.displayClientMessage(Component.translatable("wayfare.remember", dish(m)), true);
        }
        case "refuse", "sorry" -> Conversation.decline(p, m, choice.equals("sorry"));
        case "give" -> {
          Item dish = Menu.dish(m);
          if (n.getBoolean("serving") || Eating.busy(p)) return;
          n.putBoolean("serving", true);
          if (!Menu.serve(p, dish, servings(m))) {
            n.remove("serving");
            Conversation.page(p, m, "missing");
            return;
          }
          Visits.finish(p, m, false);
          if (visitor) {
            Payment.pay(p, m);
          } else {
            m.heal(4);
            Conversation.heart(m);
          }
          Eating.begin(p, m);
        }
      }
    }
  }
}

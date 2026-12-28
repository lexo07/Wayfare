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
    DialogueSpeakers.NAMING.register(Names::neighbor);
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
    if (!discussed(n)) {
      if (i % 3 == 0) return i == 0 ? Voice.action(n, "call", 0)
          : Component.translatable(Voice.key(n, "hungry", i / 3), dish(m));
      if (i % 3 == 1) return Component.translatable(Voice.tone(n, "ask", i / 3), dish(m));
      String prefix = "wayfare.waiting." + n.getString("kind") + ".";
      return Component.translatable(prefix + Voice.draw(n, "waiting", 3, i / 3));
    }
    // Following and staying are directions to acknowledge once, not ongoing chatter.
    int step = n.getInt("asides");
    n.putInt("asides", step + 1);
    if (n.getInt("feeling") < 0) return Voice.action(n, "huff", step + 1);
    if (step % 3 == 1 && !n.getBoolean("follow") && !n.getBoolean("guided"))
      return Component.translatable(Voice.key(n, "remind", step / 3), dish(m));
    String group = Regulars.friends(m) ? "friend" : "new";
    String start = "wayfare.aside." + n.getString("mood") + "." + group + ".";
    return Component.translatable(start + Voice.draw(n, start, 6,
        step - (n.getBoolean("guided") ? 0 : (step + 1) / 3)));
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
      Patience.reading(p, m);
      if (part.startsWith("memoryNote")) return Remembrance.line(p, m, part);
      if (part.startsWith("favor") && !Visits.guest(m)) return Errands.line(p, m, part);
      if (!Visits.guest(m) && GuardTalk.handles(m))
        return part.startsWith("watch") ? GuardTalk.line(p, m, part) : Neighbors.line(p, m, part);
      if (m instanceof Villager v && !Visits.guest(m)) {
        if (part.equals("village")) {
          Wayfare.mark(p, m);
          var mem = v.getPersistentData();
          int i =
              mem.contains("wayfare:story")
                  ? (mem.getInt("wayfare:story") + 1) % 12
                  : v.getRandom().nextInt(12);
          mem.putInt("wayfare:story", i);
          return Component.translatable("wayfare.village." + (v.isBaby() ? "young" : job(v)) + "." + i);
        }
        return Neighbors.line(p, v, part);
      }
      if (!Visits.owns(p, m) || (Visits.waiting(m) && !Menu.ensure(p, m))) return Component.empty();
      var n = Visits.data(m);
      boolean pet = !Visits.guest(m);
      return switch (part) {
        case "dish" -> dish(m);
        case "passHello", "heardHello", "newsAsk", "newsAbout", "newsAnswer" -> Relationships.news(p, n, part);
        case "tasteOffer", "tasteMemory", "tasteRecall", "tasteGive", "tasteLikes" -> Tastes.line(m, part);
        case "story", "topic" -> Rapport.story(m, part.equals("topic"));
        case "label", "prompt", "pick1", "pick2", "answer" -> Rapport.moment(m, part);
        case "invite" ->
            Voice.personal(n, "invite", 0) ? Rapport.species(n, "invite") : voice(m, "invite");
        case "chat", "choice1", "choice2", "choice3" -> TableTalk.line(m, part);
        case "chatLabel" -> n.contains("reply") ? Component.translatable("wayfare.resume")
            : n.getBoolean("tableTalk") ? TableTalk.line(m, "topic")
            : Component.translatable("wayfare.defaultTopic");
        case "paused", "resume", "resumed" -> TableTalk.resumed(n, part);
        case "replyTo1", "replyTo2", "response" -> TableTalk.chapterLine(n, part);
        case "followup", "ending", "later", "return" -> TableTalk.part(m, part);
        case "companyLabel", "company", "delayed", "friendLabel", "friendStory", "friendQuestion", "friendReply", "check",
            "check1", "check2", "checking", "listening", "listen", "peace", "reunion", "frog",
            "mealLabel", "meal", "quietReply" -> Company.line(m, part);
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
        case "backLabel" -> Component.translatable(n.getBoolean("social")
            ? "wayfare.dropin.back" : "wayfare.choice.order");
        case "snackAsk" -> Social.line(n, "take");
        case "snack" -> Social.line(n, "gift");
        case "snackThanks" -> Component.translatable("wayfare.dropin.thanks", n.getString("name"));
        case "welcome" -> Social.line(n, "welcome");
        case "order" -> {
          Component request = n.getBoolean("social") ? Social.greeting(n) : order(m);
          n.putBoolean("greeted", true);
          yield request;
        }
        case "taste" -> AfterMeal.taste(m);
        case "parting" -> AfterMeal.sendOff(m, false);
        case "farewell" -> AfterMeal.sendOff(m, true);
        case "goodbye" -> AfterMeal.goodbye(m);
        case "directions" ->
            Component.empty().append(voice(m, "wait")).append("\n").append(dish(m));
        case "trade" -> {
          if (n.getBoolean("accepted")
                    || n.getBoolean("bargain")
                    || n.getBoolean("changed")
                    || servings(m) > 1) yield Component.literal("Let's stick with that.");
          Item other = Conversation.alternative(p, m);
          yield Conversation.pieOffer(n) ? Component.translatable("wayfare.pieOffer")
              : Voice.pick(n, "trade", other.getDescription());
        }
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
    Chits.issue(p, m);
    if (stay && n.getString("kind").equals("wolf") && Voice.personal(n, "wolfWait", 0))
      Visits.say(m, Component.translatable("wayfare.wolfWait." + n.getString("mood")), false);
    else Visits.say(m, voice(m, stay ? "stay" : "follow"), false);
  }

  public record Answer(String choice) implements DialogueAction {
    static final MapCodec<Answer> CODEC =
        Codec.STRING.xmap(Answer::new, Answer::choice).fieldOf("choice");

    public MapCodec<Answer> codec() {
      return CODEC;
    }

    public boolean opensScreen() {
      return switch (choice) {
        case "accept", "refuse", "sorry", "follow", "stay", "give", "tasteGive", "socialBye", "socialStay" -> false;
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
      if (choice.startsWith("favor")) {
        Errands.respond(p, m, choice);
        return;
      }
      if (!Visits.guest(m) && GuardTalk.handles(m)) {
        if (choice.startsWith("local")) Neighbors.visit(p, m, choice);
        else if (choice.startsWith("watch")) GuardTalk.request(p, m, choice);
        return;
      }
      if (m instanceof Villager v && !Visits.guest(m) && choice.startsWith("local")) {
        Neighbors.visit(p, v, choice);
        return;
      }
      if (!Visits.owns(p, m) || !Visits.waiting(m) || !Menu.ensure(p, m)) return;
      var n = Visits.data(m);
      boolean visitor = Visits.guest(m);
      if (choice.startsWith("social")) {
        Social.respond(p, m, choice);
        return;
      }
      if (n.getBoolean("social") && Social.mealAction(choice)) return;
      switch (choice) {
        case "more" -> TableTalk.next(p, m);
        case "moment" -> Rapport.share(p, m, 0);
        case "pick1", "pick2" -> Rapport.share(p, m, choice.equals("pick1") ? 1 : 2);
        case "invite" -> Rapport.invite(p, m);
        case "chat" -> TableTalk.start(p, m);
        case "chapter1", "chapter2" -> TableTalk.continueChapter(p, m, choice.equals("chapter1") ? 1 : 2);
        case "resume" -> TableTalk.resume(p, m);
        case "recall" -> TableTalk.recall(p, m);
        case "worn", "good", "miss", "worry", "small", "silence", "speak", "check1", "check2",
            "friend", "passHello", "newsSeen", "newsHello", "reunion", "peace", "memory", "delayed" -> Company.respond(p, m, choice);
        case "warm", "joke", "brusque" ->
            Conversation.respond(p, m, choice.equals("warm") ? 1 : choice.equals("joke") ? 2 : 3);
        case "apology" -> Conversation.apologize(p, m);
        case "bargain" -> Conversation.bargain(p, m);
        case "follow", "stay" -> guide(p, m, choice.equals("stay"));
        case "accept" -> {
          if (!n.getBoolean("accepted")) {
            n.putBoolean("accepted", true);
            if (visitor) Patience.start(p, m);
            else n.putLong("until", p.level().getGameTime() + Wayfare.WAIT.get() * 20L);
          }
          Chits.issue(p, m);
          int credit = Patience.credit(n, m.level().getGameTime());
          n.putLong("speak", Math.max(n.getLong("speak"), m.level().getGameTime() + 125));
          if (!n.getBoolean("quiet"))
            Visits.say(m, credit <= 0 ? Rapport.patience(n, credit, 0)
                : voice(m, n.getInt("feeling") < 0 ? "huff" : "wait"), false);
          p.displayClientMessage(Component.translatable("wayfare.remember", dish(m)), true);
        }
        case "refuse", "sorry" -> Conversation.decline(p, m, choice.equals("sorry"));
        case "tasteMemory" -> {
          if (Tastes.available(p, m, choice)) {
            n.putLong("recalledDay", m.level().getGameTime());
            Conversation.page(p, m, "memorable");
          }
        }
        case "tasteOffer" -> Tastes.offer(p, m);
        case "give", "tasteGive" -> {
          Item dish = Menu.dish(m);
          if (n.getBoolean("serving") || Eating.busy(p)) return;
          n.putBoolean("serving", true);
          boolean surprise = choice.equals("tasteGive");
          if (surprise ? !Tastes.serve(p, m) : !Menu.serve(p, dish, servings(m))) {
            n.remove("serving");
            Conversation.page(p, m, "missing");
            return;
          }
          Tastes.cooked(p, Menu.dish(m));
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

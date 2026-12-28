package iron.wayfare;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.pixeldreamstudios.rpgdialogue.dialogue.DialogueCondition;
import net.pixeldreamstudios.rpgdialogue.dialogue.DialogueContext;

/** Questions, replies and later visits follow the same branch. */
final class TableTalk {
  private static final String RECENT = "wayfare:recent_stories";
  private TableTalk() {}

  record Available(String when) implements DialogueCondition {
    static final MapCodec<Available> CODEC =
        Codec.STRING.xmap(Available::new, Available::when).fieldOf("when");

    public MapCodec<Available> codec() { return CODEC; }

    public boolean test(DialogueContext ctx) {
      if (!(ctx.target() instanceof Mob m)) return false;
      if (when.equals("memoryNote")) return Remembrance.held(ctx.player(), m) != null;
      if (when.startsWith("favor")) return Errands.available(ctx.player(), m, when);
      if (when.equals("resident")) return m instanceof net.minecraft.world.entity.npc.Villager
          && !Visits.guest(m);
      if (when.startsWith("watch")) return !Visits.guest(m) && GuardTalk.handles(m)
          && GuardTalk.show(ctx.player(), m, when);
      if (!Visits.owns(ctx.player(), m)) return false;
      var n = Visits.data(m);
      if (when.startsWith("social")) return Social.available(n, when);
      if (when.startsWith("taste")) return Tastes.available(ctx.player(), m, when);
      if (when.equals("recipe"))
        return n.getBoolean("serving") && n.getString("kind").equals("villager")
            && Regulars.rank(n) >= 3 && !n.getBoolean("longWait") && n.getInt("feeling") >= 0;
      if (!Visits.waiting(m)) return false;
      if (n.getBoolean("social") && Set.of("newOrder", "swap", "meal", "delayed", "story").contains(when)) return false;
      return switch (when) {
        case "continue" -> canContinue(n);
        case "chat" -> !n.getBoolean("catchUpFirst") && !n.getBoolean("heard") && !n.getBoolean("apology")
            && (!n.contains("reply") || n.getInt("reply") != 3 && n.getBoolean("tableTalk"));
        case "delayed" -> !n.getBoolean("acknowledged") && n.getInt("feeling") >= 0
            && Patience.credit(n, m.level().getGameTime()) <= 0;
        case "chapter" -> chapter(n);
        case "unfinished" -> unfinished(n);
        case "remember" -> n.contains("lastTalk") && n.getInt("feeling") >= 0;
        case "breakfast" -> n.getCompound("recalled").getString("key").equals("wayfare.talk.morning_grumps.")
            && n.getCompound("recalled").getInt("branch") == 1;
        case "story" -> !n.getBoolean("memoryRead") && n.getInt("memory") > 0;
        case "newOrder" -> !n.getBoolean("accepted");
        case "swap" -> !n.getBoolean("accepted") && !n.getBoolean("bargain")
            && !n.getBoolean("changed") && Talk.servings(m) == 1;
        case "chatty" -> n.getInt("feeling") >= 0;
        case "apologize" -> n.getInt("feeling") < 0;
        case "quiet" -> !n.getBoolean("quiet");
        case "speak" -> n.getBoolean("quiet");
        default -> Company.available(n, when);
      };
    }
  }

  private static boolean canContinue(CompoundTag n) {
    int answer = n.getInt("reply");
    return n.getBoolean("tableTalk") && !n.getBoolean("heard") && !n.getBoolean("counterReply")
        && !n.getBoolean("apology") && (answer == 1 || answer == 2);
  }

  static void load(CompoundTag n, CompoundTag record, long now) {
    for (String key : List.of("lastTalk", "unreadTalks", "subjects", "interest", "quietLast",
        "checkBack", "companion", "oldJoke", "lastMeal", "misunderstanding", "homecoming", "moments"))
      if (record.contains(key)) n.put(key, record.get(key).copy());
    if (!n.contains("interest"))
      n.putString("interest", StoryDeck.INTERESTS.get(Math.floorMod(n.getInt("voiceSeed"), StoryDeck.INTERESTS.size())));
    if (record.contains("lastVisit") && now - record.getLong("lastVisit") >= 7 * 24000L)
      n.putBoolean("away", true);
  }

  private static List<String> strings(CompoundTag n, String name) {
    return n.getList(name, Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
  }

  static void track(CompoundTag n, String name, String key, int max) {
    var values = n.getList(name, Tag.TAG_STRING);
    values.remove(StringTag.valueOf(key));
    values.add(StringTag.valueOf(key));
    while (values.size() > max) values.removeFirst();
    n.put(name, values);
  }

  // Called on the first interaction, after the whole party has been introduced.
  static void prepare(ServerPlayer p, Mob m) {
    var n = Visits.data(m);
    if (!n.getBoolean("storyBook") || n.getBoolean("opened") || n.contains("reply")) return;
    var now = p.serverLevel();
    var context = new HashSet<String>();
    boolean visitor = Visits.guest(m);
    context.add(visitor ? "visitor" : "home");
    if (p.getFoodData().getFoodLevel() <= 10) context.add("hungry");
    boolean late = n.getBoolean("accepted") && Patience.credit(n, now.getGameTime()) <= 0;
    if (late) context.add("late");
    context.add(n.contains("company") ? "group" : "alone");
    if (n.getBoolean("away")) context.add("away");
    if (n.getBoolean("quietLast")) context.add("quiet");
    if (n.getBoolean("usual")) context.add("usual");
    if (n.contains("sentBy")) context.add("introduced");
    if (!n.getBoolean("accepted")) context.add("before");
    if (n.getString("oldJoke").equals("frog") && n.getBoolean("away")) context.add("frog");
    var party = new HashSet<String>();
    int waiting = 0;
    if (n.getBoolean("social")) context.add("social");
    var here = new HashSet<String>();
    if (visitor) for (Mob other : Visits.present(p)) {
      if (other == m || !Visits.waiting(other)) continue;
      var info = Visits.data(other);
      here.add(info.getString("name"));
      if (info.contains("episode")) party.add(info.getString("episode"));
      if (n.contains("stand") && info.contains("stand") && n.getLong("stand") == info.getLong("stand"))
        waiting++;
    }
    if (visitor) Relationships.alone(p, n, here);
    for (Tag t : n.getList("unreadTalks", Tag.TAG_COMPOUND)) party.add(((CompoundTag) t).getString("key"));
    if (n.contains("lastTalk")) party.add(n.getCompound("lastTalk").getString("key"));
    if (waiting > 0 && !n.getBoolean("accepted")) context.add("line");
    var weather = Specials.at(p);
    context.add(weather.sky());
    context.add(weather.season());
    if (now.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
      context.add(Visits.night(now) ? "night" : "day");
      int time = Math.floorMod(now.getDayTime(), 24000);
      if (now.isDay() && time < 3000) context.add("morning");
      if (time >= 11400 && time < 13200) context.add("dusk");
      if (now.isDay() && weather.sky().isEmpty()
          && (weather.season().equals("summer") || now.getBiome(m.blockPosition()).value().getBaseTemperature() > 1))
        context.add("warm");
    }
    int level = Regulars.rank(n);
    var reader = new StoryDeck.Reader(n.getString("kind"), n.getString("mood"), level, n.getString("interest"), context);
    // Keep an offered subject until the real situation changes. A started story is never swapped.
    var current = StoryDeck.SCENES.get(n.getString("episode"));
    if (current != null && current.fits(reader) && (!late || n.getBoolean("lateSubject"))) return;
    if (late) n.putBoolean("lateSubject", true);
    var selection = StoryDeck.choose(reader, strings(n, "subjects"),
        Set.copyOf(strings(p.getPersistentData(), RECENT)), party, p.getRandom().nextLong());
    // All eligible stories may already be in progress on a social visit. Let
    // the cook finish one before offering its opening again.
    if (party.contains(selection.key())) {
      n.putBoolean("catchUpFirst", true);
      n.remove("episode");
    } else {
      n.remove("catchUpFirst");
      n.putString("episode", selection.key());
    }
    Company.prepare(n);
  }

  static String episode(CompoundTag n) {
    if (n.contains("episode")) return n.getString("episode");
    // Don't change either half of a conversation already open before the update.
    boolean extended = n.getBoolean("newStories");
    int slot = Voice.draw(n, "table", extended ? 10 : 7, 0);
    boolean personal = extended ? (slot % 5) % 2 == 0 : (slot & 1) != 0;
    int index = extended ? slot / 5 * (personal ? 3 : 2) + slot % 5 / 2 : slot / 2;
    String speaker = n.getString(personal ? "mood" : "kind");
    return "wayfare.talk." + speaker + "." + index + ".";
  }

  static StoryDeck.Scene scene(CompoundTag n) {
    return StoryDeck.SCENES.get(episode(n));
  }

  static void start(ServerPlayer p, Mob m) {
    var n = Visits.data(m);
    prepare(p, m);
    if (n.contains("reply")) {
      n.remove("counterReply");
      Conversation.reaction(p, m);
      return;
    }
    if (!n.getBoolean("opened") && n.contains("episode")) {
      n.putBoolean("opened", true);
      track(p.getPersistentData(), RECENT, episode(n), 24);
      track(n, "subjects", episode(n), 192);
    }
    Gestures.respond(m, false);
    Conversation.page(p, m, "chat");
  }

  static boolean snub(CompoundTag n) {
    return n.getBoolean("tableTalk") && scene(n) != null && scene(n).has("snub");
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

  static Component line(Mob m, String field) {
    var n = Visits.data(m);
    var scene = scene(n);
    if (field.equals("chat") && scene != null && scene.has("opening")) field += "." + n.getString("mood");
    if (field.equals("topic") && scene != null && scene.needs().equals("introduced"))
      return Component.translatable(Voice.chat(n) + field, n.getString("sentBy"));
    return Component.translatable(Voice.chat(n) + field, Talk.dish(m));
  }

  static void recall(ServerPlayer p, Mob m) {
    var n = Visits.data(m);
    if (!n.contains("lastTalk")) {
      Conversation.page(p, m, "order");
      return;
    }
    var memory = n.getCompound("lastTalk");
    n.put("recalled", memory.copy());
    var scene = StoryDeck.SCENES.get(memory.getString("key"));
    if (scene != null && scene.has("note" + memory.getInt("branch")) && !n.contains("letterStory"))
      n.put("letterStory", memory.copy());
    // Keep an unanswered question at the front. Closing the screen or stepping away
    // to cook mustn't turn an abandoned page into a choice on the player's behalf.
    if (unfinished(n)) {
      Conversation.page(p, m, "paused_story");
      return;
    }
    if (!chapter(n)) advance(n);
    Conversation.page(p, m, chapter(n) ? "next_chapter" : "last_time");
  }

  private static void advance(CompoundTag n) {
    n.remove("lastTalk");
    var pending = n.getList("unreadTalks", Tag.TAG_COMPOUND);
    if (!pending.isEmpty()) n.put("lastTalk", pending.removeFirst());
  }

  private static boolean unfinished(CompoundTag n) {
    return n.getCompound("recalled").getBoolean("unfinished");
  }

  static Component resumed(CompoundTag n, String field) {
    var memory = n.getCompound("recalled");
    String part = switch (field) {
      case "paused" -> "reply";
      case "resume" -> "followup";
      default -> "ending";
    };
    return Component.translatable(memory.getString("key") + part + memory.getInt("branch"));
  }

  static void resume(ServerPlayer p, Mob m) {
    var n = Visits.data(m);
    if (!unfinished(n)) return;
    var memory = n.getCompound("recalled");
    memory.remove("unfinished");
    advance(n);
    defer(n, memory.copy());
    memory.putBoolean("answered", true);
    Conversation.page(p, m, "resumed_story");
  }

  private static boolean chapter(CompoundTag n) {
    var memory = n.getCompound("recalled");
    var scene = StoryDeck.SCENES.get(memory.getString("key"));
    return scene != null && scene.has("serial") && !memory.contains("path")
        && !unfinished(n) && !memory.contains("answered");
  }

  static Component chapterLine(CompoundTag n, String field) {
    var memory = n.getCompound("recalled");
    int which = field.equals("response") ? memory.getInt("answered") : field.equals("replyTo1") ? 1 : 2;
    return Component.translatable(memory.getString("key") + (field.equals("response") ? "response" : "replyTo")
        + memory.getInt("branch") + which);
  }

  static void continueChapter(ServerPlayer p, Mob m, int answer) {
    var n = Visits.data(m);
    if (!chapter(n)) return;
    var memory = n.getCompound("recalled");
    memory.putInt("answered", answer);
    var last = new CompoundTag();
    last.putString("key", memory.getString("key"));
    last.putInt("path", 10 * memory.getInt("branch") + answer);
    advance(n);
    defer(n, last);
    Conversation.page(p, m, "chapter");
  }

  private static void defer(CompoundTag n, CompoundTag later) {
    var next = n.getList("endings", Tag.TAG_COMPOUND);
    next.add(later);
    n.put("endings", next);
  }

  static Component part(Mob m, String field) {
    var n = Visits.data(m);
    if (field.equals("later") || field.equals("return")) {
      var memory = n.getCompound(field.equals("later") ? "lastTalk" : "recalled");
      if (memory.getBoolean("unfinished")) return Component.translatable("wayfare.resume");
      if (memory.contains("path"))
        return Component.translatable(memory.getString("key") +
            (field.equals("later") ? "askAgain" : "conclusion") + memory.getInt("path"));
      return Component.translatable(memory.getString("key") + field + memory.getInt("branch"));
    }
    return line(m, field + n.getInt("reply"));
  }

  static void remember(CompoundTag n, CompoundTag record, long now) {
    if (n.getBoolean("conversationSaved")) return;
    n.putBoolean("conversationSaved", true);
    record.putLong("lastVisit", now);
    if (!n.contains("company")) record.putLong("lastSolo", now);
    if (n.contains("recalledDay")) record.putLong("recalledDay", n.getLong("recalledDay"));
    record.putBoolean("quietLast", n.getBoolean("quiet"));
    if (n.contains("interest")) record.putString("interest", n.getString("interest"));
    if (n.contains("subjects")) record.put("subjects", n.get("subjects").copy());
    var open = n.getList("unreadTalks", Tag.TAG_COMPOUND).copy();
    if (n.contains("lastTalk")) open.addFirst(n.getCompound("lastTalk").copy());
    boolean partial = !n.getBoolean("heard") && n.contains("reply") && scene(n) != null && scene(n).has("serial");
    if ((partial || n.getBoolean("heard")) && n.getInt("reply") > 0 && n.getInt("reply") <= 2) {
      var next = new CompoundTag();
      next.putString("key", episode(n));
      next.putInt("branch", n.getInt("reply"));
      if (partial) next.putBoolean("unfinished", true);
      if (episode(n).equals("wayfare.talk.frog_race.")) record.putString("oldJoke", "frog");
      open.removeIf(t -> ((CompoundTag) t).getString("key").equals(episode(n)));
      open.addFirst(next);
    }
    // An answer given today can only come back on a subsequent visit.
    for (Tag ending : n.getList("endings", Tag.TAG_COMPOUND)) open.addFirst(ending.copy());
    record.remove("lastTalk");
    record.remove("unreadTalks");
    if (!open.isEmpty()) record.put("lastTalk", open.removeFirst());
    while (open.size() > 15) {
      int index = open.size() - 1;
      while (index > 0 && open.getCompound(index).contains("path")) --index;
      open.remove(index);
    }
    if (!open.isEmpty()) record.put("unreadTalks", open);
    Company.remember(n, record);
  }
}

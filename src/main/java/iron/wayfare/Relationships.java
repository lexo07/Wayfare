package iron.wayfare;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

/** One shared chapter per pair and cook. Each guest gets their own view of it for this visit. */
final class Relationships {
  private Relationships() {}
  private static final String KEY = "wayfare:friendships";
  private static final String RECENT = "wayfare:pair_history";

  private static CompoundTag ties(ServerPlayer p) {
    return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(KEY);
  }

  private static String identity(CompoundTag n) {
    return n.getString("name") + "#" + n.getInt("voiceSeed");
  }

  private static boolean present(CompoundTag tie, String role, CompoundTag n) {
    return tie.getString(role).equals(n.getString("name")) && tie.getInt(role + "Seed") == n.getInt("voiceSeed");
  }

  private record Link(String id, CompoundTag tie, String name, CompoundTag row) {}

  private static Link other(ServerPlayer p, CompoundTag n, Set<String> here, Map<String, Roster.Entry> pool) {
    var ties = ties(p);
    var book = Regulars.book(p);
    Link chosen = null;
    long best = Long.MIN_VALUE;
    for (String id : ties.getAllKeys()) {
      var tie = ties.getCompound(id);
      String key = present(tie, "a", n) ? "b" : present(tie, "b", n) ? "a" : "";
      if (key.isEmpty()) continue;
      String name = tie.getString(key);
      var row = book.getCompound(name);
      if (here.contains(name) || !row.contains("voiceSeed") || row.getInt("voiceSeed") != tie.getInt(key + "Seed")
          || Regulars.enabled(pool, row) == null || !Visits.MOODS.contains(row.getString("mood"))) continue;
      long score = tie.getLong("met") + (tie.getInt("chapter") % 3 == 0 ? 0 : 72000)
          + p.getRandom().nextInt(48000);
      if (score > best) {
        best = score;
        chosen = new Link(id, tie, name, row);
      }
    }
    return chosen;
  }

  static Regulars.Guest bring(ServerPlayer p, Mob leader, Set<String> here, Map<String, Roster.Entry> pool) {
    var n = Visits.data(leader);
    var link = other(p, n, here, pool);
    if (link == null) return null;
    boolean invited = Regulars.book(p).getCompound(n.getString("name")).getBoolean("invited");
    if (!invited && p.getRandom().nextInt(100) >= (link.tie.getInt("chapter") % 3 == 0 ? 40 : 80)) return null;
    return new Regulars.Guest(link.name, Regulars.enabled(pool, link.row), link.row.getString("mood"), link.row);
  }

  static void alone(ServerPlayer p, CompoundTag n, Set<String> here) {
    if (n.getInt("meals") == 0 || n.contains("company") || n.contains("otherFriend") || n.contains("greeting")) return;
    var book = Regulars.book(p);
    var messages = book.getCompound(n.getString("name")).getCompound("regards");
    String sender = messages.getAllKeys().stream().filter(name -> !here.contains(name)
        && book.contains(name) && Regulars.enabled(Roster.configured(), book.getCompound(name)) != null)
        .min(Comparator.comparingLong(messages::getLong)).orElse(null);
    if (sender != null) {
      n.putString("greeting", sender);
      return;
    }
    var link = other(p, n, here, Roster.configured());
    if (link == null) return;
    n.putString("otherFriend", link.name);
    n.putString("bond", link.tie.getString("bond"));
    // A solo visit can pick up the very last outing the cook heard about.
    // Record both sides separately, even when a new outing has just been offered.
    String side = link.tie.getString("lastA").equals(n.getString("name")) ? "a" : "b";
    int chapter = link.tie.getInt("chapter");
    if (chapter > 0 && link.tie.contains("lastStory") && PairDeck.known(link.tie.getInt("lastStory"))
        && link.tie.getInt("asked" + side) < chapter) {
      n.putString("newsTie", link.id);
      n.putString("newsSide", side);
      n.putInt("newsChapter", chapter);
      n.putString("newsLine", "wayfare.friends." + link.tie.getInt("lastStory") + "."
          + (chapter - 1) % 3 + ".apart" + side);
    }
    if (link.row.getLong("lastSolo") > link.tie.getLong("met")
        && p.level().getGameTime() - link.row.getLong("lastSolo") < 3L * 24000)
      n.putBoolean("seenFriend", true);
  }

  static void sendRegards(ServerPlayer p, CompoundTag n) {
    if (p.isCreative()) return;
    var friend = Regulars.book(p).getCompound(n.getString("otherFriend"));
    var messages = friend.getCompound("regards");
    messages.putLong(n.getString("name"), p.level().getGameTime());
    if (messages.size() > 6) messages.getAllKeys().stream().min(Comparator.comparingLong(messages::getLong))
        .ifPresent(messages::remove);
    friend.put("regards", messages);
  }

  static void deliver(ServerPlayer p, CompoundTag n) {
    n.putBoolean("passed", true);
    if (!p.isCreative()) Regulars.book(p).getCompound(n.getString("name"))
        .getCompound("regards").remove(n.getString("greeting"));
  }

  private static List<Integer> numbers(CompoundTag tag, String key) {
    return Arrays.stream(tag.getIntArray(key)).boxed().toList();
  }

  private static void append(CompoundTag tag, String field, int story, int limit) {
    var history = new ArrayList<>(numbers(tag, field));
    history.remove((Integer) story);
    history.add(story);
    if (history.size() > limit) history.removeFirst();
    tag.putIntArray(field, history);
  }

  static void introduce(ServerPlayer p, List<Mob> group) {
    if (group.size() < 2 || p.isCreative()) return;
    var keep = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
    var ties = keep.getCompound(KEY);
    for (int i = 1; i < group.size(); ++i) {
      var first = group.getFirst();
      var second = group.get(i);
      var left = Visits.data(first);
      var right = Visits.data(second);
      String l = identity(left), r = identity(right);
      String id = l.compareTo(r) < 0 ? l + "/" + r : r + "/" + l;
      var tie = ties.getCompound(id);
      boolean known = !tie.isEmpty();
      int chapter = tie.getInt("chapter");
      if (!tie.contains("story") || chapter / 3 != tie.getInt("volume")) {
        int story = PairDeck.choose(left.getString("mood"), right.getString("mood"), numbers(tie, "seen"),
            new HashSet<>(numbers(keep, RECENT)), p.getRandom().nextLong());
        var voices = PairDeck.STORIES.get(story);
        boolean reverse = voices != null && !voices.first().equals(left.getString("mood"));
        var a = reverse ? right : left;
        var b = reverse ? left : right;
        tie.putString("a", a.getString("name"));
        tie.putInt("aSeed", a.getInt("voiceSeed"));
        tie.putString("b", b.getString("name"));
        tie.putInt("bSeed", b.getInt("voiceSeed"));
        tie.putString("bond", voices == null ? "friend" : voices.bond());
        tie.putInt("story", story);
        tie.putInt("volume", chapter / 3);
        append(tie, "seen", story, 14);
        append(keep, RECENT, story, 8);
      }
      tie.putLong("met", p.level().getGameTime());
      if (known) {
        right.remove("sentBy");
        // They can say hello in person. No belated messages on the next solo visit.
        var book = Regulars.book(p);
        book.getCompound(left.getString("name")).getCompound("regards").remove(right.getString("name"));
        book.getCompound(right.getString("name")).getCompound("regards").remove(left.getString("name"));
      }
      if (i == 1 && known) left.remove("brought");
      views(left, right, tie, id);
      views(right, left, tie, id);
      if (i == 1 && PairDeck.known(tie.getInt("story"))) {
        var speaker = present(tie, "a", left) ? first : second;
        var listener = speaker == first ? second : first;
        var sender = Visits.data(speaker);
        sender.putUUID("chatWith", listener.getUUID());
        sender.putInt("banter", tie.getInt("story"));
        sender.putInt("banterStage", chapter % 3);
      }
      if (!known && ties.size() >= 96) ties.getAllKeys().stream()
          .min(Comparator.comparingLong(k -> ties.getCompound(k).getLong("met"))).ifPresent(ties::remove);
      ties.put(id, tie);
    }
    keep.put(KEY, ties);
    p.getPersistentData().put(Player.PERSISTED_NBT_TAG, keep);
  }

  private static void views(CompoundTag n, CompoundTag friend, CompoundTag tie, String id) {
    var view = new CompoundTag();
    view.putString("tie", id);
    view.putString("name", friend.getString("name"));
    view.putInt("chapter", tie.getInt("chapter"));
    view.putInt("story", tie.getInt("story"));
    view.putInt("stage", tie.getInt("chapter") % 3);
    view.putString("side", present(tie, "a", n) ? "a" : "b");
    n.put(n.getCompound("companion").contains("tie") ? "secondFriend" : "companion", view);
  }

  static void hear(ServerPlayer p, CompoundTag n) {
    var view = n.getCompound("companion");
    n.put("heardPair", view.copy());
    if (view.contains("tie")) {
      var tie = ties(p).getCompound(view.getString("tie"));
      // The two speakers can be heard in either order, but advance the shared chapter once.
      if (tie.getInt("story") == view.getInt("story") && tie.getInt("chapter") == view.getInt("chapter")) {
        tie.putInt("chapter", view.getInt("chapter") + 1);
        tie.putInt("lastStory", view.getInt("story"));
        tie.putString("lastA", tie.getString("a"));
      }
    }
    if (n.contains("secondFriend")) {
      n.put("companion", n.getCompound("secondFriend").copy());
      n.remove("secondFriend");
    } else n.putBoolean("pairRead", true);
  }

  static Component news(ServerPlayer cook, CompoundTag n, String part) {
    if (part.equals("newsAbout") && n.contains("newsLine")) {
      if (!cook.isCreative()) {
        var tie = ties(cook).getCompound(n.getString("newsTie"));
        tie.putInt("asked" + n.getString("newsSide"), n.getInt("newsChapter"));
      }
      return Component.translatable(n.getString("newsLine"), n.getString("otherFriend"));
    }
    String key = "wayfare.news." + n.getString("mood") + ".";
    if (part.equals("passHello")) return Component.translatable("wayfare.news.greeting", n.getString("greeting"));
    if (part.equals("heardHello")) return Component.translatable(key + "passed." + Voice.draw(n, key, 3, 0),
        n.getString("greeting"));
    String event = switch (part) {
      case "newsAsk" -> "ask";
      case "newsAnswer" -> n.getBoolean("heardNews") ? "seen" : "hello";
      default -> n.getString("bond").equals("rival") ? "rival" : "friend";
    };
    return Component.translatable(key + event + "." + Voice.draw(n, event, 3, 0), n.getString("otherFriend"));
  }

  // One brief exchange per party, using the same speech budget as the queue.
  static boolean banter(ServerPlayer p, Mob m, long now) {
    var n = Visits.data(m);
    if (!n.hasUUID("chatWith") || n.getInt("calls") < 1 || !n.contains("stand")) return false;
    if (n.getBoolean("banterReply") && now > n.getLong("answerBy")) {
      n.remove("chatWith");
      return false;
    }
    var entity = p.serverLevel().getEntity(n.getUUID("chatWith"));
    if (!(entity instanceof Mob other) || !Visits.owns(p, other) || !Visits.waiting(other)
        || other.distanceToSqr(m) > 36 || m.distanceToSqr(p) > 196) return false;
    var peer = Visits.data(other);
    if (peer.getBoolean("quiet") || peer.getInt("feeling") < 0 || peer.getInt("calls") == 0
        || !peer.contains("stand") || peer.getLong("stand") != n.getLong("stand")
        || Patience.credit(peer, now) <= 0) return false;
    boolean reply = n.getBoolean("banterReply");
    String key = "wayfare.friends." + n.getInt("banter") + "." + n.getInt("banterStage");
    Visits.say(m, Component.translatable(key + (reply ? ".listen" : ".call"), peer.getString("name")), false);
    n.remove("chatWith");
    n.putLong("speak", now + 500);
    if (!reply) {
      peer.putInt("banter", n.getInt("banter"));
      peer.putInt("banterStage", n.getInt("banterStage"));
      peer.putBoolean("banterReply", true);
      peer.putUUID("chatWith", m.getUUID());
      peer.putLong("speak", now + 115);
      peer.putLong("answerBy", now + 300);
    }
    return true;
  }
}

package iron.wayfare;

import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.player.Player;

/** A customer is a per-cook identity. A visit is a disposable entity with its own order. */
final class Regulars {
  private static final String BOOK = "wayfare:regulars";

  static CompoundTag book(ServerPlayer p) {
    return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(BOOK);
  }

  record Guest(String name, Roster.Entry entry, String mood, CompoundTag memory) {
    Guest(String name, String id, String mood, CompoundTag memory) {
      this(name, Roster.configured().get(id), mood, memory);
    }

    String kind() {
      return entry.profile();
    }
  }

  static Roster.Entry enabled(Map<String, Roster.Entry> pool, CompoundTag record) {
    String key = record.contains("visitorType") ? "visitorType" : "kind";
    return pool.get(record.getString(key));
  }

  // The five printed hearts stay capped at five. Rank six changes their finish.
  static final int FAVORITE = 6;

  static int rank(CompoundTag data) {
    return data.getBoolean("cherished") ? FAVORITE : Math.clamp(data.getInt("hearts"), 0, 5);
  }

  static int groupChance(CompoundTag history) {
    int base = Wayfare.GROUPS.get();
    if (base == 0) return 0;
    if (history.getBoolean("invited")) return 100;
    int bonus = rank(history) * Wayfare.FRIEND_GROUP_BONUS.get();
    return Math.min(100, base + bonus + (history.getBoolean("recommend") ? 5 : 0));
  }

  static Guest recommender(ServerPlayer p, Map<String, Roster.Entry> pool, Set<String> here) {
    var known = book(p);
    Guest chosen = null;
    int count = 0;
    for (String name : known.getAllKeys()) {
      var history = known.getCompound(name);
      // A personal invitation is for a visit together. Keep it for the host's return.
      if (!history.getBoolean("recommend") || history.getBoolean("invited") || here.contains(name))
        continue;
      var kind = enabled(pool, history);
      String mood = history.getString("mood");
      if (kind == null || !Visits.MOODS.contains(mood)) continue;
      if (p.getRandom().nextInt(++count) == 0) chosen = new Guest(name, kind, mood, history);
    }
    return chosen;
  }

  static Guest choose(
      ServerPlayer p,
      String kind,
      String mood,
      Map<String, Roster.Entry> pool,
      Set<String> here,
      String recall,
      boolean introduction) {
    var known = book(p);
    var rand = p.getRandom();
    var eligible = new ArrayList<Guest>();
    for (String name : known.getAllKeys()) {
      if (here.contains(name)) continue;
      var record = known.getCompound(name);
      var type = enabled(pool, record);
      String nature = record.getString("mood");
      if (type == null || !Visits.MOODS.contains(nature)) continue;
      if (!kind.equals("random") && !kind.equals(type.id())
          || !mood.equals("random") && !mood.equals(nature)) continue;
      var past = new Guest(name, type, nature, record);
      if (recall != null && name.equalsIgnoreCase(recall)) return past;
      eligible.add(past);
    }
    if (recall != null) return null;
    if (!introduction && !eligible.isEmpty() && rand.nextInt(100) < Wayfare.RETURNS.get())
      return eligible.get(rand.nextInt(eligible.size()));
    var list = List.copyOf(pool.values());
    var type = kind.equals("random") ? list.get(rand.nextInt(list.size())) : pool.get(kind);
    if (type == null) return null;
    var familiar = eligible.stream().filter(g -> g.entry.equals(type)).toList();
    if (familiar.size() >= 2 || !mood.equals("random") && !familiar.isEmpty())
      return familiar.get(rand.nextInt(familiar.size()));
    if (mood.equals("random")) mood = Visits.MOODS.get(rand.nextInt(Visits.MOODS.size()));
    String name = Names.pick(rand, type, mood, known, here);
    if (name == null)
      return eligible.isEmpty() ? null : eligible.get(rand.nextInt(eligible.size()));
    return new Guest(name, type, mood, new CompoundTag());
  }

  static void introduce(ServerPlayer p, Mob m, Guest guest) {
    var n = Visits.data(m);
    var previous = guest.memory;
    n.putString("name", guest.name);
    n.putString("visitorType", guest.entry.id());
    n.putInt("hearts", previous.getInt("hearts"));
    n.putBoolean("cherished", previous.getBoolean("cherished"));
    n.putInt("memory", previous.getInt("memory"));
    if (n.getInt("memory") > 0 && previous.getInt("storyVersion") < 2)
      n.putBoolean("priorStory", true);
    if (n.getInt("memory") > 0 && !previous.contains("storyVersion"))
      n.putBoolean("earlyMemory", true);
    n.putBoolean("loyal", previous.getInt("hearts") >= 5);
    n.putInt("meals", previous.getInt("meals"));
    n.putInt("turn", previous.contains("visits") ? previous.getInt("visits") : previous.getInt("meals"));
    if (previous.contains("voiceSeed")) n.putInt("voiceSeed", previous.getInt("voiceSeed"));
    TableTalk.load(n, previous, p.level().getGameTime());
    if (n.getInt("meals") > 0)
      n.putBoolean("usual", n.getString("item").equals(previous.getString("favorite")));
    if (m instanceof Cat cat) {
      var cats = p.registryAccess().registryOrThrow(Registries.CAT_VARIANT);
      var variant = ResourceLocation.tryParse(previous.getString("coat"));
      var coat = variant == null ? null : cats.getHolder(variant).orElse(null);
      cat.setVariant(coat != null ? coat : cats.getRandom(p.getRandom()).orElseThrow());
    }
    m.setCustomName(Component.literal(guest.name));
    m.setCustomNameVisible(false);
  }

  static boolean friends(Mob m) {
    return Visits.data(m).getInt("hearts") >= 3;
  }

  // Older saves only have the visible rank. Start them on its exact boundary.
  private static void adjust(
      ServerPlayer p, Mob m, CompoundTag record, int change, boolean eligible) {
    var n = Visits.data(m);
    int before = rank(n);
    int points =
        record.contains("friendshipPoints")
            ? record.getInt("friendshipPoints")
            : before * Patience.HEART;
    int ceiling = (eligible || before == FAVORITE ? FAVORITE : 5) * Patience.HEART;
    points = Math.clamp(points + change, 0, ceiling);
    int next = points / Patience.HEART;
    record.putInt("friendshipPoints", points);
    record.putInt("hearts", Math.min(5, next));
    record.putBoolean("cherished", next == FAVORITE);
    n.putInt("hearts", record.getInt("hearts"));
    n.putBoolean("cherished", next == FAVORITE);
    if (next != before) Wayfare.mark(p, m);
    if (next > before) {
      if (next == FAVORITE) n.putBoolean("justFavorite", true);
      Conversation.heart(m);
    }
  }

  static void missed(ServerPlayer p, Mob m) {
    var n = Visits.data(m);
    if (!Visits.guest(m)
        || p.isCreative()
        || n.getBoolean("credited")
        || Patience.credit(n, m.level().getGameTime()) >= 0) return;
    // Only an existing customer can lose progress. No entry or meal for a no-show.
    var customers = book(p);
    String name = n.getString("name");
    if (!customers.contains(name)) return;
    n.putBoolean("credited", true);
    adjust(p, m, customers.getCompound(name), -Patience.HEART, true);
  }

  static void served(ServerPlayer p, Mob m) {
    var n = Visits.data(m);
    if (!Visits.guest(m) || p.isCreative() || !n.contains("name") || n.getBoolean("credited"))
      return;
    n.putBoolean("credited", true);
    var persisted = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
    var customers = persisted.getCompound(BOOK);
    var record = customers.getCompound(n.getString("name"));
    int credit = Patience.credit(n, m.level().getGameTime());
    if (credit <= 0) n.putBoolean("longWait", true);
    if (credit < 0) n.putBoolean("late", true);
    int meals = n.getInt("meals") + 1;
    boolean kind =
        credit > 0
            && n.getInt("feeling") >= 0
            && !n.getBoolean("apology")
            && (Conversation.gentle(m) || n.contains("momentChoice") || n.getBoolean("invited"));
    int warm = record.getInt("kindMeals") + (kind ? 1 : 0);
    adjust(p, m, record, credit, meals >= 7 && warm >= 2);
    n.putInt("meals", meals);
    record.putInt("kindMeals", warm);
    record.putInt("voiceSeed", n.getInt("voiceSeed"));
    record.putInt("meals", meals);
    // A guest can have one pending introduction, consumed only after a successful arrival.
    if (credit > 0 && (kind || meals % 3 == 0 && n.getInt("feeling") == 0)) {
      // Avoid repeating a promise on every visit while the same referral is pending.
      n.putBoolean("putInWord", !record.getBoolean("recommend") || n.getBoolean("invited"));
      record.putBoolean("recommend", true);
      if (n.getBoolean("invited")) record.putBoolean("invited", true);
    }
    AfterMeal.remember(n, record);
    TableTalk.remember(n, record, m.level().getGameTime());
    record.putString("lastMeal", n.getString("item"));
    if (credit > 0 && n.getInt("feeling") >= 0) Keepsakes.afterMeal(p, n, record);
    record.remove("tale");
    record.putString(
        "visitorType",
        n.contains("visitorType") ? n.getString("visitorType") : n.getString("kind"));
    record.putString("kind", n.getString("kind"));
    record.putString("mood", n.getString("mood"));
    if (!record.contains("favorite")
        || !Pantry.foods.contains(Cookbook.item(record.getString("favorite"))))
      record.putString("favorite", n.getString("item"));
    if (m instanceof Cat cat)
      cat.getVariant()
          .unwrapKey()
          .ifPresent(key -> record.putString("coat", key.location().toString()));
    customers.put(n.getString("name"), record);
    persisted.put(BOOK, customers);
    p.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
  }

  static String remark(Mob m) {
    var n = Visits.data(m);
    return switch (n.getString("craving")) {
      case "snow" -> "It's bitter out in the snow. Anything hot today?";
      case "storm" -> "Can I wait out the thunder here?";
      case "rain" -> "I'm soaked! Something warm would be lovely.";
      case "spring" -> "I can smell spring in the air!";
      case "summer" -> "I'd love a bite in the shade.";
      case "autumn" -> "I love the smell of harvest cooking.";
      case "winter" -> "A hot meal would keep the cold out.";
      case "wet" -> "A warm meal would make up for this rain.";
      case "dry" -> "I'd love something light in this heat.";
      default -> "";
    };
  }
}

package iron.wayfare;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;

/** Preferences use the server's recipe index. Never guess from a translated display name. */
final class Tastes {
  private Tastes() {}
  private static final String RECENT = "wayfare:kitchen";
  private static final List<String> FLAVOURS = List.of("onion", "garlic", "tomato", "mushroom",
      "beetroot", "carrot", "cabbage", "potato", "pumpkin", "egg", "honey", "apple", "salmon",
      "pepper", "cheese", "spinach", "cucumber", "corn", "ginger", "leek");
  private static final Map<String, Set<Item>> contains = new LinkedHashMap<>();

  static void clear() { contains.clear(); }

  private static String flavour(Item item) {
    String id = Cookbook.key(item);
    String name = id.substring(id.indexOf(':') + 1);
    for (String f : FLAVOURS)
      if (name.equals(f) || name.endsWith("_" + f) || name.equals(f + "_slice")) return f;
    return "";
  }

  // A dislike applies only when every eligible recipe requires that ingredient.
  // An optional ingredient or an interchangeable tag mustn't rule out the dish.
  static void index() {
    clear();
    var types = new IdentityHashMap<Item, String>();
    for (Item dish : Menu.menu) {
      Set<String> always = null;
      for (var plan : Meals.eligible(dish)) {
        var required = new HashSet<String>();
        for (var need : Meals.ingredients(plan, dish)) {
          var options = need.choices();
          if (options.isEmpty()) continue;
          String f = types.computeIfAbsent(options.getFirst(), Tastes::flavour);
          if (!f.isEmpty() && options.stream().allMatch(i -> types.computeIfAbsent(i, Tastes::flavour).equals(f)))
            required.add(f);
        }
        if (always == null) always = required;
        else always.retainAll(required);
        if (always.isEmpty()) break;
      }
      if (always != null) for (String f : always)
        contains.computeIfAbsent(f, k -> new HashSet<>()).add(dish);
    }
  }

  static Set<Item> avoided(CompoundTag n) {
    return contains.getOrDefault(n.getString("avoid"), Set.of());
  }

  static void load(CompoundTag n, CompoundTag past) {
    for (String key : List.of("favorite", "bestDish", "bestDay", "avoid", "lastMeal", "recalledDay"))
      if (past.contains(key)) n.put(key, past.get(key).copy());
    Item fav = Cookbook.item(n.getString("favorite"));
    if (!Pantry.foods.contains(fav)) n.remove("favorite");
    if (!Pantry.foods.contains(Cookbook.item(n.getString("bestDish")))) n.remove("bestDish");
    if (contains.containsKey(n.getString("avoid")) && !avoided(n).contains(fav)) return;
    n.remove("avoid");
    int start = Math.floorMod(n.getInt("voiceSeed"), FLAVOURS.size());
    for (int i = 0; i < FLAVOURS.size(); ++i) {
      String f = FLAVOURS.get((i + start) % FLAVOURS.size());
      var dishes = contains.get(f);
      if (dishes != null && !dishes.contains(fav) && dishes.size() * 2 <= Menu.menu.size()) {
        n.putString("avoid", f);
        break;
      }
    }
  }

  static void cooked(ServerPlayer p, Item item) {
    if (p.isCreative() || !Pantry.foods.contains(item)) return;
    var keep = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
    var recent = keep.getCompound(RECENT);
    recent.putLong(Cookbook.key(item), p.level().getGameTime());
    if (recent.size() > 6) recent.getAllKeys().stream().min(Comparator.comparingLong(recent::getLong))
        .ifPresent(recent::remove);
    keep.put(RECENT, recent);
    p.getPersistentData().put(Player.PERSISTED_NBT_TAG, keep);
  }

  static Item recent(ServerPlayer p, CompoundTag n, Pantry pantry, Set<Item> seen) {
    var meals = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(RECENT);
    Item best = null;
    long since = p.level().getGameTime() - 3L * 24000;
    for (String id : meals.getAllKeys()) {
      if (meals.getLong(id) <= since || id.equals(n.getString("favorite"))) continue;
      Item food = Cookbook.item(id);
      // A dish the cook just served is also in the six-order history. Let another
      // regular ask for it later, without copying another member of today's party.
      if (id.equals(n.getString("lastMeal")) || avoided(n).contains(food)
          || seen.contains(food) && p.level().getGameTime() - meals.getLong(id) < 2400
          || !pantry.ready.contains(food) && !pantry.cookable.contains(food)) continue;
      since = meals.getLong(id);
      best = food;
    }
    if (best != null) n.putBoolean("recentRequest", true);
    return best;
  }

  static void remember(ServerPlayer p, CompoundTag n, CompoundTag past, int credit) {
    String id = n.getString("item");
    if (n.contains("avoid")) past.putString("avoid", n.getString("avoid"));
    if (credit <= 0 || n.getInt("feeling") < 0) return;
    if (!n.contains("favorite") || n.getBoolean("surprised")) past.putString("favorite", id);
    // Don't overwrite a fond memory every time they come in for their usual.
    if ((!n.contains("bestDish") || n.contains("recalledDay")) && (n.getBoolean("surprised")
        || n.getBoolean("usual") || credit == Patience.HEART && n.getBoolean("heard"))) {
      past.remove("recalledDay");
      past.putString("bestDish", id);
      past.putLong("bestDay", p.level().getGameTime());
    }
  }

  static boolean available(ServerPlayer p, Mob m, String event) {
    var n = Visits.data(m);
    if (n.getBoolean("social") || !Visits.waiting(m) || n.getInt("feeling") < 0) return false;
    return switch (event) {
      case "tasteLikes" -> n.contains("favorite") || n.contains("avoid");
      case "tasteMemory" -> Regulars.rank(n) >= 3 && n.contains("bestDish") && !n.contains("recalledDay")
          && m.level().getGameTime() - n.getLong("bestDay") >= 2 * 24000L;
      case "tasteOffer" -> willing(n) && Talk.servings(m) == 1 && !n.getBoolean("bargain");
      case "tasteGive" -> valid(p, m, offered(n));
      default -> false;
    };
  }

  private static boolean willing(CompoundTag n) {
    return Regulars.rank(n) >= 3 || Regulars.rank(n) >= 1 && Voice.draw(n, "surprise", 3, 0) == 0;
  }

  private static Item offered(CompoundTag n) {
    return Cookbook.item(n.getString("offeredDish"));
  }

  private static boolean valid(ServerPlayer p, Mob m, Item item) {
    var n = Visits.data(m);
    if (!available(p, m, "tasteOffer") || item == Menu.dish(m) || !Pantry.foods.contains(item)
        || !item.isEnabled(p.level().enabledFeatures()) || !Menu.fits(n.getString("kind"), item)
        || avoided(n).contains(item)) return false;
    for (ItemStack hand : p.getHandSlots()) if (hand.is(item)) return true;
    return false;
  }

  static void offer(ServerPlayer p, Mob m) {
    if (!available(p, m, "tasteOffer")) return;
    var n = Visits.data(m);
    n.remove("offeredDish");
    n.remove("declinedIngredient");
    for (var hand : p.getHandSlots()) {
      if (avoided(n).contains(hand.getItem())) n.putBoolean("declinedIngredient", true);
      if (valid(p, m, hand.getItem())) {
        n.putString("offeredDish", Cookbook.key(hand.getItem()));
        break;
      }
    }
    Conversation.page(p, m, "surprise");
  }

  static boolean serve(ServerPlayer p, Mob m) {
    var n = Visits.data(m);
    Item item = offered(n);
    if (!valid(p, m, item)) return false;
    for (var stack : p.getHandSlots()) if (stack.is(item)) {
      if (!p.isCreative()) Menu.take(p, stack);
      n.putString("item", Cookbook.key(item));
      n.putBoolean("surprised", true);
      n.putBoolean("usual", n.getString("item").equals(n.getString("favorite")));
      n.remove("craving");
      if (Visits.guest(m)) Menu.remember(p, item);
      return true;
    }
    return false;
  }

  static Component words(CompoundTag n, String part, Object... args) {
    String key = "wayfare.tastes." + n.getString("mood") + "." + part + ".";
    return Component.translatable(key + Voice.draw(n, key, 2, 0), args);
  }

  static Component line(Mob m, String part) {
    var n = Visits.data(m);
    var dislike = Component.translatable("wayfare.ingredient." + n.getString("avoid"));
    var best = Cookbook.item(n.getString("bestDish")).getDescription();
    return switch (part) {
      case "tasteGive" -> Component.translatable("wayfare.give",
          offered(n).getDescription().copy().withStyle(ChatFormatting.GOLD));
      case "tasteOffer" -> n.contains("offeredDish") ? words(n, "yes")
          : n.getBoolean("declinedIngredient") ? words(n, "avoid", dislike) : words(n, "hold");
      case "tasteMemory" -> words(n, "fond", best);
      case "tasteRecall" -> Component.translatable("wayfare.surprise.remember", best);
      default -> {
        var line = Component.empty();
        if (n.contains("favorite"))
          line.append(words(n, "like", Cookbook.item(n.getString("favorite")).getDescription()));
        if (n.contains("avoid")) {
          if (n.contains("favorite")) line.append(" ");
          line.append(words(n, "avoid", dislike));
        }
        yield line;
      }
    };
  }
}

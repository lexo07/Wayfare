package iron.wayfare;

import com.mojang.logging.LogUtils;
import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;

public final class Menu {
  static final TagKey<Item> INCLUDE = TagKey.create(Registries.ITEM, Wayfare.id("meals"));
  static final TagKey<Item> EXCLUDE = TagKey.create(Registries.ITEM, Wayfare.id("excluded"));
  static final Pattern AVOID =
      Pattern.compile(
          "(^|_)(raw|uncooked|rotten|poisonous|poison|spoiled|moldy|mouldy|toxic|unripe|inedible|unbaked|dough|batter|seed|seeds|potion|flask|bait|burnt|charred|flour|feed|unfinished|creative|debug|test|kibble|forage|medicine|tobacco|cigarette|mash|yeast|lure|pet_food|spawn|bottle_of_war)($|_)");
  static final Set<String> NEVER =
      Set.of(
          "beef",
          "porkchop",
          "mutton",
          "cod",
          "salmon",
          "chicken",
          "rabbit",
          "pufferfish",
          "tropical_fish",
          "spider_eye",
          "chorus_fruit",
          "suspicious_stew",
          "enchanted_golden_apple",
          "ominous_bottle",
          "potion",
          "milk_bucket",
          "dried_kelp_block",
          "fermented_spider_eye",
          "dog_food",
          "bacon",
          "minced_beef",
          "mutton_chops",
          "salmon_slice",
          "cod_slice",
          "reindeer",
          "ham",
          "lamb_ham",
          "pie_crust",
          "coffee_beans",
          "yerba_mate_leaf",
          "rooibos_leaf",
          "tea_blossom",
          "minced_midas_fish",
          "sliced_snatcher_squid",
          "tuna_slice",
          "barracuda_steak",
          "barracuda_burger",
          "golden_apple");
  static final List<Item> menu = new ArrayList<>();
  static final Set<Item> unsuitableForPets = new HashSet<>();
  static final Map<String, Integer> counts = new TreeMap<>();

  static String summary() {
    return menu.size() + " menu items • " + counts;
  }

  static void refresh(net.minecraft.server.MinecraftServer server) {
    unsuitableForPets.clear();
    menu.clear();
    counts.clear();
    Pantry.indexRecipes(server);
    var candidates = new ArrayList<Item>();
    for (Item item : BuiltInRegistries.ITEM) {
      var key = BuiltInRegistries.ITEM.getKey(item);
      try {
        ItemStack stack = item.getDefaultInstance();
        if (stack.isEmpty() || stack.is(EXCLUDE) || !edible(stack, key)) continue;
        candidates.add(item);
      } catch (RuntimeException ex) {
        LogUtils.getLogger().debug("Wayfare could not query {}", key, ex);
      }
    }
    Meals.index(candidates);
    for (Item item : candidates) {
      if (Meals.eligible(item).isEmpty()) continue;
      var key = BuiltInRegistries.ITEM.getKey(item);
      menu.add(item);
      String name = key.getPath();
      if ((key.getNamespace().equals("vinery") && !name.contains("juice") && !name.equals("cherry"))
          || ADULT.matcher(name).find()) unsuitableForPets.add(item);
      counts.merge(key.getNamespace(), 1, Integer::sum);
    }
    Pantry.indexMenu();
    Specials.index(menu);
    Tastes.index();
    LogUtils.getLogger().info("Wayfare menu: {}", summary());
  }

  static boolean edible(ItemStack s, ResourceLocation id) {
    String n = id.getPath();
    if (id.getNamespace().equals("tide") || n.startsWith("dried_") && n.endsWith("_tea"))
      return false;
    if (s.getTags().anyMatch(k -> k.location().getPath().startsWith("foods/raw_"))) return false;
    if (AVOID.matcher(n).find() || NEVER.contains(n) || s.isDamageableItem()) return false;
    FoodProperties f = s.get(DataComponents.FOOD);
    UseAnim use = s.getUseAnimation();
    if (use == UseAnim.DRINK) return false;
    if (f == null && (use == UseAnim.EAT || s.is(INCLUDE))) f = s.getFoodProperties(null);
    if (f == null) return use == UseAnim.EAT;
    if (f.effects().stream()
        .anyMatch(
            effect ->
                effect.effect().getEffect().value().getCategory()
                    == net.minecraft.world.effect.MobEffectCategory.HARMFUL)) return false;
    return f.nutrition() > 0;
  }

  // Share recent orders across all visitors at this kitchen, including members of a group.
  private static final String HISTORY = "wayfare:recent_dishes";

  static void remember(ServerPlayer p, Item dish) {
    var recent = p.getPersistentData().getList(HISTORY, Tag.TAG_STRING);
    var name = StringTag.valueOf(Cookbook.key(dish));
    recent.remove(name);
    recent.add(name);
    while (recent.size() > 6) recent.remove(0);
    p.getPersistentData().put(HISTORY, recent);
  }

  private static Set<Item> recent(ServerPlayer p) {
    var seen = new LinkedHashSet<Item>();
    for (var name : p.getPersistentData().getList(HISTORY, Tag.TAG_STRING))
      seen.add(Cookbook.item(name.getAsString()));
    return seen;
  }

  static Item choose(ServerPlayer p, String kind) {
    return choose(p, kind, new CompoundTag(), Specials.at(p));
  }

  static Item choose(ServerPlayer p, String kind, CompoundTag tastes, Specials specials) {
    if (menu.isEmpty()) return null;
    var r = p.getRandom();
    var seen = recent(p);
    Item favorite = Cookbook.item(tastes.getString("favorite"));
    var avoid = Tastes.avoided(tastes);
    if (r.nextInt(100) < 80) {
      var pantry = Pantry.read(p, kind);
      pantry.ready.removeIf(avoid::contains);
      pantry.cookable.removeIf(avoid::contains);
      if ((pantry.ready.contains(favorite) || pantry.cookable.contains(favorite))
          && r.nextInt(100) < (tastes.getBoolean("loyal") ? 32 : 16)) return favorite;
      if (r.nextInt(100) < 35) {
        Item fresh = Tastes.recent(p, tastes, pantry, seen);
        if (fresh != null) return fresh;
      }
      pantry.ready.removeIf(seen::contains);
      pantry.cookable.removeIf(seen::contains);
      Item local = pantry.pick(p, kind, null, specials);
      if (local != null) return local;
    }
    var skip = new HashSet<>(seen);
    skip.addAll(avoid);
    Item fresh = specials.pick(p, kind, menu, null, skip);
    if (fresh != null) return fresh;
    // Very small menus cycle oldest first, while still respecting reloads and diets.
    for (Item old : seen)
      if (!avoid.contains(old) && Pantry.foods.contains(old) && old.isEnabled(p.level().enabledFeatures())
          && fits(kind, old)) return old;
    // A tiny datapack may have only one suitable meal. Never promise to avoid its ingredients.
    tastes.remove("avoid");
    return specials.pick(p, kind, menu, null);
  }

  static final Set<String> PEOPLE = Set.of("zombie", "villager", "skeleton", "creeper", "traveler");
  static final Pattern ADULT =
      Pattern.compile(
          "wine|beer|whiskey|rum_|vodka|whisky|cider|liqueur|ale_|chocolate|coffee|cocoa|brandy|cocktail|mead|martini|mojito|sake|tequila|bourbon");

  static boolean fits(String kind, Item item) {
    String n = BuiltInRegistries.ITEM.getKey(item).getPath();
    if (n.contains(kind)
        || n.contains("pork") && kind.equals("pig")
        || n.contains("mutton") && kind.equals("sheep")
        || n.contains("beef") && kind.equals("cow")) return false;
    return PEOPLE.contains(kind) || !unsuitableForPets.contains(item);
  }

  static Item dish(Mob m) {
    var key = ResourceLocation.tryParse(Visits.data(m).getString("item"));
    return key == null ? Items.AIR : BuiltInRegistries.ITEM.get(key);
  }

  static int price(Item item) {
    return Meals.price(item);
  }

  // Revalidate saved orders before a visitor speaks, including pets and reloaded chits.
  static boolean ensure(ServerPlayer p, Mob m) {
    if (Visits.data(m).getBoolean("social")) return true;
    Item current = dish(m);
    if (Pantry.foods.contains(current) && current.isEnabled(p.level().enabledFeatures()))
      return true;
    var n = Visits.data(m);
    n.remove("recentRequest");
    Item replacement = choose(p, n.getString("kind"), n, Specials.at(p));
    if (replacement == null) {
      Visits.finish(p, m, false);
      return false;
    }
    n.putString("item", Cookbook.key(replacement));
    if (Visits.guest(m)) remember(p, replacement);
    n.remove("craving");
    n.remove("usual");
    n.remove("alternative");
    // A data reload invalidated the promised dish. Give the new recipe its own wait.
    if (Visits.guest(m) && n.getBoolean("accepted")) Patience.start(p, m);
    Chits.update(p, m);
    return true;
  }

  static Item alternative(ServerPlayer p, Mob m) {
    Item original = dish(m);
    String kind = Visits.data(m).getString("kind");
    var specials = Specials.at(p);
    var seen = recent(p);
    var pantry = Pantry.read(p, kind);
    var avoid = Tastes.avoided(Visits.data(m));
    seen.addAll(avoid);
    pantry.ready.removeIf(seen::contains);
    pantry.cookable.removeIf(seen::contains);
    Item local = pantry.pick(p, kind, original, specials);
    if (local != null) return local;
    var other = specials.pick(p, kind, menu, original, seen);
    if (other == null) other = specials.pick(p, kind, menu, original, avoid);
    return other == null ? original : other;
  }

  // Validate the full order before taking even one serving. Serving bowls can occupy
  // just-emptied slots, so collect the actual food stacks before returning containers.
  static boolean serve(ServerPlayer p, Item item, int count) {
    if (item == Items.AIR || !Pantry.foods.contains(item)) return false;
    var slots = new ArrayList<ItemStack>();
    int have = 0;
    for (var s : p.getInventory().items)
      if (s.is(item)) {
        slots.add(s);
        have += s.getCount();
      }
    if (p.getOffhandItem().is(item)) {
      slots.add(p.getOffhandItem());
      have += p.getOffhandItem().getCount();
    }
    if (have < count) return false;
    if (p.isCreative()) return true;
    int i = 0;
    while (count-- > 0) {
      while (slots.get(i).isEmpty()) i++;
      take(p, slots.get(i));
    }
    return true;
  }

  static void give(ServerPlayer p, ItemStack s) {
    if (!s.isEmpty() && !p.addItem(s)) p.drop(s, false);
  }

  static ItemStack container(ItemStack one) {
    var f = one.get(DataComponents.FOOD);
    ItemStack empty =
        f == null
            ? ItemStack.EMPTY
            : f.usingConvertsTo().map(ItemStack::copy).orElse(ItemStack.EMPTY);
    if (empty.isEmpty() && one.hasCraftingRemainingItem()) empty = one.getCraftingRemainingItem();
    return empty;
  }

  static void take(ServerPlayer p, ItemStack s) {
    ItemStack empty = container(s.copyWithCount(1));
    s.shrink(1);
    give(p, empty);
  }
}

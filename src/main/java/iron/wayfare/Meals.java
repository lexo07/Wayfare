package iron.wayfare;

import static iron.wayfare.Cookbook.*;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.*;

/** Compiled once per recipe reload. Only completed dishes enter the visitor pools. */
final class Meals {
  private static final Map<Item, List<Plan>> offers = new IdentityHashMap<>();
  private static final Map<Item, Integer> effort = new IdentityHashMap<>();
  private static final Pattern COMPONENT =
      Pattern.compile(
          "(^|_)(flour|batter|dough|stock|broth|syrup|vinegar|yeast|butter|oil|salt|sauce|mayonnaise|mustard|dressing|jam|jelly|mixture|paste|patty|cutlet|fillet|cheese|mozzarella|tofu|crust|base|icing|sugar|spice|seasoning|cream_cheese|noodles_uncooked|chopped|grated|minced|puree|lard|juice|concentrate|extract|powder|slices|seeds|bread|toast|bun)$");
  private static final Pattern SUPPLY =
      Pattern.compile(
          "(^|_)(milk|milk_bucket|milk_bottle|wheat|sugar|honey|egg|eggs|pumpkin|cocoa_beans|mushroom|rice|salt|flour|oil|yeast|spice|cinnamon|spices|seasoning|jam|dough|batter|pasta|noodles|sauce|butter|crust|vinegar|stock|cheese|cream|grain|pepper|corn|oats|seaweed|nori|syrup|tofu|vanilla|garlic|kelp|bean|beans|chocolate|ginger)$");

  static List<Plan> eligible(Item item) {
    return offers.getOrDefault(item, List.of());
  }

  static int price(Item item) {
    return effort.getOrDefault(item, 0);
  }

  static void clear() {
    offers.clear();
    effort.clear();
  }

  private static String name(Item i) {
    return BuiltInRegistries.ITEM.getKey(i).getPath();
  }

  private static boolean supply(Item item) {
    if (item == Items.AIR
        || item == Items.BOWL
        || item == Items.WATER_BUCKET
        || item == Items.GLASS_BOTTLE
        || item == Items.BUCKET) return false;
    var stack = item.getDefaultInstance();
    if (stack.isDamageableItem() || item == Items.POTION) return false;
    return stack.has(DataComponents.FOOD)
        || stack.getUseAnimation() == UseAnim.EAT
        || SUPPLY.matcher(name(item)).find()
        || stack
            .getTags()
            .anyMatch(
                t -> {
                  String path = t.location().getPath();
                  return path.startsWith("foods/")
                      || path.startsWith("crops/")
                      || path.startsWith("milk")
                      || path.equals("eggs");
                });
  }

  // Overlapping tags can be satisfied by the same ingredient. Count each group once.
  static List<Need> ingredients(Plan plan, Item result) {
    var rows = new ArrayList<Need>();
    Set<Item> seen = new HashSet<>();
    Item vessel = Menu.container(result.getDefaultInstance()).getItem();
    for (var n : plan.rows()) {
      if (n.unit().equals("tool")
          || n.unit().equals("serve")
          || n.unit().equals("water")
          || n.choices().isEmpty()) continue;
      if (n.choices().contains(result)
          || n.choices().contains(vessel)
          || n.choices().stream().noneMatch(Meals::supply)) continue;
      if (Collections.disjoint(seen, n.choices())) rows.add(n);
      seen.addAll(n.choices());
    }
    return rows;
  }

  // Bounded preparation cost. An unpacking loop or a choice of a raw crop adds no extra work.
  private static int prep(Item i, Set<Item> path, int depth) {
    if (depth == 0 || storage(i) || !path.add(i)) return 0;
    int best = Integer.MAX_VALUE;
    for (Plan plan : plans(i)) {
      if (plan.rows().size() > 32) continue;
      var inputs = ingredients(plan, i);
      if (inputs.isEmpty()
          || inputs.stream()
              .anyMatch(n -> n.choices().stream().anyMatch(x -> path.contains(x) || storage(x))))
        continue;
      int points = 1;
      if (depth > 1) for (Need n : inputs) points += step(n, path, depth - 1);
      best = Math.min(best, points);
    }
    path.remove(i);
    return best == Integer.MAX_VALUE ? 0 : best;
  }

  private static int step(Need need, Set<Item> path, int depth) {
    if (need.choices().isEmpty() || need.choices().size() > 16) return 0;
    int best = Integer.MAX_VALUE;
    for (Item i : need.choices()) {
      best = Math.min(best, prep(i, path, depth));
      if (best == 0) break;
    }
    return best;
  }

  static void index(List<Item> candidates) {
    clear();
    var components = new HashSet<Item>();
    for (Item i : candidates) {
      if (storage(i)) continue;
      for (Plan plan : plans(i))
        for (var n : plan.rows())
          if (!n.unit().equals("tool") && !n.unit().equals("serve"))
            for (Item component : n.choices()) if (component != i) components.add(component);
    }
    for (Item i : candidates) {
      if (storage(i) || components.contains(i) || COMPONENT.matcher(name(i)).find()) continue;
      for (Plan plan : plans(i)) {
        if (plan.rows().size() > 32 || plan.rows().stream().anyMatch(n -> n.choices().contains(i)))
          continue;
        var inputs = ingredients(plan, i);
        if (inputs.size() < 2) continue;
        var path = new HashSet<>(Set.of(i));
        int extra = 0;
        for (var need : inputs) extra += step(need, path, 2);
        int score = inputs.size() - 1 + Math.min(4, extra);
        effort.merge(i, Math.min(12, score), Math::min);
        offers.computeIfAbsent(i, k -> new ArrayList<>()).add(plan);
      }
    }
  }
}

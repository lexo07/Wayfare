package iron.wayfare;

import com.mojang.logging.LogUtils;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;

/** Only the server chooses a recipe. Never walk the recipe manager in the render or tick loop. */
final class Cookbook {
  record Source(ResourceLocation id, Recipe<?> recipe, int yield, String type) {}

  record Need(List<Item> choices, int count, String unit) {}

  record Plan(String station, int yield, List<Need> rows) {}

  static final Map<Item, List<Source>> sources = new IdentityHashMap<>();
  static final Map<Item, List<Plan>> cooked = new IdentityHashMap<>();
  static final Set<ResourceLocation> assemblies = new HashSet<>();

  static String key(Item item) {
    return BuiltInRegistries.ITEM.getKey(item).toString();
  }

  static Item item(String id) {
    var at = ResourceLocation.tryParse(id);
    return at == null ? Items.AIR : BuiltInRegistries.ITEM.get(at);
  }

  static void clear() {
    sources.clear();
    cooked.clear();
    assemblies.clear();
    Preparation.decoration.clear();
  }

  static void index(RecipeHolder<?> h, ItemStack out) {
    var recipe = h.value();
    String type = BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer()).toString();
    if (type.equals("farmersrespite:brewing")
        && call(recipe, "getResultFluid") instanceof FluidStack fluid) {
      String name = BuiltInRegistries.FLUID.getKey(fluid.getFluid()).getPath();
      Item drink = item("farmersrespite:" + name);
      if (drink == Items.AIR) drink = item("farmersdelight:" + name);
      if (drink != Items.AIR) out = new ItemStack(drink, Math.max(1, fluid.getAmount() / 250));
    }
    if (type.equals("bakery:blank_cake_interaction")) Preparation.cake(recipe);
    if (out.isEmpty()) return;
    sources
        .computeIfAbsent(out.getItem(), k -> new ArrayList<>())
        .add(new Source(h.id(), recipe, out.getCount(), type));
  }

  // These are actual grid recipes reassigned to the assembly board by Hands On.
  static void boards() {
    if (!ModList.get().isLoaded("handson_delight")) return;
    try {
      if (com.pockyl.handson_delight.HandsOnConfig.removeCraftingRecipes())
        for (var a : com.pockyl.handson_delight.assembly.AssemblyRecipes.all())
          assemblies.add(a.id());
    } catch (LinkageError | RuntimeException e) {
      LogUtils.getLogger().warn("Wayfare could not read board assignments", e);
    }
  }

  // Optional recipe extensions expose e.g. vessels and fluids outside getIngredients().
  static Object call(Object instance, String name) {
    if (instance == null) return null;
    try {
      return instance.getClass().getMethod(name).invoke(instance);
    } catch (ReflectiveOperationException | LinkageError ignored) {
      return null;
    }
  }

  static List<Item> options(Ingredient in) {
    return Arrays.stream(in.getItems())
        .filter(s -> !s.isEmpty() && in.test(s))
        .map(ItemStack::getItem)
        .distinct()
        .sorted(Comparator.comparing(Cookbook::key))
        .toList();
  }

  static void add(List<Need> rows, Item item, int count, String unit) {
    if (item != Items.AIR && count > 0) rows.add(new Need(List.of(item), count, unit));
  }

  static void vessel(List<Need> rows, Item item) {
    if (item != Items.AIR && rows.stream().noneMatch(n -> n.choices.contains(item)))
      add(rows, item, 1, "serve");
  }

  static Plan read(Source source) {
    var recipe = source.recipe;
    var rows = new ArrayList<Need>();
    for (var in : recipe.getIngredients()) {
      if (in.isEmpty()) continue;
      var choices = options(in);
      if (choices.isEmpty()) return null;
      int i = 0;
      while (i < rows.size() && !rows.get(i).choices.equals(choices)) i++;
      if (i == rows.size()) rows.add(new Need(choices, 1, ""));
      else rows.set(i, new Need(choices, rows.get(i).count + 1, ""));
    }
    String type = source.type;
    String station =
        switch (type) {
          case "minecraft:crafting_shapeless", "minecraft:crafting_shaped" ->
              assemblies.contains(source.id) ? "Cutting Board" : "Crafting Table";
          case "minecraft:smelting" -> "Furnace";
          case "minecraft:smoking" -> "Smoker";
          case "minecraft:campfire_cooking" -> "Campfire";
          case "farmersdelight:cooking", "farm_and_charm:pot_cooking" -> "Cooking Pot";
          case "farmersdelight:cutting",
              "farm_and_charm:cutting_board",
              "farm_and_charm:cutting_board_assembly" ->
              "Cutting Board";
          case "farm_and_charm:stove" -> "Stove";
          case "farm_and_charm:drying" -> "Drying Silo";
          case "farm_and_charm:crafting_bowl" -> "Crafting Bowl";
          case "farm_and_charm:mincer" -> "Mincer";
          case "farm_and_charm:roaster" -> "Roaster";
          case "vinery:wine_fermentation" -> "Fermentation Barrel";
          case "vinery:apple_fermenting", "vinery:apple_mashing" -> "Apple Press";
          case "bakery:jam_cooking" -> "Jam Pot";
          case "brewery:brewing" -> "Brewing Station";
          case "herbalbrews:kettle_brewing", "farmersrespite:brewing" -> "Tea Kettle";
          case "culturaldelights:baking" -> "Oven";
          case "culturaldelights:aging" -> "Vat";
          case "barbequesdelight:grilling" -> "Grill";
          case "barbequesdelight:skewering" -> "Skewering";
          default -> {
            String path = type.substring(type.indexOf(':') + 1).replace('_', ' ');
            yield Character.toUpperCase(path.charAt(0)) + path.substring(1);
          }
        };
    if (type.startsWith("barbequesdelight:") && rows.isEmpty()) Preparation.barbecue(recipe, rows);
    if (type.equals("bakery:jam_cooking")) vessel(rows, item("bakery:jar"));
    if (type.equals("brewery:brewing")) add(rows, Items.WATER_BUCKET, 1, "");
    if (type.equals("culturaldelights:aging")
        && call(recipe, "getContainer") instanceof Ingredient container
        && !container.isEmpty()) {
      var choices = options(container);
      if (!choices.isEmpty() && rows.stream().noneMatch(row -> row.choices.equals(choices)))
        rows.add(new Need(choices, 1, "serve"));
    }
    if (type.equals("farmersdelight:cutting") && call(recipe, "getTool") instanceof Ingredient in) {
      var tools = options(in);
      if (!tools.isEmpty()) rows.add(new Need(tools, 1, "tool"));
    }
    if (type.equals("farmersdelight:cooking")
        && call(recipe, "getOutputContainer") instanceof ItemStack s) vessel(rows, s.getItem());
    if (type.equals("farm_and_charm:pot_cooking")
        && Boolean.TRUE.equals(call(recipe, "isContainerRequired"))
        && call(recipe, "getContainerItem") instanceof ItemStack s) vessel(rows, s.getItem());
    if ((type.equals("farm_and_charm:roaster") || type.equals("culturaldelights:aging"))
        && call(recipe, "getContainer") instanceof ItemStack s) vessel(rows, s.getItem());
    if (type.equals("vinery:wine_fermentation")) {
      Object juice = call(recipe, "getJuiceData");
      if (call(juice, "type") instanceof String id && call(juice, "amount") instanceof Integer num)
        add(
            rows,
            item("vinery:" + (id.equals("apple") ? "apple_juice" : id + "_grapejuice")),
            num,
            "juice");
      if (Boolean.TRUE.equals(call(recipe, "isWineBottleRequired")))
        vessel(rows, item("vinery:wine_bottle"));
    }
    if (type.equals("vinery:apple_fermenting")) vessel(rows, item("vinery:wine_bottle"));
    if (type.equals("herbalbrews:kettle_brewing")
        && call(recipe, "getRequiredWater") instanceof Integer amount)
      add(rows, Items.WATER_BUCKET, amount, "water");
    if (type.equals("farmersrespite:brewing")
        && call(recipe, "getInputFluid") instanceof FluidStack f) {
      add(rows, f.getFluid().getBucket(), f.getAmount(), "mB");
      vessel(rows, Items.GLASS_BOTTLE);
    }
    return rows.isEmpty() || rows.stream().anyMatch(n -> n.choices.isEmpty())
        ? null
        : new Plan(station, source.yield, rows);
  }

  static List<Plan> plans(Item item) {
    return cooked.computeIfAbsent(
        item,
        k -> {
          var list = new ArrayList<Plan>();
          var recipes = sources.get(k);
          if (recipes != null) {
            recipes.sort(Comparator.comparing(Source::id));
            for (var s : recipes)
              try {
                var plan = read(s);
                if (plan != null
                    && !plan.rows.stream()
                        .anyMatch(n -> n.choices.size() == 1 && n.choices.getFirst() == item))
                  list.add(plan);
              } catch (RuntimeException err) {
                LogUtils.getLogger().debug("Skipped recipe {}", s.id, err);
              }
          }
          if (list.isEmpty()) {
            Plan extra = Preparation.manual(k);
            if (extra != null
                && !extra.rows.isEmpty()
                && extra.rows.stream().noneMatch(n -> n.choices.isEmpty())) list.add(extra);
          }
          return list;
        });
  }

  static boolean storage(Item item) {
    String key = key(item);
    return key.endsWith("_crate")
        || key.endsWith("_block")
        || key.endsWith("_sack")
        || key.endsWith("_bag")
        || key.endsWith("_bale")
        || key.endsWith("_basket")
        || key.endsWith("_bundle")
        || key.endsWith("_box");
  }

  static int units(Need n, int count, Plan plan) {
    return switch (n.unit) {
      case "tool" -> 1;
      case "serve", "each" -> count;
      case "juice" -> {
        int per = Math.max(1, net.satisfy.vinery.platform.PlatformHelper.getMaxFluidIncrease());
        yield (n.count * ((count + plan.yield - 1) / plan.yield) + per - 1) / per;
      }
      default -> n.count * ((count + plan.yield - 1) / plan.yield);
    };
  }

  private final Map<Item, Integer> stock = new IdentityHashMap<>();

  Cookbook(ServerPlayer p) {
    stock.putAll(Pantry.storage(p));
    for (var stack : p.getInventory().items)
      stock.merge(stack.getItem(), stack.getCount(), Integer::sum);
    var off = p.getOffhandItem();
    stock.merge(off.getItem(), off.getCount(), Integer::sum);
  }

  private int score(Plan plan, int count) {
    int missing = 0;
    for (var n : plan.rows) {
      int need = units(n, count, plan);
      for (Item i : n.choices) need -= stock.getOrDefault(i, 0);
      if (need > 0) missing++;
    }
    return missing * 100 / plan.rows.size()
        + (plan.station.equals("Campfire") ? 3 : plan.station.equals("Furnace") ? 2 : 0);
  }

  // One finite preparation tree per ticket. Skip unpacking/storage loops and reusable equipment.
  private int remaining;

  CompoundTag page(Item dish, int count) {
    remaining = 32;
    return page(dish, count, new HashSet<>());
  }

  private CompoundTag page(Item dish, int count, Set<Item> path) {
    var out = new CompoundTag();
    out.putString("item", key(dish));
    out.putInt("count", count);
    if (path.size() >= 5 || remaining <= 0 || !path.add(dish)) return out;
    remaining--;
    Plan best = null;
    int value = Integer.MAX_VALUE;
    for (var plan : path.size() == 1 ? Meals.eligible(dish) : plans(dish)) {
      if (plan.rows.size() > 32
          || plan.rows.stream().anyMatch(n -> n.choices.stream().allMatch(path::contains)))
        continue;
      if (path.size() > 1
          && plan.rows.stream()
              .anyMatch(
                  n ->
                      n.choices.stream()
                          .allMatch(
                              i -> {
                                String k = key(i);
                                return k.contains(":wild_")
                                    || k.endsWith("_colony")
                                    || k.endsWith("_ore")
                                    || k.endsWith("_ball")
                                    || k.endsWith("_crate")
                                    || k.equals("minecraft:hay_block");
                              }))) continue;
      if (plan.rows.size() == 1
          && plan.rows.getFirst().choices.stream().allMatch(Cookbook::storage)
          && plan.yield >= 4
          && !plan.station.equals("Cutting Board")) continue;
      int score = score(plan, count);
      if (score < value) {
        best = plan;
        value = score;
      }
    }
    if (best != null) {
      out.putString("station", best.station);
      var rows = new ListTag();
      for (var n : best.rows) {
        int need = units(n, count, best);
        var options = new ArrayList<>(n.choices);
        if (!n.unit.equals("tool"))
          options.sort(
              Comparator.<Item>comparingInt(i -> -Math.min(need, stock.getOrDefault(i, 0)))
                  .thenComparing(i -> !key(i).startsWith("minecraft:")));
        var line = new CompoundTag();
        line.putInt("count", need);
        line.putString("unit", n.unit);
        var choices = new ListTag();
        for (Item item : options) choices.add(StringTag.valueOf(key(item)));
        line.put("choices", choices);
        Item item = options.getFirst();
        if ((n.unit.isEmpty() || n.unit.equals("juice") || n.unit.equals("each"))
            && !path.contains(item)
            && (!storage(item) || best.station.equals("Plate the feast"))
            && remaining > 0
            && item != Items.BOWL
            && item != Items.GLASS_BOTTLE
            && !item.getDefaultInstance().isDamageableItem()) {
          var prep = page(item, need, path);
          if (prep.contains("rows")) line.put("prep", prep);
        }
        rows.add(line);
      }
      out.put("rows", rows);
    }
    path.remove(dish);
    return out;
  }
}

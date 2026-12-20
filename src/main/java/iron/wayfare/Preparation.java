package iron.wayfare;

import static iron.wayfare.Cookbook.*;

import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;

/** Finishing steps that give a serving through block interactions rather than recipe output. */
final class Preparation {
  static final Map<String, Recipe<?>> decoration = new HashMap<>();

  static void cake(Recipe<?> r) {
    if (call(call(r, "result"), "setBlock") instanceof ResourceLocation id)
      decoration.put(id.toString(), r);
  }

  static List<Item> tag(String id) {
    return options(Ingredient.of(TagKey.create(Registries.ITEM, ResourceLocation.parse(id))));
  }

  static void knife(List<Need> rows) {
    var knives = new ArrayList<>(tag("bakery:knives"));
    Item breadKnife = item("bakery:bread_knife");
    if (knives.remove(breadKnife)) knives.addFirst(breadKnife);
    if (!knives.isEmpty()) rows.add(new Need(knives, 1, "tool"));
  }

  static Plan manual(Item output) {
    String id = key(output);
    var rows = new ArrayList<Need>();
    if (id.startsWith("bakery:")) {
      String base = id.replace("_slice", "").replace("glowberry_pie", "glowberry_tart");
      if (id.endsWith("_cupcake")) base += "_block";
      if (id.endsWith("_glazed_cookie")) base = base.replace("_glazed_cookie", "_cookie_block");
      var stage = decoration.get(base);
      if (stage != null && call(stage, "ingredient") instanceof Ingredient in) {
        String shape = String.valueOf(call(stage, "stage"));
        add(rows, item(shape.equals("CAKE") ? "bakery:cake_dough" : "bakery:sweet_dough"), 1, "");
        if (shape.equals("COOKIE")) add(rows, item("bakery:rolling_pin"), 1, "tool");
        if (!shape.equals("CAKE")) knife(rows);
        rows.add(new Need(options(in), 1, ""));
        if (shape.equals("CAKE")) knife(rows);
        return new Plan("Baker's Station", 4, rows);
      }
      if (id.endsWith("_slice") && item(base) != Items.AIR) {
        add(rows, item(base), 1, "");
        knife(rows);
        return new Plan("Slice to serve", 4, rows);
      }
      if (id.equals("bakery:cornet") || id.equals("bakery:jam_roll")) {
        boolean roll = id.endsWith("roll");
        add(
            rows,
            item(roll ? "bakery:sponge_sheet" : "bakery:cornet_shell"),
            1,
            roll ? "" : "each");
        rows.add(new Need(tag("bakery:jam"), 1, ""));
        if (roll) knife(rows);
        else return new Plan("Baker's Station", 4, rows);

        return new Plan("Baker's Station", 5, rows);
      }
    }
    if (id.startsWith("vinery:") && id.endsWith("_grapejuice")) {
      String[] kind = id.substring(7).split("_");
      String fruit = kind.length == 2 ? kind[0] + "_grape" : kind[1] + "_grapes_" + kind[0];
      add(rows, item("vinery:" + fruit), 6, "");
      vessel(rows, item("vinery:wine_bottle"));
      return new Plan("Grapevine Pot", 2, rows);
    }
    if (id.startsWith("farm_and_charm:") && id.endsWith("_tea_cup")) {
      add(rows, item(id.replace("_cup", "")), 1, "");
      vessel(rows, Items.GLASS_BOTTLE);
      return new Plan("Pour from jug", 2, rows);
    }
    if (id.equals("culturaldelights:caramelized_marshmallow_on_a_stick")) {
      add(rows, item("culturaldelights:marshmallow_on_a_stick"), 1, "");
      return new Plan("Toast over fire", 1, rows);
    }
    if (id.equals("beachparty:coconut_open")) {
      add(rows, item("beachparty:coconut"), 1, "");
      return new Plan("Crack coconut", 2, rows);
    }
    if (item(id + "_block") instanceof BlockItem block && sources.containsKey(block)) {
      var amount = call(block.getBlock(), "getMaxServings");
      if (amount instanceof Integer || id.equals("vanilladelight:milky_pumpkin")) {
        add(rows, block, 1, "");
        vessel(rows, Items.BOWL);
        return new Plan("Plate the feast", amount instanceof Integer n ? Math.max(1, n) : 4, rows);
      }
    }
    return null;
  }

  static void barbecue(Recipe<?> r, List<Need> rows) {
    for (String name : List.of("ingredient", "side", "tool"))
      try {
        if (r.getClass().getField(name).get(r) instanceof Ingredient in && !in.isEmpty()) {
          int count = 1;
          try {
            count = r.getClass().getField(name + "Count").getInt(r);
          } catch (NoSuchFieldException ignored) {
          }
          if (count > 0) rows.add(new Need(options(in), count, ""));
        }
      } catch (ReflectiveOperationException ignored) {
      }
  }
}

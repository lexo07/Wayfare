package iron.wayfare;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.*;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;

final class Payment {
  // Each entry is a possible trade, with quantities chosen for a modest meal.
  // Silver resolves through the common ingot tag, with iron for packs without it.
  record Gift(Item item, int count) {}

  static final TagKey<Item> SILVER =
      TagKey.create(Registries.ITEM, ResourceLocation.parse("c:ingots/silver"));
  static final Map<String, String> GIFTS =
      Map.ofEntries(
          Map.entry(
              "wolf",
              "beef:2 rabbit:2 chicken:2 mutton:2 porkchop:2 white_wool:3 string:5 feather:6"
                  + " rabbit_hide:4 leather:3 bone:5"),
          Map.entry(
              "zombie",
              "bone:6 iron_ingot:2 copper_ingot:5 stick:14 #silver:2 carrot:6 potato:6 wheat:8"
                  + " beetroot:6 melon_slice:8 stone_sword stone_axe wooden_sword iron_sword"
                  + " iron_axe"),
          Map.entry(
              "skeleton", "arrow:16 bone:7 flint:6 bow string:5 feather:7 bone_meal:10"),
          Map.entry(
              "creeper",
              "gunpowder:5 fire_charge:3 gunpowder:4 sand:16 red_sand:12"),
          Map.entry(
              "villager",
              "emerald:2 book:3 honey_bottle:2 bread:5 pumpkin:4 golden_carrot:2"
                  + " experience_bottle:2 leather:4"),
          Map.entry(
              "cat",
              "cod:4 salmon:3 rabbit_hide:4 rabbit_foot feather:6 string:6 phantom_membrane"
                  + " chicken:3"),
          Map.entry(
              "fox",
              "sweet_berries:10 glow_berries:7 rabbit_hide:5 sweet_berries:9 rabbit:2 egg:5 feather:7"
                  + " chicken:3"),
          Map.entry(
              "polar_bear",
              "cod:5 salmon:4 packed_ice:8 ice:12 snow_block:8 salmon:5"),
          Map.entry("traveler", "iron_ingot:2 copper_ingot:4 coal:5 emerald:2 book:2"),
          Map.entry("pet", "sweet_berries:8 feather:6 wheat:8 string:5 rabbit_hide:4"),
          Map.entry(
              "cow", "leather:4 milk_bucket wheat:10 hay_block:2 leather:3"),
          Map.entry(
              "pig",
              "carrot:7 potato:8 beetroot:6 brown_mushroom:5 red_mushroom:5 melon_slice:10"
                  + " golden_carrot:2 rooted_dirt:8"),
          Map.entry(
              "sheep",
              "white_wool:5 gray_wool:4 brown_wool:4 black_wool:4 string:8 shears light_gray_wool:4"),
          Map.entry(
              "rabbit",
              "carrot:7 dandelion:7 sugar_cane:8 wheat_seeds:10 rabbit_hide:5 rabbit_foot"
                  + " golden_carrot:2 beetroot_seeds:7"),
          Map.entry(
              "chicken",
              "egg:6 feather:9 wheat_seeds:12 pumpkin_seeds:6 melon_seeds:6 beetroot_seeds:7"
                  + " feather:8 wheat:9"));
  // Each extra preparation step, large order and tip comes from the same guest.
  // The larger gift is chosen once, so asking about payment cannot reroll it.
  record Bundle(String extra, String specials, String tip) {}
  static final Map<String, Bundle> BUNDLES =
      Map.ofEntries(
          Map.entry("wolf", new Bundle("bone", "beef:2 mutton:2 leather:2 rabbit:2", "white_wool:2")),
          Map.entry("zombie", new Bundle("iron_nugget:2", "iron_ingot #silver copper_ingot:3", "iron_ingot")),
          Map.entry("skeleton", new Bundle("arrow:2", "spectral_arrow:5 bone_block flint:3", "bone:3")),
          Map.entry("creeper", new Bundle("gunpowder", "tnt fire_charge:3 firework_rocket:5", "gunpowder:2")),
          Map.entry("villager", new Bundle("wheat:2", "emerald experience_bottle:2 book:2", "emerald")),
          Map.entry("cat", new Bundle("string", "phantom_membrane rabbit_foot salmon:3", "cod:2")),
          Map.entry("fox", new Bundle("sweet_berries:2", "glow_berries:5 rabbit_foot rabbit:2", "feather:3")),
          Map.entry("cow", new Bundle("wheat:2", "leather:3 hay_block:2", "leather:2")),
          Map.entry("pig", new Bundle("carrot:2", "golden_carrot:2 brown_mushroom:5 potato:8", "beetroot:4")),
          Map.entry("sheep", new Bundle("white_wool", "pink_wool:4 black_wool:5 brown_wool:5", "string:4")),
          Map.entry("rabbit", new Bundle("rabbit_hide", "rabbit_foot golden_carrot:2", "carrot:4")),
          Map.entry("chicken", new Bundle("feather:2", "egg:6 feather:9 hay_block:2", "egg:3")),
          Map.entry("polar_bear", new Bundle("salmon", "blue_ice packed_ice:6 cod:5", "salmon:2")),
          Map.entry("traveler", new Bundle("copper_ingot", "iron_ingot #silver book:2", "coal:3")),
          Map.entry("pet", new Bundle("string", "rabbit_hide:4 glow_berries:5 feather:7", "sweet_berries:4")));

  static Gift parse(String entry) {
    var bits = entry.split(":");
    Item item =
        bits[0].equals("#silver")
            ? BuiltInRegistries.ITEM
                .getTag(SILVER)
                .flatMap(tag -> tag.stream().findFirst())
                .map(h -> h.value())
                .orElse(Items.IRON_INGOT)
            : BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(bits[0]));
    if (item == Items.AIR) item = Items.IRON_INGOT;
    return new Gift(item, bits.length == 1 ? 1 : Integer.parseInt(bits[1]));
  }

  static void roll(Mob m) {
    var n = Visits.data(m);
    var options = GIFTS.getOrDefault(n.getString("kind"), "emerald").split(" ");
    var g = parse(options[m.getRandom().nextInt(options.length)]);
    n.putString("gift", BuiltInRegistries.ITEM.getKey(g.item).toString());
    n.putInt("baseCount", g.count);
    var specials = bundle(n.getString("kind")).specials.split(" ");
    n.putString("specialGift", specials[m.getRandom().nextInt(specials.length)]);
  }

  private static Bundle bundle(String kind) {
    return BUNDLES.getOrDefault(kind, BUNDLES.get("traveler"));
  }

  static List<ItemStack> offer(Mob m) {
    var n = Visits.data(m);
    if (!n.contains("gift")) roll(m); // existing orders from 1.0
    var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(n.getString("gift")));
    if (item == Items.AIR) item = Items.IRON_INGOT;
    int count = Math.max(1, n.getInt("baseCount"));
    int price = Math.max(1, Menu.price(Menu.dish(m)));
    int servings = Talk.servings(m);
    var rewards = new ArrayList<ItemStack>();
    // The visitor's gift stays stable. More steps always add value, even for single tools.
    int limit = item.getDefaultInstance().getMaxStackSize();
    int amount =
        limit == 1 ? 1 : Math.max(1, (count * (Math.min(price, 5) + 2) + 2) / 5) * servings;
    add(rewards, item, amount);
    Bundle bundle = bundle(n.getString("kind"));
    int extra = (price - 1) * servings + (limit == 1 ? 2 * (servings - 1) : 0);
    if (extra > 0) addGift(rewards, bundle.extra, extra);
    int special = price >= 5 ? (1 + (price - 5) / 3) * servings : 0;
    if (n.getBoolean("loyal")) special++;
    if (special > 0) {
      // A visitor already present when the world was upgraded has no saved bonus.
      String key = n.contains("specialGift") ? n.getString("specialGift") : bundle.specials.split(" ")[0];
      addGift(rewards, key, special);
    }
    if (n.getInt("feeling") > 0) addGift(rewards, bundle.tip, 1);
    return rewards;
  }

  private static void addGift(List<ItemStack> rewards, String entry, int multiplier) {
    var gift = parse(entry);
    add(rewards, gift.item, gift.count * multiplier);
  }

  private static void add(List<ItemStack> rewards, Item item, int count) {
    for (var stack : rewards)
      if (stack.is(item)) {
        int grow = Math.min(count, stack.getMaxStackSize() - stack.getCount());
        stack.grow(grow);
        count -= grow;
      }
    int limit = item.getDefaultInstance().getMaxStackSize();
    while (count > 0) {
      int n = Math.min(count, limit);
      rewards.add(new ItemStack(item, n));
      count -= n;
    }
  }

  static Component describe(Mob m) {
    MutableComponent list = Component.empty();
    int i = 0;
    for (ItemStack reward : offer(m)) {
      if (i++ > 0) list.append(", ");
      list.append(
          Component.literal(reward.getCount() + " × ")
              .append(reward.getHoverName())
              .withStyle(ChatFormatting.GOLD));
    }
    return list;
  }

  static void pay(ServerPlayer p, Mob m) {
    var n = Visits.data(m);
    if (!Visits.guest(m) || n.getBoolean("paid")) return;
    var level = p.serverLevel();
    var gift = offer(m);
    n.putBoolean("paid", true);
    var inventory = p.getInventory();
    for (ItemStack stack : gift) {
      // Creative inventory.add silently voids overflow. Fill actual slots in
      // both modes and leave only the remainder at the cook's feet.
      while (!stack.isEmpty()) {
        int slot = inventory.getSlotWithRemainingSpace(stack);
        if (slot < 0) slot = inventory.getFreeSlot();
        if (slot < 0) break;
        int space = stack.getMaxStackSize() - inventory.getItem(slot).getCount();
        if (space <= 0) break;
        inventory.add(slot, stack.split(Math.min(space, stack.getCount())));
      }
      if (!stack.isEmpty()) {
        var drop = new ItemEntity(level, p.getX(), p.getY() + .15, p.getZ(), stack);
        drop.setDeltaMovement(0, .08, 0);
        drop.setTarget(p.getUUID());
        drop.setNoPickUpDelay();
        level.addFreshEntity(drop);
      }
    }
    inventory.setChanged();
    int old = Regulars.rank(n);
    if (!p.isCreative()) Regulars.served(p, m);
    int now = Regulars.rank(n);
    boolean milestone =
        old < 3 && now >= 3
            || old < 5 && now >= 5
            || old < Regulars.FAVORITE && now == Regulars.FAVORITE;
    level.playSound(
        null,
        m.getX(),
        m.getY(),
        m.getZ(),
        milestone ? SoundEvents.PLAYER_LEVELUP : SoundEvents.EXPERIENCE_ORB_PICKUP,
        SoundSource.PLAYERS,
        milestone ? .32f : .8f,
        milestone ? 1.35f : 1.12f);
  }
}

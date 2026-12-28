package iron.wayfare;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;

/** A named object from this friend's life. No currency, bonuses or extra screen. */
final class Mementos {
  private Mementos() {}

  static void give(ServerPlayer p, Mob m, ItemStack item) {
    var drop = new ItemEntity(p.serverLevel(), m.getX(), m.getY() + m.getBbHeight() * .65, m.getZ(), item);
    var toward = p.position().subtract(m.position()).horizontalDistanceSqr() < .01
        ? net.minecraft.world.phys.Vec3.ZERO : p.position().subtract(m.position()).normalize().scale(.16);
    drop.setDeltaMovement(toward.x, .16, toward.z);
    drop.setTarget(p.getUUID());
    drop.setDefaultPickUpDelay();
    if (!p.serverLevel().addFreshEntity(drop)) Menu.give(p, item);
  }

  static void share(ServerPlayer p, Mob m, CompoundTag record, int credit) {
    var n = Visits.data(m);
    if (Regulars.rank(n) != Regulars.FAVORITE || credit <= 0 || n.getInt("feeling") < 0) return;
    int count = record.getInt("mementos");
    if (count >= 2 || count > 0 && n.getInt("meals") - record.getInt("lastToken") < 12) return;
    String kind = n.getString("kind");
    // The first is tied to the guest. The second reflects a personal interest.
    String theme = count == 0 ? kind : n.getString("interest");
    Item base = switch (theme) {
      case "zombie" -> Items.COPPER_INGOT;
      case "skeleton" -> Items.ARROW;
      case "creeper" -> Items.FLINT;
      case "villager" -> Items.WHEAT;
      case "wolf" -> Items.STICK;
      case "cat" -> Items.STRING;
      case "fox" -> Items.SWEET_BERRIES;
      case "cow" -> Items.DANDELION;
      case "pig" -> Items.BROWN_MUSHROOM;
      case "sheep" -> Items.WHITE_WOOL;
      case "rabbit" -> Items.PINK_PETALS;
      case "chicken", "birding" -> Items.FEATHER;
      case "polar_bear" -> Items.SNOWBALL;
      case "baking" -> Items.COOKIE;
      case "mapping" -> Items.MAP;
      case "gardening" -> Items.SUNFLOWER;
      case "collecting" -> Items.AMETHYST_SHARD;
      case "music" -> Items.NOTE_BLOCK;
      default -> Items.CORNFLOWER;
    };
    String key = "wayfare.keepsake." + (theme.isEmpty() ? "traveler" : theme) + ".";
    var item = new ItemStack(base);
    item.set(DataComponents.CUSTOM_NAME, Component.translatable(key + "name")
        .withStyle(ChatFormatting.GOLD).withStyle(s -> s.withItalic(false)));
    var message = Component.translatable(key + n.getString("mood"));
    item.set(DataComponents.LORE, new ItemLore(List.of(message.withStyle(ChatFormatting.GRAY),
        Component.literal("— " + n.getString("name")).withStyle(ChatFormatting.YELLOW))));
    record.putInt("mementos", count + 1);
    record.putInt("lastToken", n.getInt("meals"));
    n.putBoolean("gaveKeepsake", true);
    n.putInt("giftIndex", count);
    give(p, m, item);
  }
}

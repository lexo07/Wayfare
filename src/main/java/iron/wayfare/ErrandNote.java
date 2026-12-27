package iron.wayfare;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

/** A live errand belongs to its reader. A crossed-out note keeps just the writing on the paper. */
public final class ErrandNote extends Item {
  static final List<String> PAPERS = List.of("errand_note", "creased_note", "worn_note");

  ErrandNote() {
    super(new Item.Properties().stacksTo(1));
  }

  record Update(CompoundTag data) implements CustomPacketPayload {
    static final Type<Update> TYPE = new Type<>(Wayfare.id("loose_notes"));
    public Type<Update> type() { return TYPE; }
  }

  private static CompoundTag read(ItemStack stack) {
    return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
  }

  static String id(ItemStack stack) {
    return stack.getItem() instanceof ErrandNote ? read(stack).getString("slip") : "";
  }

  static String paper(CompoundTag job) {
    String name = job.getString("paper");
    return PAPERS.contains(name) ? name : PAPERS.getFirst();
  }

  // Draw without replacement while possible. Legacy saves can have more than three jobs.
  private static void assign(ServerPlayer p, CompoundTag job, ListTag open) {
    var choices = new ArrayList<>(PAPERS);
    for (var entry : open) choices.remove(((CompoundTag)entry).getString("paper"));
    var pool = choices.isEmpty() ? PAPERS : choices;
    job.putString("paper", pool.get(p.getRandom().nextInt(pool.size())));
    if (job.getString("slip").isBlank()) job.putString("slip", UUID.randomUUID().toString());
  }

  private static ItemStack label(CompoundTag job, ItemStack old) {
    var item = Wayfare.NOTES.get(PAPERS.indexOf(paper(job))).get();
    var stack = old.isEmpty() ? new ItemStack(item) : old.transmuteCopy(item, 1);
    var tag = read(stack);
    for (String key : List.of("slip", "who", "task")) tag.putString(key, job.getString(key));
    stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    return stack;
  }

  static void handOver(ServerPlayer p, CompoundTag job, ListTag open) {
    assign(p, job, open);
    var stack = label(job, ItemStack.EMPTY);
    if (!p.getInventory().add(stack)) {
      var dropped = p.drop(stack, false);
      if (dropped != null) {
        dropped.setTarget(p.getUUID());
        dropped.setDeltaMovement(0, 0, 0);
      }
      p.displayClientMessage(FavorBook.text("pockets"), false);
    }
  }

  static void restore(ServerPlayer p, CompoundTag job, ListTag open) {
    if (PAPERS.contains(job.getString("paper")) && !job.getString("slip").isBlank()) return;
    assign(p, job, open);
    refreshLabel(p, job);
  }

  private static int slot(Player p, CompoundTag job) {
    String slip = job.getString("slip");
    var bag = p.getInventory();
    if (!slip.isBlank()) {
      for (int i = 0; i < bag.getContainerSize(); ++i)
        if (slip.equals(id(bag.getItem(i)))) return i;
    }
    return -1;
  }

  static boolean carried(Player p, CompoundTag job) {
    return slot(p, job) >= 0;
  }

  // Only replace the paper. A missing sheet might still be in a chest or on the ground.
  static boolean replace(ServerPlayer p, CompoundTag job) {
    var bag = p.getInventory();
    int free = bag.getFreeSlot();
    if (free < 0 || carried(p, job)) return false;
    job.putString("slip", UUID.randomUUID().toString());
    bag.setItem(free, label(job, ItemStack.EMPTY));
    bag.setChanged();
    return true;
  }

  static void refreshLabel(ServerPlayer p, CompoundTag job) {
    int slot = slot(p, job);
    if (slot < 0) return;
    var bag = p.getInventory();
    var stack = bag.getItem(slot);
    var updated = label(job, stack);
    if (ItemStack.isSameItemSameComponents(stack, updated)) return;
    bag.setItem(slot, updated);
    bag.setChanged();
  }

  static void putAway(ServerPlayer p, CompoundTag job) {
    int slot = slot(p, job);
    if (slot < 0) return;
    p.getInventory().removeItem(slot, 1);
    p.getInventory().setChanged();
  }

  static boolean crossOut(ServerPlayer p, ItemStack stack, CompoundTag waiting) {
    if (!(stack.getItem() instanceof ErrandNote) || waiting.isEmpty()) return false;
    var tag = read(stack);
    String slip = tag.getString("slip");
    if (slip.isBlank() || !waiting.contains(slip)) return false;
    var letter = waiting.getCompound(slip);
    tag.putString("who", letter.getString("who"));
    tag.putUUID("reader", p.getUUID());
    tag.put("letter", letter.copy());
    stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    waiting.remove(slip);
    return true;
  }

  static CompoundTag letter(ServerPlayer p, ItemStack stack) {
    var tag = read(stack);
    if (!tag.hasUUID("reader") || !p.getUUID().equals(tag.getUUID("reader"))) return null;
    var letter = tag.getCompound("letter");
    return letter.getBoolean("crossed") && FavorBook.task(letter) != null
        && tag.getString("slip").equals(letter.getString("slip")) ? letter : null;
  }

  @Override
  public Component getName(ItemStack stack) {
    var tag = read(stack);
    String who = tag.getString("who");
    if (tag.contains("letter")) {
      var writer = who.isBlank() ? FavorBook.text("giver").copy() : Component.literal(who);
      return FavorBook.text("by", writer.withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.STRIKETHROUGH));
    }
    return who.isBlank() ? super.getName(stack) : FavorBook.text("by", who);
  }

  @Override
  public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
    var tag = read(stack);
    var task = tag.contains("letter") ? null : FavorBook.task(tag);
    if (task != null) lines.add(task.line("title").copy().withStyle(ChatFormatting.GRAY));
    lines.add(FavorBook.text("readNote").copy().withStyle(ChatFormatting.DARK_GRAY));
  }

  @Override
  public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
    var stack = user.getItemInHand(hand);
    if (user instanceof ServerPlayer p) {
      if (!Errands.openNote(p, hand))
        p.displayClientMessage(FavorBook.text("noLetter"), true);
      stack = user.getItemInHand(hand);
    }
    return InteractionResultHolder.sidedSuccess(stack, world.isClientSide);
  }
}

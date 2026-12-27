package iron.wayfare;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

/** Order tickets hold a compact recipe index. Personal notes stay with the cook. */
public final class Chits extends Item {
  Chits() {
    super(new Item.Properties().stacksTo(1));
  }

  private static final String OPEN = "wayfare:chits",
      NEXT = "wayfare:serial",
      NUMBER = "chit",
      ISSUED = "wayfare:pad",
      PENDING = "wayfare:pending";

  record Update(CompoundTag data) implements CustomPacketPayload {
    static final Type<Update> TYPE = new Type<>(Wayfare.id("chit"));

    public Type<Update> type() {
      return TYPE;
    }
  }

  static CompoundTag info(ItemStack stack) {
    return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
  }

  @Override
  public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
    var stack = player.getItemInHand(hand);
    if (level.isClientSide) HeldTicket.focus(hand);
    return InteractionResultHolder.consume(stack);
  }

  @Override
  public void appendHoverText(
      ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
    var pages = info(stack).getList("orders", Tag.TAG_COMPOUND);
    if (pages.isEmpty())
      lines.add(Component.translatable("wayfare.empty").withStyle(ChatFormatting.GRAY));
    for (int i = 0; i < Math.min(4, pages.size()); i++) {
      var tag = pages.getCompound(i);
      lines.add(
          Component.literal("#" + tag.getInt("number") + "  " + tag.getInt("count") + " × ")
              .append(Cookbook.item(tag.getString("item")).getDescription())
              .withStyle(ChatFormatting.GOLD));
    }
    if (pages.size() > 4)
      lines.add(Component.literal("+" + (pages.size() - 4)).withStyle(ChatFormatting.GRAY));
    lines.add(Component.translatable("wayfare.read").withStyle(ChatFormatting.GRAY));
  }

  static CompoundTag active(ServerPlayer p) {
    return p.getPersistentData().getCompound(OPEN);
  }

  static List<Mob> guests(ServerPlayer p) {
    var result = new ArrayList<Mob>();
    for (String key : active(p).getAllKeys()) {
      if (p.serverLevel().getEntity(UUID.fromString(key)) instanceof Mob m
          && m.isAlive()
          && Visits.guest(m)
          && Visits.owns(p, m)
          && Visits.waiting(m)) result.add(m);
    }
    return result;
  }

  // Keep only a compact index on the item. Recipe trees go directly to the cook.
  private static void write(ServerPlayer p, ItemStack pad) {
    var tag = info(pad);
    var pages = new ListTag();
    var open = active(p);
    open.getAllKeys().stream()
        .map(open::getCompound)
        .sorted(Comparator.comparingLong(t -> t.getLong("sequence")))
        .forEach(t -> pages.add(t.copy()));
    if (pages.isEmpty()) tag.remove("orders");
    else tag.put("orders", pages);
    if (tag.isEmpty()) pad.remove(DataComponents.CUSTOM_DATA);
    else pad.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
  }

  @Override
  public void inventoryTick(
      ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
    if (holder instanceof ServerPlayer p && p.tickCount % 40 == 0) {
      var pages = info(stack).getList("orders", Tag.TAG_COMPOUND);
      var open = active(p);
      if (pages.size() != open.size()
          || pages.stream().anyMatch(t -> !t.equals(open.get(((CompoundTag) t).getString("id")))))
        write(p, stack);
    }
  }

  static void bind(ServerPlayer p, boolean issue) {
    var inv = p.getInventory();
    var mem = p.getPersistentData();
    boolean found = false;
    for (int i = 0; i < inv.getContainerSize(); i++) {
      var s = inv.getItem(i);
      if (s.is(Wayfare.CHIT.get())) {
        write(p, s);
        found = true;
      }
    }
    if (!found && issue && !mem.getBoolean(ISSUED)) {
      if (inv.getFreeSlot() < 0) {
        if (!mem.getBoolean(PENDING))
          p.displayClientMessage(Component.translatable("wayfare.full"), false);
        mem.putBoolean(PENDING, true);
        return;
      }
      var pad = new ItemStack(Wayfare.CHIT.get());
      write(p, pad);
      found = inv.add(pad);
    }
    if (found) {
      mem.putBoolean(ISSUED, true);
      mem.remove(PENDING);
      inv.setChanged();
    }
  }

  static void issue(ServerPlayer p, Mob m) {
    var n = Visits.data(m);
    if (!n.contains(NUMBER)) {
      var mem = p.getPersistentData();
      long seq = mem.getLong(NEXT) + 1;
      mem.putLong(NEXT, seq);
      n.putLong("sequence", seq);
      n.putInt(NUMBER, (int) ((seq - 1) % 999 + 1));
    }
    send(p, m, true);
  }

  static void update(ServerPlayer p, Mob m) {
    if (Visits.data(m).contains(NUMBER) && Visits.waiting(m)) send(p, m, false);
  }

  private static void send(ServerPlayer p, Mob m, boolean issue) {
    var n = Visits.data(m);
    var tag = new CompoundTag();
    tag.putString("id", m.getStringUUID());
    tag.putLong("sequence", n.getLong("sequence"));
    tag.putInt("number", n.getInt(NUMBER));
    tag.putString("guest", m.getName().getString());
    if (Visits.owns(p, m) && n.contains("name")) tag.putInt("hearts", Regulars.rank(n));
    tag.putString("item", n.getString("item"));
    tag.putInt("count", Talk.servings(m));
    var open = active(p);
    open.put(m.getStringUUID(), tag.copy());
    p.getPersistentData().put(OPEN, open);
    bind(p, issue);
    tag.put("page", new Cookbook(p).page(Menu.dish(m), Talk.servings(m)));
    PacketDistributor.sendToPlayer(p, new Update(tag));
  }

  static void finish(ServerPlayer p, Mob m) {
    if (p != null && Visits.data(m).contains(NUMBER)) clear(p, m.getStringUUID());
  }

  private static void clear(ServerPlayer p, String id) {
    var active = active(p);
    if (!active.contains(id)) return;
    active.remove(id);
    if (active.isEmpty()) p.getPersistentData().remove(OPEN);
    bind(p, false);
    var tag = new CompoundTag();
    tag.putString("id", id);
    PacketDistributor.sendToPlayer(p, new Update(tag));
  }

  static void check(ServerPlayer p, boolean resend) {
    if (resend) Keepsakes.sync(p);
    if (p.getPersistentData().getBoolean(PENDING)) bind(p, true);
    if (!p.getPersistentData().contains(OPEN)) return;
    var open = active(p);
    for (String id : List.copyOf(open.getAllKeys())) {
      if (p.serverLevel().getEntity(UUID.fromString(id)) instanceof Mob m
          && m.isAlive()
          && Visits.owns(p, m)
          && Visits.waiting(m)
          && Visits.data(m).getInt(NUMBER) == open.getCompound(id).getInt("number")) {
        Item before = Menu.dish(m);
        if (Menu.ensure(p, m) && resend && before == Menu.dish(m)) send(p, m, false);
      } else clear(p, id);
    }
  }
}

package iron.wayfare;

import static iron.wayfare.FavorBook.*;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.pixeldreamstudios.rpgdialogue.dialogue.DialogueSpeakers;

/** The server owns each promise. A job stays with its original speaker even if they change trade. */
final class Errands {
  private Errands() {}

  private static final String SESSION = "wayfare:errand_page";
  private static final int HISTORY = 48;

  private static CompoundTag data(ServerPlayer p) {
    return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(KEY);
  }

  private static void save(ServerPlayer p, CompoundTag book) {
    var keep = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
    keep.put(KEY, book);
    p.getPersistentData().put(Player.PERSISTED_NBT_TAG, keep);
  }

  private static int today(ServerPlayer p) { return day(p.level().getDayTime()); }
  private static String dim(ServerPlayer p) { return p.level().dimension().location().toString(); }
  private static boolean enabled() { return !LegacyErrands.external && Wayfare.FAVORS.get(); }

  private static ListTag active(ServerPlayer p) {
    return data(p).getList("open", Tag.TAG_COMPOUND);
  }

  private static CompoundTag past(ServerPlayer p, String uuid) {
    return data(p).getCompound("past").getCompound(uuid);
  }

  static boolean helped(ServerPlayer p, Mob guard) {
    return past(p, guard.getStringUUID()).getInt("helped") > 0;
  }

  private static CompoundTag find(ServerPlayer p, String uuid) {
    for (var raw : active(p)) {
      var job = (CompoundTag) raw;
      if (uuid.equals(job.getString("giver")) && task(job) != null) return job;
    }
    return null;
  }

  static CompoundTag make(Task t, String id, String name, BlockPos start, String dimension) {
    var job = new CompoundTag();
    job.putString("task", t.id());
    job.putString("giver", id);
    job.putString("who", name);
    job.putInt("amount", t.amount());
    job.putLong("start", start.asLong());
    job.putString("dim", dimension);
    return job;
  }

  static boolean add(ServerPlayer p, CompoundTag job) {
    if (find(p, job.getString("giver")) != null || task(job) == null) return false;
    var book = data(p);
    var open = active(p);
    ErrandNote.handOver(p, job, open);
    open.add(job);
    book.put("open", open);
    save(p, book);
    return true;
  }

  static void restoreNotes(ServerPlayer p) {
    var open = active(p);
    for (var raw : open) {
      var job = (CompoundTag) raw;
      if (task(job) != null) ErrandNote.restore(p, job, open);
    }
  }

  private static boolean news(ServerPlayer p, CompoundTag row) {
    return row.contains("news") && (row.getInt("day") < today(p)
        || p.level().getGameTime() - row.getLong("time") >= 2400);
  }

  private static void end(ServerPlayer p, CompoundTag job, boolean completed) {
    var book = data(p);
    var open = active(p);
    open.remove(job);
    ErrandNote.putAway(p, job);
    book.put("open", open);
    String uuid = job.getString("giver");
    var all = book.getCompound("past");
    if (!all.contains(uuid) && all.size() >= HISTORY)
      all.getAllKeys().stream().min(Comparator.comparingLong(k -> all.getCompound(k).getLong("time")))
          .ifPresent(all::remove);
    var row = all.getCompound(uuid);
    row.putLong("time", p.level().getGameTime());
    row.putInt("day", today(p));
    row.putString("task", job.getString("task"));
    if (completed) {
      row.putString("news", job.getString("task"));
      row.putInt("helped", row.getInt("helped") + 1);
    }
    all.put(uuid, row);
    book.put("past", all);
    save(p, book);
    sync(p);
  }

  private static boolean adult(Mob m) {
    return m.isAlive() && !m.isBaby() && !Visits.guest(m) && (m instanceof Villager || GuardTalk.handles(m));
  }

  private static CompoundTag delivery(ServerPlayer p, Mob m) {
    if (!(m instanceof Villager v)) return null;
    for (var raw : active(p)) {
      var job = (CompoundTag) raw;
      if (recipient(job, m.getStringUUID(), Talk.job(v), dim(p), m.blockPosition())) return job;
    }
    return null;
  }

  private static boolean openForWork(ServerPlayer p, Mob m) {
    if (!enabled() || active(p).size() >= LIMIT || !offers(m.getUUID(), today(p))
        || find(p, m.getStringUUID()) != null) return false;
    var row = past(p, m.getStringUUID());
    return row.isEmpty() || row.getInt("day") != today(p) && !row.contains("news");
  }

  // An offer is stable across reopened menus and server restarts. Mostly draw from their own trade.
  private static CompoundTag proposal(ServerPlayer p, Mob m) {
    String type = m instanceof Villager v ? Talk.job(v) : "watch";
    var random = new Random(m.getUUID().getMostSignificantBits() ^ (today(p) * 0x9e3779b97f4a7c15L));
    String pool = !type.equals("watch") && random.nextInt(4) == 0 ? "common" : type;
    var row = past(p, m.getStringUUID());
    var tasks = ALL.values().stream().filter(t -> t.job().equals(pool)
        && !t.id().equals(row.getString("task"))
        && active(p).stream().noneMatch(n -> ((CompoundTag)n).getString("task").equals(t.id()))).toList();
    if (tasks.isEmpty()) tasks = ALL.values().stream().filter(t -> t.job().equals(type)).toList();
    Task t = tasks.get(random.nextInt(tasks.size()));
    return make(t, m.getStringUUID(), DialogueSpeakers.nameOf(m).getString(), m.blockPosition(), dim(p));
  }

  static boolean available(ServerPlayer p, Mob m, String action) {
    if (!adult(m)) return false;
    String id = m.getStringUUID();
    var job = find(p, id);
    return switch (action) {
      case "favorActive", "favorCancel" -> job != null;
      case "favorConfirm" -> job != null && matches(p, m, "check", job);
      case "favorTell" -> delivery(p, m) != null;
      case "favorFinish" -> job != null && ready(p, job);
      case "favorLater" -> news(p, past(p, id));
      case "favorOffer" -> openForWork(p, m);
      case "favorAccept", "favorDecline" -> matches(p, m, "ask", null);
      default -> false;
    };
  }

  private static boolean matches(ServerPlayer p, Mob m, String step, CompoundTag job) {
    var s = p.getPersistentData().getCompound(SESSION);
    return s.getString("npc").equals(m.getStringUUID()) && s.getString("step").equals(step)
        && task(s.getCompound("job")) != null && (job == null || task(s.getCompound("job")) == task(job));
  }

  private static void page(ServerPlayer p, Mob m, CompoundTag job, String step) {
    var session = new CompoundTag();
    session.putString("npc", m.getStringUUID());
    session.put("job", job.copy());
    session.putString("step", step);
    p.getPersistentData().put(SESSION, session);
    Conversation.page(p, m, switch (step) {
      case "ask" -> "favor_offer";
      case "remind" -> "favor_detail";
      case "check" -> "favor_check";
      default -> "favor_result";
    });
  }

  static int progress(List<ItemStack> items, CompoundTag job) {
    Task t = task(job);
    return t.fetch() ? t.count(items, t.need(job)) : job.getInt("done");
  }

  private static boolean ready(ServerPlayer p, CompoundTag job) {
    return progress(p.getInventory().items, job) >= task(job).need(job);
  }

  static Component line(ServerPlayer p, Mob m, String field) {
    if (field.equals("favorTell")) {
      var parcel = delivery(p, m);
      return parcel == null ? Component.empty() : task(parcel).line("tell");
    }
    var s = p.getPersistentData().getCompound(SESSION);
    var job = s.getCompound("job");
    Task t = task(job);
    String step = s.getString("step");
    if (t == null || !s.getString("npc").equals(m.getStringUUID())) return text("closed");
    int qty = job.getInt("amount");
    if (field.equals("favorFinish")) return t.fetch() ? text("bring", qty, t.line("what")) : text("finish");
    if (step.equals("check") || step.equals("closed") || step.equals("full")) return text(step);
    if (step.equals("yes") || step.equals("no")) {
      int i = Math.floorMod(m.getUUID().hashCode() + t.id().hashCode(), 3);
      return text((m instanceof Villager ? "villager." : "watch.") + step + "." + i);
    }
    if (!step.equals("ask") && !step.equals("remind")) return t.line(step);
    MutableComponent result = Component.empty().append(t.line(step)).append("\n")
        .append(t.objective(qty).copy().withStyle(ChatFormatting.DARK_AQUA));
    if (step.equals("remind")) result.append("  " + progress(p.getInventory().items, job) + "/" + t.need(job));
    return result.append("\n").append(t.pay(job).copy().withStyle(ChatFormatting.DARK_GREEN));
  }

  static void respond(ServerPlayer p, Mob m, String action) {
    if (!available(p, m, action)) return;
    String id = m.getStringUUID();
    var offered = p.getPersistentData().getCompound(SESSION).getCompound("job");
    var job = find(p, id);
    switch (action) {
      case "favorOffer" -> page(p, m, proposal(p, m), "ask");
      case "favorAccept" -> {
        if (!enabled() || job != null || !id.equals(offered.getString("giver"))
            || !dim(p).equals(offered.getString("dim"))) {
          page(p, m, offered, "closed");
          return;
        }
        if (active(p).size() >= LIMIT) {
          page(p, m, offered, "full");
          return;
        }
        if (add(p, offered.copy())) {
          sync(p);
          p.displayClientMessage(text("added", who(offered).getString().split(" · ", 2)[0]), true);
          page(p, m, offered, "yes");
        }
      }
      case "favorDecline" -> {
        if (job == null) end(p, offered, false);
        page(p, m, offered, "no");
      }
      case "favorActive" -> {
        if (job.getString("who").isEmpty()) {
          job.putString("who", DialogueSpeakers.nameOf(m).getString());
          ErrandNote.refreshLabel(p, job);
          sync(p);
        }
        page(p, m, job, "remind");
      }
      case "favorCancel" -> page(p, m, job, "check");
      case "favorConfirm" -> {
        end(p, job, false);
        page(p, m, job, "no");
      }
      case "favorTell" -> {
        var parcel = delivery(p, m);
        if (parcel == null) return;
        parcel.putInt("done", 1);
        sync(p);
        page(p, m, parcel, "reply");
        p.displayClientMessage(text("done", who(parcel)), true);
      }
      case "favorFinish" -> {
        if (!matches(p, m, "remind", job) || !ready(p, job)) return;
        Task t = task(job);
        if (t.fetch() && !collect(t, p.getInventory().items, t.need(job))) return;
        end(p, job, true);
        p.getInventory().setChanged();
        p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, t.emeralds()));
        var bonus = t.bonus(job);
        if (!bonus.isEmpty()) p.getInventory().placeItemBackInInventory(bonus);
        VillageFriends.shared(p, m, VillageFriends.Kind.FAVOR);
        page(p, m, job, "thanks");
      }
      case "favorLater" -> {
        var row = past(p, id);
        var result = new CompoundTag();
        result.putString("task", row.getString("news"));
        row.remove("news");
        sync(p);
        page(p, m, result, "after");
      }
    }
  }

  static boolean collect(Task t, List<ItemStack> items, int need) {
    if (!t.fetch() || need <= 0 || t.count(items, need) < need) return false;
    int remaining = need;
    for (ItemStack stack : items) {
      if (!t.accepts(stack)) continue;
      int take = Math.min(remaining, stack.getCount());
      stack.shrink(take);
      remaining -= take;
      if (remaining == 0) return true;
    }
    throw new IllegalStateException("Changed inventory during a hand-in");
  }

  static void kill(LivingDeathEvent event) {
    if (!(event.getSource().getEntity() instanceof ServerPlayer p) || p.isSpectator()
        || !p.getPersistentData().contains(Player.PERSISTED_NBT_TAG)) return;
    for (Tag entry : active(p)) {
      var job = (CompoundTag)entry;
      Task t = task(job);
      if (t == null || !t.hunt() || job.getInt("done") >= t.need(job) || !t.counts(event.getEntity())) continue;
      int done = job.getInt("done") + 1;
      job.putInt("done", done);
      sync(p);
      var update = Component.empty().append(t.line("title")).append("  " + done + "/" + t.need(job));
      if (done == t.need(job)) update.append("  ").append(text("done", who(job)));
      p.displayClientMessage(update, true);
      break;
    }
  }

  static Component who(CompoundTag job) {
    return job.getString("who").isBlank() ? text("giver") : Component.literal(job.getString("who"));
  }

  static Component location(CompoundTag job) {
    BlockPos pos = start(job);
    return text("loc", pos.getX(), pos.getY(), pos.getZ());
  }

  static int list(ServerPlayer p) {
    int i = 0;
    for (Tag raw : active(p)) {
      var job = (CompoundTag) raw;
      i++;
      var t = task(job);
      if (t == null) continue;
      var title = Component.literal(i + ". ").append(t.line("title")).withStyle(ChatFormatting.GOLD);
      var body = Component.empty().append(title).append(" · ").append(who(job)).append("  ")
          .append(location(job)).append(" (" + job.getString("dim") + ")\n")
          .append(t.objective(job.getInt("amount"))).append("  " + progress(p.getInventory().items, job)
          + "/" + t.need(job) + "  ").append(t.pay(job));
      p.sendSystemMessage(body);
    }
    p.sendSystemMessage(text(i == 0 ? "empty" : "list"));
    return i;
  }

  static int cancel(ServerPlayer p, int index) {
    var jobs = active(p);
    if (index <= 0 || index > jobs.size()) return list(p);
    var job = jobs.getCompound(index - 1);
    var t = task(job);
    end(p, job, false);
    p.sendSystemMessage(text("removed", t == null ? job.getString("task") : t.line("title")));
    return 1;
  }

  /** Pushed only to the owner, on changes. No mob scans and no custom item data for other players. */
  static void sync(ServerPlayer p) { send(p, -1); }

  static int read(ServerPlayer p, int number) {
    var open = active(p);
    if (number < 1 || number > open.size()) return list(p);
    send(p, number - 1);
    return 1;
  }

  static int show(ServerPlayer p, String id) {
    var open = active(p);
    if (id.isEmpty()) return open.size() == 1 ? read(p, 1) : list(p);
    for (int i = 0; i < open.size(); ++i) {
      var job = open.getCompound(i);
      if (id.equals(job.getString("slip")) && task(job) != null) {
        // A note left in a chest may have missed the inventory update on login.
        ErrandNote.refreshLabel(p, job);
        send(p, i);
        return 1;
      }
    }
    return 0;
  }

  private static void send(ServerPlayer p, int page) {
    var packet = new CompoundTag();
    if (page >= 0) packet.putInt("read", page);
    packet.put(KEY, active(p).copy());
    packet.putBoolean("enable", enabled());
    packet.putBoolean("watch", Wayfare.GUARD_TALK.get());
    packet.putBoolean("markers", Wayfare.ERRAND_MARKS.get());
    var recent = data(p).getCompound("past");
    var marks = new CompoundTag();
    for (String key : recent.getAllKeys()) {
      var row = recent.getCompound(key);
      if (row.contains("news")) marks.putInt(key, Integer.MAX_VALUE);
      else if (row.getInt("day") == today(p)) marks.putInt(key, today(p));
    }
    packet.put("closed", marks);
    PacketDistributor.sendToPlayer(p, new ErrandNote.Update(packet));
  }
}

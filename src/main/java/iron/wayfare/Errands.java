package iron.wayfare;

import static iron.wayfare.FavorBook.*;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.pixeldreamstudios.rpgdialogue.dialogue.DialogueSpeakers;

/** The server owns each promise. A job stays with its original speaker even if they change trade. */
final class Errands {
  private Errands() {}

  private static final String SESSION = "wayfare:errand_page";
  private static final String STORED = "storedLetters";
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
    Remembrance.connect(p, job);
    ErrandNote.handOver(p, job, open);
    open.add(job);
    book.put("open", open);
    save(p, book);
    ErrandGivers.get(p.serverLevel().getServer()).track(p, job.getString("giver"));
    return true;
  }

  static void restoreNotes(ServerPlayer p) {
    var open = active(p);
    var writers = ErrandGivers.get(p.serverLevel().getServer());
    for (var raw : List.copyOf(open)) {
      var job = (CompoundTag) raw;
      if (task(job) == null) continue;
      Remembrance.connect(p, job);
      ErrandNote.restore(p, job, open);
      String giver = job.getString("giver");
      if (writers.gone(giver)) closeForDeath(p, giver);
      else writers.track(p, giver);
    }
    checkStoredNotes(p, p.containerMenu);
  }

  static void writerDied(Entity entity) {
    if (!(entity.level() instanceof ServerLevel level) || !(entity instanceof Mob)) return;
    if (!(entity instanceof Villager)
        && !BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString().equals("guardvillagers:guard")) return;
    ErrandGivers.get(level.getServer()).died(level.getServer(), entity.getStringUUID());
  }

  // This is neither a failed favor nor a hand-in. Keep the text, without setting up a reward or follow-up.
  static void closeForDeath(ServerPlayer p, String giver) {
    var job = find(p, giver);
    ErrandGivers.get(p.serverLevel().getServer()).forget(p, giver);
    if (job == null) return;
    var book = data(p);
    var open = active(p);
    open.remove(job);
    book.put("open", open);
    var letter = new CompoundTag();
    for (String key : List.of("slip", "paper", "who", "task", "dim"))
      letter.putString(key, job.getString(key));
    letter.putInt("amount", job.getInt("amount"));
    letter.putLong("start", job.getLong("start"));
    letter.putBoolean("crossed", true);
    if (job.hasUUID("neighbour")) letter.putUUID("neighbour", job.getUUID("neighbour"));
    if (job.getBoolean("bystander")) letter.putBoolean("bystander", true);
    var stored = book.getCompound(STORED);
    stored.put(letter.getString("slip"), letter);
    book.put(STORED, stored);
    save(p, book);
    var session = p.getPersistentData().getCompound(SESSION);
    if (giver.equals(session.getCompound("job").getString("giver"))) p.getPersistentData().remove(SESSION);
    checkStoredNotes(p, p.containerMenu);
    send(p, -1, letter, false);
  }

  static boolean waitingForPaper(ServerPlayer p) {
    var keep = p.getPersistentData();
    return keep.contains(Player.PERSISTED_NBT_TAG) && keep.getCompound(Player.PERSISTED_NBT_TAG).contains(KEY)
        && data(p).contains(STORED);
  }

  // A sheet may be in a chest, on the ground, or on the cursor. Only mark the current slip.
  static void checkStoredNotes(ServerPlayer p, AbstractContainerMenu menu) {
    var book = data(p);
    if (!book.contains(STORED)) return;
    var waiting = book.getCompound(STORED);
    var bag = p.getInventory();
    for (int i = 0; i < bag.getContainerSize() && !waiting.isEmpty(); i++) {
      if (ErrandNote.crossOut(p, bag.getItem(i), waiting)) bag.setChanged();
    }
    ErrandNote.crossOut(p, menu.getCarried(), waiting);
    for (var slot : menu.slots) {
      if (waiting.isEmpty()) break;
      if (slot.container != bag && ErrandNote.crossOut(p, slot.getItem(), waiting)) slot.setChanged();
    }
    if (waiting.isEmpty()) book.remove(STORED);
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
    if (job.contains("slip")) ErrandGivers.get(p.serverLevel().getServer()).forget(p, uuid);
    book.getCompound("offers").remove(uuid);
    var all = book.getCompound("past");
    if (!all.contains(uuid) && all.size() >= HISTORY)
      all.getAllKeys().stream().min(Comparator.comparingLong(k -> all.getCompound(k).getLong("time")))
          .ifPresent(all::remove);
    var row = all.getCompound(uuid);
    row.putLong("time", p.level().getGameTime());
    row.putInt("day", today(p));
    row.putString("task", job.getString("task"));
    TableTalk.track(row, "requests", job.getString("task"), 16);
    TableTalk.track(book, "recent", job.getString("task"), 10);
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
      if (recipient(job, m.getStringUUID(), Talk.job(v), dim(p), m.blockPosition())
          && ErrandNote.carried(p, job)) return job;
    }
    return null;
  }

  private static boolean openForWork(ServerPlayer p, Mob m) {
    if (!enabled() || active(p).size() >= LIMIT || !offers(m.getUUID(), today(p))
        || find(p, m.getStringUUID()) != null) return false;
    var row = past(p, m.getStringUUID());
    return row.isEmpty() || row.getInt("day") != today(p) && !row.contains("news");
  }

  private static List<String> keys(CompoundTag tag, String field) {
    return tag.getList(field, Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
  }

  private static boolean suitable(ErrandDeck.Request request, String gift) {
    var item = Cookbook.item(gift);
    return item != Items.AIR && !ALL.get(request.key()).accepts(item.getDefaultInstance());
  }

  // Never roll again when reading, replacing or handing in a note.
  private static CompoundTag proposal(ServerPlayer p, Mob m) {
    String type = m instanceof Villager v ? Talk.job(v) : "watch";
    String voice = m instanceof Villager ? "" : GuardTalk.voice(m);
    String giver = m.getStringUUID();
    var book = data(p);
    int day = today(p);
    boolean peaceful = p.level().getDifficulty() == Difficulty.PEACEFUL;
    var open = new HashSet<String>();
    for (var entry : active(p)) open.add(((CompoundTag) entry).getString("task"));

    // A conversation can close before the player accepts. Remember that day's price
    // even if they help another neighbour or restart the game in the meantime.
    var offers = book.getInt("offerDay") == day ? book.getCompound("offers") : new CompoundTag();
    var previous = offers.getCompound(giver);
    var request = ErrandDeck.REQUESTS.get(previous.getString("task"));
    if (request != null && type.equals(previous.getString("trade"))
        && !(peaceful && request.kind().equals("hunt"))
        && open.stream().noneMatch(k -> ErrandDeck.baseOf(k).equals(request.base())))
      return promised(p, m, previous);

    var row = past(p, giver);
    var seen = keys(row, "requests");
    if (seen.isEmpty() && row.contains("task")) seen = List.of(row.getString("task"));
    var history = new ErrandDeck.History(open, seen, keys(book, "recent"));
    long seed = m.getUUID().getMostSignificantBits() ^ Long.rotateLeft(m.getUUID().getLeastSignificantBits(), 23)
        ^ p.getUUID().getLeastSignificantBits() ^ day * 0x9e3779b97f4a7c15L;
    var offer = ErrandDeck.choose(type, voice, seed, peaceful, history, Errands::suitable);
    var terms = new CompoundTag();
    terms.putString("trade", type);
    terms.putString("task", offer.request().key());
    terms.putInt("amount", offer.amount());
    terms.putInt("coins", offer.emeralds());
    if (offer.gift().count() > 0) {
      terms.putString("gift", offer.gift().item());
      terms.putInt("units", offer.gift().count());
    }
    if (offers.size() >= HISTORY && !offers.contains(giver)) offers.remove(offers.getAllKeys().iterator().next());
    offers.put(giver, terms);
    book.put("offers", offers);
    book.putInt("offerDay", day);
    save(p, book);
    return promised(p, m, terms);
  }

  private static CompoundTag promised(ServerPlayer p, Mob m, CompoundTag terms) {
    var job = make(task(terms), m.getStringUUID(), DialogueSpeakers.nameOf(m).getString(), m.blockPosition(), dim(p));
    job.merge(terms);
    return job;
  }

  static boolean available(ServerPlayer p, Mob m, String action) {
    if (!adult(m)) return false;
    String id = m.getStringUUID();
    var job = find(p, id);
    return switch (action) {
      case "favorReplace" -> job != null && !ErrandNote.carried(p, job);
      case "favorActive", "favorCancel" -> job != null && ErrandNote.carried(p, job);
      case "favorConfirm" -> job != null && matches(p, m, "check", job) && ErrandNote.carried(p, job);
      case "favorTell" -> delivery(p, m) != null;
      case "favorFinish" -> job != null && ErrandNote.carried(p, job) && ready(p, job);
      case "favorLater" -> news(p, past(p, id));
      case "favorOffer" -> openForWork(p, m);
      case "favorAccept", "favorDecline" -> matches(p, m, "ask", null);
      default -> false;
    };
  }

  private static boolean matches(ServerPlayer p, Mob m, String step, CompoundTag job) {
    var s = p.getPersistentData().getCompound(SESSION);
    return s.getString("npc").equals(m.getStringUUID()) && s.getString("step").equals(step)
        && task(s.getCompound("job")) != null && (job == null ||
            job.getString("slip").equals(s.getCompound("job").getString("slip")));
  }

  private static void page(ServerPlayer p, Mob m, CompoundTag job, String step) {
    var session = new CompoundTag();
    session.putString("npc", m.getStringUUID());
    session.put("job", job.copy());
    session.putString("step", step);
    p.getPersistentData().put(SESSION, session);
    Conversation.page(p, m, switch (step) {
      case "ask" -> "favor_offer";
      case "replaced" -> "favor_replaced";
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
    boolean report = !t.fetch() && ErrandDeck.REQUESTS.containsKey(t.id());
    if (field.equals("favorFinish")) {
      if (t.fetch()) return text("bring", qty, t.line("what"));
      return report ? t.line("report") : text("finish");
    }
    if (step.equals("check") || step.equals("closed") || step.equals("full") || step.equals("noRoom"))
      return text(step);
    if (step.equals("replaced")) {
      if (m instanceof Villager) return text("replacement." + Math.floorMod(m.getUUID().hashCode(), 3));
      return text("replacement." + GuardTalk.voice(m));
    }
    if (step.equals("yes") || step.equals("no")) {
      int seed = m.getUUID().hashCode() + t.id().hashCode() + qty;
      if (m instanceof Villager) return text("villager." + step + "." + Math.floorMod(seed, 3));
      if (Math.floorMod(seed, 4) == 0) return text("watch." + step + "." + Math.floorMod(seed, 3));
      return text("watch." + GuardTalk.voice(m) + "." + step + "." + ((seed >>> 2) & 1));
    }
    if (!step.equals("ask") && !step.equals("remind")) return t.line(step);
    boolean reminder = step.equals("remind");
    int count = reminder ? progress(p.getInventory().items, job) : 0;
    boolean done = reminder && report && count >= t.need(job);
    var objective = done && t.letter() ? text("wrote") : t.objective(qty);
    MutableComponent result = Component.empty().append(t.line(done ? "askBack" : step)).append("\n")
        .append(objective.copy().withStyle(ChatFormatting.DARK_AQUA));
    if (reminder && !t.letter()) result.append("  " + count + "/" + t.need(job));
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
      case "favorReplace" -> {
        if (job.getString("who").isEmpty()) job.putString("who", DialogueSpeakers.nameOf(m).getString());
        if (!ErrandNote.replace(p, job)) {
          page(p, m, job, "noRoom");
          return;
        }
        sync(p);
        page(p, m, job, "replaced");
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
        p.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, t.coins(job)));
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
      if (ErrandNote.carried(p, job)) {
        var update = Component.empty().append(t.line("title")).append("  " + done + "/" + t.need(job));
        if (done == t.need(job)) update.append("  ").append(text("done", who(job)));
        p.displayClientMessage(update, true);
      }
      break;
    }
  }

  static Component who(CompoundTag job) {
    return job.getString("who").isBlank() ? text("giver") : Component.literal(job.getString("who"));
  }

  /** Pushed only to the owner, on changes. No mob scans and no custom item data for other players. */
  static void sync(ServerPlayer p) { send(p, -1, null, false); }

  static boolean openNote(ServerPlayer p, InteractionHand hand) {
    var stack = p.getItemInHand(hand);
    String id = ErrandNote.id(stack);
    if (id.isBlank()) return false;
    checkStoredNotes(p, p.containerMenu);
    var letter = ErrandNote.letter(p, stack);
    if (letter != null) {
      send(p, -1, letter, true);
      return true;
    }
    var open = active(p);
    for (int i = 0; i < open.size(); ++i) {
      var job = open.getCompound(i);
      if (id.equals(job.getString("slip")) && task(job) != null) {
        // A note left in a chest may have missed the inventory update on login.
        ErrandNote.refreshLabel(p, job);
        send(p, i, null, false);
        return true;
      }
    }
    return false;
  }

  private static void send(ServerPlayer p, int page, CompoundTag letter, boolean unfold) {
    var packet = new CompoundTag();
    if (page >= 0) packet.putInt("read", page);
    if (letter != null) packet.put(unfold ? "letter" : "crossed", letter.copy());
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

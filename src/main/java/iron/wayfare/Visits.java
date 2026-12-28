package iron.wayfare;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import net.pixeldreamstudios.rpgdialogue.dialogue.DialogueManager;
import net.pixeldreamstudios.rpgdialogue.murmur.MurmurManager;

public final class Visits {
  public static final String FLAG = "wayfare_guest";
  static final String DATA = "wayfare:order",
      NEXT = "wayfare:next",
      ACTIVE = "wayfare:active";
  static final List<String> KINDS =
      List.of(
          "zombie",
          "skeleton",
          "creeper",
          "villager",
          "wolf",
          "cat",
          "fox",
          "cow",
          "pig",
          "sheep",
          "rabbit",
          "chicken",
          "polar_bear");
  static final List<String> MOODS = List.of("neighborly", "shy", "grand", "rude", "curious", "dry");
  static final String WAITING = "waiting",
      ANGER = "angry",
      LEAVE = "leaving",
      PARTY = "wayfare:party";

  public static boolean guest(Entity e) {
    return e != null && e.getTags().contains(FLAG);
  }

  static CompoundTag data(Mob m) {
    return m.getPersistentData().getCompound(DATA);
  }

  static boolean owns(ServerPlayer p, Mob m) {
    var n = data(m);
    return n.hasUUID("owner")
        && n.getUUID("owner").equals(p.getUUID())
        && (guest(m) || m instanceof TamableAnimal pet && pet.isOwnedBy(p) && Wayfare.PETS.get());
  }

  static boolean waiting(Mob m) {
    return WAITING.equals(data(m).getString("state"))
        && m.level().getGameTime() < data(m).getLong("until");
  }

  static boolean occupiesPlace(Mob m) {
    var n = data(m);
    if (n.getBoolean("social")) return false;
    return waiting(m) || (LEAVE.equals(n.getString("state")) && !n.contains("departed"));
  }

  static boolean home(ServerPlayer p) {
    var l = p.serverLevel();
    var b = p.getRespawnPosition();
    if (b == null || p.getRespawnDimension() != Level.OVERWORLD || l.dimension() != Level.OVERWORLD)
      return false;
    // A bed validated while at home remains a valid anchor while travelling.
    // Never load distant terrain to check it. Re-check as soon as it is loaded.
    var mem = p.getPersistentData();
    if (!l.hasChunkAt(b))
      return mem.contains("wayfare:home") && mem.getLong("wayfare:home") == b.asLong();
    if (mem.contains("wayfare:home") && mem.getLong("wayfare:home") != b.asLong())
      mem.remove("wayfare:home");
    var bed = l.getBlockState(b);
    if (!(bed.getBlock() instanceof BedBlock)) {
      mem.remove("wayfare:home");
      return false;
    }
    var part = BedBlock.PART;
    var facing = bed.getValue(BedBlock.FACING);
    var other = b.relative(bed.getValue(part) == BedPart.HEAD ? facing.getOpposite() : facing);
    if (!l.hasChunkAt(other)) return false;
    var pair = l.getBlockState(other);
    if (!pair.is(bed.getBlock())
        || pair.getValue(part) == bed.getValue(part)
        || pair.getValue(BedBlock.FACING) != facing) {
      mem.remove("wayfare:home");
      return false;
    }
    if (!mem.contains("wayfare:home")) mem.putLong("wayfare:home", b.asLong());
    return true;
  }

  static boolean night(ServerLevel l) {
    long hour = Math.floorMod(l.getDayTime(), 24000L);
    return hour >= 13000 && hour < 23000 && !l.isDay();
  }

  static boolean nocturnal(String kind) {
    return kind.equals("zombie") || kind.equals("skeleton");
  }

  static int invite(ServerPlayer p, String requested, String mood) {
    return invite(p, requested, mood, false);
  }

  static int fail(ServerPlayer p, boolean natural, String message) {
    if (natural) VisitSchedule.retry(p, message);
    else p.sendSystemMessage(Component.literal("Wayfare: " + message).withStyle(ChatFormatting.RED));
    return 0;
  }

  static int invite(ServerPlayer p, String requested, String mood, boolean natural) {
    return invite(p, requested, mood, natural, 1, null);
  }

  static int group(ServerPlayer p, int size) {
    return invite(p, "random", "random", false, size, null);
  }

  static int recall(ServerPlayer p, String name) {
    return invite(p, "random", "random", false, 1, name);
  }

  // Include walk-ins who have not accepted a ticket yet. The index never scans the world.
  static List<Mob> present(ServerPlayer p) {
    var mem = p.getPersistentData();
    var party = mem.getCompound(PARTY);
    if (mem.hasUUID(ACTIVE) && !party.contains(mem.getUUID(ACTIVE).toString()))
      party.putBoolean(mem.getUUID(ACTIVE).toString(), true);
    var result = Chits.guests(p);
    for (String key : List.copyOf(party.getAllKeys())) {
      if (p.serverLevel().getEntity(UUID.fromString(key)) instanceof Mob m
          && guest(m)
          && owns(p, m)
          && m.isAlive()) {
        if (!result.contains(m)) result.add(m);
      } else party.remove(key);
    }
    if (party.isEmpty()) mem.remove(PARTY);
    else mem.put(PARTY, party);
    if (mem.hasUUID(ACTIVE) && !party.contains(mem.getUUID(ACTIVE).toString())) mem.remove(ACTIVE);
    return result;
  }

  private static int invite(
      ServerPlayer p, String requested, String mood, boolean natural, int count, String recall) {
    ServerLevel l = p.serverLevel();
    var rand = p.getRandom();
    long now = l.getGameTime();
    var mem = p.getPersistentData();
    if (!p.isAlive() || p.isSpectator())
      return fail(p, natural, "Leave Spectator mode or respawn before inviting a guest.");
    requested = requested.toLowerCase(Locale.ROOT);
    mood = mood.toLowerCase(Locale.ROOT);
    var pool = Roster.available(l);
    if (requested.startsWith("minecraft:")) requested = requested.substring(10);
    if (!requested.equals("random") && !Roster.configured().containsKey(requested))
      return fail(
          p,
          natural,
          "That visitor is disabled or unknown. Check visitorMobs in wayfare-common.toml.");
    if (pool.isEmpty() || !requested.equals("random") && !pool.containsKey(requested))
      return fail(
          p,
          natural,
          "No eligible visitor right now. Check the time of day, difficulty and visitorMobs.");
    if (!mood.equals("random") && !MOODS.contains(mood))
      return fail(p, natural, "Choose a personality from " + String.join(", ", MOODS) + ".");
    BlockPos stand = Stand.nearby(p);
    if (stand == null && count > 1)
      return fail(p, natural, "Set a Serving Table nearby for a group.");
    var here = present(p);
    var names = new HashSet<String>();
    var reserved = new HashSet<Long>();
    Mob replace = null;
    int places = stand == null ? 1 : WaitingLine.LIMIT;
    for (Mob current : here) {
      var info = data(current);
      names.add(info.getString("name"));
      if (info.getBoolean("social")) continue;
      if (stand != null && occupiesPlace(current)) {
        places--;
        continue;
      }
      if (LEAVE.equals(info.getString("state"))) continue;
      if (!natural
          && count == 1
          && recall == null
          && waiting(current)
          && !info.getBoolean("accepted")
          && !info.contains("company")
          && replace == null
          && !DialogueManager.isTalkingTo(p, current)) {
        replace = current;
        continue;
      }
      return fail(p, natural, "Finish the visit with " + current.getName().getString() + " first.");
    }
    if (places < 1 || (!natural && places < count))
      return fail(p, natural, "Not enough free places. Serve a guest first.");
    // Use the existing arrival budget and table seats. No extra spawn timers or path searches.
    boolean canBring = natural && stand != null && places >= 2 && Wayfare.GROUPS.get() > 0;
    Regulars.Guest host = null;
    var arrived = new ArrayList<Mob>();
    for (int i = 0; i < Math.min(count, places); i++) {
      var face = i > 0 && natural ? Relationships.bring(p, arrived.getFirst(), names, pool) : null;
      if (face == null) face = Regulars.choose(p, requested, mood, pool, names, recall, i > 0 && host != null);
      if (face == null) {
        if (i == 0)
          return fail(
              p, natural, "That guest is unknown, already here, or can't visit at this time.");
        break;
      }
      var leader = i == 0 ? null : arrived.getFirst();
      Mob m = arrive(p, face, stand, leader, reserved, false);
      if (m == null) break;
      arrived.add(m);
      if (stand != null) reserved.add(data(m).getLong("seat"));
      names.add(face.name());
      // Roll once for the actual leader. Friends never get rolls of their own.
      if (i == 0 && canBring && rand.nextInt(100) < Regulars.groupChance(face.memory())) {
        var history = face.memory();
        if (Regulars.rank(history) > 0 || history.getBoolean("recommend")) host = face;
        boolean invited = history.getBoolean("invited") && Regulars.rank(history) >= 5;
        count = places >= 3 && (invited || rand.nextInt(4) == 0) ? 3 : 2;
      }
    }
    if (arrived.isEmpty() || (!natural && arrived.size() < count)) {
      for (Mob m : arrived) remove(m, p);
      return fail(
          p,
          natural,
          Menu.menu.isEmpty()
              ? "No meal available. Check /wayfare menu."
              : "Not enough clear floor or table space. Try a spot with more room.");
    }
    if (replace != null) remove(replace, p);
    if (host != null && arrived.size() > 1) {
      for (int j = 1; j < arrived.size(); j++)
        data(arrived.get(j)).putString("sentBy", host.name());
      data(arrived.getFirst()).putBoolean("brought", true);
    } else if (natural && stand == null && arrived.size() == 1) {
      // A walk-up kitchen still gets word-of-mouth visitors, one at a time.
      host = Regulars.recommender(p, pool, names);
      if (host != null) data(arrived.getFirst()).putString("sentBy", host.name());
    } else host = null;
    if (host != null) {
      host.memory().remove("recommend");
      host.memory().remove("invited");
    }
    var party = mem.getCompound(PARTY);
    for (int i = 0; i < arrived.size(); i++) {
      var m = arrived.get(i);
      var info = data(m);
      if (arrived.size() > 1) {
        String other = data(arrived.get(i == 0 ? 1 : 0)).getString("name");
        info.putString("company", other);
        info.putBoolean("leader", i == 0);
        info.putInt("partyDay", (int) (now / 24000L));
        info.putInt("partySize", arrived.size());
        info.putLong("speak", now + 40L * i);
      }
      party.putBoolean(m.getStringUUID(), true);
      if (!natural)
        p.sendSystemMessage(
            Component.literal("Wayfare: ")
                .append(m.getName())
                .append(
                    " is walking over from " + m.blockPosition().toShortString() + ".")
                .withStyle(ChatFormatting.GREEN));
    }
    Relationships.introduce(p, arrived);
    mem.put(PARTY, party);
    var firstGuest = arrived.getFirst();
    mem.putUUID(ACTIVE, firstGuest.getUUID());
    VisitSchedule.start(p);
    return arrived.size();
  }

  static Mob arrive(
      ServerPlayer p,
      Regulars.Guest face,
      BlockPos stand,
      Mob leader,
      Set<Long> reserved, boolean social) {
    var l = p.serverLevel();
    Mob m = face.entry().create(l);
    if (m == null) return null;
    BlockPos target = stand == null ? p.blockPosition() : WaitingLine.seat(l, stand, m, reserved);
    if (target == null) return null;
    var nav = m.getNavigation();
    var route = VisitorTravel.inbound(p, m, leader, target, stand != null);
    if (route == null) return null;
    BlockPos start = m.blockPosition();
    var n = social ? Social.meeting(p, m, face) :
        order(p, m, face.kind(), face.mood(), face.memory());
    if (n == null) return null;
    m.addTag(FLAG);
    m.setPersistenceRequired();
    m.setCanPickUpLoot(false);
    Regulars.introduce(p, m, face);
    n.putBoolean("nightGuest", face.entry().nightOnly());
    n.putLong("start", start.asLong());
    if (stand != null) {
      n.putLong("joined", l.getGameTime());
      n.putLong("stand", stand.asLong());
      n.putLong("seat", target.asLong());
    }
    if (!l.addFreshEntity(m) || m.isRemoved()) return null;
    if (!social) Menu.remember(p, Menu.dish(m));
    nav.moveTo(route, VisitorTravel.pace(m));
    return m;
  }

  static boolean queued(ServerPlayer p, Mob m, BlockPos stand) {
    var n = data(m);
    return stand != null
        && owns(p, m)
        && occupiesPlace(m)
        && !n.getBoolean("follow") && !n.contains("stay")
        && n.contains("stand")
        && n.getLong("stand") == stand.asLong();
  }

  static CompoundTag order(ServerPlayer p, Mob m, String kind, String mood) {
    return order(p, m, kind, mood, new CompoundTag());
  }

  static CompoundTag order(ServerPlayer p, Mob m, String kind, String mood, CompoundTag past) {
    var specials = Specials.at(p);
    CompoundTag n = new CompoundTag();
    n.putInt("voiceSeed", past.contains("voiceSeed") ? past.getInt("voiceSeed") : p.getRandom().nextInt());
    n.putBoolean("loyal", past.getInt("hearts") >= 5);
    Tastes.load(n, past);
    Item item = Menu.choose(p, kind, n, specials);
    if (item == null) return null;
    n.putString("craving", specials.remark(item));
    n.putUUID("owner", p.getUUID());
    n.putString("kind", kind);
    n.putString(
        "mood", mood.equals("random") ? MOODS.get(p.getRandom().nextInt(MOODS.size())) : mood);
    n.putString("state", WAITING);
    n.putString("item", BuiltInRegistries.ITEM.getKey(item).toString());
    n.putLong("until", p.level().getGameTime() + 20L * Wayfare.WAIT.get());
    n.putBoolean("tableTalk", true);
    n.putBoolean("newStories", true);
    n.putBoolean("storyBook", true);
    m.getPersistentData().put(DATA, n);
    if (!(m instanceof TamableAnimal pet && pet.isOwnedBy(p))) Payment.roll(m);
    return n;
  }

  static void pet(ServerPlayer p, Mob m) {
    if (owns(p, m) && waiting(m)) {
      Wayfare.mark(p, m);
      return;
    }
    String kind = m instanceof Cat ? "cat" : m instanceof Wolf ? "wolf" : "pet";
    var past = m.getPersistentData().getCompound("wayfare:companion");
    if (!past.hasUUID("owner") || !past.getUUID("owner").equals(p.getUUID())) past = new CompoundTag();
    String mood = past.getString("mood");
    var n = order(p, m, kind, MOODS.contains(mood) ? mood : "random", past);
    if (n == null) return;
    n.putBoolean("home", true);
    n.putString("name", m.getName().getString());
    if (past.contains("voiceSeed")) n.putInt("voiceSeed", past.getInt("voiceSeed"));
    n.putInt("meals", past.getInt("meals"));
    VillageFriends.pet(n);
    n.putInt("turn", past.getInt("visits"));
    n.putInt("memory", past.getInt("memory"));
    n.putBoolean("usual", n.getString("item").equals(past.getString("favorite")));
    TableTalk.load(n, past, p.level().getGameTime());
    past.putUUID("owner", p.getUUID());
    past.putInt("voiceSeed", n.getInt("voiceSeed"));
    past.putString("mood", n.getString("mood"));
    m.getPersistentData().put("wayfare:companion", past);
    Wayfare.mark(p, m);
  }

  private static boolean canSpeak(CompoundTag n, long now) {
    int credit = Patience.credit(n, now);
    if (n.getBoolean("quiet")) return credit < 0;
    if (credit <= 0) return true;
    // Leave room to cook. An actual deadline can still prompt a warning.
    return n.getInt("asides") < (n.getInt("feeling") < 0 ? 1 : 4);
  }

  static void say(Mob m, Component line, boolean angry) {
    var n = data(m);
    if (n.contains("stand") && n.hasUUID("owner") && m.level() instanceof ServerLevel level
        && level.getPlayerByUUID(n.getUUID("owner")) instanceof ServerPlayer owner)
      Tables.current.spoken(owner, n, level.getGameTime(), line.getString().length());
    MurmurManager.speak(
        m,
        Component.empty().append(line).withStyle(angry ? ChatFormatting.RED : ChatFormatting.GREEN),
        28);
  }

  static void finish(ServerPlayer p, Mob m, boolean angry) {
    Chits.finish(p, m);
    var n = data(m);
    long now = m.level().getGameTime();
    if (p != null && owns(p, m) && WAITING.equals(n.getString("state"))) {
      if (!guest(m)) {
        var pet = m.getPersistentData().getCompound("wayfare:companion");
        if (n.getBoolean("serving")) {
          n.putInt("meals", n.getInt("meals") + 1);
          pet.putInt("meals", n.getInt("meals"));
          pet.putString("lastMeal", n.getString("item"));
          Tastes.remember(p, n, pet, Patience.HEART);
          VillageFriends.pet(n);
          Wayfare.mark(p, m);
        }
        TableTalk.remember(n, pet, now);
      } else if (!p.isCreative() && !n.getBoolean("serving") && Talk.discussed(n)) {
        var book = Regulars.book(p);
        if (book.contains(n.getString("name")))
          TableTalk.remember(n, book.getCompound(n.getString("name")), now);
      }
    }
    n.putString("state", angry ? ANGER : LEAVE);
    n.remove("repath");
    n.remove("departed");
    n.remove("hiddenSince");
    if (angry) n.putLong("end", now + 300);
    else n.remove("end");
    n.putLong("move", now + 55);
    if (angry && m instanceof Creeper creeper) {
      n.putLong("fuse", now + 20);
      m.getNavigation().stop();
      m.setZza(0);
      creeper.setSwellDir(1);
    }
  }

  static void remove(Mob m, ServerPlayer p) {
    Chits.finish(p, m);
    if (p != null) {
      var mem = p.getPersistentData();
      mem.getCompound(PARTY).remove(m.getStringUUID());
      if (mem.hasUUID(ACTIVE) && m.getUUID().equals(mem.getUUID(ACTIVE))) {
        mem.remove(ACTIVE);
      }
    }
    DialogueManager.interrupt(m);
    m.discard();
  }

  public static void tick(Mob m) {
    if (!(m.level() instanceof ServerLevel l)) return;
    var n = data(m);
    long now = l.getGameTime();
    ServerPlayer p =
        n.hasUUID("owner") ? l.getServer().getPlayerList().getPlayer(n.getUUID("owner")) : null;
    Gestures.tick(m, n, now);
    if (guest(m) && LEAVE.equals(n.getString("state"))) {
      boolean busy = p != null && p.level() == l
          && (DialogueManager.isTalkingTo(p, m) || Eating.dining(p, m));
      if (busy) n.putLong("move", now + 9);
      if (busy || now < n.getLong("move")) {
        m.getNavigation().stop();
        m.setZza(0);
        m.setXxa(0);
        if (busy && !Eating.dining(p, m)) m.getLookControl().setLookAt(p, 30, 30);
      } else if (VisitorTravel.leave(l, m, n, now)) {
        remove(m, p);
        return;
      }
      controls(m);
      return;
    }
    if (p == null
        || !p.isAlive()
        || p.level() != l
        || p.isSpectator()
        || p.distanceToSqr(m) > 96 * 96
        || !guest(m)) {
      remove(m, p);
      return;
    }
    if (!n.contains("visitorType") && n.contains("name")) {
      n.putString("visitorType", n.getString("kind"));
      m.setCustomName(Component.literal(n.getString("name")));
    }
    var nav = m.getNavigation();
    String phase = n.getString("state");
    boolean social = n.getBoolean("social");
    boolean talk = DialogueManager.isTalkingTo(p, m);
    boolean reading = talk || Patience.reading(p);
    if (WAITING.equals(phase) && reading) Patience.hold(n, now);
    if (WAITING.equals(phase)
        && m.tickCount % 10 == 1
        && now < n.getLong("until")
        && !Menu.ensure(p, m)) return;
    if (ANGER.equals(phase) && m instanceof Creeper creeper && n.contains("fuse")) {
      if (p.isCreative() || l.getDifficulty() == Difficulty.PEACEFUL) {
        creeper.setSwellDir(-1);
        finish(p, m, false);
        return;
      }
      if (now >= n.getLong("fuse")) {
        // Entity damage and knockback, but no fire or damage to the kitchen.
        l.explode(m, m.getX(), m.getY(), m.getZ(), 3.0f, false, Level.ExplosionInteraction.NONE);
        remove(m, p);
      }
      return;
    }
    if (WAITING.equals(phase)
        && (nocturnal(n.getString("kind")) || n.getBoolean("nightGuest"))
        && !night(l)
        && !n.getBoolean("accepted")
        && !talk) {
      if (social) { Social.leave(p, m); return; }
      say(m, Regulars.remark(n, "dawn"), false);
      finish(p, m, false);
      phase = LEAVE;
    }
    if (WAITING.equals(phase) && now >= n.getLong("until")) {
      if (social) { Social.leave(p, m); return; }
      Regulars.missed(p, m);
      DialogueManager.interrupt(m);
      say(m, Talk.voice(m, "timeout"), false);
      finish(p, m, false);
      phase = LEAVE;
    }
    if (LEAVE.equals(phase)) return;
    if (ANGER.equals(phase) && now >= n.getLong("end")) {
      finish(p, m, false);
      return;
    }
    if (talk || Eating.dining(p, m)) {
      n.remove("stepUntil");
      nav.stop();
      m.setZza(0);
      m.setXxa(0);
    } else if (m.tickCount % 10 == 1) {
      if (WAITING.equals(phase)) {
        boolean follow = n.getBoolean("follow");
        BlockPos stand = social || follow || n.contains("stay") ? null : Stand.nearby(p);
        if (n.contains("stand")) {
          var old = BlockPos.of(n.getLong("stand"));
          if (!Stand.assignedTo(p, old)
              || !l.hasChunkAt(old)
              || !l.getBlockState(old).is(Wayfare.STAND.get())) {
            n.remove("stand");
            n.remove("seat");
            n.remove("repath");
            nav.stop();
          }
        }
        if (stand != null && !n.contains("stand")) {
          BlockPos at = WaitingLine.seat(l, stand, m, Set.of());
          if (at != null) {
            n.putLong("joined", now);
            n.putLong("stand", stand.asLong());
            n.putLong("seat", at.asLong());
          }
        }
        boolean stay = n.contains("stay"), fixed = stay || n.contains("seat");
        Vec3 dest =
            stay
                ? new Vec3(n.getDouble("sx"), n.getDouble("sy"), n.getDouble("sz"))
                : fixed ? WaitingLine.feet(l, BlockPos.of(n.getLong("seat")), m) : p.position();
        double d = m.position().distanceToSqr(dest);
        n.remove("stepUntil");
        if (d < (stay ? .16 : fixed ? .10 : follow ? 4.0 : 8.0)) {
          nav.stop();
          m.setZza(0);
        } else if (fixed && WaitingLine.nearStep(m, dest, d)
            && l.clip(new net.minecraft.world.level.ClipContext(
                m.position().add(0, .25 + Math.max(0, dest.y - m.getY()), 0),
                dest.add(0, .25 + Math.max(0, m.getY() - dest.y), 0), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, m)).getType()
                == net.minecraft.world.phys.HitResult.Type.MISS) {
          nav.stop();
          n.putLong("stepUntil", now + 9);
          WaitingLine.advance(l, m, dest);
        } else if (now >= n.getLong("repath")) {
          var goal = nav.getTargetPos();
          if (nav.isDone() || goal == null || !goal.closerToCenterThan(dest, follow ? 1.8 : 3)) {
            boolean found =
                nav.moveTo(nav.createPath(fixed && !stay ? BlockPos.of(n.getLong("seat"))
                    : BlockPos.containing(dest), fixed ? 0 : 1, 48),
                    VisitorTravel.pace(m));
            n.putLong("repath", now + (found ? (follow ? 10 : 20) : 60));
          }
        }
        if (!reading && (!social || n.getInt("calls") < 2 && !Talk.discussed(n))
            && now >= n.getLong("speak") && canSpeak(n, now)
            && (n.getInt("calls") > 0 || d < 64)
            && m.distanceToSqr(p) < 28 * 28 && Tables.current.canCall(p, n, now)) {
          int i = n.getInt("calls");
          int credit = Patience.credit(n, now);
          Component line;
          boolean arriving = i == 0 && !Talk.discussed(n);
          if (credit > 0 && n.getInt("feeling") >= 0 && Relationships.banter(p, m, now)) {
            controls(m);
            return;
          }
          if (social) line = Social.line(n, "call");
          else if (credit <= 0) line = Rapport.patience(n, credit, 0);
          else if (arriving && n.contains("sentBy"))
            line = Component.translatable("wayfare.sentby.call", n.getString("sentBy"));
          else if (arriving && n.contains("company"))
            line = n.getBoolean("leader")
                ? Regulars.remark(n, n.getInt("partySize") == 3 ? "three" : "two")
                : Regulars.remark(n, "with", n.getString("company"));
          else if (arriving && n.getInt("meals") > 0) line = Rapport.arrival(m);
          else if (i == 1 && !Talk.discussed(n) && !n.getString("craving").isEmpty())
            line = Regulars.weather(n);
          else line = Talk.call(m, i);
          say(m, line, false);
          int gap = social ? 980 : Talk.discussed(n) ? 490 : n.contains("stand") ? 345 : n.contains("company") ? 205 : 115;
          long next = now + gap + m.getRandom().nextInt(65);
          n.putInt("calls", i + 1);
          n.putLong("speak", Patience.nextCall(n, credit, next));
        }
      } else if (now < n.getLong("move")) {
        nav.stop();
        m.setZza(0);
      } else if (ANGER.equals(phase)) {
        if (p.isCreative()
            || l.getDifficulty() == Difficulty.PEACEFUL
            || p.distanceToSqr(m) > 24 * 24) {
          finish(p, m, false);
          return;
        }
        m.setAggressive(true);
        nav.moveTo(p, VisitorTravel.pace(m));
        if (p.distanceToSqr(m) < 3.8 && m.hasLineOfSight(p) && now >= n.getLong("hit")) {
          m.swing(InteractionHand.MAIN_HAND);
          p.hurt(m.damageSources().mobAttack(m), 2.0f);
          n.putLong("hit", now + 32);
        }
        if (now >= n.getLong("shout")) {
          say(m, Voice.action(n, "angry", n.getInt("shouts")), true);
          n.putInt("shouts", n.getInt("shouts") + 1);
          n.putLong("shout", now + 95);
        }
      }
    } else if (WAITING.equals(phase) && now <= n.getLong("stepUntil") && nav.isDone()
        && (n.contains("seat") || n.contains("stay"))) {
      // MOVE_TO only supplies one tick of motion. Keep walking across the lip while airborne.
      var move = m.getMoveControl();
      WaitingLine.advance(l, m, new Vec3(move.getWantedX(), move.getWantedY(), move.getWantedZ()));
    }
    if (talk || m.distanceToSqr(p) < 9) {
      Gestures.look(m, p, n, now);
    } else if (WAITING.equals(phase) && nav.isDone() && n.contains("stand") && n.contains("seat")
        && WaitingLine.inPlace(m, BlockPos.of(n.getLong("seat")))) {
      var counter = BlockPos.of(n.getLong("stand"));
      m.getLookControl().setLookAt(counter.getX() + .5, m.getEyeY(), counter.getZ() + .5, 16, 12);
      m.setYRot(net.minecraft.util.Mth.approachDegrees(m.getYRot(), m.getYHeadRot(), 10));
    } else if (m.distanceToSqr(p) < 16) {
      m.getLookControl().setLookAt(p, 30, 30);
    }
    controls(m);
  }

  private static void controls(Mob m) {
    if (m.isInWater()) m.getJumpControl().jump();
    var nav = m.getNavigation();
    m.getSensing().tick();
    if (!nav.isDone()) nav.setSpeedModifier(VisitorTravel.pace(m));
    nav.tick();
    // A rabbit's ground controller waits for its own hop timer before it will move.
    if (m instanceof net.minecraft.world.entity.animal.Rabbit rabbit) rabbit.customServerAiStep();
    m.getMoveControl().tick();
    m.getLookControl().tick();
    m.getJumpControl().tick();
  }
}

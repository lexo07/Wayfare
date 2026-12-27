package iron.wayfare;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.neoforged.fml.ModList;
import tallestegg.guardvillagers.common.entities.Guard;
import tallestegg.guardvillagers.configuration.GuardConfig;

/** Conversation requests, not a second guard AI. Guard Villagers still owns movement, combat and gear. */
public final class GuardTalk {
  private GuardTalk() {}

  private static final String JOB = "wayfare:watch", SESSION = "wayfare:watch_reply";
  private static final List<String> VOICES = List.of("kind", "quiet", "proper", "stern", "keen", "wry");

  public static ServerPlayer escortOwner(Mob m) {
    if (m.level().isClientSide() || !Wayfare.ESCORT.get() || !m.getPersistentData().contains(JOB)) return null;
    var duty = m.getPersistentData().getCompound(JOB);
    if (!duty.getBoolean("volunteer") || !duty.getString("mode").equals("escort")
        || !Native.isEscort(m, duty)) return null;
    return m.level().getPlayerByUUID(duty.getUUID("cook")) instanceof ServerPlayer p
        && p.isAlive() && !p.isSpectator() ? p : null;
  }

  static boolean handles(Mob m) {
    return ModList.get().isLoaded("guardvillagers")
        && BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).toString().equals("guardvillagers:guard")
        && (Wayfare.GUARD_TALK.get() || m.getPersistentData().contains(JOB))
        && Native.isGuard(m);
  }

  public static boolean escorting(Mob guard) {
    var tag = guard.getPersistentData();
    if (!tag.contains(JOB)) return false;
    var duty = tag.getCompound(JOB);
    return duty.getString("mode").equals("escort") && Native.isEscort(guard, duty);
  }

  // A guard keeps the same disposition through restarts. Two players meet the same person.
  static String voice(Mob m) {
    return VOICES.get(Math.floorMod(m.getUUID().hashCode(), VOICES.size()));
  }

  static void open(ServerPlayer p, Mob m) {
    String state = Native.greeting(p, m);
    if (state.equals("busy")) {
      // Never lock an active combatant in a dialogue screen.
      p.displayClientMessage(words(p, m, state), true);
      return;
    }
    var session = p.getPersistentData().getCompound(SESSION);
    session.putInt("turn", session.getInt("turn") + 1);
    session.putUUID("guard", m.getUUID());
    session.putString("hello", state);
    session.remove("reply");
    p.getPersistentData().put(SESSION, session);
    Wayfare.mark(p, m);
    Conversation.page(p, m, "watch");
  }

  static boolean show(ServerPlayer p, Mob m, String when) {
    String active = Native.active(p, m);
    if (when.equals("watchLeave")) return !active.isEmpty();
    return Wayfare.GUARD_REQUESTS.get() && Wayfare.GUARD_TALK.get() &&
        (when.equals("watchEscort") && !active.equals("escort")
            || when.equals("watchPatrol") && !active.equals("patrol"));
  }

  private static Component words(ServerPlayer p, Mob m, String event) {
    int turn = p.getPersistentData().getCompound(SESSION).getInt("turn");
    int count = switch (event) {
      case "hello" -> 5;
      case "escort", "patrol", "leave", "duty" -> 3;
      default -> 2;
    };
    int variant = Math.floorMod(m.getUUID().hashCode() + turn + event.hashCode(), count);
    return Component.translatable("wayfare.watch." + voice(m) + "." + event + "." + variant);
  }

  static Component line(ServerPlayer p, Mob m, String field) {
    var session = p.getPersistentData().getCompound(SESSION);
    String key = session.getString(field.equals("watchReply") ? "reply" : "hello");
    return words(p, m, key.isEmpty() ? "hello" : key);
  }

  static void request(ServerPlayer p, Mob m, String choice) {
    var session = p.getPersistentData().getCompound(SESSION);
    if (!session.hasUUID("guard") || !m.getUUID().equals(session.getUUID("guard"))) return;
    if (!show(p, m, choice)) return;
    String result = Native.ask(p, m, choice);
    session.putString("reply", result);
    session.putString("hello", Native.greeting(p, m));
    Conversation.page(p, m, "watch_reply");
  }

  // This class is only resolved when Guard Villagers is present.
  private static final class Native {
    static boolean isGuard(Mob m) { return m instanceof Guard; }

    static boolean isEscort(Mob m, CompoundTag duty) { return m instanceof Guard g && assigned(g, duty); }

    static boolean assigned(Guard g, CompoundTag duty) {
      if (!duty.hasUUID("cook")) return false;
      if (duty.getString("mode").equals("escort"))
        return g.isFollowing() && duty.getUUID("cook").equals(g.getOwnerId());
      return g.isPatrolling() && !g.isFollowing() && g.getPatrolPos() != null
          && g.getPatrolPos().asLong() == duty.getLong("post")
          && (g.getOwnerId() == null || g.getOwnerId().equals(duty.getUUID("cook")));
    }

    static String active(ServerPlayer p, Mob m) {
      Guard g = (Guard) m;
      var duty = g.getPersistentData().getCompound(JOB);
      return assigned(g, duty) && p.getUUID().equals(duty.getUUID("cook")) ? duty.getString("mode") : "";
    }

    static boolean busy(Guard g) {
      return g.interacting || g.getTarget() != null && g.getTarget().isAlive() || g.isNoAi() || g.isSleeping();
    }

    static String greeting(ServerPlayer p, Mob m) {
      Guard g = (Guard) m;
      if (busy(g)) return "busy";
      if (g.getHealth() < g.getMaxHealth() * .4f) return "hurt";
      return switch (active(p, g)) {
        case "escort" -> "walking";
        case "patrol" -> "posted";
        default -> "hello";
      };
    }

    static String ask(ServerPlayer p, Mob m, String action) {
      Guard g = (Guard) m;
      var tag = g.getPersistentData();
      var duty = tag.getCompound(JOB);
      boolean ongoing = assigned(g, duty);
      UUID owner = g.getOwnerId();
      if (ongoing && !p.getUUID().equals(duty.getUUID("cook"))
          || owner != null && !p.getUUID().equals(owner)) return "taken";
      if (action.equals("watchLeave")) {
        if (!ongoing) return "taken";
        g.setFollowing(false);
        g.setOwnerId(duty.hasUUID("priorOwner") ? duty.getUUID("priorOwner") : null);
        g.setPatrolPos(duty.contains("priorPost") ? BlockPos.of(duty.getLong("priorPost")) : null);
        g.setPatrolling(duty.getBoolean("priorPatrol"));
        g.setFollowing(duty.getBoolean("priorFollow"));
        tag.remove(JOB);
        if (!busy(g)) g.getNavigation().stop();
        return "leave";
      }
      if (busy(g) || p.serverLevel().isRaided(g.blockPosition())) return "busy";
      if (g.getHealth() < g.getMaxHealth() * .4f) return "hurt";
      boolean escort = action.equals("watchEscort");
      boolean hero = p.hasEffect(MobEffects.HERO_OF_THE_VILLAGE);
      int reputation = g.getPlayerReputation(p);
      if (reputation < 0 || p.getUUID().equals(g.getPersistentAngerTarget())) return "distrust";
      if (!ongoing && (g.isFollowing() || g.isPatrolling()) && owner == null) return "taken";
      if (escort && voice(g).equals("stern") && !ongoing && (g.getUUID().getLeastSignificantBits() & 1L) == 0)
        return "duty";
      if (!hero && (escort ? GuardConfig.COMMON.followHero.get() && !Wayfare.ESCORT.get()
          : GuardConfig.COMMON.setGuardPatrolHotv.get()))
        return "hero";
      boolean trusted = hero || VillageFriends.rank(p, g) >= 3 || Errands.helped(p, g)
          || reputation >= GuardConfig.COMMON.reputationRequirement.get()
          || p.getUUID().equals(owner);
      if (!trusted && !ongoing && (voice(g).equals("stern") || escort && voice(g).equals("proper")))
        return "duty";
      if (!ongoing) {
        duty = new CompoundTag();
        duty.putUUID("cook", p.getUUID());
        if (owner != null) duty.putUUID("priorOwner", owner);
        if (g.getPatrolPos() != null) duty.putLong("priorPost", g.getPatrolPos().asLong());
        duty.putBoolean("priorPatrol", g.isPatrolling());
        duty.putBoolean("priorFollow", g.isFollowing());
      }
      BlockPos post = g.blockPosition();
      duty.putLong("post", post.asLong());
      duty.putBoolean("volunteer", escort && Wayfare.ESCORT.get());
      duty.putString("mode", escort ? "escort" : "patrol");
      tag.put(JOB, duty);
      g.getNavigation().stop();
      g.setFollowing(false);
      g.setPatrolPos(escort ? null : post);
      g.setPatrolling(!escort);
      g.setOwnerId(escort ? p.getUUID() : duty.hasUUID("priorOwner") ? duty.getUUID("priorOwner") : null);
      g.setFollowing(escort);
      return duty.getString("mode");
    }
  }
}

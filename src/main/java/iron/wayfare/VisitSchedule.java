package iron.wayfare;

import static iron.wayfare.Visits.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/** One outstanding roll per cook. Only a successful arrival spends it. */
final class VisitSchedule {
  private static final String SINCE = "wayfare:since", ROLL = "wayfare:roll";
  private record Retry(long until, String why) {}
  private static final Map<ServerPlayer, Retry> retries = new WeakHashMap<>();
  private static long lastAttempt = Long.MIN_VALUE;

  static void reset() {
    retries.clear();
    lastAttempt = Long.MIN_VALUE;
  }

  static void start(ServerPlayer p) {
    var mem = p.getPersistentData();
    mem.remove("wayfare:until"); // Retired single-guest lock from older saves.
    Social.reset(p);
    mem.putLong(SINCE, p.level().getGameTime());
    mem.putDouble(ROLL, p.getRandom().nextDouble());
    retries.remove(p);
    deadline(mem, 100);
  }

  // Store a fraction so changing either end of the interval also affects a pending visit.
  static long deadline(CompoundTag mem, int percent) {
    int min = Wayfare.MIN.get(), max = Math.max(min, Wayfare.MAX.get());
    long since = mem.getLong(SINCE);
    long seconds = min + (long) (mem.getDouble(ROLL) * (max - min + 1));
    long full = since + seconds * 20;
    if (mem.getLong(NEXT) != full) mem.putLong(NEXT, full);
    return since + Math.max(20L, (seconds * percent + 99) / 100 * 20);
  }

  private static String paused(ServerPlayer p, BlockPos table) {
    if (!Wayfare.ENABLE.get()) return "Random visits are disabled in the config.";
    if (p.level().dimension() != Level.OVERWORLD) return "Visits take place in the Overworld.";
    if (!p.level().getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING))
      return "The doMobSpawning game rule is off.";
    if (!p.isAlive() || p.isSpectator() || p.isSleeping()) return "Waiting for you to come back.";
    if (table != null) return null;
    var assigned = Tables.current.get(p);
    if (assigned != null && assigned.dimension() == Level.OVERWORLD)
      return "Come within " + Tables.RANGE + " blocks of your table at " + assigned.pos().toShortString() + ".";
    if (p.isCreative()) return "Set a Serving Table to receive visitors in Creative.";
    return home(p) ? null : "Set a Serving Table or set your spawn at a bed.";
  }

  private static long due(ServerPlayer p, BlockPos table, long now, boolean preview) {
    var mem = p.getPersistentData();
    if (table != null) return deadline(mem, Wayfare.SET_INTERVAL.get());
    long full = deadline(mem, 100);
    long bare = deadline(mem, Wayfare.PLACED_INTERVAL.get());
    // Check chunk palettes only when the boost can actually admit a visitor.
    if (bare < full && (preview || (now >= bare && now < full)) && Tables.current.nearPlaced(p))
      return bare;
    return full;
  }

  static void retry(ServerPlayer p, String why) {
    retries.put(p, new Retry(p.level().getGameTime() + 100, why));
  }

  static void tick(ServerPlayer p) {
    if (Tables.current == null || p.level().dimension() != Level.OVERWORLD) return;
    var table = Stand.nearby(p);
    var mem = p.getPersistentData();
    if (table != null && (mem.contains(PARTY) || mem.hasUUID(ACTIVE)))
      WaitingLine.advance(p, table);
    if (paused(p, table) != null) return;
    long now = p.level().getGameTime();
    if (!mem.contains(SINCE) || mem.getLong(SINCE) > now) start(p);
    else if (!mem.contains(ROLL)) mem.putDouble(ROLL, p.getRandom().nextDouble());
    var retry = retries.get(p);
    if (retry != null && now < retry.until) return;
    long next = due(p, table, now, false);
    if (now < next) {
      if (lastAttempt != now && Social.tryVisit(p, mem.getLong(SINCE), now, next)) lastAttempt = now;
      return;
    }
    if (table == null) {
      if (p.isUnderWater() || p.isFallFlying() || p.isPassenger() || p.isInLava()
          || (!p.level().canSeeSky(p.blockPosition())
          && p.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ())
              - p.getY() > 9)) {
        retry(p, "Find a safe place above ground.");
        return;
      }
    }
    // Stagger expensive route probes. A full queue never consumes the next roll.
    if (lastAttempt == now) return;
    if (occupied(p, table) >= (table == null ? 1 : WaitingLine.LIMIT))
      return;
    lastAttempt = now;
    invite(p, "random", "random", true);
  }

  private static long occupied(ServerPlayer p, BlockPos table) {
    long own = present(p).stream().filter(Visits::occupiesPlace).count();
    // Count other cooks' seats too, without charging twice for the same party.
    return table == null ? own : Math.max(own, Tables.current.line(p.serverLevel(), table).size());
  }

  static String status(ServerPlayer p) {
    var table = Stand.nearby(p);
    String why = paused(p, table);
    if (why != null) return why;
    long now = p.level().getGameTime();
    var mem = p.getPersistentData();
    int limit = table == null ? 1 : WaitingLine.LIMIT;
    long waiting = occupied(p, table);
    String prefix = table == null ? "Walk-ins. " : "Table at " + table.toShortString() + ". ";
    if (waiting >= limit)
      return prefix + (table == null ? "You already have a guest." : "All " + limit + " spots are taken.");
    if (!mem.contains(ROLL)) return prefix + "Starting the visit timer.";
    long ticks = due(p, table, now, true) - now;
    if (ticks > 0) return prefix + "Next visit in " + (ticks + 19) / 20 + "s.";
    var retry = retries.get(p);
    if (retry != null && retry.until > now)
      return prefix + retry.why + " Trying again in " + (retry.until - now + 19) / 20 + "s.";
    return prefix + "A visit is due.";
  }
}

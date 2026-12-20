package iron.wayfare;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Walk-ins and departures use ordinary mob navigation, including command invites. */
final class VisitorTravel {
  private static final int RANGE = 48;
  private static final int LEAVE_TICKS = 60 * 20;

  private static BlockPos ground(ServerLevel level, Mob mob, BlockPos at) {
    if (!level.hasChunkAt(at) || !level.getWorldBorder().isWithinBounds(at)) return null;
    BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
    if (Math.abs(pos.getY() - at.getY()) > 9 || !Visits.safe(level, pos, mob)) return null;
    return pos;
  }

  static Path inbound(ServerPlayer cook, Mob mob, Mob leader, BlockPos target, boolean table) {
    var level = cook.serverLevel();
    var rng = cook.getRandom();
    var nav = mob.getNavigation();
    nav.setMaxVisitedNodesMultiplier(1.2f);
    double heading = rng.nextDouble() * 2 * Math.PI;
    int attempts = 0;
    for (int i = 0; i < 28 && attempts < 3; i++) {
      double angle = heading + i * 2.399963;
      int radius = leader == null ? 25 + rng.nextInt(12) : 2 + rng.nextInt(3);
      var origin = leader == null ? target : leader.blockPosition();
      var test = origin.offset((int) Math.round(Math.cos(angle) * radius), 0,
          (int) Math.round(Math.sin(angle) * radius));
      var pos = ground(level, mob, test);
      if (pos == null || pos.distSqr(target) < 24 * 24 || pos.distSqr(target) > 37 * 37) continue;
      Vec3 center = Vec3.atBottomCenterOf(pos);
      if (level.players().stream().anyMatch(p -> p.distanceToSqr(center) < 22 * 22)) continue;
      if (!level.getEntities(mob, mob.getDimensions(mob.getPose()).makeBoundingBox(center),
          Entity::isAlive).isEmpty()) continue;
      // Favor a screened approach or one outside the cook's forward view.
      if (leader == null && i < 13 && cook.getLookAngle().dot(center.subtract(cook.position())) > 0
          && clear(level, cook, center.add(0, mob.getEyeHeight(), 0))) continue;
      mob.moveTo(center.x, center.y, center.z, (float) Math.toDegrees(
          Math.atan2(center.x - target.getX() - .5, target.getZ() + .5 - center.z)), 0);
      mob.setOnGround(true);
      attempts++;
      Path path = nav.createPath(target, table ? 0 : 2, RANGE);
      if (path != null && path.canReach()) return path;
    }
    return null;
  }

  private static boolean clear(ServerLevel level, ServerPlayer p, Vec3 to) {
    return level.clip(new ClipContext(p.getEyePosition(), to, ClipContext.Block.VISUAL,
        ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
  }

  private static boolean visible(ServerLevel level, Mob mob) {
    for (var p : level.players()) {
      if (!p.isAlive() || p.distanceToSqr(mob) > 128 * 128) continue;
      // Check both ends and the middle. A low wall can hide the feet alone.
      if (p.distanceToSqr(mob) < 10 * 10 || clear(level, p, mob.getEyePosition())
          || clear(level, p, mob.getBoundingBox().getCenter())
          || clear(level, p, mob.position().add(0, .12, 0))) return true;
    }
    return false;
  }

  static boolean leave(ServerLevel level, Mob mob, CompoundTag n, long now) {
    var nav = mob.getNavigation();
    if (!n.contains("departed")) {
      n.putLong("departed", now);
      n.putLong("door", mob.blockPosition().asLong());
      n.remove("repath");
      n.remove("nextView");
      mob.setAggressive(false);
      nav.stop();
    }
    long elapsed = now - n.getLong("departed");
    if (elapsed >= LEAVE_TICKS) {
      level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY(.45), mob.getZ(),
          9, .19, .21, .19, .022);
      return true;
    }
    if (now < n.getLong("nextView")) return false;
    n.putLong("nextView", now + 10);
    var door = BlockPos.of(n.getLong("door"));
    if (mob.blockPosition().distSqr(door) >= 9 * 9 && !visible(level, mob)) {
      if (!n.contains("hiddenSince")) n.putLong("hiddenSince", now);
      if (now - n.getLong("hiddenSince") >= 20) return true;
    } else n.remove("hiddenSince");
    if (now < n.getLong("repath")) return false;
    // A blocked exit must not leave the mob pushing against the same block all minute.
    if (!nav.isDone() && n.contains("stride")
        && mob.blockPosition().distSqr(BlockPos.of(n.getLong("stride"))) >= 2) {
      n.putLong("stride", mob.blockPosition().asLong());
      n.putLong("repath", now + 50);
      return false;
    }
    nav.stop();
    n.putLong("repath", now + 40);
    n.putLong("stride", mob.blockPosition().asLong());
    var home = BlockPos.of(n.getLong("start"));
    if (elapsed == 0 && level.hasChunkAt(home) && mob.blockPosition().distSqr(home) < RANGE * RANGE
        && home.distSqr(door) >= 100 && travel(mob, home)) return false;

    // Continue past the original spawn, seeking cover instead of vanishing there.
    var here = mob.blockPosition();
    double bearing = Math.atan2(here.getZ() - door.getZ(), here.getX() - door.getX());
    double turn = mob.getRandom().nextDouble() * 1.6 - .8;
    BlockPos best = null;
    double score = -Double.MAX_VALUE;
    var observer = level.getNearestPlayer(mob, 96);
    for (int i = 0; i < 12; i++) {
      double yaw = bearing + turn + i * 2.399963;
      int r = 9 + mob.getRandom().nextInt(9);
      var next = ground(level, mob, here.offset((int) Math.round(Math.cos(yaw) * r),
          0, (int) Math.round(Math.sin(yaw) * r)));
      if (next == null || next.distSqr(door) < Math.min(100, here.distSqr(door))) continue;
      Vec3 to = Vec3.atBottomCenterOf(next);
      double merit = Math.sqrt(next.distSqr(door));
      if (observer instanceof ServerPlayer p) {
        double away = p.position().distanceTo(to);
        if (away < 10 || away > 52) continue;
        boolean screened = !clear(level, p, to.add(0, mob.getEyeHeight(), 0));
        // Stay within ticking range. Circle toward cover instead of doubling back on open ground.
        if (!screened && away < Math.min(45, p.distanceTo(mob)) - 1) continue;
        merit = away + (screened ? 18 : 0);
      }
      if (merit > score) {
        best = next;
        score = merit;
      }
    }
    if (best != null) travel(mob, best);
    return false;
  }

  private static boolean travel(Mob m, BlockPos to) {
    var nav = m.getNavigation();
    var path = nav.createPath(to, 1, RANGE);
    return path != null && path.canReach() && nav.moveTo(path, 1.08);
  }
}

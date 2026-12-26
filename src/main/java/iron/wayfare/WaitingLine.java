package iron.wayfare;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import net.pixeldreamstudios.rpgdialogue.dialogue.DialogueManager;

/** A queue is ordered by arrival even if a faster guest gets to the counter first. */
final class WaitingLine {
  static final int LIMIT = 3;
  private static final int[] LANES = {0, -1, 1};
  private final ServerLevel level;
  private final BlockPos stand;
  private final Direction front;
  private final List<BlockPos> taken = new ArrayList<>(LIMIT);
  private int tail;

  WaitingLine(ServerLevel level, BlockPos stand) {
    this.level = level;
    this.stand = stand;
    front = level.getBlockState(stand).getValue(Stand.FACING);
  }

  private void reserve(BlockPos pos) {
    taken.add(pos);
    var delta = pos.subtract(stand);
    if (front.getAxis() == Direction.Axis.X ? delta.getZ() == 0 : delta.getX() == 0)
      tail = Math.max(tail, delta.getX() * front.getStepX() + delta.getZ() * front.getStepZ());
  }

  private BlockPos next(Mob m) {
    if (taken.size() >= LIMIT) return null;
    // Prefer one straight line. Widen it only if the kitchen is too short.
    for (int lane : LANES) {
      depth:
      for (int depth = 1; depth <= LIMIT * 2; depth++) {
        var pos = stand.relative(front, depth).relative(front.getClockWise(), lane);
        if (!level.hasChunkAt(pos) || level.getBlockState(pos).isSolidRender(level, pos)) break;
        if (lane == 0 && depth < tail || depth == 1 && m.getBbWidth() > 1) continue;
        for (var other : taken) {
          boolean sameLane = front.getAxis() == Direction.Axis.X
              ? pos.getZ() == other.getZ() : pos.getX() == other.getX();
          if (other.distSqr(pos.atY(other.getY())) < (sameLane ? 4 : 2)) continue depth;
        }
        if (safe(level, pos, m)) return pos;
        if (safe(level, pos.below(), m)) return pos.below();
      }
    }
    return null;
  }

  static BlockPos seat(ServerLevel level, BlockPos table, Mob mob, Set<Long> incoming) {
    var line = new WaitingLine(level, table);
    for (Mob other : Tables.current.line(level, table)) {
      var n = Visits.data(other);
      if (other != mob && n.contains("seat")) line.reserve(BlockPos.of(n.getLong("seat")));
    }
    for (long pos : incoming) line.reserve(BlockPos.of(pos));
    return line.next(mob);
  }

  static void advance(ServerPlayer cook, BlockPos table) {
    var level = cook.serverLevel();
    var guests = Tables.current.line(level, table);
    if (guests.isEmpty()) return;
    var line = new WaitingLine(level, table);
    guests.removeIf(m -> {
      var n = Visits.data(m);
      if (n.contains("seat") && (!Visits.waiting(m)
          || level.getPlayerByUUID(n.getUUID("owner")) instanceof ServerPlayer p
              && DialogueManager.isTalkingTo(p, m))) {
        line.taken.add(BlockPos.of(n.getLong("seat")));
        return true;
      }
      return false;
    });
    for (var m : guests) {
      var n = Visits.data(m);
      var old = n.contains("seat") ? BlockPos.of(n.getLong("seat")) : null;
      var pos = line.next(m);
      if (pos == null) {
        if (old != null) line.reserve(old);
        continue;
      }
      line.reserve(pos);
      if (!pos.equals(old)) {
        n.remove("stepUntil");
        n.putLong("seat", pos.asLong());
        n.remove("repath");
        m.getNavigation().stop();
      }
    }
  }

  // Facing the counter too early fights the guest's last step, especially when stepping off it.
  static boolean inPlace(Mob m, BlockPos pos) {
    double dx = pos.getX() + .5 - m.getX(), dz = pos.getZ() + .5 - m.getZ();
    return dx * dx + dz * dz <= .10 && Math.abs(m.getY() - pos.getY()) <= .55;
  }

  static boolean nearStep(Mob m, Vec3 dest, double distanceSquared) {
    double rise = dest.y - m.getY();
    if (rise > 1.01 || rise < -1.51) return false;
    // A guest advancing one spot can hit a snow lip before the navigator requests a jump.
    return distanceSquared - rise * rise <= 2.5 * 2.5;
  }

  static void advance(ServerLevel level, Mob m, Vec3 dest) {
    double dx = dest.x - m.getX(), dz = dest.z - m.getZ();
    double remaining = dx * dx + dz * dz;
    if (remaining <= .065 && Math.abs(dest.y - m.getY()) <= .55) {
      Visits.data(m).remove("stepUntil");
      m.setZza(0);
      return;
    }
    if (atLedge(level, m, dest)) m.getJumpControl().jump();
    double pace = VisitorTravel.pace(m) * Math.min(1, Math.sqrt(remaining) * 1.5);
    m.getMoveControl().setWantedPosition(dest.x, dest.y, dest.z, pace);
  }

  static boolean atLedge(ServerLevel level, Mob m, Vec3 dest) {
    if (!m.onGround()) return false;
    // Test the lip itself. A layer of snow on the intervening block may be higher
    // than either seat. A guest ahead is never a reason to start jumping.
    var forward = new Vec3(dest.x - m.getX(), 0, dest.z - m.getZ()).normalize().scale(.25);
    var box = m.getBoundingBox().move(forward);
    return level.getBlockCollisions(m, box.move(0, m.maxUpStep() + .001, 0)).iterator().hasNext()
        && !level.getBlockCollisions(m, box.move(0, 1.01, 0)).iterator().hasNext();
  }

  // A path block, the lower half of a slab and a snow layer all have different walking heights.
  private static double height(ServerLevel l, BlockPos pos) {
    var below = pos.below();
    var floor = l.getBlockState(below).getCollisionShape(l, below);
    var cover = l.getBlockState(pos).getCollisionShape(l, pos);
    return cover.isEmpty()
        ? (floor.isEmpty() ? 0 : floor.max(Direction.Axis.Y) - 1)
        : cover.max(Direction.Axis.Y);
  }

  static Vec3 feet(ServerLevel l, BlockPos pos, Mob m) {
    double offset = height(l, pos);
    // The edge of a bear can rest on the snow beside a path. Don't move it up onto a wall.
    if (m.getBbWidth() > 1) {
      for (var edge : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) {
        if (edge.equals(pos) || !l.hasChunkAt(edge)) continue;
        double side = height(l, edge);
        if (side > offset && side <= .5) offset = side;
      }
    }
    return Vec3.atBottomCenterOf(pos).add(0, offset, 0);
  }

  static boolean safe(ServerLevel l, BlockPos pos, Mob m) {
    if (!l.hasChunkAt(pos) || !l.getWorldBorder().isWithinBounds(pos)) return false;
    var below = pos.below();
    var block = l.getBlockState(below);
    var feet = l.getBlockState(pos);
    if (!block.isFaceSturdy(l, below, Direction.UP) && !block.is(Blocks.DIRT_PATH)
        && !block.is(Blocks.FARMLAND) && !(block.hasProperty(SlabBlock.TYPE)
        && block.getValue(SlabBlock.TYPE) == SlabType.BOTTOM && block.getFluidState().isEmpty())) return false;
    if (block.is(Blocks.MAGMA_BLOCK) || block.is(Blocks.CAMPFIRE) || block.is(Blocks.SOUL_CAMPFIRE)
        || block.is(Blocks.CACTUS) || block.is(Wayfare.STAND.get())) return false;
    if (!(feet.isAir() || feet.canBeReplaced() || feet.is(Blocks.SNOW))
        || feet.is(Blocks.FIRE) || feet.is(Blocks.SOUL_FIRE) || feet.is(Blocks.POWDER_SNOW)
        || feet.is(Blocks.SWEET_BERRY_BUSH) || !feet.getFluidState().isEmpty()) return false;
    var bounds = m.getDimensions(m.getPose()).makeBoundingBox(feet(l, pos, m));
    return l.hasChunksAt(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
        BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ)) && l.noCollision(m, bounds);
  }
}

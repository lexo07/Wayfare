package iron.wayfare;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;

/** Small, one-shot reactions using the mob's own synchronized controls. */
final class Gestures {
  private Gestures() {}

  static void respond(Mob m, boolean delighted) {
    if (!Visits.guest(m)) return;
    var n = Visits.data(m);
    long now = m.level().getGameTime();
    if (now < n.getLong("nextGesture")) return;
    if (m instanceof Wolf wolf && (!delighted || n.getString("mood").equals("curious"))) {
      wolf.setIsInterested(true);
      n.putLong("tiltUntil", now + 24);
    } else if (n.getString("mood").equals("shy")) {
      n.putLong("glanceUntil", now + 22);
    } else if (delighted && Rapport.animal(n) && m.onGround() && !m.isInWater()
        && !n.contains("stay") && !(m instanceof TamableAnimal a && a.isInSittingPose())
        && !n.getBoolean("quiet") && !n.getString("mood").equals("grand")
        && !n.getString("mood").equals("dry") && !n.getString("mood").equals("rude")
        && (n.getString("mood").equals("curious") || m.getRandom().nextInt(3) == 0)
        && m.level().noCollision(m, m.getBoundingBox().move(0, .9, 0))) {
      // RPG Dialogue suspends the jump controller while the dialogue is open.
      // A small upward impulse uses normal gravity and can't be saved for a later jump.
      m.push(0, .26, 0);
    } else return;
    n.putLong("nextGesture", now + 55);
  }

  static void tick(Mob m, CompoundTag n, long now) {
    if (n.contains("tiltUntil") && now >= n.getLong("tiltUntil")) {
      if (m instanceof Wolf wolf) wolf.setIsInterested(false);
      n.remove("tiltUntil");
    }
  }

  // Dialogue turns the head back to the speaker each tick. Put the glance on
  // the head alone after that turn, with a short ease in and out.
  static void glance(Mob m) {
    if (!Visits.guest(m)) return;
    var n = Visits.data(m);
    if (!n.contains("glanceUntil")) return;
    long left = n.getLong("glanceUntil") - m.level().getGameTime();
    if (left <= 0) {
      n.remove("glanceUntil");
      return;
    }
    float t = Math.clamp(Math.min(22 - left, left) / 6f, 0f, 1f);
    float turn = t * t * (3f - 2f * t);
    m.setYHeadRot(m.getYRot() + ((n.getInt("voiceSeed") & 1) == 0 ? 23 : -23) * turn);
    m.setXRot(net.minecraft.util.Mth.lerp(turn, m.getXRot(), 11f));
  }

  static void look(Mob m, Player p, CompoundTag n, long now) {
    if (now < n.getLong("glanceUntil")) {
      var side = p.position().subtract(m.position()).cross(new net.minecraft.world.phys.Vec3(0, 1, 0)).normalize();
      if ((n.getInt("voiceSeed") & 1) != 0) side = side.scale(-1);
      m.getLookControl().setLookAt(p.getX() + side.x, p.getY() + .45, p.getZ() + side.z, 9, 8);
    } else m.getLookControl().setLookAt(p, 30, 30);
  }
}

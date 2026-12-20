package iron.wayfare;

import java.util.*;
import net.minecraft.core.particles.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** A cosmetic pause after payment. Only active diners need a tick. */
final class Eating {
  private static final Map<UUID, Eating> active = new HashMap<>();
  private final ServerPlayer cook;
  private final Mob mob;
  private final boolean seated, ordered;
  private final ItemParticleOption crumbs;
  private int age;

  private Eating(ServerPlayer p, Mob m) {
    cook = p;
    mob = m;
    seated =
        m instanceof TamableAnimal pet && pet.isInSittingPose()
            || m instanceof Fox fox && fox.isSitting();
    ordered = m instanceof TamableAnimal pet && pet.isOrderedToSit();
    crumbs = new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Menu.dish(m)));
  }

  static void begin(ServerPlayer p, Mob m) {
    var meal = new Eating(p, m);
    active.put(p.getUUID(), meal);
    m.getNavigation().stop();
    m.setZza(0);
    m.setXxa(0);
    meal.sit(true);
  }

  static boolean busy(ServerPlayer p) {
    return active.containsKey(p.getUUID());
  }

  static boolean dining(ServerPlayer p, Mob m) {
    var meal = active.get(p.getUUID());
    return meal != null && meal.mob == m;
  }

  private void sit(boolean value) {
    if (mob instanceof TamableAnimal pet) {
      // Leave the owner's stay/follow command intact throughout the meal.
      if (pet.isOrderedToSit() == ordered) pet.setInSittingPose(value);
    } else if (mob instanceof Fox fox) fox.setSitting(value);
  }

  private void bite(int i) {
    ServerLevel world = cook.serverLevel();
    Vec3 forward = Vec3.directionFromRotation(0, mob.getYHeadRot());
    // The sitting feline model lifts its muzzle above its standing eye level.
    double drop =
        mob instanceof Cat cat && cat.isInSittingPose()
            ? -.08
            : mob instanceof Wolf || mob instanceof Fox ? .09 : .12;
    double reach =
        mob.getBbWidth()
            * (mob instanceof Cat || mob instanceof Fox ? .94 : mob instanceof Wolf ? .98 : .68);
    Vec3 mouth = mob.getEyePosition().add(forward.scale(reach)).add(0, -drop, 0);
    var rng = mob.getRandom();
    float pitch =
        (mob.getBbHeight() < .9f ? 1.19f : .97f) + rng.nextFloat() * .08f - (i == 1 ? .14f : 0);
    world.playSound(
        null,
        mouth.x,
        mouth.y,
        mouth.z,
        SoundEvents.GENERIC_EAT,
        SoundSource.NEUTRAL,
        i == 1 ? .32f : .42f,
        pitch);
    world.sendParticles(crumbs, mouth.x, mouth.y, mouth.z, i == 1 ? 7 : 5, .052, .04, .052, .032);
  }

  private boolean tick() {
    if (!mob.isAlive()
        || !cook.isAlive()
        || mob.level() != cook.level()
        || mob.distanceToSqr(cook) > 36
        || !Visits.owns(cook, mob)
        || !Visits.data(mob).getBoolean("serving")) return true;
    age++;
    if (age < 35) {
      mob.getNavigation().stop();
      if (mob.onGround() && !mob.isInWater()) sit(true);
      int cycle = (age + 1) % 9;
      mob.getLookControl()
          .setLookAt(cook.getX(), mob.getEyeY() - (cycle < 4 ? 1.3 : .16), cook.getZ(), 40, 20);
      if (age == 9 || age == 18 || age == 27) bite(age / 9 - 1);
      return false;
    }
    if (cook.containerMenu == cook.inventoryMenu && cook.hasLineOfSight(mob) && !cook.isSpectator())
      Conversation.page(cook, mob, "thanks");
    return true;
  }

  private void restore() {
    sit(seated);
  }

  static void cancel(ServerPlayer p) {
    var meal = active.remove(p.getUUID());
    if (meal != null) meal.restore();
  }

  static void clear() {
    active.values().forEach(Eating::restore);
    active.clear();
  }

  static void advance() {
    if (active.isEmpty()) return;
    var it = active.values().iterator();
    while (it.hasNext()) {
      var meal = it.next();
      if (meal.tick()) {
        it.remove();
        meal.restore();
      }
    }
  }
}

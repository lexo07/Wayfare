package iron.wayfare;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/** The guest's existing departure deadline doubles as the clock. No extra tick work. */
final class Patience {
  private Patience() {}

  static final int HEART = 4;

  // One active conversation per cook. Other guests in their queue also wait while
  // the player is reading. No searches for nearby mobs or paused time after logout.
  private static final java.util.Map<java.util.UUID, Mob> reading = new java.util.HashMap<>();

  static void reading(ServerPlayer p, Mob m) { reading.put(p.getUUID(), m); }
  static void close(net.minecraft.world.entity.player.Player p) { reading.remove(p.getUUID()); }
  static void clear() { reading.clear(); }
  static void afterTurns() {
    if (!reading.isEmpty()) reading.values().forEach(Gestures::glance);
  }

  static boolean reading(ServerPlayer p) {
    Mob m = reading.get(p.getUUID());
    if (m == null) return false;
    if (m.isAlive() && m.level() == p.level() && p.isAlive() && p.distanceToSqr(m) <= 144
        && net.pixeldreamstudios.rpgdialogue.dialogue.DialogueManager.isTalkingTo(p, m)) return true;
    close(p);
    return false;
  }

  static void tick(ServerPlayer p) {
    if (!reading(p)) return;
    Mob m = reading.get(p.getUUID());
    // Dialogue can suspend the speaker's AI. Advance its deadline from the player
    // tick as well. heldAt prevents double credit when the mob also ticks.
    var n = Visits.data(m);
    long now = p.level().getGameTime();
    if (Visits.WAITING.equals(n.getString("state")) && n.hasUUID("owner") && n.getUUID("owner").equals(p.getUUID())) {
      hold(n, now);
      Gestures.tick(m, n, now);
    }
  }

  static void hold(CompoundTag n, long now) {
    if (n.getLong("until") < now || n.getLong("heldAt") == now) return;
    n.putLong("heldAt", now);
    n.putLong("until", n.getLong("until") + 1);
    if (n.getLong("speak") >= now) n.putLong("speak", n.getLong("speak") + 1);
    if (n.getLong("answerBy") >= now) n.putLong("answerBy", n.getLong("answerBy") + 1);
  }

  // One twelfth of the configured wait per rank (30s at the default).
  // A guest keeps their personality even after reaching Best Friend or Favorite.
  private static long window(CompoundTag n, long base) {
    int parts =
        switch (n.getString("mood")) {
          case "rude" -> 8;
          case "grand" -> 10;
          case "dry" -> 11;
          case "shy" -> 13;
          case "neighborly" -> 14;
          default -> 12; // curious, or a personality from an older save
        };
    return (base * (parts + Regulars.rank(n)) + 6) / 12;
  }

  static void start(ServerPlayer p, Mob m) {
    var n = Visits.data(m);
    long base = Wayfare.WAIT.get() * 20L;
    long window = window(n, base);
    // The same recipe earns the same extra preparation time for every guest.
    int steps = Math.clamp(Menu.price(Menu.dish(m)) - 1 + 2 * (Talk.servings(m) - 1), 0, 4);
    long until = p.level().getGameTime() + window + base * steps / 24;
    n.putLong("cookWindow", window);
    n.putLong("until", until);
  }

  // Quarter hearts. Keep the agreed timing even if settings or ranks change later.
  static int credit(CompoundTag n, long now) {
    long window = n.getLong("cookWindow");
    if (!n.getBoolean("accepted") || window <= 0) return HEART; // walk-ups and pre-update orders
    long left = (n.getLong("until") - now) * 6;
    if (left > 4 * window) return HEART;
    if (left > 3 * window) return 2;
    if (left > 2 * window) return 1;
    if (left > window) return 0;
    return -HEART;
  }

  // Only one ambient remark in each of the final two stages.
  static long nextCall(CompoundTag n, int credit, long normal) {
    if (credit > 0) return normal;
    long remaining = credit == 0 ? n.getLong("cookWindow") / 6 : 0;
    return Math.max(normal, n.getLong("until") - remaining);
  }
}

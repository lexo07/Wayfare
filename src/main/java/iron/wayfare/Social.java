package iron.wayfare;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.item.*;

/** Drop-ins use the normal spawn safety checks, without taking a seat or starting an order. */
final class Social {
  private Social() {}
  private static final String ROLL = "wayfare:drop_in";
  private static final Set<String> MEAL_ACTIONS = Set.of("accept", "refuse", "sorry", "give", "tasteOffer",
      "tasteGive", "bargain", "follow", "stay", "delayed", "invite", "moment", "pick1", "pick2");
  static boolean mealAction(String choice) { return MEAL_ACTIONS.contains(choice); }

  static void reset(ServerPlayer p) { p.getPersistentData().remove(ROLL); }

  static boolean tryVisit(ServerPlayer p, long since, long now, long next) {
    if (now - since < (next - since) / 2 || next - now < 100 || p.getPersistentData().contains(ROLL)
        || Wayfare.SOCIAL.get() == 0 || p.isCreative()) return false;
    p.getPersistentData().putBoolean(ROLL, true);
    if (p.getRandom().nextInt(100) >= Wayfare.SOCIAL.get() || p.isInWater() || p.isPassenger()
        || p.isInLava() || p.isFallFlying() || Patience.reading(p)) return false;
    var records = Regulars.book(p);
    if (records.isEmpty() || !Visits.present(p).isEmpty()) return false;
    var roster = Roster.available(p.serverLevel());
    int total = 0;
    Regulars.Guest chosen = null;
    for (String name : records.getAllKeys()) {
      var row = records.getCompound(name);
      int rank = Regulars.rank(row);
      if (rank < 5 || (row.contains("lastSocial") && now - row.getLong("lastSocial") < 12000)
          || !Visits.MOODS.contains(row.getString("mood"))) continue;
      var type = Regulars.enabled(roster, row);
      if (type == null) continue;
      int weight = 1 + (rank == 6 ? 1 : 0) + (row.contains("checkBack") ? 1 : 0);
      total += weight;
      if (p.getRandom().nextInt(total) < weight)
        chosen = new Regulars.Guest(name, type, row.getString("mood"), row);
    }
    if (chosen == null) return false;
    Mob m = Visits.arrive(p, chosen, null, null, Set.of(), true);
    if (m != null) {
      var party = p.getPersistentData().getCompound(Visits.PARTY);
      party.putBoolean(m.getStringUUID(), true);
      p.getPersistentData().put(Visits.PARTY, party);
      chosen.memory().putLong("lastSocial", now);
      var n = Visits.data(m);
      int count = chosen.memory().getInt("dropIns");
      chosen.memory().putInt("dropIns", count + 1);
      n.putInt("visitLine", n.getInt("voiceSeed") + count);
      if (Math.floorMod(n.getInt("voiceSeed") + count, 3) == 0) n.putBoolean("snack", true);
    }
    return true;
  }

  static CompoundTag meeting(ServerPlayer p, Mob m, Regulars.Guest face) {
    var n = new CompoundTag();
    n.putUUID("owner", p.getUUID());
    n.putString("kind", face.kind());
    n.putString("mood", face.mood());
    n.putBoolean("social", true);
    n.putString("state", Visits.WAITING);
    // An idle departure keeps a wandering friend from getting stranded. No meal deadline or penalty.
    n.putLong("until", p.level().getGameTime() + 3000);
    n.putBoolean("tableTalk", true);
    n.putBoolean("newStories", true);
    n.putBoolean("storyBook", true);
    m.getPersistentData().put(Visits.DATA, n);
    return n;
  }

  static boolean available(CompoundTag n, String key) {
    boolean visit = n.getBoolean("social");
    return switch (key) {
      case "socialOrder" -> !visit;
      case "socialGift" -> visit && n.getBoolean("snack") && !n.getBoolean("sharedSnack");
      case "socialListen" -> visit && !n.contains("disclosed") && n.getInt("feeling") >= 0;
      case "socialStay" -> visit && !n.contains("stay");
      case "socialHello" -> visit && !n.contains("welcomed") && n.getInt("feeling") >= 0;
      default -> visit;
    };
  }

  static Component line(CompoundTag n, String part) {
    String key = "wayfare.dropin." + n.getString("mood") + "." + part + ".";
    if (part.equals("keepsake"))
      return Component.translatable(key + Math.floorMod(n.getInt("voiceSeed") + n.getInt("giftIndex"), 2));
    return Component.translatable(key + Math.floorMod(n.getInt("visitLine"),
        switch (part) { case "hello", "reply" -> 5; case "call", "bye" -> 3; default -> 2; }));
  }

  static Component greeting(CompoundTag n) {
    if (n.contains("welcomed")) return line(n, "reply");
    return available(n, "socialGift") ? line(n, "offer") : line(n, "hello");
  }

  private static void sit(Mob m, boolean value) {
    if (m instanceof TamableAnimal a) a.setInSittingPose(value);
    else if (m instanceof Fox fox) fox.setSitting(value);
  }

  static void leave(ServerPlayer p, Mob m) {
    sit(m, false);
    var n = Visits.data(m);
    Visits.finish(p, m, false);
    if (!n.getBoolean("quiet")) Visits.say(m, line(n, "bye"), false);
  }

  static void respond(ServerPlayer p, Mob m, String choice) {
    var n = Visits.data(m);
    if (!n.getBoolean("social") || !available(n, choice)) return;
    switch (choice) {
      case "socialBye" -> leave(p, m);
      case "socialStay" -> {
        n.putBoolean("stay", true);
        n.putDouble("sx", m.getX());
        n.putDouble("sy", m.getY());
        n.putDouble("sz", m.getZ());
        n.putLong("until", m.level().getGameTime() + 4800);
        if (m.onGround() && !m.isInWater()) sit(m, true);
        m.getNavigation().stop();
        Visits.say(m, line(n, "stay"), false);
      }
      case "socialGift" -> {
        n.putBoolean("sharedSnack", true);
        Item snack = switch (n.getString("mood")) {
          case "grand" -> Items.PUMPKIN_PIE;
          case "rude" -> Items.BAKED_POTATO;
          case "curious" -> Items.SWEET_BERRIES;
          case "shy" -> Items.APPLE;
          case "dry" -> Items.COOKIE;
          default -> Items.BREAD;
        };
        Mementos.give(p, m, new ItemStack(snack));
        Conversation.page(p, m, "drop_in_gift");
      }
      case "socialHello" -> {
        n.putBoolean("welcomed", true);
        Gestures.respond(m, true);
        Conversation.page(p, m, "order");
      }
    }
  }
}

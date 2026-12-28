package iron.wayfare;

import static iron.wayfare.ErrandDeck.*;
import java.util.*;

/** Use the packaged requests and the production selector. No game or world required. */
public final class ErrandRotation {
  private static final History NEW = new History(Set.of(), List.of(), List.of());

  private static void check(boolean success, String why) {
    if (!success) throw new AssertionError(why);
  }

  private static Offer roll(String payer, long seed, boolean peaceful, History h) {
    boolean guard = payer.startsWith("watch_");
    return choose(guard ? "watch" : payer, guard ? payer.substring(6) : "", seed, peaceful, h,
        (r, item) -> true);
  }

  private static void remember(List<String> history, String key, int max) {
    history.remove(key);
    history.add(key);
    if (history.size() > max) history.removeFirst();
  }

  public static void main(String[] args) {
    var rng = new Random(1993);
    var seen = new HashSet<String>();
    var bases = new HashMap<String, Set<String>>();
    int combinations = 0;
    for (var r : REQUESTS.values()) {
      check(!r.base().equals("wolves"), "A retired hunt is still offered");
      check(r.base().equals(baseOf(r.key())), r.key());
      bases.computeIfAbsent(r.base(), unused -> new HashSet<>()).add(r.target());
      int last = 0;
      for (int n = r.min(); n <= r.max(); n += r.step()) {
        int price = r.price(n);
        check(price >= Math.max(1, last) && price <= 16, "Invalid price " + r);
        last = price;
        combinations++;
      }
    }
    check(bases.size() == 58 && bases.values().stream().allMatch(targets -> targets.size() >= 3),
        "Missing request variants");
    check(REQUESTS.get("raiders").price(4) > REQUESTS.get("undead").price(4), "Danger pay");
    check(REQUESTS.get("word").price(256) > REQUESTS.get("word").price(96), "Travel pay");
    check(REQUESTS.get("iron").price(6) > REQUESTS.get("seed").price(12), "Material cost");

    for (var payer : PAY.keySet()) {
      boolean guard = payer.startsWith("watch_");
      int shared = 0, personal = 0;
      var tiers = new HashSet<Integer>();
      var reached = new HashSet<String>();
      for (int i = 0; i < 2048; i++) {
        long seed = rng.nextLong();
        var offer = roll(payer, seed, false, NEW);
        var r = offer.request();
        if (i < 10) check(offer.equals(roll(payer, seed, false, NEW)), "Unstable offer");
        seen.add(r.key());
        reached.add(r.key());
        if (r.owner().equals("common")) shared++;
        if (r.personal()) personal++;
        check(r.owner().equals(payer) || r.owner().equals(guard ? "watch" : "common"), payer + " " + r);
        int n = offer.amount();
        check(n >= r.min() && n <= r.max() && (n - r.min()) % r.step() == 0, r.key());
        check(offer.emeralds() == r.price(n), "Mismatched price");
        int tier = offer.emeralds() < 3 ? 0 : offer.emeralds() < 6 ? 1 : 2;
        tiers.add(tier);
        check(PAY.get(payer).get(tier).contains(offer.gift()), "Wrong pocket for " + payer);
        check(!offer.gift().item().equals(r.target()), "Returned the requested item");
        check(!roll(payer, seed, true, NEW).request().kind().equals("hunt"), "Hunt in Peaceful");
      }
      check(tiers.size() == 3, "Missing payment tier for " + payer);
      check(guard ? personal > 850 && shared == 0 : shared > 395 && shared < 625, "Mix for " + payer);
      for (var r : REQUESTS.values())
        if (r.owner().equals(payer) || r.owner().equals(guard ? "watch" : "common"))
          check(reached.contains(r.key()), "Unreachable " + r.key() + " for " + payer);
      var personalHistory = new ArrayList<String>();
      var townHistory = new ArrayList<String>();
      for (int i = 0; i < 128; i++) {
        var history = new History(Set.of(), personalHistory, townHistory);
        var r = roll(payer, rng.nextLong(), false, history).request();
        check(personalHistory.isEmpty() || !r.base().equals(baseOf(personalHistory.getLast())),
            "Repeated a story immediately for " + payer);
        remember(personalHistory, r.key(), 16);
        remember(townHistory, r.key(), 10);
      }
    }
    check(seen.equals(REQUESTS.keySet()), "Request missing from all pools");
    var busy = new History(Set.of("bone.bone_meal", "honey.sugar_cane"), List.of(), List.of());
    for (int i = 0; i < 100; i++) {
      var alt = roll("cleric", rng.nextLong(), true, busy);
      check(alt.request().owner().equals("common") && !alt.request().kind().equals("hunt"),
          "No suitable work left for the cleric");
      var offer = roll("cleric", rng.nextLong(), false, busy);
      check(!Set.of("bone", "honey").contains(offer.request().base()), "Repeated an open job");
    }
    var empty = choose("farmer", "", 3, false, NEW, (r, item) -> false);
    check(empty.gift().count() == 0 && empty.emeralds() > 0, "All gifts match an ingredient tag");
    System.out.printf("%d foundations, %d requests, %d amounts and distances, %d payers%n",
        bases.size(), seen.size(), combinations, PAY.size());
  }
}

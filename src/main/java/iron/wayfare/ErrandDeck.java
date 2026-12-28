package iron.wayfare;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BiPredicate;

/** Roll the work and the payment together, only when somebody asks for a job. */
final class ErrandDeck {
  private ErrandDeck() {}

  record Request(String base, String owner, String kind, String target, String key,
                 int min, int max, int step, int rate) {
    boolean personal() { return owner.startsWith("watch_"); }

    int price(int amount) {
      // Rates are hundredths of an emerald per item, opponent or block of travel.
      // A messenger has to find the right person, then make the return trip too.
      int work = amount * rate + (kind.equals("message") ? 200 : 0);
      return Math.clamp((work + 50) / 100, 1, 16);
    }

    int amount(Random random) {
      return min + step * random.nextInt(1 + (max - min) / step);
    }
  }

  record Gift(String item, int count) {}
  record Offer(Request request, int amount, int emeralds, Gift gift) {}
  static final Map<String, Request> REQUESTS = new LinkedHashMap<>();
  static final Map<String, List<List<Gift>>> PAY = new LinkedHashMap<>();
  private static final Map<String, List<Request>> POOLS = new LinkedHashMap<>();
  private static final Map<String, Set<String>> DUTIES = Map.of(
      "kind", Set.of("bandages", "torches"),
      "quiet", Set.of("nightwatch", "torches"),
      "proper", Set.of("supply", "bandages"),
      "stern", Set.of("scouts", "nightwatch"),
      "keen", Set.of("arrows", "scouts"),
      "wry", Set.of("supply", "arrows"));

  static {
    for (String[] f : rows("requests")) {
      Request request = new Request(f[0], f[1], f[2], f[3], f[4],
          Integer.parseInt(f[5]), Integer.parseInt(f[6]), Integer.parseInt(f[7]), Integer.parseInt(f[8]));
      if (REQUESTS.put(request.key, request) != null) throw new IllegalStateException(request.key);
      POOLS.computeIfAbsent(request.owner, k -> new ArrayList<>()).add(request);
    }
    for (String[] f : rows("pay")) {
      var tiers = new ArrayList<List<Gift>>();
      for (int i = 1; i < f.length; i++) {
        tiers.add(Arrays.stream(f[i].split(" ")).map(pair -> {
          int split = pair.indexOf(':');
          return new Gift(pair.substring(0, split), Integer.parseInt(pair.substring(split + 1)));
        }).toList());
      }
      PAY.put(f[0], List.copyOf(tiers));
    }
  }

  private static List<String[]> rows(String book) {
    String file = "/wayfare-" + book + ".txt";
    try (var input = ErrandDeck.class.getResourceAsStream(file)) {
      if (input == null) throw new FileNotFoundException(file);
      var lines = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
      return lines.lines().map(row -> row.split("\\|")).toList();
    } catch (IOException e) {
      throw new ExceptionInInitializerError(e);
    }
  }

  // Both histories run from oldest to newest. Prefer requests the player hasn't seen.
  record History(Set<String> open, List<String> personal, List<String> recent) {
    private static int ago(List<String> list, String value) {
      int at = list.lastIndexOf(value);
      return at < 0 ? Integer.MAX_VALUE : list.size() - at;
    }

    private int penalty(Request r) {
      // Don't hand out two versions of one story. Also avoid sending someone to
      // hunt the same enemies for two writers when another job would fit.
      int overlap = 0;
      for (String key : open) {
        if (baseOf(key).equals(r.base)) return Integer.MAX_VALUE;
        Request active = REQUESTS.get(key);
        if (active != null && active.kind.equals(r.kind) && active.target.equals(r.target))
          overlap = 256;
      }
      int age = ago(personal, r.key);
      int repeat = age == Integer.MAX_VALUE ? 0 : Math.max(1, 32 - age);
      if (ago(recent, r.key) <= 8) repeat += 16;
      for (int i = Math.max(0, recent.size() - 2); i < recent.size(); i++) {
        Request previous = REQUESTS.get(recent.get(i));
        if (previous == null) continue;
        if (previous.base.equals(r.base)) repeat += 4;
        if (previous.target.equals(r.target)) repeat += 8;
      }
      if (!personal.isEmpty() && baseOf(personal.getLast()).equals(r.base)) repeat += 128;
      return overlap + repeat;
    }
  }

  static String baseOf(String key) {
    var request = REQUESTS.get(key);
    return request == null ? key : request.base;
  }

  private static Request draw(String role, String voice, boolean peaceful, History history, Random random) {
    boolean guard = role.equals("watch");
    String pool = !guard && random.nextInt(4) == 0 ? "common" : role;
    // A guard can draw a shared duty or one written for their own personality.
    var options = new ArrayList<Request>();
    int best = Integer.MAX_VALUE;
    for (String source : guard ? List.of(pool, "watch_" + voice) : List.of(pool)) {
      for (Request r : POOLS.get(source)) {
        if (peaceful && r.kind.equals("hunt")) continue;
        int penalty = history.penalty(r);
        if (penalty == Integer.MAX_VALUE || penalty > best) continue;
        if (penalty < best) {
          options.clear();
          best = penalty;
        }
        options.add(r);
      }
    }
    if (options.isEmpty()) return null;
    if (guard) {
      var duties = DUTIES.get(voice);
      if (random.nextBoolean() && options.stream().anyMatch(Request::personal))
        options.removeIf(r -> !r.personal());
      else if (random.nextInt(3) != 0 && options.stream().anyMatch(r -> duties.contains(r.base)))
        options.removeIf(r -> !duties.contains(r.base));
    }
    return options.get(random.nextInt(options.size()));
  }

  static Offer choose(String role, String voice, long seed, boolean peaceful, History history,
                      BiPredicate<Request, String> suitable) {
    var random = new Random(seed);
    boolean guard = role.equals("watch");
    Request work = draw(role, voice, peaceful, history, random);
    // A trade with a hunt and both other jobs open on Peaceful can still help a neighbour.
    if (work == null) work = draw("common", "", peaceful, history, random);
    if (work == null) throw new IllegalStateException("No available errands for " + role);
    int amount = work.amount(random);
    int price = work.price(amount);
    String payer = guard ? "watch_" + voice : role;
    var gifts = PAY.get(payer).get(price <= 2 ? 0 : price <= 5 ? 1 : 2);
    int first = random.nextInt(gifts.size());
    for (int i = 0; i < gifts.size(); i++) {
      var gift = gifts.get((first + i) % gifts.size());
      if (!gift.item.equals(work.target) && suitable.test(work, gift.item))
        return new Offer(work, amount, price, gift);
    }
    // A pack can add every item in this pocket to a matching ingredient tag.
    return new Offer(work, amount, price, new Gift("", 0));
  }
}

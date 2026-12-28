package iron.wayfare;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** The index contains routing only. All the words stay in the language pack. */
final class StoryDeck {
  private StoryDeck() {}

  record Reader(String kind, String mood, int rank, String interest, Set<String> context) {}

  record Scene(String id, String voice, int rank, String needs, Set<String> flags) {
    String key() { return "wayfare.talk." + id + "."; }
    boolean has(String flag) { return flags.contains(flag); }

    boolean fits(Reader r) {
      return (!r.context.contains("social") || has("serial")) && r.rank >= rank && (needs.equals("any") || r.context.contains(needs))
          && (voice.equals("all") || voice.equals(r.kind) || voice.equals(r.mood)
              || voice.equals(r.kind + "+" + r.mood) || voice.equals(r.interest));
    }

    int weight(Reader r) {
      if (has("serial")) return rank >= 3 ? 42 : 27;
      if (has("special")) return needs.equals("line") || needs.equals("introduced") ? 1600 : 120;
      if (Set.of("morning", "day", "night", "alone", "rested", "before").contains(needs)) return 4;
      if (!needs.equals("any") && !needs.equals("visitor")) return 16;
      if (voice.indexOf('+') >= 0) return 24;
      if (voice.equals(r.interest)) return 6;
      if (voice.equals(r.mood)) return 9;
      if (voice.equals(r.kind)) return 4;
      return 1;
    }
  }

  static final List<String> INTERESTS = List.of("birding", "baking", "mapping", "gardening", "collecting", "music");
  static final Map<String, Scene> SCENES = load();

  private static Map<String, Scene> load() {
    var index = new LinkedHashMap<String, Scene>();
    try (var input = StoryDeck.class.getResourceAsStream("/wayfare-stories.txt")) {
      if (input == null) throw new FileNotFoundException("wayfare-stories.txt");
      var lines = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
      for (String row; (row = lines.readLine()) != null; ) {
        String[] data = row.split(" ");
        var scene = new Scene(data[0], data[1], Integer.parseInt(data[2]), data[3],
            Set.of(Arrays.copyOfRange(data, 4, data.length)));
        if (index.put(scene.key(), scene) != null) throw new IOException("Duplicate story " + scene.id);
      }
    } catch (IOException e) {
      throw new ExceptionInInitializerError(e);
    }
    return Collections.unmodifiableMap(index);
  }

  /**
   * Prefer unheard subjects, including new stories unlocked mid-cycle. Once exhausted,
   * rotate the oldest quarter. The personal list takes precedence over the cook's recent
   * conversations. No retries, no per-tick scans, and no re-roll on opening a page again.
   */
  static Scene choose(Reader who, List<String> seen, Set<String> recent, Set<String> party, long seed) {
    var age = new HashMap<String, Integer>();
    for (int i = 0; i < seen.size(); ++i) age.put(seen.get(i), i);
    var available = new ArrayList<Scene>();
    int oldest = Integer.MAX_VALUE;
    for (var scene : SCENES.values()) {
      if (!scene.fits(who) || party.contains(scene.key())) continue;
      available.add(scene);
      oldest = Math.min(oldest, age.getOrDefault(scene.key(), -1));
    }
    // A regular may have a whole backlog of unread serials. Never force a repeat
    // over a pending chapter while another appropriate story is available.
    if (available.isEmpty() && !party.isEmpty()) return choose(who, seen, recent, Set.of(), seed);
    int cutoff = oldest < 0 ? -1 : oldest + Math.max(1, available.size() / 4);
    available.removeIf(s -> age.getOrDefault(s.key(), -1) > cutoff);
    if (available.stream().anyMatch(s -> !recent.contains(s.key())))
      available.removeIf(s -> recent.contains(s.key()));
    int total = 0;
    var random = new Random(seed);
    Scene picked = null;
    for (var scene : available) {
      int weight = scene.weight(who);
      total += weight;
      if (random.nextInt(total) < weight) picked = scene;
    }
    return Objects.requireNonNull(picked, "Empty visitor story pool");
  }
}

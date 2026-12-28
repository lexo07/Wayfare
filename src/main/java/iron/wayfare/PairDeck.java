package iron.wayfare;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Stable numbers are part of saved games. The first twelve stories fit any pairing. */
final class PairDeck {
  private PairDeck() {}
  record Story(int id, String first, String second, String bond) {
    boolean matches(String a, String b) {
      return first.equals(a) && second.equals(b) || first.equals(b) && second.equals(a);
    }
  }
  static final int ORIGINAL = 12;
  static final Map<Integer, Story> STORIES = load();

  static boolean known(int id) {
    return (id >= 0 && id < ORIGINAL) || STORIES.containsKey(id);
  }

  private static Map<Integer, Story> load() {
    var entries = new LinkedHashMap<Integer, Story>();
    try (var input = PairDeck.class.getResourceAsStream("/wayfare-pairs.txt")) {
      if (input == null) throw new IOException("Missing companion index");
      for (String line : new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().toList()) {
        var fields = line.split(" ");
        int id = Integer.parseInt(fields[0]);
        if (entries.put(id, new Story(id,fields[1],fields[2],fields[3])) != null)
          throw new IOException("Duplicate companion story " + id);
      }
    } catch (IOException error) {
      throw new UncheckedIOException(error);
    }
    return Collections.unmodifiableMap(entries);
  }

  static int choose(String a, String b, List<Integer> seen, Set<Integer> recent, long seed) {
    var choices = new ArrayList<Integer>();
    for (var s : STORIES.values()) if (s.matches(a, b)) choices.add(s.id);
    if (choices.stream().allMatch(seen::contains) || choices.stream().allMatch(recent::contains)) {
      for (int i = 0; i < ORIGINAL; ++i) choices.add(i);
    }
    if (choices.stream().anyMatch(i -> !seen.contains(i))) choices.removeIf(seen::contains);
    else {
      var last = seen.subList(Math.max(0, seen.size() - 5), seen.size());
      choices.removeIf(last::contains);
    }
    if (choices.stream().anyMatch(i -> !recent.contains(i))) choices.removeIf(recent::contains);
    return choices.get(Math.floorMod(seed, choices.size()));
  }
}

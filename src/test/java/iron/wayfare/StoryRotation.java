package iron.wayfare;

import java.util.*;

/** Keep returning guests from repeating an eligible scene before the rest have been heard. */
public final class StoryRotation {
  private static final String[] GUESTS = ("zombie skeleton creeper villager wolf cat fox cow pig sheep "
      + "rabbit chicken polar_bear traveler pet").split(" ");
  private static final String[] VOICES = "neighborly shy grand rude curious dry".split(" ");

  public static void main(String[] args) {
    pairings();
    neighborhoods();
    int count = 0;
    int[] least = new int[7];
    Arrays.fill(least, Integer.MAX_VALUE);
    for (String kind : GUESTS) {
      for (String voice : VOICES) {
        for (var hobby : StoryDeck.INTERESTS) {
          for (int level = 0; level <= 6; ++level) {
            var guest = new StoryDeck.Reader(kind, voice, level, hobby, Set.of("visitor"));
            int size = (int) StoryDeck.SCENES.values().stream().filter(s -> s.fits(guest)).count();
            least[level] = Math.min(least[level], size);
            if (size < (level >= 3 ? 80 : 60)) throw new AssertionError(guest + " only has " + size);
            if (hobby.equals("music") && (level == 0 || level == 3 || level == 6)) rotation(guest, size);
            ++count;
          }
        }
        if (StoryDeck.SCENES.values().stream().noneMatch(s -> s.voice().equals(kind + "+" + voice)))
          throw new AssertionError("No specific scene for " + kind + "+" + voice);
        if (Set.of("cat", "wolf", "pet").contains(kind)) {
          var pet = new StoryDeck.Reader(kind, voice, 3, "birding", Set.of("home"));
          rotation(pet, (int) StoryDeck.SCENES.values().stream().filter(s -> s.fits(pet)).count());
        }
      }
    }
    System.out.println(StoryDeck.SCENES.size() + " stories. " + count
        + " profiles checked. Minimum per rank " + Arrays.toString(least));
  }

  private static void pairings() {
    int count = 0;
    for (String a : VOICES) {
      var close = new StoryDeck.Reader("wolf", a, 5, "birding", Set.of("visitor", "social"));
      var favorite = new StoryDeck.Reader("wolf", a, 6, "music", Set.of("visitor", "social"));
      var episodes = StoryDeck.SCENES.values().stream().filter(s -> s.fits(favorite)).toList();
      if (episodes.size() < 12 || episodes.stream().anyMatch(s -> !s.voice().equals(a) || !s.has("serial"))
          || episodes.stream().noneMatch(s -> !s.fits(close)))
        throw new AssertionError("Missing personal stories for " + a);
      rotation(favorite, episodes.size());
      for (String b : VOICES) {
        var seen = new ArrayList<Integer>();
        var bonds = new HashSet<String>();
        int matches = (int) PairDeck.STORIES.values().stream().filter(s -> s.matches(a, b)).count();
        for (int i = 0; i < matches + PairDeck.ORIGINAL; ++i) {
          int id = PairDeck.choose(a, b, seen, Set.of(), -9271L + i);
          if (!PairDeck.known(id)) throw new AssertionError("Unknown pair story " + id);
          if (seen.contains(id)) throw new AssertionError("Repeat for " + a + " and " + b);
          if (i < matches) {
            var arc = PairDeck.STORIES.get(id);
            if (arc == null || !arc.matches(b, a)) throw new AssertionError("Mismatched voices " + id);
            bonds.add(arc.bond());
          }
          seen.add(id);
        }
        if (!bonds.equals(Set.of("friend", "rival"))) throw new AssertionError(a + " " + b + " " + bonds);
        if (seen.subList(seen.size() - 5, seen.size()).contains(PairDeck.choose(a,b,seen,Set.of(),5L)))
          throw new AssertionError("Repeated recent story " + a + " " + b);
        count++;
      }
    }
    System.out.println(count + " ordered pairs, " + (PairDeck.ORIGINAL + PairDeck.STORIES.size()) + " voiced stories");
  }

  private static void neighborhoods() {
    for (String job : ("farmer fisherman armorer butcher cartographer cleric fletcher leatherworker librarian "
        + "mason shepherd toolsmith weaponsmith none nitwit young watch.kind watch.quiet watch.proper "
        + "watch.stern watch.keen watch.wry").split(" ")) {
      int size = job.equals("young") ? 30 : 14;
      for (int seed : new int[]{Integer.MIN_VALUE, -3, 0, 10, Integer.MAX_VALUE}) {
        var shared = new HashSet<String>();
        for (int round = 0; round < 6; ++round) {
          var topics = new HashSet<String>();
          for (int i = 0; i < size; ++i) {
            String key = NeighborTopics.subject(job, seed, i + round * size);
            if (!topics.add(key)) throw new AssertionError("Repeated " + key);
            if (key.startsWith("common.") || key.startsWith("watch.common.")) shared.add(key);
            if (key.startsWith("street.")) {
              String ending = NeighborTopics.sequel(key + ".then2");
              if (ending.isEmpty() || !NeighborTopics.sequel(ending + ".end").isEmpty())
                throw new AssertionError("Missing or looping ending " + key);
            }
          }
          long fresh = topics.stream().filter(k -> k.startsWith("street." + job + ".")).count();
          if (fresh != (job.startsWith("watch.") ? 3 : 6)) throw new AssertionError(topics);
        }
        if (!job.equals("young") && shared.size() != 28) throw new AssertionError("Lost stories " + job);
      }
    }
  }

  private static void rotation(StoryDeck.Reader reader, int n) {
    var seen = new ArrayList<String>();
    for (int i = 0; i < n; ++i) {
      var scene = StoryDeck.choose(reader, seen, Set.of(), Set.of(), 2749L + i);
      if (!scene.fits(reader) || seen.contains(scene.key())) throw new AssertionError(reader + " " + scene);
      seen.add(scene.key());
    }
    var first = StoryDeck.choose(reader, seen, Set.of(), Set.of(), 1373L);
    if (seen.indexOf(first.key()) > n/4) throw new AssertionError("Repeated too soon " + first);
    var second = StoryDeck.choose(reader, List.of(), Set.of(), Set.of(first.key()), 1373L);
    var third = StoryDeck.choose(reader, List.of(), Set.of(first.key()), Set.of(second.key()), 1373L);
    if (Set.of(first, second, third).size() != 3) throw new AssertionError("Party repeated a story");
  }
}

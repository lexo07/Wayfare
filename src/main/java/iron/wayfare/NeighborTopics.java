package iron.wayfare;

/** Keep the original questions and their save keys. Mix in role-specific stories
 * between them and rotate through the shared pool across several rounds. */
final class NeighborTopics {
  private NeighborTopics() {}

  static String subject(String role, int seed, int turn) {
    boolean watch = role.startsWith("watch.");
    boolean child = role.equals("young");
    // The guard voice already uses the last six residues of this hash.
    // Fold in higher bits so guards with the same voice have different stories.
    if (watch) seed = Integer.rotateRight(seed, 9) ^ (seed >>> 15);
    int fresh = watch ? 3 : 6;
    int familiar = child ? 24 : watch ? 6 : 3;
    int common = child ? 0 : 5;
    int size = fresh + familiar + common;
    int round = Math.floorDiv(turn, size);
    int position = Math.floorMod(turn, size);
    // In a village, the first conversation still introduces the person's job.
    int interval = child ? 5 : watch ? 4 : 2;
    int earlier = Math.min(fresh, (position + interval - 2) / interval);
    if (position % interval == 1 && earlier < fresh) {
      int index = Math.floorMod((long) seed + earlier + round, fresh);
      return "street." + role + "." + index;
    }
    int slot = position - earlier;
    if (child) return "young." + Math.floorMod(seed + 7L * slot, familiar);
    if ((slot & 1) == 0 && slot / 2 < familiar) {
      int index = Math.floorMod((long) seed + slot / 2 + round, familiar);
      return role + (index == 0 && !watch ? "" : "." + index);
    }
    int shared = slot - Math.min(familiar, (slot + 1) / 2);
    return (watch ? "watch.common." : "common.") +
        Math.floorMod(seed + 11L * ((long) common * round + shared), 28);
  }

  static String sequel(String key) {
    if (key.startsWith("street.") && (key.endsWith(".then1") || key.endsWith(".then2"))) return key;
    return switch (key) {
      case "fisherman.then1", "fisherman.then2", "fisherman.then3" -> key;
      default -> "";
    };
  }
}

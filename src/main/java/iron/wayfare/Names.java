package iron.wayfare;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;

/** Name pools are grouped by voice, never by individual species. */
final class Names {
  private Names() {}

  static net.minecraft.network.chat.Component neighbor(net.minecraft.world.entity.Entity entity) {
    if (!(entity instanceof net.minecraft.world.entity.Mob mob) || Visits.guest(mob)) return null;
    boolean resident = mob instanceof net.minecraft.world.entity.npc.Villager;
    if (resident && net.neoforged.fml.ModList.get().isLoaded("rpg_villagers")) return null;
    if (!resident && !GuardTalk.handles(mob)) return null;
    var rng = new java.util.Random(mob.getUUID().getLeastSignificantBits() ^ mob.getUUID().getMostSignificantBits());
    var pool = names.get(Visits.MOODS.get(rng.nextInt(Visits.MOODS.size())));
    var first = resident ? pool.townsfolk() : pool.old();
    String who = first[rng.nextInt(first.length)];
    return net.minecraft.network.chat.Component.literal(who + " · ").append(mob.getName());
  }

  record Pool(String[] companion, String[] townsfolk, String[] old) {
    Pool(String pet, String local, String stranger) {
      this(pet.split(" "), local.split(" "), stranger.split(" "));
    }
  }

  private static final Map<String, Pool> names =
      Map.of(
          "neighborly",
              new Pool(
                  "Biscuit Poppy Buddy Mabel Toast Sunny Pip Winnie Gus Daisy Lou Bean Maple Penny"
                      + " Otis Merry",
                  "Alfie Rose Ned Annie Bert Elsie Tom Maisie Sam Jo Arthur Hazel Ben Miriam Edmund"
                      + " Clara",
                  "Aldric Oswin Edwyn Matilda Rowena Wilfred Edith Conrad Hugh Beatrice Roland"
                      + " Eleanor Godfrey Martha Tobias Joan"),
          "shy",
              new Pool(
                  "Pipkin Dot Nib Fawn Pebble Mallow Miso Posy Muffin Button Minnow Tilly Patch"
                      + " Nelly Sprig Fern",
                  "Kit Rue Wren Nell Asa Beth Noel Millie Elin Ivy Bram Ida Willow Simon James Mae",
                  "Alden Ivo Elias Agnes Elspeth Osric Silas Isolde Cecil Ruth Ethel Adela Eleanor"
                      + " Hugh Iona Abel"),
          "grand",
              new Pool(
                  "Basil Mabel Percy Pearl Winston Honey Walter Violet Chester Plum Jasper Mimi"
                      + " Marmalade Bonnie Biscuit Tilly",
                  "Edmund Florence Alfred Helena Ambrose Lydia Hugo Augusta Ernest Arabella Julian"
                      + " Rose Fabian Iris Benedict Esther",
                  "Alaric Theodora Baldwin Leonora Percival Isolde Cedric Margery Edmund Rosamund"
                      + " Alistair Beatrice Laurence Helena Godric Eleanor"),
          "rude",
              new Pool(
                  "Pickle Ruckus Pepper Boots Gus Ziggy Brisket Smudge Crackle Scout Boss Chutney"
                      + " Spike Dash Skip Beans",
                  "Bess Vic Nell Flint Artie Gwen Rex Maeve Roy Marta Clay Tess Cal Bonnie Hank"
                      + " Vera",
                  "Garrick Hilda Ulric Ingrid Conrad Bertha Magnus Ursula Bruno Maud Edgar Edith"
                      + " Leofric Judith Aldous Greta"),
          "curious",
              new Pool(
                  "Scout Pocket Pippin Doodle Juno Ziggy Pip Acorn Puck Wiggle Birdie Cricket"
                      + " Sprout Tinker Gizmo Buttons",
                  "Jasper Ada Finn Ivy Hugh Tansy Felix Alice Robin Della Theo Faye Jules Elsie"
                      + " Oliver Mina",
                  "Anselm Cecily Ambrose Sibyl Edmund Edith Benedict Aveline Lucian Imogen Oswald"
                      + " Joan Thomas Hildegard August Agnes"),
          "dry",
              new Pool(
                  "Toast Basil Socks Fred Dot Crumpet Ralph Olive Goose Noodle Nigel Pickles Bert"
                      + " Tofu Potato Midge",
                  "Edna Ned Bea Morris Agnes Frank Pearl Tom Ida Walter Bess Otto Jane Hugh Edith"
                      + " Alf",
                  "Mortimer Winifred Ambrose Mildred Basil Agnes Gilbert Mabel Edwin Margot Arthur"
                      + " Agatha Walter Sybil Hugo Ethel"));
  private static final String[] families =
      ("Grey Hale Ashby Vale North Thorne Wren Finch Blythe Ward Hart Beck Reed Ford West Brook"
           + " Alder Shaw Moss Hawke Hill Carr Wood Fletcher Drake Halecrest")
          .split(" ");
  private static final String[] tags =
      ("Boo Lou Mae Jo Bee Bean Pop Blue Pie Pip Bear Sprout Puff Dot Kit Rue").split(" ");

  static String pick(
      RandomSource r, Roster.Entry entry, String mood, CompoundTag known, Set<String> present) {
    Pool pool = names.get(mood);
    boolean pet = !entry.hostile() && !Menu.PEOPLE.contains(entry.profile());
    String[] first = entry.hostile() ? pool.old : pet ? pool.companion : pool.townsfolk;
    boolean grand = mood.equals("grand");
    String[] last = pet && !grand ? tags : families;
    int count = first.length * last.length, start = r.nextInt(count), step = count - 1;
    for (int i = -20; i < count; i++) {
      int k = i < 0 ? r.nextInt(count) : Math.floorMod(start + i * step, count);
      int at = k % first.length;
      String s = first[at];
      if (grand && i < 0 && r.nextInt(4) != 0) s = (at % 2 == 0 ? "Sir " : "Madam ") + s;
      else if (grand || i >= 0 || r.nextInt(pet ? 6 : 3) == 0) {
        String suffix = last[k / first.length];
        if (s.equals(suffix)) continue;
        s += " " + suffix;
      }
      if (!known.contains(s) && !present.contains(s)) return s;
    }
    return null;
  }
}

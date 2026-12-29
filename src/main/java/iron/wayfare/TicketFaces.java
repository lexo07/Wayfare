package iron.wayfare;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** Flat portraits drawn from active pack textures. No live entities on the ticket. */
final class TicketFaces {
  private record Part(ResourceLocation texture, int tw, int th,
                      int u, int v, int w, int h, int x, int y, int scale) {
    void draw(TicketScreen.Ink ink, int cx, int cy) {
      ink.crop(texture, cx + x, cy + y, w * scale, h * scale, u, v, w, h, tw, th);
    }
  }

  private static Part patch(String path, int tw, int th, int u, int v,
      int w, int h, int x, int y, int scale) {
    var texture = ResourceLocation.parse(path);
    if (!texture.getPath().startsWith("textures/"))
      texture = texture.withPrefix("textures/entity/");
    texture = texture.withSuffix(".png");
    return new Part(texture, tw, th, u, v, w, h, x, y, scale);
  }

  private static Part face(String path, int u, int v, int w, int h, int x, int y) {
    return patch(path, 64, 32, u, v, w, h, x, y, 3);
  }

  private static final Map<String, Part[]> HEADS = new HashMap<>();

  private static void head(String mob, Part... parts) {
    HEADS.put(mob, parts);
  }

  static {
    head("cow", face("cow/cow", 6, 6, 8, 8, -12, -11),
        face("cow/cow", 23, 1, 1, 3, -15, -14), face("cow/cow", 23, 1, 1, 3, 12, -14));
    head("pig", face("pig/pig", 8, 8, 8, 8, -12, -12),
        face("pig/pig", 17, 17, 4, 3, -6, 0));
    head("chicken", patch("chicken", 64, 32, 3, 3, 4, 6, -8, -12, 4),
        patch("chicken", 64, 32, 16, 2, 4, 2, -8, -4, 4),
        patch("chicken", 64, 32, 16, 6, 2, 2, -4, 4, 4));
    head("sheep", patch("sheep/sheep_fur", 64, 32, 6, 6, 6, 6, -12, -12, 4),
        face("sheep/sheep", 8, 8, 6, 6, -9, -9));
    String rabbit = "rabbit/white_splotched";
    head("rabbit", face(rabbit, 53, 1, 2, 5, -10, -15),
        face(rabbit, 59, 1, 2, 5, 4, -15),
        patch(rabbit, 64, 32, 37, 5, 5, 4, -10, 0, 4),
        patch(rabbit, 64, 32, 33, 10, 1, 1, -2, 8, 4));
    head("skeleton", face("skeleton/skeleton", 8, 8, 8, 8, -12, -12));
    head("zombie", patch("zombie/zombie", 64, 64, 8, 8, 8, 8, -12, -12, 3));
    head("creeper", face("creeper/creeper", 8, 8, 8, 8, -12, -12));
    head("blaze", face("blaze", 8, 8, 8, 8, -12, -12));
    head("spider", face("spider/spider", 40, 12, 8, 8, -12, -12),
        face("spider_eyes", 40, 12, 8, 8, -12, -12));
    head("slime", face("slime/slime", 6, 22, 6, 6, -9, -9),
        face("slime/slime", 34, 2, 2, 2, -9, -6), face("slime/slime", 34, 6, 2, 2, 3, -6),
        face("slime/slime", 33, 9, 1, 1, 0, 3));
    head("frog", patch("frog/temperate_frog", 48, 48, 9, 22, 7, 3, -14, -2, 4),
        patch("frog/temperate_frog", 48, 48, 3, 3, 3, 2, -14, -10, 4),
        patch("frog/temperate_frog", 48, 48, 3, 8, 3, 2, 2, -10, 4));
    String horse = "horse/horse_brown";
    head("horse", patch(horse, 64, 64, 20, 17, 2, 3, -9, -15, 3),
        patch(horse, 64, 64, 20, 17, 2, 3, 3, -15, 3),
        patch(horse, 64, 64, 7, 20, 6, 5, -9, -9, 3),
        patch(horse, 64, 64, 3, 21, 2, 1, -9, -6, 3),
        patch(horse, 64, 64, 15, 21, 2, 1, 3, -6, 3),
        patch(horse, 64, 64, 5, 30, 4, 5, -6, 0, 3));
    head("squid", patch("squid/squid", 64, 32, 12, 14, 12, 14, -12, -14, 2));
    head("glow_squid", patch("squid/glow_squid", 64, 32, 12, 14, 12, 14, -12, -14, 2));
    head("alpinewhispers:reindeer",
        patch("alpinewhispers:reindeer", 96, 96, 51, 48, 8, 7, -12, -10, 3),
        patch("alpinewhispers:reindeer", 96, 96, 56, 6, 6, 5, -9, -2, 3),
        patch("alpinewhispers:reindeer", 96, 96, 1, 1, 3, 2, -16, -13, 2),
        patch("alpinewhispers:reindeer", 96, 96, 1, 1, 3, 2, 10, -13, 2));
    String deer = "nomansland:deer/deer_brown";
    head("nomansland:deer", patch(deer, 64, 64, 5, 5, 4, 6, -8, -10, 4),
        patch(deer, 64, 64, 18, 13, 3, 2, -15, -12, 3),
        patch(deer, 64, 64, 18, 13, 3, 2, 6, -12, 3),
        patch(deer, 64, 64, 4, 20, 3, 3, -6, 2, 4));
    String krifto = "smop:krifto/krifto_male";
    head("smop:kriftognathus", patch(krifto, 64, 64, 30, 5, 6, 3, -12, -10, 4),
        patch(krifto, 64, 64, 41, 25, 3, 3, -6, -6, 4),
        patch(krifto, 64, 64, 35, 42, 3, 2, -6, 6, 4));
    String buffalo = "koopascritters:textures/entities/capebuff";
    head("koopascritters:cape_buffalo",
        patch(buffalo, 64, 64, 6, 6, 8, 10, -8, -9, 2),
        patch(buffalo, 64, 64, 36, 4, 4, 3, -14, -9, 2),
        patch(buffalo, 64, 64, 36, 4, 4, 3, 6, -9, 2),
        patch(buffalo, 64, 64, 53, 3, 2, 4, -16, -12, 2),
        patch(buffalo, 64, 64, 53, 3, 2, 4, 12, -12, 2));
    head("iceandfire:pixie", patch("iceandfire:pixie/pixie_0", 64, 64, 8, 8, 8, 8, -12, -12, 3));
    // The bestiary already illustrates each dragon in profile, horns, eyes and all.
    for (String element : new String[] {"fire", "ice", "lightning"}) {
      String page = "iceandfire:textures/gui/bestiary/drawings_" + element + "dragon";
      head("iceandfire:" + element + "_dragon",
          patch(page, 512, 512, 154, 16, 37, 15, -18, -7, 1));
    }
  }

  static void draw(TicketScreen.Ink ink, String mob, int x, int y) {
    Part[] parts = HEADS.get(mob);
    if (parts != null) for (var part : parts) part.draw(ink, x, y);
  }
}

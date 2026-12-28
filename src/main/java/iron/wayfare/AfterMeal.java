package iron.wayfare;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Mob;

/** Pick once at payment so revisiting a page cannot change what the guest said. */
final class AfterMeal {
  private AfterMeal() {}

  private static String closing(CompoundTag n) {
    String voice = "wayfare.visit." + n.getString("kind") + ".";
    String social = "wayfare.parting." + n.getString("mood") + ".";
    int choice = n.getInt("momentChoice"), meals = n.getInt("meals");
    if (n.getInt("feeling") < 0) return social + "quiet";
    if (n.getBoolean("apology")) return social + "peace";
    if (n.getBoolean("justFavorite")) {
      if (n.getString("kind").equals("cat") && n.getInt("memory") / 10 != 3 && choice / 10 != 3)
        return "wayfare.favoriteCat";
      return voice + "dearest";
    }
    if (n.getBoolean("heard")) {
      var scene = TableTalk.scene(n);
      String closing = "close" + n.getInt("reply");
      if (scene != null && scene.has(closing)) return scene.key() + closing;
    }
    if (n.getBoolean("quiet")) return "wayfare.parting." + n.getString("mood") + ".rest";
    if (n.getBoolean("invited")) return social + "invite";
    if (n.getBoolean("brought")) return social + "host";
    if (n.contains("sentBy")) return social + "guest";
    if (n.getBoolean("changed") && n.getBoolean("bargain")) return social + "swap";
    if (choice > 0) {
      if (choice / 10 > 5) return Voice.momentKey(n, choice / 10, "closing");
      if (n.getString("kind").equals("cat") && choice % 10 == 2)
        return voice + "other" + choice / 10;
      return voice + "shared" + choice / 10;
    }
    if (n.getBoolean("putInWord"))
      return Voice.personal(n, "word", 0) ? voice + "word" : Voice.tone(n, "word", 0);
    if (n.getInt("reply") > 0) return social + "chat";
    if (n.getBoolean("usual") && Voice.personal(n, "usual", 0)) return social + "usual";
    if (!Voice.personal(n, "thanks", 0)) return Voice.tone(n, "thanks", 0);
    if (Voice.personal(n, "full", 0)) return Voice.flavor(n, "full");
    if (meals == 1) return voice + "firstThanks";
    if (n.getBoolean("usual")) return social + "usual";
    if (meals == 2) return voice + "thanks";
    return voice + "return" + Math.floorMod(meals, 3);
  }

  static void remember(CompoundTag n, CompoundTag record) {
    String key = closing(n);
    if (n.getBoolean("longWait")) {
      String mood = n.getBoolean("late") ? "late" : "slow";
      key = Voice.tone(n, mood, 0);
      if (key.equals(record.getString("lastClosing"))) key = Voice.tone(n, mood, 1);
    } else if (key.equals(record.getString("lastClosing"))) {
      String mood = "wayfare.parting." + n.getString("mood") + ".";
      if (n.getInt("feeling") < 0) key = "wayfare.shortThanks";
      else if (n.contains("sentBy")) key = "wayfare.referralThanks";
      else if (n.getBoolean("brought")) key = "wayfare.partyThanks";
      else if (n.getBoolean("invited")) key = "wayfare.nextThanks";
      else key = Voice.tone(n, "thanks", 1);
    }
    if (n.getBoolean("usual")) {
      int repeats = record.getInt("usualMeals");
      n.putInt("usualIndex", repeats % 24);
      record.putInt("usualMeals", repeats + 1);
    }
    record.putString("lastClosing", key);
    n.putString("closing", key);
  }

  static Component thanks(Mob m) {
    var n = Visits.data(m);
    if (n.getBoolean("gaveKeepsake") && !n.getBoolean("justFavorite")) return Social.line(n, "keepsake");
    if (!n.contains("closing")) return Talk.voice(m, "thanks");
    return Component.translatable(n.getString("closing"), n.getString("sentBy"));
  }

  static Component goodbye(Mob m) {
    var n = Visits.data(m);
    if (!Visits.guest(m)) return Component.translatable("wayfare.bye.pet");
    if (n.getBoolean("longWait")) return Component.translatable("wayfare.bye.wait");
    String part =
        n.getInt("feeling") < 0
            ? "short"
            : n.getBoolean("justFavorite")
                ? "favorite"
                : n.getBoolean("brought")
                    ? "group"
                    : n.getBoolean("invited")
                        ? "invite"
                        : n.getInt("meals") == 1
                            ? "first"
                            : "bye" + Math.floorMod(n.getInt("meals"), 5);
    if ((part.equals("first") || part.startsWith("bye")) && !Voice.personal(n, "bye", 0))
      return Voice.pick(n, "bye");
    return Component.translatable("wayfare.bye." + part, n.getString("name"));
  }

  // The choice and its answer must agree even after the cook asks how the food tasted.
  static Component sendOff(Mob m, boolean answer) {
    var n = Visits.data(m);
    String role = n.getString("mood");
    String moment;
    if (n.getInt("feeling") < 0) moment = "hurt";
    else if (n.getBoolean("late")) moment = "late";
    else if (n.getBoolean("apology")) moment = "peace";
    else if (n.getBoolean("justFavorite")) moment = "favorite";
    else if (n.getBoolean("longWait")) moment = "slow";
    else if (Voice.personal(n, "sendOff", 0)) {
      role = n.getString("kind");
      moment = "visit" + Voice.draw(n, "visit." + role, 2, 0);
    } else {
      boolean close = Regulars.rank(n) >= 3 || !Visits.guest(m);
      moment = (close ? "friend" : "first") + Voice.draw(n, "sendOff." + role, 2, 0);
    }
    return Component.translatable("wayfare.farewell." + role + "." + moment
        + (answer ? ".answer" : ".choice"));
  }

  static Component taste(Mob m) {
    var n = Visits.data(m);
    if (n.getBoolean("late")) return Component.translatable("wayfare.taste.late");
    if (n.getBoolean("surprised")) return Tastes.words(n, "surprise", Talk.dish(m));
    if (n.getInt("feeling") < 0) return Component.translatable("wayfare.taste.quiet");
    if (n.getString("kind").equals("chicken") && n.getString("mood").equals("grand")
        && Voice.draw(n, "leftovers", 3, 0) == 0)
      return Component.translatable("wayfare.taste.leftovers");
    String id = n.getString("item");
    String food =
        switch (id) {
          case "farmersdelight:baked_cod_stew" -> "cod";
          case "farmersdelight:grilled_salmon" -> "salmon";
          case "farmersdelight:pumpkin_soup" -> "pumpkin";
          case "farmersdelight:mushroom_rice" -> "mushroom";
          case "farmersdelight:noodle_soup" -> "noodles";
          case "farmersdelight:egg_sandwich" -> "egg";
          case "farmersdelight:chicken_soup" -> "chicken";
          case "farmersdelight:fried_rice" -> "rice";
          default -> {
            String path = id.substring(id.indexOf(':') + 1);
            if (path.endsWith("soup") || path.endsWith("stew")) yield "broth";
            if (path.endsWith("sandwich") || path.endsWith("burger")) yield "sandwich";
            if (path.endsWith("cake") || path.endsWith("pie") || path.endsWith("cookie"))
              yield "baked";
            yield n.getString("mood");
          }
        };
    int count = n.getInt("meals");
    if (n.getBoolean("usual") && Voice.personal(n, "usualTaste", 0))
      return Component.translatable("wayfare.bag.usual." + n.getInt("usualIndex"));
    if (!Voice.personal(n, "taste", 0)) food = n.getString("mood");
    return Component.translatable(
        "wayfare.taste." + food + "." + Math.floorMod(count + id.hashCode(), 3));
  }
}

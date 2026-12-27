package iron.wayfare;

import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

/** Private notes on the backs of completed tickets. The item itself never carries them. */
final class Keepsakes {
  private Keepsakes() {}
  static final String KEY = "wayfare:notes";
  private static final int LIMIT = 8;

  static void sync(ServerPlayer cook) {
    var letters = cook.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getList(KEY, Tag.TAG_COMPOUND);
    var data = new CompoundTag();
    data.put(KEY, letters.copy());
    PacketDistributor.sendToPlayer(cook, new Chits.Update(data));
  }

  static void afterMeal(ServerPlayer cook, CompoundTag n, CompoundTag record) {
    if (!n.contains("chit") || Regulars.rank(n) < 4 || n.getBoolean("apology")) return;
    var last = n.getCompound("letterStory");
    var scene = StoryDeck.SCENES.get(last.getString("key"));
    String extra = "note" + last.getInt("branch");
    boolean personal = scene != null && scene.has(extra);
    boolean favorite = n.getBoolean("justFavorite");
    if (!personal && !favorite && (!n.getBoolean("heard") && !n.contains("checkAnswer")
        && !n.getBoolean("quiet") || cook.getRandom().nextInt(6) != 0
        || n.getInt("meals") - record.getInt("wroteAt") < 4)) return;
    var persisted = cook.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
    var notes = persisted.getList(KEY, Tag.TAG_COMPOUND);
    String type = favorite ? "favorite" : n.getBoolean("quiet") ? "quiet" : "visit";
    String key = personal ? scene.key() + extra
        : "wayfare.note." + n.getString("mood") + "." + type + "." + Voice.draw(n, "letter", 3, 0);
    if (notes.stream().anyMatch(t -> key.equals(((CompoundTag)t).getString("text")))) return;
    var note = new CompoundTag();
    note.putString("text", key);
    note.putString("guest", n.getString("name"));
    note.putInt("number", n.getInt("chit"));
    note.putString("item", n.getString("item"));
    note.putInt("hearts", Regulars.rank(n));
    notes.addFirst(note);
    while (notes.size() > LIMIT) notes.removeLast();
    persisted.put(KEY, notes);
    cook.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    record.putInt("wroteAt", n.getInt("meals"));
    sync(cook);
    cook.displayClientMessage(Component.translatable("wayfare.newNote", n.getString("name")), true);
  }
}

package iron.wayfare;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;

/** Paper handled by the local player. A held page stays quiet until it moves. */
final class PaperSounds {
  private PaperSounds() {}

  private static long lastLift, lastFlex, lastTurn;

  private static void play(SoundEvent sound, float pitch, float gain) {
    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, gain));
  }

  static void lift() {
    long now = Util.getMillis();
    if (now - lastLift < 145) return;
    lastLift = now;
    play(Wayfare.PAPER_LIFT.get(), 1f, .54f);
  }

  static void flex() {
    long now = Util.getMillis();
    if (now - lastFlex < 165 || now - lastLift < 120 || now - lastTurn < 150) return;
    lastFlex = now;
    play(Wayfare.PAPER_FLEX.get(), 1.04f, .40f);
  }

  static void turn() {
    long now = Util.getMillis();
    if (now - lastTurn < 145) return;
    lastTurn = now;
    play(Wayfare.PAPER_TURN.get(), 1f, .55f);
  }
}

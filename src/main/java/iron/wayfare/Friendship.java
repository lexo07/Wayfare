package iron.wayfare;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

/** The same stamp is used on the paper, the inventory ticket and the visitor's caption. */
public final class Friendship {
  private Friendship() {}

  public static final int GAP = 2, HEIGHT = 24;

  public static int score(LivingEntity speaker) {
    if (!Visits.guest(speaker)) return -1;
    var data = speaker.getPersistentData();
    return data.contains(Wayfare.FRIENDSHIP)
        ? Math.clamp(data.getByte(Wayfare.FRIENDSHIP), -1, Regulars.FAVORITE)
        : -1;
  }

  static Component rank(int score) {
    return Component.translatable("wayfare.friendship." + score);
  }

  static void hearts(TicketScreen.Ink g, int x, int y, int score) {
    boolean gold = score == Regulars.FAVORITE;
    int shine = gold ? (int) ((net.minecraft.Util.getMillis() % 3000L) / 32) - 6 : 0;
    for (int i = 0; i < 5; i++, x += 10) {
      if (gold) {
        int sweep = shine - 10 * i;
        goldRow(g, x + 1, y, 2, 0xffffd747, sweep - 1);
        goldRow(g, x + 4, y, 2, 0xffffd747, sweep - 4);
        goldRow(g, x, y + 1, 7, 0xffffce24, sweep - 1);
        goldRow(g, x, y + 2, 7, 0xffffc014, sweep - 2);
        goldRow(g, x + 1, y + 3, 5, 0xffefa30d, sweep - 4);
        goldRow(g, x + 2, y + 4, 3, 0xffd98206, sweep - 6);
        goldRow(g, x + 3, y + 5, 1, 0xffb76706, sweep - 8);
        g.fill(x + 1, y + 1, 1, 1, 0xfffff8bc);
        continue;
      }
      int ink = i < score ? 0xffb84332 : 0xffdac09a;
      g.fill(x + 1, y, 2, 1, ink);
      g.fill(x + 4, y, 2, 1, ink);
      g.fill(x, y + 1, 7, 2, ink);
      g.fill(x + 1, y + 3, 5, 1, ink);
      g.fill(x + 2, y + 4, 3, 1, ink);
      g.fill(x + 3, y + 5, 1, 1, ink);
    }
  }

  // Clip a diagonal glint to the ink, including on the moving, folded 3D paper.
  private static void goldRow(TicketScreen.Ink g, int x, int y, int width, int color, int sweep) {
    g.fill(x, y, width, 1, color);
    int left = Math.max(0, sweep - 1), right = Math.min(width, sweep + 2);
    if (left < right) g.fill(x + left, y, right - left, 1, 0xffffeb72);
    if (sweep >= 0 && sweep < width) g.fill(x + sweep, y, 1, 1, 0xffffffeb);
  }

  public static void caption(GuiGraphics graphics, int x, int y, int width, int score) {
    var g = new TicketScreen.GuiInk(graphics);
    // Recess the paper one pixel like the portrait window above it.
    g.fill(x, y, width, HEIGHT, 0xff555555);
    g.fill(x + 1, y + 1, width - 1, HEIGHT - 1, 0xffffffff);
    g.fill(x + 1, y + 1, width - 2, HEIGHT - 2, 0xfff9eed2);
    g.fill(x + 1, y + 1, width - 2, 1, 0xffe6cfa7);
    g.fill(x + 1, y + HEIGHT - 2, width - 2, 1, 0xfff1dfba);
    int center = x + width / 2;
    for (int i = 0; i < 2; i++) {
      g.fill(x + 3 + i * 4, y + 7, 2, 1, 0xffd6b98c);
      g.fill(x + width - 5 - i * 4, y + 7, 2, 1, 0xffd6b98c);
    }
    hearts(g, center - 24, y + 4, score);
    var font = Minecraft.getInstance().font;
    var title = rank(score);
    int length = font.width(title);
    if (length <= width - 4) {
      graphics.drawString(font, title, center - length / 2, y + 13, TicketScreen.INK, false);
    } else {
      // Leave room for longer translations and custom fonts.
      float scale = (width - 4f) / length;
      graphics.pose().pushPose();
      graphics.pose().translate(x + 2, y + 13 + Math.round((1 - scale) * 4), 0);
      graphics.pose().scale(scale, scale, 1);
      graphics.drawString(font, title, 0, 0, TicketScreen.INK, false);
      graphics.pose().popPose();
    }
  }
}

package iron.wayfare;

import static iron.wayfare.FavorBook.*;
import static iron.wayfare.NoteSurface.*;
import net.minecraft.Util;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import org.lwjgl.glfw.GLFW;

/** A single loose errand. The two faces always belong to the same slip, even after an update. */
@EventBusSubscriber(modid = Wayfare.ID, value = Dist.CLIENT)
public final class LooseNotes extends Screen {
  private static final KeyMapping READ =
      new KeyMapping("key.wayfare.notes", GLFW.GLFW_KEY_N, "key.categories.wayfare");
  private static final int INK = 0xff353338, PENCIL = 0xff4d5158;
  private final List<FormattedCharSequence> lines = new ArrayList<>();
  private final NoteTurn turn = new NoteTurn();
  private final String slip;
  private final ResourceLocation front, reverse;
  private CompoundTag job;
  private NoteSurface sheet;
  private int lastCount = -1;
  private boolean opened, flexed, turned;

  private LooseNotes(CompoundTag note) {
    super(Component.translatable("item.wayfare." + ErrandNote.paper(note)));
    job = note;
    slip = note.getString("slip");
    String base = "textures/gui/" + ErrandNote.paper(note);
    front = Wayfare.id(base + ".png");
    reverse = Wayfare.id(base + "_back.png");
  }

  @SubscribeEvent
  public static void register(RegisterKeyMappingsEvent e) {
    e.register(READ);
  }

  @SubscribeEvent
  public static void duringPlay(ClientTickEvent.Post e) {
    var mc = Minecraft.getInstance();
    while (READ.consumeClick()) {
      if (mc.screen != null || mc.player == null || hasControlDown() || hasAltDown()) continue;
      var stack = mc.player.getMainHandItem();
      if (!(stack.getItem() instanceof ErrandNote)) stack = mc.player.getOffhandItem();
      if (stack.getItem() instanceof ErrandNote) {
        var job = ErrandMarkers.find(ErrandNote.id(stack));
        if (job != null) mc.setScreen(new LooseNotes(job));
        else mc.player.displayClientMessage(text("noLetter"), true);
      } else mc.player.connection.sendCommand("wayfare errands");
    }
  }

  @SubscribeEvent
  public static void clear(ClientPlayerNetworkEvent.LoggingOut e) {
    ErrandMarkers.clear();
  }

  static void receive(CompoundTag packet) {
    ErrandMarkers.read(packet);
    var mc = Minecraft.getInstance();
    if (packet.contains("read")) {
      var target = packet.getList(KEY,Tag.TAG_COMPOUND).getCompound(packet.getInt("read"));
      if (task(target) != null && !target.getString("slip").isBlank()) mc.setScreen(new LooseNotes(target));
    } else if (mc.screen instanceof LooseNotes visible) {
      var update = ErrandMarkers.find(visible.slip);
      if (update == null) visible.onClose();
      else if (!visible.job.equals(update)) {
        visible.job = update;
        visible.lastCount = -1;
      }
    }
  }

  @Override public boolean isPauseScreen() { return false; }

  @Override protected void init() {
    releasePrint();
    lastCount = -1;
    if (!opened) {
      opened = true;
      PaperSounds.lift();
    }
  }

  private void releasePrint() {
    if (sheet != null) sheet.close();
    sheet = null;
  }

  @Override public void removed() {
    releasePrint();
    super.removed();
  }

  @Override public boolean mouseClicked(double x, double y, int button) {
    if (button == 1) onClose();
    else if (button == 0 && Math.abs(x-width/2) < W/2-2 && Math.abs(y-height/2) < H/2-3) {
      turn.press(x-width/2, y-height/2, Util.getMillis());
      flexed = turned = false;
    }
    return true;
  }

  @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
    if (button != 0) return false;
    turn.drag(x-width/2, y-height/2);
    if (turn.holding()) {
      float angle = Math.abs(turn.phase);
      if (!turned && angle >= .5f) {
        flexed = turned = true;
        PaperSounds.turn();
      } else if (!flexed && (angle > .09f || Math.abs(turn.lift) > 1)) {
        flexed = true;
        PaperSounds.flex();
      }
    }
    return true;
  }

  @Override public boolean mouseReleased(double x, double y, int button) {
    if (button != 0) return false;
    if (turn.release(x-width/2, y-height/2, Util.getMillis()) && !turned) PaperSounds.turn();
    return true;
  }

  @Override public boolean keyPressed(int key, int scan, int mods) {
    if (READ.matches(key, scan) || minecraft.options.keyInventory.matches(key, scan)) onClose();
    else if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) {
      if (turn.tap(Util.getMillis())) PaperSounds.turn();
    } else return super.keyPressed(key, scan, mods);
    return true;
  }

  private void write(Component c) { lines.addAll(font.split(c, W - 44)); }

  private void compose(boolean back) {
    Task t = task(job);
    int count = lastCount;
    lines.clear();
    if (!back) {
      write(Component.translatable("wayfare.favor." + t.id() + ".note", job.getInt("amount")));
      return;
    }
    BlockPos pos = start(job);
    write(Errands.who(job));
    write(text("place", pos.getX(), pos.getY(), pos.getZ()));
    String dim = job.getString("dim");
    if (!dim.equals(minecraft.level.dimension().location().toString())) {
      Component place = switch (dim) {
        case "minecraft:overworld", "minecraft:the_nether", "minecraft:the_end" ->
            text(dim.substring(10));
        default -> Component.literal(dim);
      };
      write(text("dimension", place));
    }
    lines.add(FormattedCharSequence.EMPTY);
    if (t.letter()) {
      if (count >= t.need(job)) write(text("wrote"));
      else write(t.objective(job.getInt("amount")));
    } else {
      write(t.line("what"));
      write(text(t.hunt() ? "huntNote" : "bagNote", count, t.need(job)));
    }
    if (count >= t.need(job)) write(text("report"));
    var reward = t.bonus(job);
    lines.add(FormattedCharSequence.EMPTY);
    write(reward.isEmpty()
        ? text(t.emeralds()==1 ? "payOne" : "payMany", t.emeralds())
        : text("paid", t.emeralds(), reward.getCount(), reward.getHoverName()));
  }

  private void print(GuiGraphics g, boolean back) {
    compose(back);
    RenderSystem.enableBlend();
    g.blit(back ? reverse : front, 0, 0, W, H, 0f, 0f, 82, 97, 82, 97);
    RenderSystem.disableBlend();
    int lineHeight = back ? 10 : 12;
    float size = Math.min(1f, (back ? 146f : 103f) / (lineHeight * lines.size()));
    int top = (int)((back ? H : 164) - size * lineHeight * lines.size()) / 2;
    g.pose().pushPose();
    g.pose().translate(22, top, 0);
    g.pose().scale(size, size, 1);
    for (int i = 0; i < lines.size(); ++i)
      g.drawString(font, lines.get(i), 0, i * lineHeight, back ? PENCIL : INK, false);
    g.pose().popPose();
    if (!back) {
      String sender = Errands.who(job).getString().split(" · ", 2)[0];
      String sig = "– " + font.plainSubstrByWidth(sender, 106);
      g.drawString(font, sig, W - 24 - font.width(sig), 145, INK, false);
    }
    g.flush();
  }

  @Override public void render(GuiGraphics g, int mx, int my, float partial) {
    if (minecraft.player == null || minecraft.level == null) return;
    if (sheet == null) sheet = new NoteSurface();
    int count = Errands.progress(minecraft.player.getInventory().items, job);
    if (count != lastCount) {
      lastCount = count;
      sheet.invalidate();
    }
    turn.advance(Util.getMillis());
    g.fill(0, 0, width, height, 0x97110c09);
    sheet.prepare(g, this::print);
    sheet.draw(g, width/2, height/2, turn);
    int hintY = (height+H)/2+12;
    if (!turn.active() && hintY+10 <= height)
      g.drawCenteredString(font, text("flip"), width/2, hintY, 0xffe5ded0);
  }
}

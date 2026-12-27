package iron.wayfare;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

/** Local player's offers only. Sample visible speakers, without a search over the level. */
@EventBusSubscriber(modid = Wayfare.ID, value = Dist.CLIENT)
public final class ErrandMarkers {
  private ErrandMarkers() {}

  private enum Mark {
    NONE("", 0), OFFER("!", 0xfff7cb6a), RETURN("?", 0xffa6edac), TALK("?", 0xfffff2d1);
    final String glyph;
    final int color;
    Mark(String glyph, int color) { this.glyph = glyph; this.color = color; }
  }

  private record Cached(int tick, Mark mark) {}
  private static final Map<Mob,Cached> cache = new WeakHashMap<>();
  private static boolean enabled, offers, guards;
  private static ListTag jobs = new ListTag();
  private static CompoundTag closed = new CompoundTag();

  static void clear() {
    enabled = offers = guards = false;
    jobs = new ListTag();
    closed = new CompoundTag();
    cache.clear();
  }

  static void read(CompoundTag data) {
    cache.clear();
    jobs = data.getList(FavorBook.KEY, Tag.TAG_COMPOUND);
    closed = data.getCompound("closed");
    enabled = data.getBoolean("markers");
    offers = data.getBoolean("enable");
    guards = data.getBoolean("watch");
  }

  static CompoundTag find(String slip) {
    if (slip.isBlank()) return null;
    for (Tag raw : jobs) {
      var job = (CompoundTag)raw;
      if (slip.equals(job.getString("slip")) && FavorBook.task(job) != null) return job;
    }
    return null;
  }

  private static Mark forSpeaker(Mob m, Minecraft mc) {
    if (m.isBaby() || !m.isAlive() || Visits.guest(m)) return Mark.NONE;
    if (!(m instanceof Villager) && (!guards ||
        !"guardvillagers:guard".equals(BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).toString())))
      return Mark.NONE;
    boolean ongoing = false;
    for (Tag raw : jobs) {
      var job = (CompoundTag)raw;
      var t = FavorBook.task(job);
      if (t == null) continue;
      if (job.getString("giver").equals(m.getStringUUID())) {
        ongoing = true;
        if (ErrandNote.carried(mc.player, job)
            && Errands.progress(mc.player.getInventory().items, job) >= t.need(job)) return Mark.RETURN;
      }
      if (t.letter() && m instanceof Villager v && FavorBook.recipient(job, v.getStringUUID(),
          Talk.job(v), v.level().dimension().location().toString(), v.blockPosition())
          && ErrandNote.carried(mc.player, job)) return Mark.TALK;
    }
    int day = FavorBook.day(m.level().getDayTime());
    if (ongoing || !offers || jobs.size() >= FavorBook.LIMIT || !FavorBook.offers(m.getUUID(), day))
      return Mark.NONE;
    if (closed.contains(m.getStringUUID()) && closed.getInt(m.getStringUUID()) >= day) return Mark.NONE;
    return Mark.OFFER;
  }

  @SubscribeEvent
  public static void render(RenderLivingEvent.Post<?,?> event) {
    if (!enabled || !(event.getEntity() instanceof Mob m)) return;
    Minecraft mc = Minecraft.getInstance();
    if (mc.screen != null || mc.player == null || mc.player.isSpectator() || mc.options.hideGui
        || m.isInvisibleTo(mc.player) || mc.player.distanceToSqr(m) > 18 * 18) return;
    int tick = mc.player.tickCount;
    var hint = cache.get(m);
    if (hint == null || tick - hint.tick >= 8 || tick < hint.tick) {
      hint = new Cached(tick, forSpeaker(m, mc));
      cache.put(m, hint);
    }
    var mark = hint.mark;
    if (mark == Mark.NONE) return;
    var pose = event.getPoseStack();
    pose.pushPose();
    pose.translate(0, m.getBbHeight() + (m.hasCustomName() ? .72 : .45), 0);
    pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
    pose.scale(.024f, -.024f, .024f);
    mc.font.drawInBatch(mark.glyph, -mc.font.width(mark.glyph) * .5f, -5, mark.color, true,
        pose.last().pose(), event.getMultiBufferSource(), Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
    pose.popPose();
  }
}

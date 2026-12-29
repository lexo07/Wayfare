package iron.wayfare;

import static net.minecraft.commands.SharedSuggestionProvider.suggest;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.*;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.*;
import net.neoforged.neoforge.event.*;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.*;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.*;
import net.pixeldreamstudios.rpgdialogue.dialogue.DialogueManager;

@Mod(Wayfare.ID)
public final class Wayfare {
  public static final String ID = "wayfare";

  static ResourceLocation id(String path) {
    return ResourceLocation.fromNamespaceAndPath(ID, path);
  }

  static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
  static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
  static final DeferredRegister<SoundEvent> SOUNDS =
      DeferredRegister.create(net.minecraft.core.registries.Registries.SOUND_EVENT, ID);
  static final DeferredHolder<SoundEvent, SoundEvent> PAPER_LIFT =
      SOUNDS.register("paper.lift", SoundEvent::createVariableRangeEvent);
  static final DeferredHolder<SoundEvent, SoundEvent> PAPER_FLEX =
      SOUNDS.register("paper.flex", SoundEvent::createVariableRangeEvent);
  static final DeferredHolder<SoundEvent, SoundEvent> PAPER_TURN =
      SOUNDS.register("paper.turn", SoundEvent::createVariableRangeEvent);
  static final DeferredBlock<Stand> STAND =
      BLOCKS.register(
          "food_stand", () -> new Stand(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));
  static final DeferredItem<BlockItem> ITEM = ITEMS.registerSimpleBlockItem(STAND);
  static final DeferredItem<Chits> CHIT = ITEMS.register("order_pad", () -> new Chits());
  static final List<DeferredItem<ErrandNote>> NOTES = ErrandNote.PAPERS.stream()
      .map(id -> ITEMS.register(id, ErrandNote::new)).toList();
  static final ModConfigSpec.Builder CFG = new ModConfigSpec.Builder();
  static final ModConfigSpec.BooleanValue ENABLE = CFG.define("randomVisitors", true);
  static final ModConfigSpec.IntValue MIN =
      CFG.defineInRange("minimumSecondsBetweenVisits", 480, 30, 86400);
  static final ModConfigSpec.IntValue MAX =
      CFG.defineInRange("maximumSecondsBetweenVisits", 960, 30, 86400);
  static final ModConfigSpec.IntValue PLACED_INTERVAL =
      CFG.comment(
              "Percent of the normal visit interval near a Serving Table (48 blocks). 100 disables"
                  + " the boost.")
          .defineInRange("placedTableIntervalPercent", 50, 1, 100);
  static final ModConfigSpec.IntValue SET_INTERVAL =
      CFG.comment(
              "Percent of the normal interval when your nearby table is set. Replaces the placed"
                  + " bonus. Visits are checked once a second, up to three waiting guests.")
          .defineInRange("setTableIntervalPercent", 25, 1, 100);
  static final ModConfigSpec.IntValue WAIT =
      CFG.comment(
              "Base wait for food. Personality and friendship adjust accepted orders. Preparation"
                  + " adds up to one sixth of this base.")
          .defineInRange("secondsToWaitForFood", 360, 30, 3600);
  static final ModConfigSpec.IntValue RUDE =
      CFG.defineInRange("percentChanceOfAngerWhenRude", 35, 0, 100);
  static final ModConfigSpec.BooleanValue PETS = CFG.define("talkToOwnPets", true);
  static final ModConfigSpec.IntValue GROUPS =
      CFG.comment(
              "Base group chance at a set Serving Table. Zero disables natural groups, including"
                  + " invitations.")
          .defineInRange("percentGroupVisits", 10, 0, 100);
  static final ModConfigSpec.IntValue FRIEND_GROUP_BONUS =
      CFG.comment(
              "Percentage points added per friendship rank of the arriving visitor. A pending"
                  + " recommendation adds 5 more.")
          .defineInRange("groupChancePerFriendshipRank", 5, 0, 100);
  static final ModConfigSpec.IntValue RETURNS =
      CFG.comment("Chance to invite a familiar face first when one is available.")
          .defineInRange("percentReturningGuests", 50, 0, 100);
  static final ModConfigSpec.IntValue SOCIAL =
      CFG.comment("Chance per visitor interval for an extra visit with no order. Requires a Best Friend or Favorite.")
          .defineInRange("percentSocialVisits", 22, 0, 100);
  static final ModConfigSpec.BooleanValue SEASONAL = CFG.define("seasonalAndWeatherOrders", true);
  static final ModConfigSpec.BooleanValue FAVORS =
      CFG.comment("Let adult villagers and guards offer new errands. Existing errands can still be finished.",
          "Wayfare leaves new offers to RPG Errands when that mod is installed.")
          .define("villageErrands", true);
  static final ModConfigSpec.BooleanValue ERRAND_MARKS =
      CFG.comment("Show a small marker over nearby speakers with an errand, delivery or hand-in.")
          .define("errandMarkers", true);
  static final ModConfigSpec.BooleanValue GUARD_TALK =
      CFG.comment("Sneak and use an empty main hand to speak to Guard Villagers.")
          .define("talkToGuards", true);
  static final ModConfigSpec.BooleanValue GUARD_REQUESTS =
      CFG.comment("Let willing guards escort a player or patrol a spot. Existing orders can always be ended.")
          .define("askGuardsForHelp", true);
  static final ModConfigSpec.BooleanValue ESCORT =
      CFG.comment("A guard who accepts a Wayfare escort can follow without Hero of the Village.",
              "Does not change equipment permissions, group orders or the normal guard menu.")
          .define("escortWithoutHero", true);
  static final ModConfigSpec.ConfigValue<List<? extends String>> ROSTER =
      CFG.comment(
              "Visitor entity IDs. Remove a row to disable that mob. An empty list disables"
                  + " visiting mobs.",
              "Modded examples: alpinewhispers:reindeer or alpinewhispers:alpine_sheep=sheep.",
              "Optional =profile shares a vanilla guest's voice, food and payment. Use land mobs.")
          .defineListAllowEmpty(
              "visitorMobs",
              Visits.KINDS.stream().map(k -> "minecraft:" + k).toList(),
              () -> "minecraft:cow",
              o -> o instanceof String s && !s.isBlank());
  static final ModConfigSpec SPEC = CFG.build();

  public Wayfare(IEventBus bus, ModContainer container) {
    BLOCKS.register(bus);
    ITEMS.register(bus);
    SOUNDS.register(bus);
    LegacyErrands.register(bus);
    container.registerConfig(ModConfig.Type.COMMON, SPEC);
    bus.addListener(this::setup);
    bus.addListener(this::network);
    bus.addListener(this::tab);
    NeoForge.EVENT_BUS.register(this);
  }

  private void setup(FMLCommonSetupEvent e) {
    e.enqueueWork(Talk::register);
  }

  private void tab(BuildCreativeModeTabContentsEvent e) {
    if (e.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) e.accept(ITEM.get());
    if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) e.accept(CHIT.get());
  }

  // A resident or pet can have a caption without becoming a meal visitor on the client.
  static final String FRIENDSHIP = "wayfare:friendship";

  record Mark(int entity, byte hearts, boolean guest) implements CustomPacketPayload {
    static final Type<Mark> TYPE = new Type<>(id("visitor"));

    public Type<Mark> type() {
      return TYPE;
    }
  }

  static void mark(ServerPlayer p, Mob m) {
    var data = Visits.data(m);
    boolean guest = Visits.guest(m);
    int hearts = Visits.owns(p, m) && data.contains("name") ? Regulars.rank(data)
        : guest ? -1 : VillageFriends.rank(p, m);
    PacketDistributor.sendToPlayer(p, new Mark(m.getId(), (byte) hearts, guest));
  }

  private void network(RegisterPayloadHandlersEvent e) {
    e.registrar("2")
        .playToClient(
            Chits.Update.TYPE,
            StreamCodec.composite(
                ByteBufCodecs.COMPOUND_TAG, Chits.Update::data, Chits.Update::new),
            (msg, ctx) -> TicketScreen.receive(msg.data()));
    e.registrar("4")
        .playToClient(
            ErrandNote.Update.TYPE,
            StreamCodec.composite(
                ByteBufCodecs.COMPOUND_TAG, ErrandNote.Update::data, ErrandNote.Update::new),
            (msg, ctx) -> LooseNotes.receive(msg.data()))
        .playToClient(
            Mark.TYPE,
            StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Mark::entity, ByteBufCodecs.BYTE, Mark::hearts,
                ByteBufCodecs.BOOL, Mark::guest, Mark::new),
            (msg, ctx) -> {
              if (ctx.player().level().getEntity(msg.entity()) instanceof Mob m) {
                if (msg.guest()) m.addTag(Visits.FLAG);
                m.getPersistentData().putByte(FRIENDSHIP, msg.hearts());
              }
            });
  }

  @SubscribeEvent
  public void tracking(PlayerEvent.StartTracking e) {
    if (e.getEntity() instanceof ServerPlayer p
        && e.getTarget() instanceof Mob m
        && Visits.guest(m)) mark(p, m);
  }

  @SubscribeEvent(priority = EventPriority.HIGHEST)
  public void talk(PlayerInteractEvent.EntityInteract e) {
    if (!(e.getTarget() instanceof Mob m)) return;
    var player = e.getEntity();
    boolean visitor = Visits.guest(m);
    boolean guard = !visitor && player.isShiftKeyDown()
        && (player.getMainHandItem().isEmpty() || player.getMainHandItem().getItem() instanceof ErrandNote)
        && GuardTalk.handles(m);
    boolean pet =
        !visitor
            && PETS.get()
            && m instanceof TamableAnimal animal
            && animal.isOwnedBy(player)
            && player.isShiftKeyDown()
            && player.getMainHandItem().isEmpty();
    if (!visitor && !pet && !guard) return;
    e.setCanceled(true);
    e.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
    if (e.getHand() != InteractionHand.MAIN_HAND
        || !(player instanceof ServerPlayer p)
        || p.isSpectator()
        || !p.isAlive()
        || !m.isAlive()
        || !p.hasLineOfSight(m)) return;
    if (Eating.busy(p)) return;
    if (guard) {
      if (!DialogueManager.isTalkingTo(p, m)) GuardTalk.open(p, m);
      return;
    }
    if (pet) Visits.pet(p, m);
    if (!Visits.owns(p, m)) {
      p.displayClientMessage(Component.literal("This guest is waiting for another cook."), true);
      return;
    }
    if (Visits.waiting(m) && Menu.ensure(p, m) && !DialogueManager.isTalkingTo(p, m)) {
      // The initial tracking packet can arrive before the client has added the visitor.
      if (visitor) mark(p, m);
      TableTalk.prepare(p, m);
      DialogueManager.open(p, id("order"), m);
    }
  }

  @SubscribeEvent
  public void target(LivingChangeTargetEvent e) {
    if (Visits.guest(e.getEntity()) || Visits.guest(e.getNewAboutToBeSetTarget()))
      e.setCanceled(true);
  }

  @SubscribeEvent
  public void loot(LivingDropsEvent e) {
    if (Visits.guest(e.getEntity())) e.setCanceled(true);
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public void hunt(LivingDeathEvent e) {
    Errands.kill(e);
  }

  // LivingDeathEvent can still be cancelled. The drops event runs after death is committed,
  // even with mob loot turned off. Cancelling the loot does not bring the writer back.
  @SubscribeEvent(receiveCanceled = true)
  public void writerDied(LivingDropsEvent e) {
    if (e.getEntity().isDeadOrDying()) Errands.writerDied(e.getEntity());
  }

  @SubscribeEvent
  public void fatalConversion(LivingConversionEvent.Post e) {
    // A villager killed and converted by a zombie skips the normal loot step.
    if (e.getEntity().isDeadOrDying()) Errands.writerDied(e.getEntity());
  }

  @SubscribeEvent
  public void writerRemoved(EntityLeaveLevelEvent e) {
    if (e.getEntity().getRemovalReason() == Entity.RemovalReason.KILLED)
      Errands.writerDied(e.getEntity());
  }

  @SubscribeEvent
  public void checkStoredNotes(PlayerContainerEvent.Open e) {
    if (e.getEntity() instanceof ServerPlayer p) Errands.checkStoredNotes(p, e.getContainer());
  }

  @SubscribeEvent
  public void foundNote(ItemEntityPickupEvent.Post e) {
    if (e.getPlayer() instanceof ServerPlayer p && Errands.waitingForPaper(p)
        && e.getOriginalStack().getItem() instanceof ErrandNote)
      Errands.checkStoredNotes(p, p.containerMenu);
  }

  @SubscribeEvent
  public void xp(LivingExperienceDropEvent e) {
    if (Visits.guest(e.getEntity())) e.setCanceled(true);
  }

  @SubscribeEvent
  public void startup(ServerStartedEvent e) {
    Roster.reset();
    Roster.configured();
    Tables.start(e.getServer());
    Menu.refresh(e.getServer());
  }

  @SubscribeEvent
  public void chunkLoaded(ChunkEvent.Load e) {
    if (Tables.current != null && e.getLevel() instanceof ServerLevel level)
      Tables.current.loaded(level, e.getChunk().getPos());
  }

  @SubscribeEvent
  public void crafting(PlayerEvent.ItemCraftedEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) Tastes.cooked(p, e.getCrafting().getItem());
  }

  @SubscribeEvent
  public void smelting(PlayerEvent.ItemSmeltedEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) Tastes.cooked(p, e.getSmelting().getItem());
  }

  @SubscribeEvent
  public void chew(ServerTickEvent.Post e) {
    Eating.advance();
    Patience.afterTurns();
  }

  @SubscribeEvent
  public void logout(PlayerEvent.PlayerLoggedOutEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) Eating.cancel(p);
    Patience.close(e.getEntity());
    Pantry.cache.remove(e.getEntity().getUUID());
  }

  @SubscribeEvent
  public void stop(ServerStoppedEvent e) {
    Eating.clear();
    Tables.current = null;
    Specials.index(List.of());
    Pantry.cache.clear();
    Pantry.byIngredient.clear();
    Pantry.foods.clear();
    Cookbook.clear();
    CropLocations.clear();
    Meals.clear();
    Tastes.clear();
    Patience.clear();
    VisitSchedule.reset();
  }

  @SubscribeEvent
  public void sync(OnDatapackSyncEvent e) {
    if (e.getPlayer() == null) {
      Menu.refresh(e.getPlayerList().getServer());
      for (ServerPlayer p : e.getPlayerList().getPlayers()) {
        PacketDistributor.sendToPlayer(p, CropLocations.update());
        Chits.check(p, true);
        Errands.sync(p);
      }
    }
  }

  @SubscribeEvent
  public void respawn(PlayerEvent.PlayerRespawnEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) {
      PacketDistributor.sendToPlayer(p, new Chits.Update(new net.minecraft.nbt.CompoundTag()));
      Chits.check(p, true);
      Errands.sync(p);
    }
  }

  @SubscribeEvent
  public void login(PlayerEvent.PlayerLoggedInEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) {
      Neighbors.migrate(p);
      Tables.current.migrate(p);
      Errands.restoreNotes(p);
      LegacyErrands.migrate(p);
      Errands.sync(p);
      PacketDistributor.sendToPlayer(p, CropLocations.update());
      Chits.check(p, true);
    }
  }

  @SubscribeEvent
  public void reading(PlayerTickEvent.Pre e) {
    if (e.getEntity() instanceof ServerPlayer p) Patience.tick(p);
  }

  @SubscribeEvent
  public void tick(PlayerTickEvent.Post e) {
    if (e.getEntity() instanceof ServerPlayer p && (p.tickCount + p.getId()) % 20 == 0) {
      VisitSchedule.tick(p);
      if ((p.tickCount + p.getId()) % 40 == 0) Chits.check(p, false);
    }
  }

  @SubscribeEvent
  public void commands(RegisterCommandsEvent e) {
    var command = Commands.literal("wayfare");
    command.then(
        Commands.literal("status").requires(s -> s.hasPermission(2))
            .executes(ctx -> {
              var player = ctx.getSource().getPlayerOrException();
              ctx.getSource().sendSuccess(() -> Component.literal(VisitSchedule.status(player)), false);
              return 1;
            }));
    command.then(
        Commands.literal("menu").requires(s -> s.hasPermission(2))
            .executes(
                ctx -> {
                  ctx.getSource().sendSuccess(() -> Component.literal(Menu.summary()), false);
                  return 1;
                }));
    command.then(
        Commands.literal("group").requires(s -> s.hasPermission(2))
            .executes(ctx -> Visits.group(ctx.getSource().getPlayerOrException(), 2))
            .then(
                Commands.argument(
                        "size", com.mojang.brigadier.arguments.IntegerArgumentType.integer(2, 3))
                    .executes(
                        ctx ->
                            Visits.group(
                                ctx.getSource().getPlayerOrException(),
                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(
                                    ctx, "size")))));
    command.then(
        Commands.literal("regular").requires(s -> s.hasPermission(2))
            .then(
                Commands.argument("name", StringArgumentType.greedyString())
                    .suggests(
                        (ctx, b) ->
                            suggest(
                                Regulars.book(ctx.getSource().getPlayerOrException()).getAllKeys(),
                                b))
                    .executes(
                        ctx ->
                            Visits.recall(
                                ctx.getSource().getPlayerOrException(),
                                StringArgumentType.getString(ctx, "name")))));
    command.then(
        Commands.literal("visit").requires(s -> s.hasPermission(2))
            .executes(
                ctx -> Visits.invite(ctx.getSource().getPlayerOrException(), "random", "random"))
            .then(
                Commands.argument(
                        "guest", net.minecraft.commands.arguments.ResourceLocationArgument.id())
                    .suggests(
                        (ctx, b) ->
                            suggest(
                                java.util.stream.Stream.concat(
                                    java.util.stream.Stream.of("random"),
                                    Roster.configured().keySet().stream()),
                                b))
                    .executes(
                        ctx ->
                            Visits.invite(
                                ctx.getSource().getPlayerOrException(),
                                Roster.key(
                                    net.minecraft.commands.arguments.ResourceLocationArgument.getId(
                                        ctx, "guest")),
                                "random"))
                    .then(
                        Commands.argument("mood", StringArgumentType.word())
                            .suggests((ctx, b) -> suggest(Visits.MOODS, b))
                            .executes(
                                ctx ->
                                    Visits.invite(
                                        ctx.getSource().getPlayerOrException(),
                                        Roster.key(
                                            net.minecraft.commands.arguments
                                                .ResourceLocationArgument.getId(ctx, "guest")),
                                        StringArgumentType.getString(ctx, "mood"))))));
    e.getDispatcher().register(command);
  }
}

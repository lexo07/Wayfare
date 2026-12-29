package iron.wayfare;

import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.*;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** Shared orders, interaction and lettering for the held ticket, in-world pad and workstation overlay. */
@EventBusSubscriber(modid = "wayfare", value = Dist.CLIENT)
public final class TicketScreen {
  record Line(List<ItemStack> options, int amount, String unit, Map<Item, Page> steps) {
    Page step(ItemStack stack) { return steps.get(stack.getItem()); }
  }

  record Page(ItemStack stack, int count, String station, List<Line> rows, SourceCard source, CropCard crop) {
    Page(ItemStack stack, int count, String station, List<Line> rows) {
      this(stack, count, station, rows, null, null);
    }

    static Page parse(CompoundTag tag) {
      List<Line> rows = new ArrayList<>();
      for (Tag raw : tag.getList("rows", Tag.TAG_COMPOUND)) {
        CompoundTag line = (CompoundTag) raw;
        String unit = line.getString("unit");
        int amount = line.getInt("count");
        var first = line.getCompound("prep");
        var other = line.getCompound("alternatives");
        var items = new ArrayList<ItemStack>();
        var steps = new IdentityHashMap<Item, Page>();
        for (Tag choice : line.getList("choices", Tag.TAG_STRING)) {
          String id = choice.getAsString();
          Item item = Cookbook.item(id);
          if (item == Items.AIR) continue;
          var icon = item == Items.POTION && unit.equals("bottle")
              ? PotionContents.createItemStack(Items.POTION, Potions.WATER)
              : item.getDefaultInstance();
          items.add(icon);
          var guide = Cookbook.gathering(item, unit);
          var child = first.getString("item").equals(id) ? first : other.getCompound(id);
          Page step = child.contains("rows") ? parse(child) : null;
          if (guide != null) {
            step = new Page(icon, Cookbook.containers(amount, unit), guide.station(),
                List.of(), new SourceCard(guide, step), null);
          } else if (unit.isEmpty()) {
            var crop = CropCard.forItem(item, step);
            if (crop != null) step = new Page(icon, amount, "Wild crops", List.of(), null, crop);
          }
          if (step != null) steps.put(item, step);
        }
        if (!items.isEmpty()) rows.add(new Line(items, amount, unit, steps));
      }
      return new Page(
          Cookbook.item(tag.getString("item")).getDefaultInstance(),
          tag.getInt("count"),
          tag.getString("station"),
          rows);
    }
  }

  record Order(String guest, int serial, long sequence, Page main, int hearts, String note) {}

  record Sheet(
      Order order, Page page, int number, int offset, Page parent, Map<Line, Integer> variants) {}

  static final Map<String, Order> orders = new LinkedHashMap<>();
  static final List<Order> notes = new ArrayList<>();
  static int letter = -1;
  record Bookmark(Page page, int offset) {}

  static final Deque<Bookmark> previous = new ArrayDeque<>();

  static Page parentPage() {
    return previous.isEmpty() ? null : previous.peek().page;
  }
  static final Map<Line, Integer> variants = new IdentityHashMap<>();
  static final int WIDTH = 144, ROW = 18, START = 76, FOOT = 184, SHOWN = 6;
  static String id;
  static Page page;
  static Screen last;
  static boolean folded, dragging, loaded, pulling;
  static double ux = 1, uy = .38, pullStart, grabX, grabY;
  static PadProjection surface;
  static final List<Component> tips = new ArrayList<>();
  static int travelX, travelY, topMargin;
  static java.util.function.BooleanSupplier itemListVisible = () -> false;
  static int x, y, w, h, offset, pressed = -1, dx, dy;
  static PadModel pad;
  static Sheet former;
  static int direction;
  static long turned;
  static float lift;
  static final int TURN = 365;
  static final java.util.regex.Pattern FOOD_MENU =
      java.util.regex.Pattern.compile(
          ".*(cooking|skillet|cutting_board|mincer|baking|baker_station|kettle|stove|pan$|oven|roaster|juicer|apple_press|ferment|grill|mixing_bowl|crafting_bowl|cauldron|palm_bar|jam_pot|brewing|steamer|chopping_block|keg|vat$).*");
  static final int INK = 0xff493024, BROWN = 0xff805139, RUST = 0xff9e4031, GREEN = 0xff387049;
  static final String SETTINGS = "wayfare-ticket.properties";

  private TicketScreen() {}

  static Minecraft mc() {
    return Minecraft.getInstance();
  }

  static void receive(CompoundTag data) {
    if (data.contains(CropLocations.KEY, Tag.TAG_COMPOUND)) {
      CropCard.load(data.getCompound(CropLocations.KEY));
      return;
    }
    if (data.contains(Keepsakes.KEY)) {
      notes.clear();
      former = null;
      for (Tag raw : data.getList(Keepsakes.KEY, Tag.TAG_COMPOUND)) {
        var t = (CompoundTag) raw;
        var meal = new Page(Cookbook.item(t.getString("item")).getDefaultInstance(), 1, "", List.of());
        notes.add(new Order(t.getString("guest"), t.getInt("number"), -1, meal,
            t.getInt("hearts"), t.getString("text")));
      }
      letter = Math.min(letter, notes.size() - 1);
      return;
    }
    String who = data.getString("id");
    if (who.isEmpty()) {
      orders.clear();
      select(null);
      return;
    }
    if (data.contains("page")) {
      boolean fresh = !orders.containsKey(who);
      orders.put(
          who,
          new Order(
              data.getString("guest"),
              data.getInt("number"),
              data.getLong("sequence"),
              Page.parse(data.getCompound("page")),
              data.contains("hearts") ? data.getInt("hearts") : -1, ""));
      if (id == null || who.equals(id) || (fresh && last == null)) select(who);
    } else {
      orders.remove(who);
      if (who.equals(id)) select(ids().stream().findFirst().orElse(null));
      else former = null;
    }
  }

  static List<String> ids() {
    return orders.keySet().stream()
        .sorted(Comparator.comparingLong(k -> orders.get(k).sequence))
        .toList();
  }

  static void select(String who) {
    letter = -1;
    id = who;
    page = id == null ? null : orders.get(id).main;
    previous.clear();
    variants.clear();
    offset = 0;
    former = null;
    pulling = false;
    lift = 0;
  }

  @SubscribeEvent
  public static void closing(ScreenEvent.Closing e) {
    if (last == e.getScreen()) {
      // Restore the order after inspecting a subrecipe at a station.
      if (!previous.isEmpty() && id != null) select(id);
      surface = null;
      tips.clear();
      last = null;
      pressed = -1;
      dragging = pulling = false;
      former = null;
      lift = 0;
    }
  }

  @SubscribeEvent
  public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
    CropCard.clear();
    orders.clear();
    notes.clear();
    select(null);
    surface = null;
    tips.clear();
    last = null;
    dragging = false;
    pressed = -1;
  }

  public static boolean kitchen(ResourceLocation key) {
    if (key == null) return false;
    return switch (key.getNamespace()) {
      case "handson_delight", "handson_letsdo" -> true;
      case "handson_vanilla", "minecraft" ->
          switch (key.getPath()) {
            case "crafting_table", "crafting", "furnace", "smoker", "brewing_stand", "campfire" ->
                true;
            default -> false;
          };
      default -> false;
    };
  }

  private static final class Hands {
    static boolean nativePad(Screen s) {
      return com.pockyl.diegesis.api.client.DiegesisClient.isStationScreen(s)
          && com.pockyl.diegesis.api.client.DiegesisClient.focusedStation()
              .flatMap(station -> station.node("wayfare_order_pad"))
              .isPresent();
    }

    static boolean food(Screen screen) {
      if (!com.pockyl.diegesis.api.client.DiegesisClient.isStationScreen(screen)) return false;
      var station = com.pockyl.diegesis.api.client.DiegesisClient.focusedStation().orElse(null);
      return station != null && (kitchen(station.type().id()) || kitchen(station.type().scene()));
    }
  }

  static boolean visible(Screen s) {
    if (mc().player == null || s == null || s instanceof TicketFocus) return false;
    if (page == null) return false;
    if (s instanceof CraftingScreen
        || s instanceof FurnaceScreen
        || s instanceof SmokerScreen
        || s instanceof BrewingStandScreen) return true;
    if (ModList.get().isLoaded("diegesis") && Hands.food(s)) return true;
    if (!(s instanceof AbstractContainerScreen<?> c)) return false;
    if (c.getMenu() == mc().player.inventoryMenu) return false;
    try {
      var k = net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(c.getMenu().getType());
      return k != null && FOOD_MENU.matcher(k.getPath()).matches();
    } catch (UnsupportedOperationException noType) {
      return false;
    }
  }

  static void position(boolean write) {
    Path file = mc().gameDirectory.toPath().resolve("config").resolve(SETTINGS);
    try {
      if (write) Files.writeString(file, ux + " " + uy);
      else if (Files.isRegularFile(file)) {
        String[] saved = Files.readString(file).trim().split(" ");
        if (saved.length == 2) {
          double a = Double.parseDouble(saved[0]), b = Double.parseDouble(saved[1]);
          if (a >= 0 && a <= 1 && b >= 0 && b <= 1) {
            ux = a;
            uy = b;
          }
        }
      }
    } catch (java.io.IOException | NumberFormatException ignored) {
    }
  }

  static boolean small() {
    return folded && last != null;
  }

  static boolean inScene(Screen s) {
    return ModList.get().isLoaded("diegesis") && Hands.nativePad(s);
  }

  static void layout(Screen screen) {
    if (!loaded) {
      loaded = true;
      position(false);
    }
    if (last != screen) {
      last = screen;
      PaperSounds.lift();
      surface = null;
      tips.clear();
      dragging = pulling = false;
      pressed = -1;
      former = null;
      lift = 0;
    }
    if (inScene(screen)) {
      pad = null;
      return;
    }
    float scale = Math.min(.80f, Math.min(screen.width / 525f, screen.height * .64f / 216));
    // Prefer whole framebuffer pixels for the printed lettering when they fit.
    double pixel = mc().getWindow().getGuiScale();
    float aligned = (float) (Math.floor(scale * pixel) / pixel);
    if (aligned >= scale * .85f) scale = aligned;
    scale = Math.max(.25f, scale);
    w = Math.round(WIDTH * scale);
    h = Math.round((small() ? 58 : 216) * scale);
    x = 8 + (int) Math.round(ux * Math.max(0, screen.width - w - 20));
    // JEI can clear item slots under the page, but its page controls and
    // search box are fixed at the top and bottom of the screen.
    topMargin = itemListVisible.getAsBoolean() ? Math.min(30, Math.max(0, (screen.height - h) / 2)) : 8;
    travelY = Math.max(0, screen.height - h - 2 * topMargin - 4);
    y = topMargin + (int) Math.round(uy * travelY);
    pad = new PadModel(x, y, scale, true, small());
  }

  static org.joml.Vector2f point(double mx, double my) {
    if (surface != null) return surface.onPage(mx, my);
    if (pad == null) return new org.joml.Vector2f(-1, -1);
    return new org.joml.Vector2f(pad.toX(mx, my), pad.toY(my));
  }

  static boolean inside(double mx, double my) {
    var p = point(mx, my);
    return p.x >= 0 && p.x < WIDTH && p.y >= 0 && p.y < (small() ? 58 : 216);
  }

  interface Ink {
    default boolean held() { return false; }

    default TicketPrint printer() { return null; }

    default List<Component> hint(int y, boolean over, List<Component> hover) {
      return printer() == null ? (over ? hover : null) : printer().hints(y);
    }

    default void start(int y) {}

    default void end() {}

    void fill(int x, int y, int w, int h, int color);

    void print(String text, int x, int y, int color);

    void icon(ItemStack item, int x, int y, int size);

    void crop(ResourceLocation texture, int x, int y, int width, int height,
        int u, int v, int w, int h, int textureWidth, int textureHeight);

    void sprite(TextureAtlasSprite sprite, int x, int y, int size, int color);

    default void water(int x, int y, int size) {
      sprite(SourceCard.waterSprite(), x, y, size, 0xff3f76e4);
    }
  }

  record GuiInk(GuiGraphics g, TicketPrint printer) implements Ink {
    GuiInk(GuiGraphics g) { this(g, null); }

    @Override
    public boolean held() { return printer != null; }

    public void start(int y) {
      if (printer == null) pad.ink(g, y);
    }

    public void end() {
      if (printer == null) pad.dry(g);
    }

    public void fill(int x, int y, int w, int h, int color) {
      g.fill(x, y, x + w, y + h, color);
    }

    public void print(String text, int x, int y, int color) {
      g.drawString(mc().font, text, x, y, color, false);
    }

    public void crop(ResourceLocation texture, int x, int y, int width, int height,
        int u, int v, int w, int h, int textureWidth, int textureHeight) {
      g.blit(texture, x, y, width, height, u, v, w, h, textureWidth, textureHeight);
    }

    public void sprite(TextureAtlasSprite sprite, int x, int y, int size, int color) {
      g.blit(x, y, 0, size, size, sprite, (color >> 16 & 255) / 255f,
          (color >> 8 & 255) / 255f, (color & 255) / 255f, 1f);
    }

    public void icon(ItemStack item, int x, int y, int size) {
      g.pose().pushPose();
      g.pose().translate(x, y, 0);
      g.pose().scale(size / 16f, size / 16f, 1);
      g.renderItem(item, 0, 0);
      g.pose().popPose();
    }
  }

  static void rect(Ink g, int a, int b, int width, int height, int color) {
    g.fill(a, b, width, height, color);
  }

  static String fit(String text, int room) {
    var font = mc().font;
    return font.width(text) <= room ? text : font.plainSubstrByWidth(text, room - font.width("…")) + "…";
  }

  static void label(Ink g, String text, int a, int b, int room, int color) {
    g.print(fit(text, room), a, b, color);
  }

  static void arrow(Ink g, int a, int b, boolean right, int color) {
    for (int i = 0; i < 4; i++) rect(g, a + (right ? i : -i), b + i, 1, 7 - 2 * i, color);
  }

  static int rowAt(double my) {
    return (int) Math.floor((my - START) / ROW);
  }

  static final Map<Item, Integer> stock = new IdentityHashMap<>();
  static int stockTick = -1;

  static int have(Line line) {
    var player = mc().player;
    if (stockTick != player.tickCount) {
      stockTick = player.tickCount;
      stock.clear();
      var inv = player.getInventory();
      for (int i = 0; i < inv.getContainerSize(); i++) {
        var stack = inv.getItem(i);
        if (!stack.isEmpty()) stock.merge(stack.getItem(), stack.getCount(), Integer::sum);
      }
    }
    int amount = 0;
    for (var choice : line.options) amount += stock.getOrDefault(choice.getItem(), 0);
    return amount;
  }

  static String unit(Line l) {
    return switch (l.unit) {
      case "mB" -> l.amount + " mB";
      case "water" -> l.amount + "%";
      case "tool" -> "Tool";
      default -> "×" + l.amount;
    };
  }

  static ItemStack option(Line line) {
    return line.options.get(variants.getOrDefault(line, 0));
  }

  static boolean ready(Line l) {
    int held = have(l);
    return switch (l.unit) {
      case "mB" -> held * 1000 >= l.amount;
      case "water" -> held * 50 >= l.amount;
      default -> held >= l.amount;
    };
  }

  static void centered(Ink g, String text, int b, int color) {
    label(g, text, (WIDTH - mc().font.width(text)) / 2, b, 114, color);
  }

  static void pageArrow(Ink g, int a, boolean right, int color) {
    int s = right ? 1 : -1;
    rect(g, a - (right ? 5 : 1), 190, 7, 3, color);
    for (int i = 0; i < 5; i++) rect(g, a + s * i, 187 + i, 1, 9 - 2 * i, color);
  }

  static boolean inHand() {
    return mc().screen == null || mc().screen instanceof TicketFocus;
  }

  static int pageCount() {
    return orders.size() + (inHand() ? notes.size() : 0);
  }

  static Sheet current() {
    if (inHand() && !notes.isEmpty() && (letter >= 0 || orders.isEmpty())) {
      int i = Math.max(0, letter);
      return new Sheet(notes.get(i), null, orders.size() + i + 1, 0, null, Map.of());
    }
    int number = 0;
    if (page != null) {
      long seq = orders.get(id).sequence;
      number = 1;
      for (var order : orders.values()) if (order.sequence < seq) number++;
    }
    return new Sheet(orders.get(id), page, number, offset, parentPage(), variants);
  }

  static void header(Ink g, Sheet view, int mx, int my, List<Component> hover) {
    var o = view.order;
    if (o.hearts >= 0) {
      g.start(15);
      if (g.printer() == null || o.hearts != Regulars.FAVORITE) Friendship.hearts(g, 48, 12, o.hearts);
      var hearts = g.hint(15, mx >= 45 && mx <= 99 && my >= 9 && my < 21, hover);
      if (hearts != null)
        hearts.add(
            o.hearts == Regulars.FAVORITE
                ? Friendship.rank(o.hearts)
                : Component.literal("Friendship  " + o.hearts + " / 5"));
      g.end();
    }
    String number = (o.serial < 10 ? "00" : o.serial < 100 ? "0" : "") + o.serial;
    var font = mc().font;
    int prefix = font.width("No.") + 3;
    int serialWidth = prefix + font.width(number);
    int nameOffset = serialWidth + (small() ? 25 : 9);
    String guest = fit(o.guest, WIDTH - 24 - nameOffset);
    int left = (WIDTH - nameOffset - font.width(guest)) / 2;
    int end = left + serialWidth;
    int base = small() ? 25 : 24;
    g.start(base + 5);
    g.print("No.", left, base + 3, BROWN);
    g.print(number, left + prefix, base + 3, 0xff9c3929);
    rect(g, end + 4, base + 1, 1, 10, 0xffccb187);
    if (small()) g.icon(o.main.stack, end + 7, base - 2, 16);
    g.print(guest, left + nameOffset, base + 3, INK);
    var title = g.hint(30, my >= 21 && my < 40, hover);
    if (g.held() && !guest.equals(o.guest) && title != null) {
      title.add(Component.literal(o.guest));
    }
    if (!g.held()) {
      int accent = mx >= 115 && my < 22 ? RUST : BROWN;
      rect(g, 121, 15, 8, 2, accent);
      if (small()) rect(g, 124, 12, 2, 8, accent);
      if (mx >= 115 && my < 22)
        hover.add(Component.literal(small() ? "Unfold ticket" : "Fold ticket"));
      else if (my >= 21 && my < 40 && mx >= 0)
        hover.add(Component.literal(o.guest + "  •  Drag to move"));
    }
    g.end();
  }

  static void paint(Ink g, Sheet view, float stop, int mx, int my, List<Component> hover) {
    if (view.order == null) {
      g.icon(new ItemStack(Items.FEATHER), 64, 70, 16);
      centered(g, "No open orders", 96, INK);
      centered(g, "Accept an order", 119, BROWN);
      centered(g, "to fill a ticket.", 130, BROWN);
      return;
    }
    if (stop < 38) return;
    header(g, view, mx, my, hover);
    if (small() || stop < 64) return;
    var sheet = view.page;
    var font = mc().font;
    if (!view.order.note.isEmpty()) {
      note(g, view.order, stop);
      footer(g, view, stop, mx, my);
      return;
    }
    g.start(51);
    int icon = view.parent == null ? 14 : 20;
    if (view.parent != null) arrow(g, 17, 48, false, RUST);
    g.icon(sheet.stack, icon, 41, 20);
    int tx = icon + 23;
    int room = WIDTH - tx - 13;
    String qty = sheet.count + "× ";
    String full = qty + sheet.stack.getHoverName().getString();
    if (font.width(full) <= room) label(g, full, tx, 47, room, INK);
    else {
      String head = font.plainSubstrByWidth(full, room);
      int split = head.lastIndexOf(' ');
      if (split <= qty.length()) split = head.length();
      label(g, full.substring(0, split), tx, 42, room, INK);
      label(g, full.substring(split).strip(), tx, 52, room, INK);
    }
    var dish = g.hint(51, my >= 40 && my < 64, hover);
    if (dish != null)
      dish.add(
          Component.literal(
              view.parent == null
                  ? full
                  : "Back to " + view.parent.stack.getHoverName().getString()));
    g.end();
    if (stop < 75) return;
    g.start(69);
    for (int i = 14; i < 130; i += 5) rect(g, i, 63, 3, 1, 0xffcaab7a);
    if (sheet.crop != null) {
      g.end();
      sheet.crop.paint(g, stop, view.offset, my, hover);
      footer(g, view, stop, mx, my);
      return;
    }
    boolean more = sheet.rows.size() > SHOWN;
    String station = sheet.station.isEmpty() ? "Order" : sheet.station;
    label(g, station, 14, 67, more ? 83 : 116, RUST);
    if (more) {
      String range = (view.offset + 1) + "–" + (view.offset + SHOWN) + "/" + sheet.rows.size();
      label(g, range, 130 - font.width(range), 67, 40, BROWN);
      var rangeTip = g.hint(69, my >= 64 && my < START, hover);
      if (rangeTip != null) rangeTip.add(Component.literal(station + "  •  Scroll for more"));
    }
    g.end();
    if (sheet.source != null) {
      sheet.source.paint(g, stop, my, hover);
      footer(g, view, stop, mx, my);
      return;
    }
    for (int i = 0; i < SHOWN; i++) {
      int top = START + i * ROW;
      if (stop < top + 15) break;
      g.start(top + 9);
      if (i > 0) rect(g, 14, top, 116, 1, 0xffe7d7b2);
      if (i + view.offset >= sheet.rows.size()) {
        if (i == 0) label(g, "Serve directly", 15, top + 6, 115, BROWN);
        g.end();
        continue;
      }
      var line = sheet.rows.get(i + view.offset);
      boolean hit = rowAt(my) == i;
      int variant = view.variants.getOrDefault(line, 0);
      var stack = line.options.get(variant);
      if (hit) rect(g, 13, top + 1, 118, ROW - 1, 0xffefdbab);
      g.icon(stack, 14, top + 1, 16);
      String amount = unit(line);
      int at = 130 - font.width(amount);
      String name = line.unit.equals("water") ? "Water" : stack.getHoverName().getString();
      if (line.unit.equals("mB") && name.endsWith(" Bucket"))
        name = name.substring(0, name.length() - 7);
      boolean expand = line.step(stack) != null;
      int width = at - 35 - (expand ? 6 : 0);
      label(g, name, 32, top + 6, width, INK);
      if (expand) arrow(g, 34 + Math.min(width, font.width(name)), top + 6, true, BROWN);
      label(g, amount, at, top + 6, WIDTH - at, ready(line) ? GREEN : BROWN);
      var details = g.hint(top, hit, hover);
      if (details != null) ingredientTips(details, line, stack, name, amount, expand, width);
      g.end();
    }
    footer(g, view, stop, mx, my);
  }

  static void note(Ink g, Order order, float stop) {
    var font = mc().font;
    g.start(50);
    g.icon(order.main.stack, 14, 41, 16);
    label(g, Component.translatable("wayfare.noteFrom").getString(), 34, 46, 96, RUST);
    g.end();
    String text = Component.translatable(order.note).getString();
    int y = 66;
    while (!text.isEmpty() && y < 157 && stop > y + 9) {
      String segment = font.plainSubstrByWidth(text, 116);
      if (segment.isEmpty()) break;
      int space = segment.lastIndexOf(' ');
      if (segment.length() < text.length() && text.charAt(segment.length()) != ' ' && space > 0)
        segment = segment.substring(0, space);
      g.start(y + 4);
      g.print(segment, 14, y, INK);
      g.end();
      y += 12;
      text = text.substring(segment.length()).stripLeading();
    }
    if (stop < 179) return;
    g.start(170);
    String sign = fit("– " + order.guest, 111);
    g.print(sign, 129 - font.width(sign), 166, BROWN);
    g.end();
  }

  static void footer(Ink g, Sheet view, float stop, int mx, int my) {
    if (stop < 197) return;
    g.start(192);
    rect(g, 14, FOOT, 116, 1, 0xffceb587);
    centered(g, view.number + " / " + pageCount(), 188, INK);
    int hot = arrowAt(mx, my);
    for (int i = 0; i < 2; i++) {
      boolean right = i == 1;
      int color = pageCount() == 1 ? 0xffc4a67b : hot == (right ? 1 : -1) ? RUST : INK;
      pageArrow(g, right ? 103 : 41, right, color);
    }
    g.end();
  }

  static void ingredientTips(List<Component> hover, Line line, ItemStack stack, String name,
      String amount, boolean expand, int width) {
    if (!expand && line.options.size() <= 1 && mc().font.width(name) <= width) return;
    hover.add(Component.literal(name + "  " + amount));
    if (expand)
      hover.add(Component.literal(line.step(stack).crop != null ? "Click to see where it grows"
              : "Click for " + line.step(stack).station)
          .withStyle(net.minecraft.ChatFormatting.YELLOW));
    if (line.options.size() > 1) {
      hover.add(Component.literal("Right-click for alternatives")
          .withStyle(net.minecraft.ChatFormatting.GRAY));
      for (var alt : line.options.stream().limit(5).toList())
        if (alt != stack)
          hover.add(Component.literal("• " + alt.getHoverName().getString())
              .withStyle(net.minecraft.ChatFormatting.GRAY));
    }
  }

  static float crease() {
    float progress = Math.min(1, (net.minecraft.Util.getMillis() - turned) / (float) TURN);
    if (progress >= 1 && !pulling) former = null;
    float f = pulling ? lift : progress;
    if (direction < 0) f = 1 - f;
    return 216 - 244 * f * f * (3 - 2 * f);
  }

  static void render(GuiGraphics g, Screen s, int mx, int my) {
    layout(s);
    if (pad == null) {
      if (surface != null && inside(mx, my) && !dragging && former == null)
        tooltip(g, s, mx, my, tips, x, x + w);
      return;
    }
    var hover = new ArrayList<Component>();
    var ink = new GuiInk(g);
    float crease = crease();
    var now = current();
    pad.begin(g);
    pad.shadow(g);
    boolean over = inside(mx, my) && !dragging && former == null;
    if (former == null || small()) {
      pad.layer(g, PadModel.LEAF, pad.h, 3, 255);
      g.pose().translate(0, 0, 4);
      paint(ink, now, 216, over ? (int) pad.toX(mx, my) : -1, over ? (int) pad.toY(my) : -1, hover);
      g.pose().translate(0, 0, -4);
    } else {
      pad.layer(g, PadModel.LEAF, 216, 3, 255);
      g.pose().pushPose();
      g.pose().translate(0, 0, 4);
      paint(ink, direction > 0 ? now : former, 216, -1, -1, hover);
      g.pose().popPose();
      if (crease > 10) {
        pad.layer(g, PadModel.LEAF, crease, 223, 255);
        g.pose().pushPose();
        g.pose().translate(0, 0, 224);
        paint(ink, direction > 0 ? former : now, crease, -1, -1, hover);
        g.pose().popPose();
      }
      pad.roll(g, crease);
    }
    pad.end(g);
    tooltip(g, s, mx, my, hover, x, x + w);
  }

  static void tooltip(GuiGraphics g, Screen s, int mx, int my, List<Component> hover,
      int left, int right) {
    if (!hover.isEmpty()) {
      g.pose().pushPose();
      g.pose().translate(0, 0, 540);
      int size = hover.stream().mapToInt(mc().font::width).max().orElse(0);
      int anchor = right + size + 22 < s.width ? right : left > size + 24 ? left - size - 22 : mx;
      g.renderComponentTooltip(mc().font, hover, anchor, my);
      g.pose().popPose();
    }
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public static void draw(ScreenEvent.Render.Post e) {
    if (visible(e.getScreen()))
      render(e.getGuiGraphics(), e.getScreen(), e.getMouseX(), e.getMouseY());
  }

  static void scroll(int amount) {
    if (page != null)
      offset = Math.clamp(offset + amount, 0, Math.max(0, page.rows.size() - SHOWN));
  }

  static void cycle(int amount) {
    if (pageCount() < 2 || pulling) return;
    var keys = ids();
    var sheet = current();
    var old = new Sheet(sheet.order, sheet.page, sheet.number, sheet.offset, sheet.parent,
        new IdentityHashMap<>(sheet.variants));
    int index = Math.floorMod(sheet.number - 1 + amount, pageCount());
    if (index < keys.size()) select(keys.get(index));
    else letter = index - keys.size();
    if (!small()) {
      former = old;
      direction = amount;
      turned = net.minecraft.Util.getMillis();
    }
    PaperSounds.turn();
  }

  @SubscribeEvent(priority = EventPriority.HIGHEST)
  public static void wheel(ScreenEvent.MouseScrolled.Pre e) {
    if (!visible(e.getScreen())) return;
    layout(e.getScreen());
    if (!inside(e.getMouseX(), e.getMouseY())) return;
    browseWheel(point(e.getMouseX(), e.getMouseY()).y, e.getScrollDeltaY());
    e.setCanceled(true);
  }

  static void browseWheel(float v, double amount) {
    if (amount == 0) return;
    if (inHand() && (letter >= 0 || page == null)) {
      cycle(amount < 0 ? 1 : -1);
      return;
    }
    if (page == null) return;
    int delta = amount < 0 ? 1 : -1;
    if (!small() && v >= 64 && v < FOOT && page.crop != null) {
      if (former == null) offset = page.crop.move(offset, v, delta, true);
    } else if (!small() && v >= 64 && v < FOOT && page.rows.size() > SHOWN) scroll(delta);
    else cycle(delta);
  }

  static int arrowAt(float u, float v) {
    if (v < FOOT || v >= 205) return 0;
    if (u >= 14 && u < 58) return -1;
    if (u >= 86 && u < 130) return 1;
    return 0;
  }

  @SubscribeEvent(priority = EventPriority.HIGHEST)
  public static void click(ScreenEvent.MouseButtonPressed.Pre e) {
    if (!visible(e.getScreen())) return;
    layout(e.getScreen());
    double mx = e.getMouseX(), my = e.getMouseY();
    if (!inside(mx, my)) return;
    e.setCanceled(true);
    pressed = e.getButton();
    if (page == null) return;
    var p = point(mx, my);
    float u = p.x, v = p.y;
    if (pressed == 0) {
      if (u >= 115 && v < 22) {
        folded = !folded;
        former = null;
        PaperSounds.flex();
        return;
      }
      if (small() || v < 40) {
        dragging = true;
        PaperSounds.flex();
        dx = (int) mx - x;
        dy = (int) my - y;
        grabX = mx - ux * travelX;
        grabY = my - uy * travelY;
        return;
      }
    }
    if (small()) return;
    if (v >= FOOT) {
      int step = arrowAt(u, v);
      if (pressed == 0 && step != 0 && orders.size() > 1) {
        cycle(step);
        pulling = true;
        pullStart = my;
        lift = 0;
      }
      return;
    }
    recipeClick(v, pressed);
  }

  static boolean recipeClick(float v, int button) {
    if (page == null || former != null || v >= FOOT || (inHand() && letter >= 0)) return false;
    if (page.crop != null && v >= 64) {
      if (v >= SourceCard.LINK && page.crop.recipe != null)
        return button == 0 && enter(page.crop.recipe);
      if (button != 0 && button != 1) return false;
      int next = page.crop.move(offset, v, button == 0 ? 1 : -1, false);
      if (next == offset) return false;
      offset = next;
      PaperSounds.flex();
      return true;
    }
    if (v < START) {
      if (button == 0 && v >= 40 && v < 64 && !previous.isEmpty()) {
        var back = previous.pop();
        page = back.page;
        offset = back.offset;
        return true;
      }
      return false;
    }
    if (page.source != null) {
      if (button != 0 || v < SourceCard.LINK || page.source.recipe == null) return false;
      return enter(page.source.recipe);
    }
    int index = rowAt(v) + offset;
    if (index >= page.rows.size()) return false;
    var line = page.rows.get(index);
    if (button == 1 && line.options.size() > 1) {
      variants.put(line, (variants.getOrDefault(line, 0) + 1) % line.options.size());
      return true;
    }
    return button == 0 && enter(line.step(option(line)));
  }

  private static boolean enter(Page step) {
    if (step == null) return false;
    previous.push(new Bookmark(page, offset));
    page = step;
    offset = 0;
    return true;
  }

  @SubscribeEvent(priority = EventPriority.HIGHEST)
  public static void drag(ScreenEvent.MouseDragged.Pre e) {
    if (e.getScreen() != last || e.getMouseButton() != pressed) return;
    e.setCanceled(true);
    if (pulling) lift = (float) Math.clamp((pullStart - e.getMouseY()) / (h * .8), 0, 1);
    if (dragging && surface != null) {
      ux = Math.clamp((e.getMouseX() - grabX) / Math.max(1, travelX), 0, 1);
      uy = Math.clamp((e.getMouseY() - grabY) / Math.max(1, travelY), 0, 1);
    } else if (dragging) {
      ux = Math.clamp((e.getMouseX() - dx - 8) / Math.max(1, last.width - w - 20), 0, 1);
      uy = Math.clamp((e.getMouseY() - dy - topMargin) / Math.max(1, travelY), 0, 1);
      layout(last);
    }
  }

  @SubscribeEvent(priority = EventPriority.HIGHEST)
  public static void up(ScreenEvent.MouseButtonReleased.Pre e) {
    if (e.getScreen() != last || e.getButton() != pressed) return;
    if (dragging) position(true);
    if (pulling) {
      turned = net.minecraft.Util.getMillis() - Math.round(lift * TURN);
      pulling = false;
    }
    dragging = false;
    pressed = -1;
    e.setCanceled(true);
  }
}

package iron.wayfare;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.ConfigValue;

/** Client-only. Keep edits in the screen until Save, including across tab and GUI scale changes. */
@EventBusSubscriber(modid = Wayfare.ID, value = Dist.CLIENT)
public final class WayfareSettings extends Screen {
    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        var container = ModList.get().getModContainerById(Wayfare.ID).orElseThrow();
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (IConfigScreenFactory) (mod, parent) -> new WayfareSettings(parent));
    }

    private static final int PAPER = 0xfffff6df, INK = 0xff542f20, RULE = 0xffd8b989, PANEL = 0x62dfb879;
    private static final int ACCENT = 0xffaa402b, HOVER = 0xff844027, EDGE = 0xffb38b5c, MUTED = 0xff77432e;
    private static final String[] TABS = {"Visits", "Tables", "Orders", "Guests", "Village"};
    private static final int BUTTON = 18;
    private final Screen parent;
    private final List<List<Option>> pages = new ArrayList<>();
    private final Map<ConfigValue<?>, String> edits = new LinkedHashMap<>();
    private int tab, x, y, w, h, step;
    private String notice = "";
    private Button save;
    private final boolean locked;
    private record Option(ConfigValue<?> key, String label, String hint, int increment) {
        boolean toggle() { return key instanceof ModConfigSpec.BooleanValue; }
        ModConfigSpec.Range<Integer> range() { return key.getSpec().getRange(); }
        String help() {
            return hint + (toggle() ? "" : "  (" + range().getMin() + " to " + range().getMax() + ")");
        }
    }

    private static Option opt(ConfigValue<?> key, String label, String hint) {
        return new Option(key, label, hint, 1);
    }

    private static Option timer(ConfigValue<?> key, String label, String hint) {
        return new Option(key, label + " (sec)", hint, 5);
    }

    private WayfareSettings(Screen parent) {
        super(Component.literal("Wayfare"));
        this.parent = parent;
        Minecraft mc = Minecraft.getInstance();
        boolean remote = mc.level != null && (mc.getSingleplayerServer() == null
                || mc.getSingleplayerServer().isPublished());
        locked = remote;
        notice = locked ? "The host controls visits." : "Hover for details. Shift-click for steps of 10.";
        pages.add(List.of(
                opt(Wayfare.ENABLE, "Random visits", "Let travelers stop by on their own."),
                timer(Wayfare.MIN, "Shortest wait", "Minimum time between regular visit attempts."),
                timer(Wayfare.MAX, "Longest wait", "Maximum time between regular visit attempts."),
                opt(Wayfare.RETURNS, "Returning guests (%)", "Chance to check for a familiar guest first."),
                opt(Wayfare.PETS, "Talk to pets", "Start conversations with your own pets.")));
        pages.add(List.of(
                opt(Wayfare.PLACED_INTERVAL, "Bare table interval (%)", "Share of the normal wait near a bare table. Lower means more visits."),
                opt(Wayfare.SET_INTERVAL, "Set table interval (%)", "Share of the normal wait with the cloth out. 25 means a quarter of the usual wait."),
                opt(Wayfare.GROUPS, "Group visits (%)", "Base chance to bring company. Zero also disables invitations."),
                opt(Wayfare.FRIEND_GROUP_BONUS, "Friendship bonus (%)", "Extra percentage points per friendship rank.")));
        pages.add(List.of(
                timer(Wayfare.WAIT, "Base patience", "How long guests wait for food before personality and friendship adjustments."),
                opt(Wayfare.RUDE, "Anger chance (%)", "Chance a guest gets angry at a rude reply."),
                opt(Wayfare.SOCIAL, "Social visits (%)", "Chance for a Best Friend or Favorite to drop by between orders."),
                opt(Wayfare.SEASONAL, "Seasonal orders", "Let weather and the seasons influence requests.")));
        pages.add(List.of());
        pages.add(List.of(
                opt(Wayfare.FAVORS, "Offer errands", "Let villagers and guards ask for help. Existing errands stay open."),
                opt(Wayfare.ERRAND_MARKS, "Errand markers", "Show who needs help and where to return."),
                opt(Wayfare.GUARD_TALK, "Talk to guards", "Sneak and use an empty main hand to talk."),
                opt(Wayfare.GUARD_REQUESTS, "Ask guards for help", "Ask for an escort or a guard at a post."),
                opt(Wayfare.ESCORT, "Escort without Hero", "A willing guard can escort you without Hero of the Village.")));
        for (var page : pages) for (Option o : page) {
            Object value = o.key.getRaw();
            edits.put(o.key, value.toString());
        }
        original = List.copyOf(Wayfare.ROSTER.get());
        roster.addAll(original);
    }

    private final List<String> original;
    private final List<String> roster = new ArrayList<>();

    private static String id(String line) {
        String key = line.split("=", 2)[0].trim();
        return key.contains(":") ? key : "minecraft:" + key;
    }

    private boolean included(String key) {
        return roster.stream().anyMatch(s -> id(s).equals(key));
    }

    // Keep custom mobs, aliases and profile overrides from the TOML intact.
    private void change(String key) {
        if (included(key)) {
            roster.removeIf(s -> id(s).equals(key));
        } else {
            var entries = original.stream().filter(s -> id(s).equals(key)).toList();
            if (entries.isEmpty()) roster.add(key);
            else roster.addAll(entries);
        }
    }

    @Override
    protected void init() {
        w = Math.min(378, width - 16);
        h = Math.min(264, height - 10);
        step = (h - 109) / 5;
        x = (width - w) / 2;
        y = (height - h) / 2;
        int n = TABS.length;
        for (int i = 0; i < n; i++) {
            int page = i;
            int start = i * (w - 21) / n;
            button(x + 12 + start, y + 30, (i + 1) * (w - 21) / n - start - 3, TABS[i],
                    () -> tab == page, b -> { tab = page; rebuildWidgets(); });
        }
        int row = 0;
        for (Option o : pages.get(tab)) {
            int top = rowTop(row++);
            int right = x + w - 13;
            if (o.toggle()) {
                button(right - 92, top, 92, enabled(o) ? "On" : "Off", () -> enabled(o), b -> {
                    boolean on = !enabled(o);
                    edits.put(o.key, String.valueOf(on));
                    b.setMessage(Component.literal(on ? "On" : "Off"));
                }).active = !locked;
            } else {
                var field = new EditBox(font, right - 66, top + 5, 42, 11, Component.literal(o.label)) {
                    @Override public void renderWidget(GuiGraphics g, int mx, int my, float delta) {
                        if (isFocused() && !locked) {
                            super.renderWidget(g, mx, my, delta);
                        } else {
                            int center = getX() + (getWidth() - font.width(getValue())) / 2;
                            g.drawString(font, getValue(), center, getY(), valid(o) ? INK : 0xffb61717, false);
                        }
                    }
                };
                field.setBordered(false);
                field.setMaxLength(6);
                field.setFilter(s -> s.matches("-?[0-9]*"));
                field.setValue(edits.get(o.key));
                field.setResponder(s -> {
                    edits.put(o.key, s);
                    field.setTextColor(valid(o) ? 0xfffff5df : 0xffff9181);
                });
                field.setTextColor(valid(o) ? 0xfffff5df : 0xffff9181);
                field.active = !locked;
                field.setEditable(!locked);
                addRenderableWidget(field);
                for (int dir : new int[]{-1, 1}) {
                    String op = dir < 0 ? "-" : "+";
                    button(right + (dir < 0 ? -92 : -19), top, 19, op, () -> false, b -> {
                        int delta = dir * (hasShiftDown() ? 10 : o.increment);
                        int val = parse(o).orElse((Integer)o.key.getDefault());
                        field.setValue(Integer.toString(Math.clamp(val + delta, o.range().getMin(), o.range().getMax())));
                        field.moveCursorToEnd(false);
                    }).active = !locked;
                }
            }
        }
        if (tab == 3) {
            for (int i = 0; i < Visits.KINDS.size(); i++) {
                String kind = Visits.KINDS.get(i);
                String key = "minecraft:" + kind;
                String name = Component.translatable("entity.minecraft." + kind).getString();
                int col = i % 3, span = (w - 21) / 3;
                button(x + 12 + col * span, rowTop(i / 3), span - 3, name,
                        () -> included(key), b -> change(key)).active = !locked;
            }
        }
        button(x + 12, y + h - 31, 84, "Reset page", () -> false, b -> {
            for (Option o : pages.get(tab)) edits.put(o.key, o.key.getDefault().toString());
            if (tab == 3) {
                for (String kind : Visits.KINDS) {
                    String key = "minecraft:" + kind;
                    if (!included(key)) change(key);
                }
            }
            rebuildWidgets();
        }).active = !locked;
        button(x + w - 157, y + h - 31, 70, locked ? "Back" : "Cancel", () -> false, b -> onClose());
        save = button(x + w - 82, y + h - 31, 70, "Save", () -> true, b -> apply());
        save.active = !locked && error().isEmpty();
    }

    private int rowTop(int i) { return y + 53 + i * step + (step - BUTTON) / 2; }
    private boolean enabled(Option o) { return Boolean.parseBoolean(edits.get(o.key)); }
    private OptionalInt parse(Option o) {
        try { return OptionalInt.of(Integer.parseInt(edits.get(o.key))); }
        catch (NumberFormatException ex) { return OptionalInt.empty(); }
    }

    private boolean valid(Option o) {
        return o.toggle() || parse(o).stream().anyMatch(i -> o.range().test(i));
    }

    private String error() {
        for (int i = 0; i < pages.size(); i++) {
            for (Option o : pages.get(i)) {
                if (!valid(o)) return TABS[i] + " / " + o.label + "  " + o.range().getMin() + " to " + o.range().getMax();
            }
        }
        if (Integer.parseInt(edits.get(Wayfare.MIN)) > Integer.parseInt(edits.get(Wayfare.MAX)))
            return "Visits  •  The shortest wait exceeds the longest.";
        return "";
    }

    private void apply() {
        if (locked || !error().isEmpty()) return;
        try {

            edits.forEach((key, val) -> {
                if (key instanceof ModConfigSpec.IntValue number) number.set(Integer.parseInt(val));
                if (key instanceof ModConfigSpec.BooleanValue flag) flag.set(Boolean.parseBoolean(val));
            });
            if (!roster.equals(original)) Wayfare.ROSTER.set(List.copyOf(roster));
            Wayfare.SPEC.save();
            var server = minecraft.getSingleplayerServer();
            if (server != null) server.execute(() -> server.getPlayerList().getPlayers().forEach(Keepsakes::sync));
            onClose();
        } catch (Exception e) {
            com.mojang.logging.LogUtils.getLogger().error("Could not save Wayfare settings", e);
            notice = "Could not save. Check the log.";
        }
    }

    @Override public void onClose() { minecraft.setScreen(parent); }

    private Button button(int left, int top, int width, String text, BooleanSupplier selected, Button.OnPress action) {
        var b = new Button(left, top, width, BUTTON, Component.literal(text), action, narration -> narration.get()) {
            @Override protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
                boolean hot = isHoveredOrFocused() && active;
                boolean on = selected.getAsBoolean();
                int color = !active ? RULE : hot ? HOVER : on ? ACCENT : PANEL;
                int left = getX(), top = getY();
                g.fill(left, top + 1, left + getWidth(), top + BUTTON - 1, color);
                g.fill(left, top + BUTTON - 2, left + getWidth(), top + BUTTON - 1, hot || on ? INK : EDGE);
                int fg = active && (on || hot) ? 0xfffff7e4 : INK;
                g.drawString(font, getMessage(), left + (getWidth() - font.width(getMessage())) / 2, top + 5, fg, false);
            }
        };
        return addRenderableWidget(b);
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0xb8100c0c);
        var paper = Wayfare.id("textures/gui/settings.png");
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(.14f, .08f, .06f, .62f);
        g.blit(paper, x + 2, y + 3, w, h, 0f, 0f, 126, 88, 126, 88);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        g.blit(paper, x, y, w, h, 0f, 0f, 126, 88, 126, 88);
        RenderSystem.disableBlend();
        int cx = x + w / 2;
        for (int side : new int[]{-1, 1}) {
            int a = cx + side * 52;
            g.fill(Math.min(a, cx + side * (w / 2 - 15)), y + 15,
                    Math.max(a, cx + side * (w / 2 - 15)), y + 16, RULE);
            int heart = cx + side * 44;
            g.fill(heart - 3, y + 12, heart - 1, y + 13, ACCENT);
            g.fill(heart + 1, y + 12, heart + 3, y + 13, ACCENT);
            for (int d = 0; d < 4; d++) g.fill(heart - 3 + d, y + 13 + d, heart + 4 - d, y + 14 + d, ACCENT);
        }
        g.pose().pushPose();
        g.pose().translate(cx, y + 9, 0);
        g.pose().scale(1.5f, 1.5f, 1f);
        g.drawString(font, title, -font.width(title) / 2, 0, INK, false);
        g.pose().popPose();
        int row = 0;
        for (Option o : pages.get(tab)) {
            int top = rowTop(row++);
            int right = x + w - 13;
            boolean over = mx >= x + 12 && mx < right && my >= top - 2 && my < top + BUTTON + 2;
            if (over) {
                g.fill(x + 10, top - 2, right + 2, top + BUTTON + 2, PANEL);
                if (mx < right - 94) setTooltipForNextRenderPass(font.split(Component.literal(o.help()), Math.min(215, width - 14)));
            }
            if (row != 1) {
                int line = top - (step - BUTTON) / 2;
                for (int i = x + 13; i < right - 3; i += 8) g.fill(i, line, i + 4, line + 1, RULE);
            }
            g.drawString(font, o.label, x + 16, top + 5, INK, false);
            if (!o.toggle()) {
                g.fill(right - 71, top, right - 21, top + BUTTON, EDGE);
                boolean editing = getFocused() instanceof EditBox edit && edit.getY() == top + 5;
                g.fill(right - 70, top + 1, right - 22, top + BUTTON - 1, editing ? 0xff342629 : PAPER);
            }
        }
        String problem = error();
        save.active = !locked && problem.isEmpty();
        String hint = problem.isEmpty() ? notice : problem;
        if (tab == 3 && !locked && problem.isEmpty()) hint = "Red buttons mark welcome guests.";
        g.drawString(font, hint, cx - font.width(hint) / 2, y + h - 46,
                problem.isEmpty() ? MUTED : 0xffb61717, false);
    }
}

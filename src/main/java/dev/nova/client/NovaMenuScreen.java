package dev.nova.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.*;

/**
 * Lunar-style tile menu, opened in game with Right Shift. Tabs (HUD / RENDER / UTILITY), 12 tiles per page.
 * Clicks and keys are read straight from GLFW so the same code works on every Minecraft version.
 */
public class NovaMenuScreen extends Screen {
    private record Hit(int x, int y, int w, int h, Runnable run) {
        boolean in(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private static final int BG = 0xF0101216, TILE = 0xFF181B20, BTN = 0xFF23272E, ORANGE = 0xFFE8801F,
            GREEN = 0xFF2FA862, RED = 0xFFD23A4A, MUTED = 0xFF8A9099;
    private static Mods.Cat tab = Mods.Cat.HUD;
    private static int page = 0;
    private List<Hit> hits = new ArrayList<>(), next = new ArrayList<>();
    private boolean lmbWas = true, rsWas = true; // true = ignore the press that opened the menu

    public NovaMenuScreen() { super(Text.literal("Nova Client")); }

    @Override public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        ctx.fill(0, 0, width, height, 0xA0000000);
    }

    private static int lighten(int c, boolean hover) {
        if (!hover) return c;
        int r = Math.min(255, ((c >> 16) & 255) + 22), g = Math.min(255, ((c >> 8) & 255) + 22), b = Math.min(255, (c & 255) + 22);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private void button(DrawContext ctx, int x, int y, int w, int h, int color, String label, int textColor,
                        int mx, int my, Runnable run) {
        Hit hit = new Hit(x, y, w, h, run);
        ctx.fill(x, y, x + w, y + h, lighten(color, run != null && hit.in(mx, my)));
        String s = textRenderer.trimToWidth(label, w - 4);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(s), x + w / 2, y + (h - 8) / 2, textColor);
        if (run != null) next.add(hit);
    }

    private void poll(int mx, int my) {
        long win = MinecraftClient.getInstance().getWindow().getHandle();
        boolean lmb = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean rs = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
        if (lmb && !lmbWas) {
            for (Hit h : hits) if (h.in(mx, my)) { h.run().run(); break; }
        }
        if (rs && !rsWas) { close(); return; }
        lmbWas = lmb;
        rsWas = rs;
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        poll(mx, my);
        if (client == null || client.currentScreen != this) return;
        renderBackground(ctx, mx, my, delta);
        next = new ArrayList<>();

        List<Mods.M> tiles = new ArrayList<>();
        for (Mods.M m : Mods.ALL) if (m.cat == tab) tiles.add(m);
        int perPage = 12, pages = Math.max(1, (tiles.size() + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);

        int cols = 4, tw = Math.min(100, (width - 50) / cols), th = 52, gap = 6, pad = 10;
        int pw = cols * tw + (cols - 1) * gap + 2 * pad, ph = 30 + 22 + 3 * (th + gap) + 26;
        int px = (width - pw) / 2, py = (height - ph) / 2;
        ctx.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, 0xFF2A2E35);
        ctx.fill(px, py, px + pw, py + ph, BG);

        // header
        ctx.drawTextWithShadow(textRenderer, "\u25C6", px + pad, py + 11, ORANGE);
        ctx.drawTextWithShadow(textRenderer, "NOVA", px + pad + 12, py + 11, 0xFFFFFFFF);
        ctx.drawTextWithShadow(textRenderer, "CLIENT", px + pad + 44, py + 11, MUTED);
        button(ctx, px + pw - pad - 18, py + 7, 18, 16, BTN, "x", 0xFFFFFFFF, mx, my, this::close);

        // tabs
        int tx = px + pad;
        for (Mods.Cat c : Mods.Cat.values()) {
            boolean sel = c == tab;
            button(ctx, tx, py + 30, 70, 16, sel ? 0xFF3B82F6 : BTN, c.name(), sel ? 0xFFFFFFFF : 0xFFB0B6BF, mx, my,
                    () -> { tab = c; page = 0; });
            tx += 74;
        }

        // tiles
        for (int i = page * perPage; i < Math.min(tiles.size(), (page + 1) * perPage); i++) {
            Mods.M m = tiles.get(i);
            int k = i - page * perPage;
            int x = px + pad + (k % cols) * (tw + gap), y = py + 52 + (k / cols) * (th + gap);
            ctx.fill(x, y, x + tw, y + th, TILE);
            ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(textRenderer.trimToWidth(m.name, tw - 6)), x + tw / 2, y + 5, 0xFFC9CED6);

            boolean skin = m.name.equals("Skin Changer");
            String opt = skin ? "OPTIONS" : m.name.equals("Waypoints") ? "ADD HERE" : m.optText();
            Runnable optRun = skin ? () -> client.setScreen(new SkinScreen(this))
                    : m.name.equals("Waypoints") ? () -> Features.addWaypoint(client) : m::cycle;
            if (opt != null) button(ctx, x + 6, y + 19, tw - 12, 13, BTN, opt, 0xFFD0D4DA, mx, my, optRun);
            else button(ctx, x + 6, y + 19, tw - 12, 13, 0xFF1D2025, "-", 0xFF4B515A, mx, my, null);

            boolean on = skin ? NovaConfig.skinEnabled : m.on();
            button(ctx, x + 6, y + 34, tw - 12, 14, on ? GREEN : RED, on ? "ENABLED" : "DISABLED", 0xFFFFFFFF, mx, my, () -> {
                if (skin) { NovaConfig.skinEnabled = !NovaConfig.skinEnabled; NovaConfig.save(); }
                else m.toggle();
            });
        }

        // footer: page arrows + key hints
        int fy = py + ph - 20;
        if (pages > 1) {
            button(ctx, px + pad, fy, 16, 14, BTN, "<", 0xFFFFFFFF, mx, my, () -> page = (page + pages - 1) % pages);
            button(ctx, px + pad + 38, fy, 16, 14, BTN, ">", 0xFFFFFFFF, mx, my, () -> page = (page + 1) % pages);
            ctx.drawCenteredTextWithShadow(textRenderer, Text.literal((page + 1) + "/" + pages), px + pad + 27, fy + 3, MUTED);
        }
        ctx.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Zoom: C   Freelook: Alt   Waypoint: B add / N clear   Close: Right Shift"),
                px + pw / 2 + 24, fy + 3, MUTED);
        hits = next;
    }
}

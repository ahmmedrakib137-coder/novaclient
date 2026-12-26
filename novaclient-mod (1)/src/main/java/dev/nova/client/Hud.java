package dev.nova.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Draws every HUD module. Only plain fill / text calls, so it is the same on all versions. */
public final class Hud {
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
    private static final String[] ARROWS = {"^", "/>", ">", "\\>", "v", "<\\", "<", "</"};
    private static final String[] COMPASS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

    private static void box(DrawContext c, TextRenderer tr, int x, int y, String s) {
        c.fill(x - 3, y - 2, x + tr.getWidth(s) + 3, y + 10, 0x66000000);
        c.drawTextWithShadow(tr, s, x, y, 0xFFFFFFFF);
    }

    private static String mmss(int sec) { return (sec / 60) + ":" + String.format("%02d", sec % 60); }

    public static void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || mc.options.hudHidden) return;
        TextRenderer tr = mc.textRenderer;
        int W = ctx.getScaledWindowWidth(), H = ctx.getScaledWindowHeight();
        var p = mc.player;

        // ---- left column: text modules ----
        List<String> L = new ArrayList<>();
        if (Mods.on("FPS")) L.add(mc.getCurrentFps() + " FPS");
        if (Mods.on("CPS")) L.add(Features.LEFT.size() + " | " + Features.RIGHT.size() + " CPS");
        if (Mods.on("Coordinates")) L.add(String.format("XYZ %.1f %.1f %.1f", p.getX(), p.getY(), p.getZ()));
        if (Mods.on("Ping")) {
            PlayerListEntry e = mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(p.getUuid());
            L.add("Ping " + (e == null ? "-" : e.getLatency() + " ms"));
        }
        if (Mods.on("Clock"))
            L.add(LocalTime.now().format(DateTimeFormatter.ofPattern(Mods.opt("Clock") == 0 ? "HH:mm" : "hh:mm a")));
        if (Mods.on("Direction")) {
            float yaw = MathHelper.wrapDegrees(p.getYaw());
            String face = COMPASS[Math.floorMod(Math.round((yaw + 180f) / 45f), 8)];
            L.add(face + " (" + Math.round(yaw) + ")");
        }
        if (Mods.on("Speed")) L.add(String.format("%.1f b/s", Features.speed));
        if (Mods.on("Combo Counter")) L.add("Combo " + Features.combo);
        if (Mods.on("Memory")) {
            Runtime r = Runtime.getRuntime();
            L.add("Mem " + (r.totalMemory() - r.freeMemory()) / 1048576 + "/" + r.maxMemory() / 1048576 + " MB");
        }
        if (Mods.on("Server TPS")) L.add(Mods.on("Time Changer") ? "TPS --" : String.format("TPS %.1f", Features.tps));
        if (Mods.on("Saturation")) L.add(String.format("Saturation %.1f", p.getHungerManager().getSaturationLevel()));
        if (Mods.on("Day Counter")) L.add("Day " + (mc.world.getTimeOfDay() / 24000L));

        int y = 4;
        for (String s : L) { box(ctx, tr, 6, y, s); y += 13; }

        // ---- waypoints (nearest 4 in this dimension) ----
        if (Mods.on("Waypoints") && !NovaConfig.WAYPOINTS.isEmpty()) {
            String dim = mc.world.getRegistryKey().getValue().toString();
            List<NovaConfig.Waypoint> near = new ArrayList<>();
            for (NovaConfig.Waypoint w : NovaConfig.WAYPOINTS) if (w.dim().equals(dim)) near.add(w);
            near.sort(Comparator.comparingDouble(w -> Math.pow(w.x() - p.getX(), 2) + Math.pow(w.z() - p.getZ(), 2)));
            y += 4;
            for (int i = 0; i < Math.min(4, near.size()); i++) {
                NovaConfig.Waypoint w = near.get(i);
                double dx = w.x() - p.getX(), dz = w.z() - p.getZ();
                float rel = MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(-dx, dz)) - p.getYaw());
                String arrow = ARROWS[Math.floorMod(Math.round(rel / 45f), 8)];
                box(ctx, tr, 6, y, arrow + " " + w.name() + "  " + Math.round(Math.sqrt(dx * dx + dz * dz)) + "m");
                y += 13;
            }
        }

        // ---- primed TNT timers ----
        if (Mods.on("TNT Timer")) {
            List<TntEntity> tnt = new ArrayList<>();
            for (Entity e : mc.world.getEntities()) if (e instanceof TntEntity t) tnt.add(t);
            tnt.sort(Comparator.comparingDouble(t -> t.squaredDistanceTo(p)));
            y += 4;
            for (int i = 0; i < Math.min(3, tnt.size()); i++) {
                TntEntity t = tnt.get(i);
                box(ctx, tr, 6, y, String.format("TNT %.1fs  %dm", t.getFuse() / 20.0, Math.round(Math.sqrt(t.squaredDistanceTo(p)))));
                y += 13;
            }
        }

        // ---- right column: potion effects ----
        if (Mods.on("Potion HUD")) {
            int ry = 4;
            for (StatusEffectInstance e : p.getStatusEffects()) {
                if (Mods.on("Fullbright") && e.getEffectType().equals(StatusEffects.NIGHT_VISION)) continue;
                String s = e.getEffectType().value().getName().getString() + " " + ROMAN[Math.min(e.getAmplifier(), 9)]
                        + "  " + (e.isInfinite() ? "inf" : mmss(e.getDuration() / 20));
                box(ctx, tr, W - 6 - tr.getWidth(s), ry, s);
                ry += 13;
            }
        }

        // ---- armor ----
        if (Mods.on("Armor HUD")) {
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            int ax = W - 56, ay = H - 4 * 18 - 8;
            for (int i = 0; i < 4; i++) {
                ItemStack st = p.getEquippedStack(slots[i]);
                if (st.isEmpty()) continue;
                ctx.drawItem(st, ax, ay + i * 18);
                if (st.isDamageable()) {
                    int left = st.getMaxDamage() - st.getDamage();
                    float f = left / (float) st.getMaxDamage();
                    int col = f > 0.5f ? 0xFF55FF55 : f > 0.2f ? 0xFFFFFF55 : 0xFFFF5555;
                    ctx.drawTextWithShadow(tr, String.valueOf(left), ax + 20, ay + i * 18 + 4, col);
                }
            }
        }

        // ---- keystrokes ----
        if (Mods.on("Keystrokes")) {
            int kx = 6, ky = H - 86;
            key(ctx, tr, kx + 20, ky, 18, 18, "W", mc.options.forwardKey.isPressed());
            key(ctx, tr, kx, ky + 20, 18, 18, "A", mc.options.leftKey.isPressed());
            key(ctx, tr, kx + 20, ky + 20, 18, 18, "S", mc.options.backKey.isPressed());
            key(ctx, tr, kx + 40, ky + 20, 18, 18, "D", mc.options.rightKey.isPressed());
            key(ctx, tr, kx, ky + 40, 29, 18, "LMB", mc.options.attackKey.isPressed());
            key(ctx, tr, kx + 31, ky + 40, 27, 18, "RMB", mc.options.useKey.isPressed());
            key(ctx, tr, kx, ky + 60, 58, 14, "SPACE", mc.options.jumpKey.isPressed());
        }

        // ---- custom crosshair ----
        if (Mods.on("Crosshair") && mc.options.getPerspective().isFirstPerson()) {
            int cx = W / 2, cy = H / 2, c = 0xFFFFFFFF, st = Mods.opt("Crosshair");
            if (st == 1) ctx.fill(cx - 1, cy - 1, cx + 2, cy + 2, c);
            else {
                int gap = st == 2 ? 3 : 0, len = 5;
                ctx.fill(cx - gap - len, cy, cx - gap, cy + 1, c);
                ctx.fill(cx + gap + 1, cy, cx + gap + len + 1, cy + 1, c);
                ctx.fill(cx, cy - gap - len, cx + 1, cy - gap, c);
                ctx.fill(cx, cy + gap + 1, cx + 1, cy + gap + len + 1, c);
            }
        }

        // ---- health of the entity you look at ----
        if (Mods.on("Damage Indicator") && mc.targetedEntity instanceof LivingEntity le && le.isAlive()) {
            float f = MathHelper.clamp(le.getHealth() / le.getMaxHealth(), 0f, 1f);
            int col = f > 0.5f ? 0xFF55FF55 : f > 0.25f ? 0xFFFFFF55 : 0xFFFF5555;
            ctx.drawCenteredTextWithShadow(tr, Text.literal(String.format("%.1f / %.1f HP", le.getHealth(), le.getMaxHealth())),
                    W / 2, H / 2 + 12, col);
        }

        Notify.render(ctx, W);
    }

    private static void key(DrawContext c, TextRenderer tr, int x, int y, int w, int h, String s, boolean down) {
        c.fill(x, y, x + w, y + h, down ? 0xAAFFFFFF : 0x66000000);
        c.drawCenteredTextWithShadow(tr, Text.literal(s), x + w / 2, y + (h - 8) / 2 + 1, down ? 0xFF000000 : 0xFFFFFFFF);
    }
}

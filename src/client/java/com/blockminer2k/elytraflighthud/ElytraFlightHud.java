package com.blockminer2k.elytraflighthud;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

public final class ElytraFlightHud implements ClientModInitializer {
    private static final String MOD_ID = "elytra-flight-hud";
    private static final int GREEN = 0xFF75FFB2;
    private static final int BRIGHT = 0xFFD8FFE8;
    private static final int DIM = 0xFF38A879;
    private static final int PANEL = 0xB9081714;
    private static final int GRID = 0xB833765B;

    private static boolean enabled = true;
    private static KeyMapping toggleKey;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.elytra-flight-hud.toggle",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_U,
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "general"))
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.consumeClick()) {
                enabled = !enabled;
                if (client.player != null) {
                    client.player.sendSystemMessage(Component.literal("A-10 FLIGHT HUD " + (enabled ? "ONLINE" : "OFFLINE")));
                }
            }
        });

        HudElementRegistry.attachElementAfter(
                VanillaHudElements.MISC_OVERLAYS,
                Identifier.fromNamespaceAndPath(MOD_ID, "flight_hud"),
                ElytraFlightHud::render
        );
    }

    private static void render(GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled || mc.player == null || !mc.player.isFallFlying()) return;

        var player = mc.player;
        int w = g.guiWidth();
        int h = g.guiHeight();
        int cx = w / 2;
        int cy = h / 2;

        Vec3 velocity = player.getDeltaMovement();
        double horizontal = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        double speedKph = velocity.length() * 72.0;
        double verticalKph = velocity.y * 72.0;
        int altitude = Mth.floor(player.getY());
        float heading = (player.getYRot() % 360.0f + 360.0f) % 360.0f;
        float[] attitude = readCameraAttitude(mc);
        float pitch = attitude[0];
        float roll = attitude[1];

        int clearance = groundClearance(mc, player.blockPosition().getX(), player.blockPosition().getY(), player.blockPosition().getZ());
        int rockets = countRockets(player);
        int durability = elytraDurability(player);

        drawTopNavigation(g, mc, w, heading);
        drawBankScale(g, mc, cx, 40, roll);
        drawSideTape(g, mc, 12, cy - 62, "IAS", (int) Math.round(speedKph), "KM/H", true);
        drawSideTape(g, mc, w - 84, cy - 62, "ALT", altitude, "M", false);
        drawAttitude(g, mc, cx, cy, pitch, roll);

        int bottomY = h - 70;
        int panelHalf = 137;
        g.fill(cx - panelHalf, bottomY, cx + panelHalf, bottomY + 20, PANEL);
        g.fill(cx - panelHalf, bottomY, cx + panelHalf, bottomY + 1, DIM);
        text(g, mc, "V/S", cx - 126, bottomY + 6, DIM);
        text(g, mc, String.format(Locale.ROOT, "%+04.0f", verticalKph), cx - 101, bottomY + 6, BRIGHT);
        text(g, mc, "HDG", cx - 43, bottomY + 6, DIM);
        text(g, mc, String.format(Locale.ROOT, "%03.0f°", heading), cx - 14, bottomY + 6, BRIGHT);
        text(g, mc, "AGL", cx + 45, bottomY + 6, DIM);
        text(g, mc, clearance < 0 ? "---" : clearance + "M", cx + 73, bottomY + 6, BRIGHT);
        text(g, mc, "W", cx + 112, bottomY + 6, DIM);
        text(g, mc, durability < 0 ? "--" : durability + "%", cx + 125, bottomY + 6, BRIGHT);

        // Pitch readout sits beside the crosshair, clear of the centre marker.
        g.fill(cx + 34, cy - 8, cx + 104, cy + 7, PANEL);
        text(g, mc, String.format(Locale.ROOT, "P %+.0f°", pitch), cx + 40, cy - 4, GREEN);

        if (clearance >= 0 && clearance < 18) {
            g.fill(cx - 57, cy + 74, cx + 57, cy + 89, 0xD9A82018);
            g.centeredText(mc.font, "PULL UP", cx, cy + 77, 0xFFFFE6D8);
        }
        if (rockets >= 0) {
            text(g, mc, "RKT " + rockets, 12, h - 16, DIM);
        }
    }

    private static void drawTopNavigation(GuiGraphicsExtractor g, Minecraft mc, int w, float heading) {
        int width = Math.min(380, w - 24);
        int left = (w - width) / 2;
        int top = 7;
        int height = 32;
        int tapeCenter = w / 2;

        g.fill(left, top, left + width, top + height, PANEL);
        g.fill(left, top, left + width, top + 1, GREEN);
        g.fill(left, top + height - 1, left + width, top + height, GRID);

        // A continuously scrolling compass tape. Fractional heading is retained,
        // so ticks and labels slide instead of jumping between integer headings.
        int firstTick = (int) Math.floor((heading - 65.0f) / 5.0f) * 5;
        for (int degree = firstTick; degree <= heading + 65.0f; degree += 5) {
            int compassDegree = Math.floorMod(degree, 360);
            float delta = Mth.wrapDegrees(degree - heading);
            int x = tapeCenter + Math.round(delta * 2.45f);
            if (x < left + 5 || x > left + width - 5) continue;

            boolean cardinal = compassDegree % 90 == 0;
            boolean major = compassDegree % 30 == 0;
            int tickHeight = cardinal ? 9 : major ? 7 : 4;
            int color = cardinal ? BRIGHT : major ? GREEN : DIM;
            g.fill(x, top + 5, x + 1, top + 5 + tickHeight, color);

            if (cardinal) {
                String label = switch (compassDegree) {
                    case 0 -> "N";
                    case 90 -> "E";
                    case 180 -> "S";
                    case 270 -> "W";
                    default -> "";
                };
                g.centeredText(mc.font, label, x, top + 19, BRIGHT);
            } else if (major) {
                g.centeredText(mc.font, String.format(Locale.ROOT, "%03d", compassDegree), x, top + 19, DIM);
            }
        }

        // Fixed lubber line at the current heading.
        g.fill(tapeCenter - 1, top + 3, tapeCenter + 2, top + 16, BRIGHT);
        g.fill(tapeCenter - 5, top + 3, tapeCenter + 6, top + 5, BRIGHT);
        g.fill(tapeCenter - 20, top + 27, tapeCenter + 21, top + 28, GREEN);
    }

    private static void drawBankScale(GuiGraphicsExtractor g, Minecraft mc, int cx, int y, float roll) {
        int half = 82;
        g.fill(cx - half, y, cx + half, y + 1, GRID);
        for (int angle = -90; angle <= 90; angle += 15) {
            int x = cx + angle * half / 90;
            int len = angle % 30 == 0 ? 7 : 4;
            g.fill(x, y - len, x + 1, y + 1, angle == 0 ? BRIGHT : DIM);
        }
        double marker = Math.max(-90, Math.min(90, roll));
        int mx = cx + (int) (marker * half / 90.0);
        g.fill(mx - 3, y - 10, mx + 4, y - 8, BRIGHT);
        g.fill(mx, y - 8, mx + 1, y - 5, BRIGHT);
        g.centeredText(mc.font, String.format(Locale.ROOT, "BANK %+.0f°", roll), cx, y + 4, GREEN);
    }

    private static void drawSideTape(GuiGraphicsExtractor g, Minecraft mc, int x, int y, String label, int value, String unit, boolean left) {
        int width = 72;
        g.fill(x, y, x + width, y + 126, PANEL);
        g.fill(left ? x + width - 1 : x, y, left ? x + width : x + 1, y + 126, DIM);
        g.centeredText(mc.font, label, x + width / 2, y + 7, DIM);
        g.centeredText(mc.font, unit, x + width / 2, y + 18, DIM);
        g.fill(x + 7, y + 37, x + width - 7, y + 38, GRID);
        g.centeredText(mc.font, String.format(Locale.ROOT, "%05d", Math.max(0, value)), x + width / 2, y + 53, BRIGHT);
        g.fill(x + 7, y + 75, x + width - 7, y + 76, GRID);
        for (int i = 0; i < 5; i++) {
            int yy = y + 86 + i * 7;
            g.fill(x + 14, yy, x + width - 14, yy + 1, GRID);
        }
    }

    private static void drawAttitude(GuiGraphicsExtractor g, Minecraft mc, int cx, int cy, float pitch, float roll) {
        // The ladder and centre reference follow world gravity, not player-up.
        float gravityAngle = -roll;
        for (int mark = -30; mark <= 30; mark += 5) {
            if (mark == 0) continue;
            int localY = Math.round((pitch - mark) * 2.1f);
            if (Math.abs(localY) > 82) continue;
            int half = mark % 10 == 0 ? 43 : 25;
            int y = cy + localY;
            drawRotatedLine(g, cx - half, y, cx + half, y, cx, cy, gravityAngle,
                    mark % 10 == 0 ? GREEN : GRID);
            if (mark % 10 == 0) {
                text(g, mc, Integer.toString(Math.abs(mark)), cx - half - 15, y - 4, DIM);
                text(g, mc, Integer.toString(Math.abs(mark)), cx + half + 5, y - 4, DIM);
            }
        }

        // Gravity-up reference marker rotates with projected world vertical.
        drawRotatedLine(g, cx - 25, cy, cx - 7, cy, cx, cy, gravityAngle, BRIGHT);
        drawRotatedLine(g, cx + 7, cy, cx + 25, cy, cx, cy, gravityAngle, BRIGHT);
        drawRotatedLine(g, cx - 7, cy, cx, cy + 5, cx, cy, gravityAngle, BRIGHT);
        drawRotatedLine(g, cx + 7, cy, cx, cy + 5, cx, cy, gravityAngle, BRIGHT);
        g.fill(cx - 1, cy - 2, cx + 2, cy + 3, BRIGHT);
    }

    private static void drawRotatedLine(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2,
                                        int cx, int cy, float degrees, int color) {
        double radians = Math.toRadians(degrees);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        int rx1 = cx + (int) Math.round((x1 - cx) * cos - (y1 - cy) * sin);
        int ry1 = cy + (int) Math.round((x1 - cx) * sin + (y1 - cy) * cos);
        int rx2 = cx + (int) Math.round((x2 - cx) * cos - (y2 - cy) * sin);
        int ry2 = cy + (int) Math.round((x2 - cx) * sin + (y2 - cy) * cos);
        drawLine(g, rx1, ry1, rx2, ry2, color);
    }

    private static void drawLine(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
        int dx = Math.abs(x2 - x1);
        int dy = Math.abs(y2 - y1);
        int sx = x1 < x2 ? 1 : -1;
        int sy = y1 < y2 ? 1 : -1;
        int err = dx - dy;
        while (true) {
            g.fill(x1, y1, x1 + 1, y1 + 1, color);
            if (x1 == x2 && y1 == y2) break;
            int e2 = err * 2;
            if (e2 > -dy) { err -= dy; x1 += sx; }
            if (e2 < dx) { err += dx; y1 += sy; }
        }
    }

    private static int groundClearance(Minecraft mc, int x, int y, int z) {
        if (mc.level == null) return -1;
        for (int scan = y - 1; scan >= mc.level.getMinY(); scan--) {
            if (!mc.level.getBlockState(new net.minecraft.core.BlockPos(x, scan, z)).isAir()) return y - scan;
        }
        return -1;
    }

    private static int countRockets(net.minecraft.world.entity.player.Player player) {
        int count = 0;
        boolean found = false;
        for (int slot = 0; slot < 36; slot++) {
            var stack = player.getInventory().getItem(slot);
            if (stack.is(net.minecraft.world.item.Items.FIREWORK_ROCKET)) {
                count += stack.getCount();
                found = true;
            }
        }
        return found ? count : 0;
    }

    private static int elytraDurability(net.minecraft.world.entity.player.Player player) {
        var chest = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        if (!chest.is(net.minecraft.world.item.Items.ELYTRA)) return -1;
        return Math.max(0, 100 - (int) Math.round(chest.getDamageValue() * 100.0 / chest.getMaxDamage()));
    }

    /*
     * Extract pitch and bank from the complete camera orientation.
     * A direct Z-Euler extraction becomes unstable when the camera is
     * freely rotated by Do a Barrel Roll.
     */
    private static float[] readCameraAttitude(Minecraft mc) {
        var q = mc.gameRenderer.mainCamera().rotation();
        double qx = q.x, qy = q.y, qz = q.z, qw = q.w;

        double[] forward = rotate(qx, qy, qz, qw, 0.0, 0.0, -1.0);
        double[] cameraUp = rotate(qx, qy, qz, qw, 0.0, 1.0, 0.0);
        double pitch = -Math.toDegrees(Math.asin(clamp(forward[1], -1.0, 1.0)));

        // Project world-up onto the plane perpendicular to camera-forward.
        double dot = forward[1];
        double[] referenceUp = {-forward[0] * dot, 1.0 - forward[1] * dot, -forward[2] * dot};
        double length = vectorLength(referenceUp);

        if (length < 1.0E-5) {
            // Avoid a singularity when looking almost straight up or down.
            double northDot = -forward[2];
            referenceUp = new double[] {-forward[0] * northDot, -forward[1] * northDot, 1.0 - forward[2] * northDot};
            length = vectorLength(referenceUp);
        }

        referenceUp[0] /= length;
        referenceUp[1] /= length;
        referenceUp[2] /= length;

        // Minecraft's camera looks along local -Z.
        double[] referenceRight = {
                forward[1] * referenceUp[2] - forward[2] * referenceUp[1],
                forward[2] * referenceUp[0] - forward[0] * referenceUp[2],
                forward[0] * referenceUp[1] - forward[1] * referenceUp[0]
        };

        double upRight = dot(cameraUp, referenceRight);
        double upLevel = dot(cameraUp, referenceUp);
        double roll = Math.toDegrees(Math.atan2(upRight, upLevel));
        return new float[] {(float) pitch, (float) roll};
    }

    private static double[] rotate(double x, double y, double z, double w,
                                   double vx, double vy, double vz) {
        // q * v * conjugate(q), expanded.
        double tx = 2.0 * (y * vz - z * vy);
        double ty = 2.0 * (z * vx - x * vz);
        double tz = 2.0 * (x * vy - y * vx);
        return new double[] {
                vx + w * tx + (y * tz - z * ty),
                vy + w * ty + (z * tx - x * tz),
                vz + w * tz + (x * ty - y * tx)
        };
    }

    private static double vectorLength(double[] v) {
        return Math.sqrt(dot(v, v));
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static void text(GuiGraphicsExtractor g, Minecraft mc, String value, int x, int y, int color) {
        g.text(mc.font, value, x, y, color);
    }
}

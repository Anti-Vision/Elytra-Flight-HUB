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

public final class ElytraFlightHud implements ClientModInitializer {
    private static final String MOD_ID = "elytra-flight-hud";
    private static boolean enabled = true;
    private static KeyMapping toggleKey;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.elytra-flight-hud.toggle",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_U,
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "general"))
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.consumeClick()) {
                enabled = !enabled;
                if (client.player != null) {
                    client.player.sendSystemMessage(
                            Component.literal("Elytra Flight HUD " + (enabled ? "enabled" : "disabled")),
                    );
                }
            }
        });

        HudElementRegistry.attachElementAfter(
                VanillaHudElements.MISC_OVERLAYS,
                Identifier.fromNamespaceAndPath(MOD_ID, "flight_hud"),
                ElytraFlightHud::render
        );
    }

    private static void render(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (!enabled || client.player == null || !client.player.isFallFlying()) return;

        var player = client.player;
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int cx = width / 2;
        int cy = height / 2;

        Vec3 velocity = player.getDeltaMovement();
        float yaw = player.getYRot();
        float pitch = player.getXRot();
        double horizontalSpeed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        int airSpeed = Mth.floor(velocity.length() * 100.0);
        int verticalSpeed = Mth.floor(velocity.y * 100.0);
        int altitude = Mth.floor(player.getY());
        int heading = Mth.floor((yaw % 360.0f + 360.0f) % 360.0f);
        int radar = 0;

        if (client.level != null) {
            var pos = player.blockPosition();
            for (int y = pos.getY() - 1; y >= client.level.getMinY(); y--) {
                if (!client.level.getBlockState(pos.atY(y)).isAir()) break;
                radar++;
            }
        }

        int panelWidth = 184;
        int left = cx - panelWidth / 2;
        int top = 8;
        int green = 0xFF35FF75;
        int dim = 0xCC082016;
        graphics.fill(left, top, left + panelWidth, top + 43, dim);
        graphics.fill(left, top, left + panelWidth, top + 1, green);
        graphics.centeredText(client.font, "BM2K  //  FLIGHT SYSTEM", cx, top + 4, green);
        graphics.text(client.font, String.format("ALT %d", altitude), left + 7, top + 17, green);
        graphics.text(client.font, String.format("SPD %03d", airSpeed), left + 7, top + 29, green);
        graphics.text(client.font, String.format("HDG %03d", heading), left + 99, top + 17, green);
        graphics.text(client.font, String.format("V/S %+03d", verticalSpeed), left + 99, top + 29, green);

        int ladderTop = cy - 42;
        int ladderWidth = 104;
        for (int angle = -30; angle <= 30; angle += 10) {
            int y = cy + (int) ((angle + pitch) * 2.0f);
            if (Math.abs(y - cy) > 85) continue;
            int half = angle == 0 ? 20 : 13;
            graphics.fill(cx - ladderWidth / 2, y, cx - ladderWidth / 2 + half, y + 1, green);
            graphics.fill(cx + ladderWidth / 2 - half, y, cx + ladderWidth / 2, y + 1, green);
            if (angle != 0) {
                graphics.text(client.font, Integer.toString(Math.abs(angle)), cx - ladderWidth / 2 - 18, y - 4, green);
                graphics.text(client.font, Integer.toString(Math.abs(angle)), cx + ladderWidth / 2 + 7, y - 4, green);
            }
        }

        graphics.fill(cx - 16, cy, cx - 5, cy + 1, green);
        graphics.fill(cx + 5, cy, cx + 16, cy + 1, green);
        graphics.fill(cx - 1, cy - 5, cx + 2, cy + 6, green);
        graphics.fill(left, height - 23, left + panelWidth, height - 7, dim);
        graphics.text(client.font, String.format("PITCH %+03.0f", -pitch), left + 7, height - 18, green);
        graphics.text(client.font, String.format("RADAR %d", radar), left + 75, height - 18, green);
        graphics.text(client.font, String.format("BANK %+03.0f", Mth.clamp((float) (velocity.x / Math.max(horizontalSpeed, 0.001) * 45.0), -45.0f, 45.0f)), left + 135, height - 18, green);
    }
}

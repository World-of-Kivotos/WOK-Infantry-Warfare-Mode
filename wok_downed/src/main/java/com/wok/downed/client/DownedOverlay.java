package com.wok.downed.client;

import com.wok.downed.WokDownedMod;
import com.wok.downed.registry.DownedEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;

public final class DownedOverlay {
    private static Method slotMethod;
    private static boolean checkedSlot;
    public static final IGuiOverlay INSTANCE =
            (gui, graphics, partialTick, width, height) ->
                    render(graphics, width, height);

    private static void render(GuiGraphics graphics, int width, int height) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui) {
            return;
        }
        MobEffectInstance effect = minecraft.player.getEffect(DownedEffects.DOWNED.get());
        if (effect == null) {
            return;
        }

        int[] slot = infantrySlot(width, height);
        int panelWidth = Math.min(260, slot == null ? width - 20 : slot[2]);
        int center = slot == null ? width / 2 : slot[0] + slot[2] / 2;
        int left = center - panelWidth / 2;
        int top = slot == null ? height / 2 + 16 : slot[1];
        // Vanilla action-bar messages start 72 logical pixels above the bottom edge.
        int available = height - 75 - top;
        boolean compact = available < 46;
        int panelHeight = compact ? 29 : 46;
        top = Math.max(2, Math.min(top, height - 75 - panelHeight));
        int right = left + panelWidth;
        int bottom = top + panelHeight;

        graphics.fill(left, top, right, bottom, 0xE5141A1D);
        graphics.fill(left, top, right, top + 3, 0xFFD0523C);
        graphics.fill(left, bottom - 1, right, bottom, 0xFF59656A);
        graphics.fill(left, top, left + 1, bottom, 0xFF59656A);
        graphics.fill(right - 1, top, right, bottom, 0xFF59656A);

        int seconds = Math.max(0, (effect.getDuration() + 19) / 20);
        if (compact) {
            Component status = Component.translatable("gui.wok_downed.title").append(" · ")
                    .append(Component.translatable("gui.wok_downed.bleedout", seconds));
            drawLine(graphics, status, center, top + 4, panelWidth - 12, 0xFFFF7663);
        } else {
            drawLine(graphics, Component.translatable("gui.wok_downed.title"),
                    center, top + 8, panelWidth - 12, 0xFFFF7663);
            drawLine(graphics, Component.translatable("gui.wok_downed.bleedout", seconds),
                    center, top + 21, panelWidth - 12, 0xFFF0D6C8);
        }
        Component hint = ClientModEvents.GIVE_UP.isUnbound()
                ? Component.translatable("gui.wok_downed.waiting")
                : Component.translatable("gui.wok_downed.give_up", ClientModEvents.GIVE_UP.getTranslatedKeyMessage());
        drawLine(graphics, hint, center, compact ? top + 15 : top + 33, panelWidth - 12, 0xFFB8C2C5);
        int progress = (panelWidth - 4) * ClientDownedEvents.giveUpTicks() / ClientDownedEvents.GIVE_UP_HOLD_TICKS;
        if (progress > 0) {
            graphics.fill(left + 2, bottom - 3, left + 2 + progress, bottom - 1, 0xFFFF7663);
        }
    }

    private static int[] infantrySlot(int width, int height) {
        if (!checkedSlot) {
            checkedSlot = true;
            if (ModList.get().isLoaded("wok_infantry")) {
                try {
                    slotMethod = Class.forName("com.wok.infantry.client.hud.InfantryHudApi")
                            .getMethod("slot", String.class, int.class, int.class);
                } catch (ReflectiveOperationException | LinkageError ignored) {
                    // Older cores have no HUD slot API.
                }
            }
        }
        if (slotMethod != null) {
            try {
                Object result = slotMethod.invoke(null, "center_low", width, height);
                if (result instanceof int[] slot && slot.length == 4 && slot[2] > 0) return slot;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                WokDownedMod.LOGGER.warn("Unable to read the infantry HUD slot", failure);
                slotMethod = null;
            }
        }
        return null;
    }

    private static void drawLine(GuiGraphics graphics, Component text, int center, int y, int maxWidth, int color) {
        var font = Minecraft.getInstance().font;
        int textWidth = font.width(text);
        float scale = Math.min(1.0F, (float) maxWidth / Math.max(1, textWidth));
        graphics.pose().pushPose();
        graphics.pose().translate(center, y, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, text, -textWidth / 2, 0, color, false);
        graphics.pose().popPose();
    }

    private DownedOverlay() {
    }
}

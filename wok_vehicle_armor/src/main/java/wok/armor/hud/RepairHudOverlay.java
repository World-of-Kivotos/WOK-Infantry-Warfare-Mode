package wok.armor.hud;

import com.atsuishio.superbwarfare.init.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import wok.armor.WokArmor;

@Mod.EventBusSubscriber(modid = WokArmor.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class RepairHudOverlay {
    private static final long ACTIVE_NANOS = 500_000_000L;
    private static final long COMPLETE_NANOS = 800_000_000L;
    private static final int BAR_WIDTH = 130;
    private static final int ROW_HEIGHT = 19;
    private static RepairHudUpdate latest = RepairHudUpdate.CLEAR;
    private static ClientLevel level;
    private static long receivedAt;

    @SubscribeEvent
    public static void register(RegisterGuiOverlaysEvent event) {
        RepairHudNetwork.bindClient(RepairHudOverlay::receive);
        event.registerAbove(VanillaGuiOverlay.CROSSHAIR.id(), "repair_progress", RepairHudOverlay::draw);
    }

    private static void receive(RepairHudUpdate update) {
        latest = update;
        level = update.rows().isEmpty() ? null : Minecraft.m_91087_().f_91073_;
        receivedAt = System.nanoTime();
    }

    private static void draw(ForgeGui gui, GuiGraphics graphics, float partialTick, int width, int height) {
        if (latest.rows().isEmpty()) return;
        Minecraft game = Minecraft.m_91087_();
        long duration = latest.complete() ? COMPLETE_NANOS : ACTIVE_NANOS;
        if (level == null || game.f_91073_ != level || game.f_91074_ == null
                || !game.f_91074_.m_21205_().m_150930_(ModItems.REPAIR_TOOL.get())
                || System.nanoTime() - receivedAt >= duration) {
            receive(RepairHudUpdate.CLEAR);
            return;
        }
        var target = level.m_6815_(latest.entityId());
        if (target == null || !target.m_20148_().equals(latest.target())) {
            receive(RepairHudUpdate.CLEAR);
            return;
        }
        if (game.f_91080_ != null || game.f_91066_.f_92062_) return;

        int barWidth = Math.min(BAR_WIDTH, width - 12);
        if (barWidth <= 20) return;
        int left = (width - barWidth) / 2;
        int y = Math.min(height / 2 + 24, height - 6 - latest.rows().size() * ROW_HEIGHT);
        Font font = game.f_91062_;
        for (RepairHudUpdate.Reading row : latest.rows()) {
            boolean full = row.progress() == RepairHudUpdate.FULL;
            int fill = full ? 0xFF80DF9A : 0xFFFFC461;
            Component label = Component.m_237115_(row.part().translationKey());
            Component percent = Component.m_237113_(row.progress() / 10 + "%");
            graphics.m_280430_(font, label, left, y, 0xFFFFFFFF);
            graphics.m_280430_(font, percent, left + barWidth - font.m_92852_(percent), y, fill);
            graphics.m_280509_(left, y + 10, left + barWidth, y + 15, 0xC8202126);
            int progressWidth = row.progress() * (barWidth - 2) / RepairHudUpdate.FULL;
            if (progressWidth > 0) graphics.m_280509_(left + 1, y + 11, left + 1 + progressWidth, y + 14, fill);
            y += ROW_HEIGHT;
        }
    }

    private RepairHudOverlay() {}
}

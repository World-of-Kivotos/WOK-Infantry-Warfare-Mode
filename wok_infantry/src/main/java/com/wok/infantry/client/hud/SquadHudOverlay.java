package com.wok.infantry.client.hud;

import com.wok.infantry.client.screen.TacticalBoardTheme;
import com.wok.infantry.client.screen.UiRect;
import com.wok.infantry.client.ui.probe.UiLayoutProbe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;

/** Transparent roster. Compact mode keeps only the viewer's row. */
public final class SquadHudOverlay {
    /** Overlay id {@code wok_infantry:squad_roster}; kept so packs can hide it by id. */
    public static final String ID = "squad_roster";
    /** Layout-probe box of the roster (uiTest only). */
    public static final String PROBE_BOX = "hud.roster";

    public static final IGuiOverlay INSTANCE =
            (gui, graphics, partialTick, width, height) -> render(graphics, width, height);

    private SquadHudOverlay() {
    }

    public static void register(RegisterGuiOverlaysEvent event) {
        event.registerBelow(VanillaGuiOverlay.DEBUG_TEXT.id(), ID, INSTANCE);
    }

    private static void render(GuiGraphics graphics, int width, int height) {
        HudFrame frame = HudFrame.current(width, height);
        if (frame == null || frame.coreHidden() || frame.roster() == null
                || frame.layout().roster() == null) {
            return;
        }
        HudPaint.begin(graphics, frame.factor());
        try {
            WokHudLayout.Layout layout = frame.layout();
            draw(graphics, Minecraft.getInstance().font, layout.roster(), frame.roster(),
                    layout.tight(),
                    frame.rosterPresence() == WokHudLayout.RosterPresence.COLLAPSED
                            || layout.rosterRows() <= 0, layout.rosterRows());
        } finally {
            HudPaint.end(graphics);
        }
    }

    static void draw(GuiGraphics graphics, Font font, UiRect rect, SquadRosterModel.Roster roster,
                     boolean tight, boolean collapsed, int shownRows) {
        if (roster.rows().isEmpty()) {
            return;
        }
        HudPaint.probeBox(graphics, PROBE_BOX, rect);
        try {
            int pitch = tight ? WokHudLayout.ROW_HEIGHT_TIGHT : WokHudLayout.ROW_HEIGHT;
            int count = collapsed ? 1 : Math.min(shownRows, roster.rows().size());
            for (int i = 0; i < count; i++) {
                var row = roster.rows().get(collapsed ? roster.viewerIndex() : i);
                int y = rect.top() + (pitch - 8) / 2 + i * pitch;
                drawState(graphics, rect.left() + 4, y + 2, row.state());
                text(graphics, font, row.name(), rect.left() + SquadRosterModel.NAME_X, y,
                        TacticalBoardTheme.ON_FILL);
                text(graphics, font, row.className(), rect.left() + roster.classX(), y, 0xFFD0DCD9);
            }
            graphics.flush();
        } finally {
            UiLayoutProbe.end(graphics);
        }
    }

    private static final int INK = 0xFF101619;

    private static void text(GuiGraphics graphics, Font font, String text, int x, int y, int color) {
        font.drawInBatch8xOutline(net.minecraft.network.chat.Component.literal(text).getVisualOrderText(),
                x, y, color, INK, graphics.pose().last().pose(), graphics.bufferSource(), 15728880);
        UiLayoutProbe.rawText(graphics, font, text, x, y);
    }

    private static void drawState(GuiGraphics g, int x, int y, com.wok.infantry.battle.MemberState state) {
        int color = SquadRosterModel.style(state).color();
        // Only the mark has a keyline. Shape also distinguishes states without colour.
        g.fill(x - 1, y - 1, x + 6, y + 6, INK);
        switch (state) {
            case DEPLOYED -> g.fill(x, y, x + 5, y + 5, color);
            case DOWNED -> {
                g.fill(x + 2, y, x + 3, y + 5, color);
                g.fill(x, y + 2, x + 5, y + 3, color);
            }
            case DEAD -> {
                for (int i = 0; i < 5; i++) {
                    g.fill(x + i, y + i, x + i + 1, y + i + 1, color);
                    g.fill(x + 4 - i, y + i, x + 5 - i, y + i + 1, color);
                }
            }
            case WAITING -> {
                g.fill(x, y, x + 5, y + 5, color);
                g.fill(x + 1, y + 1, x + 4, y + 4, INK);
            }
            case OFFLINE -> g.fill(x, y + 2, x + 5, y + 3, color);
        }
    }
}

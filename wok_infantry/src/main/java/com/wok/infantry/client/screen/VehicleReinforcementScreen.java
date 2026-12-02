package com.wok.infantry.client.screen;

import com.wok.infantry.formation.vehicle.VehicleReinforcements.View;
import com.wok.infantry.formation.vehicle.VehicleReinforcements.Path;
import java.util.List;
import com.wok.infantry.network.battle.BattleNetwork;
import com.wok.infantry.network.battle.VehicleRoutePackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class VehicleReinforcementScreen extends TacticalScreen {
    private final Screen parent;
    private View view;
    private String feedback;
    private int slotIndex;
    private int pathIndex;
    private UiRect area;

    public VehicleReinforcementScreen(Screen parent, VehicleRoutePackets.Show packet) {
        super(Component.literal("载具增援"));
        this.parent = parent;
        view = packet.view();
        feedback = packet.feedback();
    }

    public static void show(VehicleRoutePackets.Show packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof VehicleReinforcementScreen screen) {
            String selectedSlot = screen.view.slots().isEmpty() ? "" : screen.view.slots().get(screen.slotIndex).id();
            var previousPaths = screen.matchingPaths();
            var selectedPath = previousPaths.isEmpty() ? null : previousPaths.get(screen.pathIndex).id();
            screen.view = packet.view();
            screen.feedback = packet.feedback();
            screen.slotIndex = screen.pathIndex = 0;
            for (int i = 0; i < screen.view.slots().size(); i++) {
                if (screen.view.slots().get(i).id().equals(selectedSlot)) screen.slotIndex = i;
            }
            var choices = screen.matchingPaths();
            for (int i = 0; i < choices.size(); i++) {
                if (choices.get(i).id().equals(selectedPath)) screen.pathIndex = i;
            }
            screen.rebuildWidgets();
        } else if (mc.screen instanceof TacticalMapScreen) {
            mc.setScreen(new VehicleReinforcementScreen(mc.screen, packet));
        }
    }

    private List<Path> matchingPaths() {
        return view.slots().isEmpty() ? List.of() : view.pathsFor(view.slots().get(slotIndex));
    }

    @Override protected void initTactical() {
        area = shellLayout().body().inset(7).centeredAtMost(440, 172);
        int w = area.width();
        int x = (width - w) / 2, y = area.top() + 2;
        var slot = view.slots().isEmpty() ? null : view.slots().get(slotIndex);
        var choices = matchingPaths();
        var path = choices.isEmpty() ? null : choices.get(pathIndex);
        selector(x, y + 12, w, slot == null ? "当前编制没有增援载具" : slot.type().displayName() + " · " + slot.name(),
                slotIndex, view.slots().size(), i -> { slotIndex = i; pathIndex = 0; });
        selector(x, y + 48, w, path == null ? "本阵营在当前维度没有匹配路线" : path.type().displayName() + " · " + path.name(),
                pathIndex, choices.size(), i -> pathIndex = i);
        int half = (w - 4) / 2;
        button(x, y + 82, half, "刷新", b -> BattleNetwork.sendToServer(new VehicleRoutePackets.Open()), true);
        var deploy = addRenderableWidget(BattleUiButton.builder(Component.literal("确认部署"), b -> {
            BattleNetwork.sendToServer(new VehicleRoutePackets.Call(view, slot.id(), path.id()));
            b.active = false;
        }).kind(BattleUiButton.Kind.SUCCESS).bounds(x + half + 4, y + 82, w - half - 4, 18).build());
        deploy.active = slot != null && slot.status().isEmpty() && path != null;
        button(x, area.bottom() - 19, w, "返回支援地图", b -> onClose(), true);
    }

    private void selector(int x, int y, int w, String label, int index, int size,
                          java.util.function.IntConsumer choose) {
        button(x, y, 25, "‹", b -> { choose.accept(index - 1); rebuildWidgets(); }, index > 0);
        Button current = addRenderableWidget(BattleUiButton.builder(Component.literal(label), b -> {
            choose.accept((index + 1) % size);
            rebuildWidgets();
        }).selected(size > 0).bounds(x + 28, y, w - 56, 18).build());
        current.active = size > 1;
        current.setTooltip(Tooltip.create(Component.literal(label)));
        button(x + w - 25, y, 25, "›", b -> { choose.accept(index + 1); rebuildWidgets(); }, index + 1 < size);
    }

    private Button button(int x, int y, int w, String label, Button.OnPress press, boolean enabled) {
        var button = BattleUiButton.builder(Component.literal(label), press)
                .bounds(x, y, w, 18).build();
        button.active = enabled;
        return addRenderableWidget(button);
    }

    @Override protected void renderTactical(GuiGraphics g, int mx, int my, float tick) {
        drawShell(g, TacticalBoardChrome.ShellSpec.of(title));
        TacticalBoardTheme.raisedPanel(g, area.left() - 4, area.top() - 5,
                area.right() + 4, area.bottom() + 4, TacticalBoardTheme.CARD);
        int w = area.width(), x = (width - w) / 2, y = area.top() + 2;
        String status = view.slots().isEmpty() ? "" : view.slots().get(slotIndex).status();
        int ink = TacticalBoardTheme.TEXT;
        g.drawString(font, "编制载具" + (status.isEmpty() ? "" : " · " + status), x, y, ink, false);
        g.drawString(font, "增援路线", x, y + 36, ink, false);
        int lineY = y + 105;
        for (String line : TextFit.wrap(font, feedback, w, Math.max(1, (area.bottom() - 22 - lineY) / 10))) {
            g.drawString(font, line, x, lineY, ink, false);
            lineY += 10;
        }
        renderWidgets(g, mx, my, tick);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}

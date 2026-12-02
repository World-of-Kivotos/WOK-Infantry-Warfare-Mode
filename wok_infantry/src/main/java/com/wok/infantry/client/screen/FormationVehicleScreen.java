package com.wok.infantry.client.screen;

import com.wok.infantry.formation.FormationDefinition;
import com.wok.infantry.formation.FormationVehicleDefinition;
import com.wok.infantry.formation.VehicleDeploymentType;
import com.wok.infantry.network.battle.BattleNetwork;
import com.wok.infantry.network.battle.VehicleRoutePackets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class FormationVehicleScreen extends TacticalScreen {
    private final Screen parent;
    private final String faction;
    private final FormationDefinition formation;
    private int index;
    private UiRect area;
    private EditBox id, name, entity, cooldown;
    private boolean manual;
    private VehicleDeploymentType selectedType = VehicleDeploymentType.LEGACY;
    private String feedback = "";

    public FormationVehicleScreen(Screen parent, String faction, FormationDefinition formation) {
        super(Component.literal("载具配装 · " + formation.displayName()));
        this.parent = parent;
        this.faction = faction;
        this.formation = formation;
    }

    private FormationVehicleDefinition current() {
        return index < formation.vehicles().size() ? formation.vehicles().get(index) : null;
    }

    @Override protected void initTactical() {
        area = shellLayout().body().inset(7).centeredAtMost(440, 182);
        int w = area.width(), x = (width - w) / 2, y = area.top();
        int half = (w - 4) / 2;
        var v = current();
        // Vanilla reinitializes widgets on resize. Preserve the draft until a different slot is chosen.
        boolean keepDraft = id != null;
        String draftId = keepDraft ? id.getValue() : v == null ? "" : v.id();
        String draftName = keepDraft ? name.getValue() : v == null ? "" : v.displayName();
        String draftEntity = keepDraft ? entity.getValue() : v == null ? "" : v.entityId();
        String draftCooldown = keepDraft ? cooldown.getValue() : v == null ? "-1" : "" + v.replenishmentCooldownSeconds();
        button(x, y, 28, "‹", b -> select(index - 1)).active = index > 0;
        var selected = addRenderableWidget(BattleUiButton.builder(Component.literal(
                v == null ? "新增槽位" : v.displayName() + " · " + (index + 1)), b -> {})
                .selected(true).bounds(x + 31, y, w - 126, 18).build());
        selected.active = false;
        button(x + w - 92, y, 28, "›", b -> select(index + 1)).active = index + 1 < formation.vehicles().size();
        button(x + w - 61, y, 61, "＋ 新增", b -> select(formation.vehicles().size()))
                .active = v != null && formation.vehicles().size() < FormationDefinition.MAX_VEHICLES;
        id = field(x, y + 33, half, 64, "槽位 ID", draftId);
        id.setEditable(v == null);
        name = field(x + half + 4, y + 33, w - half - 4, 40, "载具名称", draftName);
        entity = field(x, y + 64, w, 128, "实体注册 ID", draftEntity);
        cooldown = field(x, y + 95, half, 6, "战损补充秒数", draftCooldown);
        if (!keepDraft) {
            manual = v == null || v.commanderCall();
            selectedType = v == null ? VehicleDeploymentType.LEGACY
                    : v.configuredDeploymentType().orElse(VehicleDeploymentType.LEGACY);
        }
        button(x + half + 4, y + 95, w - half - 4, eventLabel(), b -> {
            manual = !manual; b.setMessage(Component.literal(eventLabel()));
        }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                "保存指挥官呼叫型槽位时，为本编制开放载具增援支援")));
        var typeButton = addRenderableWidget(BattleUiButton.builder(typeLabel(), b -> {
            var types = VehicleDeploymentType.configuredTypes();
            int next = types.indexOf(selectedType) + 1;
            selectedType = next < types.size() ? types.get(next) : VehicleDeploymentType.LEGACY;
            b.setMessage(typeLabel());
        }).kind(BattleUiButton.Kind.CONTROL).bounds(x, y + 117, w, 18).build());
        entity.setResponder(value -> typeButton.setMessage(typeLabel()));
        int third = (w - 8) / 3;
        button(x, area.bottom() - 18, third, "返回", b -> onClose());
        var remove = BattleUiButton.builder(Component.literal("移除"), b -> openModal(
                TacticalConfirmDialog.builder(Component.literal("移除载具槽位？"), Component.literal(v.displayName()))
                        .danger(true).onConfirm(() -> send(true)).build()))
                .kind(BattleUiButton.Kind.DANGER).bounds(x + third + 4, area.bottom() - 18, third, 18).build();
        remove.active = v != null;
        addRenderableWidget(remove);
        addRenderableWidget(BattleUiButton.builder(Component.literal("保存"), b -> send(false))
                .kind(BattleUiButton.Kind.SUCCESS).bounds(x + third * 2 + 8, area.bottom() - 18, w - third * 2 - 8, 18).build());
    }

    private void select(int value) {
        id = null;
        feedback = "";
        index = value;
        rebuildWidgets();
    }

    public void feedback(String message) { feedback = message; }
    private String eventLabel() { return manual ? "指挥官呼叫" : "编制部署"; }
    private Component typeLabel() {
        String chosen = selectedType == VehicleDeploymentType.LEGACY
                ? "自动 · " + VehicleDeploymentType.forEntity(entity.getValue()).displayName()
                : selectedType.displayName();
        return Component.literal("部署类型 · " + chosen);
    }
    private Button button(int x, int y, int w, String label, Button.OnPress action) {
        return addRenderableWidget(BattleUiButton.builder(Component.literal(label), action).bounds(x,y,w,18).build());
    }
    private EditBox field(int x, int y, int w, int length, String label, String value) {
        var box = new EditBox(font, x, y, w, 17, Component.literal(label));
        box.setMaxLength(length); box.setValue(value);
        return addRenderableWidget(box);
    }

    private void send(boolean delete) {
        var v = current();
        int seconds;
        try { seconds = delete ? -1 : Integer.parseInt(cooldown.getValue()); }
        catch (NumberFormatException e) {
            feedback = "补充时间须为整数";
            return;
        }
        BattleNetwork.sendToServer(new VehicleRoutePackets.Edit(faction, formation.id(), id.getValue(),
                FormationVehicleDefinition.revision(v), name.getValue(), entity.getValue(), seconds, manual, delete,
                selectedType == VehicleDeploymentType.LEGACY ? "" : selectedType.id()));
    }

    @Override protected void renderTactical(GuiGraphics g, int mx, int my, float tick) {
        drawShell(g, TacticalBoardChrome.ShellSpec.of(title));
        TacticalBoardTheme.raisedPanel(g, area.left() - 4, area.top() - 5,
                area.right() + 4, area.bottom() + 4, TacticalBoardTheme.CARD);
        int ink = TacticalBoardTheme.TEXT;
        g.drawString(font, "槽位 ID", id.getX(), id.getY()-11, ink, false);
        g.drawString(font, "显示名称", name.getX(), name.getY()-11, ink, false);
        g.drawString(font, "实体注册 ID", entity.getX(), entity.getY()-11, ink, false);
        g.drawString(font, "战损补充秒数（-1 耗尽）", cooldown.getX(), cooldown.getY()-11, ink, false);
        g.drawString(font, "刷新事件", name.getX(), cooldown.getY()-11, ink, false);
        if (!feedback.isEmpty()) {
            int lineY = area.top() + 139;
            int lines = Math.max(1, (area.bottom() - 18 - lineY) / 10);
            for (String line : TextFit.wrap(font, feedback, entity.getWidth(), lines)) {
                g.drawString(font, line, id.getX(), lineY, TacticalBoardTheme.DANGER, false);
                lineY += 10;
            }
        }
        renderWidgets(g,mx,my,tick);
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}

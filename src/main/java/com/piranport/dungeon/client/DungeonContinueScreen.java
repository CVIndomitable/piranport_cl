package com.piranport.dungeon.client;

import static com.piranport.config.ModEquipmentConfig.FOLLOWERS_ENABLED;

import com.piranport.dungeon.block.DungeonLecternBlockEntity;
import com.piranport.dungeon.data.StageData;
import com.piranport.combat.TransformationManager;
import com.piranport.dungeon.event.BranchDoorText;
import com.piranport.dungeon.event.BranchEvaluator;
import com.piranport.item.ShipCoreItem;
import com.piranport.dungeon.key.DungeonKeyItem;
import com.piranport.dungeon.key.DungeonProgress;
import com.piranport.dungeon.network.ClientDungeonData;
import com.piranport.dungeon.network.FormationActionPayload;
import com.piranport.dungeon.network.OpenContinueScreenPayload;
import com.piranport.npc.follower.FollowerFormation.Member;
import com.piranport.npc.follower.StageFormationInfo;
import com.piranport.npc.shipgirl.ShipGirlRoster;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class DungeonContinueScreen extends Screen {
    private static final String KEY = "dungeon.piranportr.formation.";
    private final BlockPos pos;
    private final Set<UUID> selected = new LinkedHashSet<>();
    private OpenContinueScreenPayload formation;
    private Map<String, int[]> nodePositions = Map.of();
    private boolean showRoster;
    private int page;

    public DungeonContinueScreen(OpenContinueScreenPayload formation) {
        super(text(formation.checkpoint() ? "checkpoint" : "entry"));
        this.formation = formation;
        pos = formation.lecternPos();
        showRoster = formation.checkpoint();
    }

    public boolean refresh(OpenContinueScreenPayload next) {
        if (!pos.equals(next.lecternPos()) || formation.checkpoint() != next.checkpoint()) return false;
        formation = next;
        selected.removeIf(id -> next.members().stream().noneMatch(member ->
                id.equals(member.id()) && (next.checkpoint() || member.status().equals("ready"))));
        rebuildWidgets();
        return true;
    }

    @Override
    public void tick() {
        if (!FOLLOWERS_ENABLED.get() && (formation.checkpoint() || !formation.members().isEmpty())) {
            super.onClose();
        }
    }

    private int sidebar() { return Math.min(240, Math.max(130, width / 3)); }
    private int rosterWidth() { return Math.min(460, width - 24); }
    private int pageSize() { return Math.max(1, (height - 68) / 24); }

    @Override
    protected void init() {
        nodePositions = Map.of();
        if (showRoster) {
            initRoster();
            return;
        }
        int w = sidebar() - 16;
        int y = height - 54;
        if (!formation.members().isEmpty()) {
            button(text("selected", selected.size()), 8, y - 24, w, () -> {
                showRoster = true;
                rebuildWidgets();
            });
        }
        boolean hasProgress = !progress().enteredNodes().isEmpty();
        button(text(hasProgress ? "continue" : "enter"), 8, y, w, () ->
                send(hasProgress ? "continue" : "enter", "", List.copyOf(selected), true)).active = stage() != null;
        button(Component.translatable("gui.cancel"), 8, y + 24, w, this::onClose);
    }

    private void initRoster() {
        int size = pageSize();
        int pages = Math.max(1, (formation.members().size() + size - 1) / size);
        page = Math.clamp(page, 0, pages - 1);
        int panel = rosterWidth();
        int x = (width - panel) / 2;
        for (int i = page * size; i < Math.min((page + 1) * size, formation.members().size()); i++) {
            Member member = formation.members().get(i);
            boolean core = member.status().equals("core");
            boolean chosen = selected.contains(member.id());
            Component label = core ? text("deploy") : Component.literal(chosen ? "☑ " : "☐ ")
                    .append(text(formation.checkpoint() ? "remove" : "select"));
            button(label, x + panel - 82, 30 + (i - page * size) * 24, 82, () -> {
                if (core) send("deploy", "", List.of(member.id()), false);
                else {
                    if (!selected.remove(member.id())) selected.add(member.id());
                    rebuildWidgets();
                }
            }).active = core && minecraft.level != null && minecraft.level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)
                    || formation.checkpoint() || member.status().equals("ready") && (chosen || selected.size() < 5);
        }
        int y = height - 29;
        button(Component.literal("<"), x, y, 22, () -> {
            page--;
            rebuildWidgets();
        }).active = page > 0;
        button(Component.literal(">"), x + 26, y, 22, () -> {
            page++;
            rebuildWidgets();
        }).active = page + 1 < pages;
        button(Component.translatable(formation.checkpoint() ? "gui.cancel" : "gui.back"),
                width / 2 - 35, y, 70, this::onClose);
        if (formation.checkpoint()) button(text("confirm"), x + panel - 88, y, 88, () ->
                send("reform", "", List.copyOf(selected), true));
    }

    private Button button(Component label, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(label, ignored -> action.run()).bounds(x, y, w, 20).build());
    }

    private void send(String action, String node, List<UUID> ids, boolean close) {
        PacketDistributor.sendToServer(new FormationActionPayload(pos, action, node, ids));
        if (close) minecraft.setScreen(null);
    }

    private DungeonLecternBlockEntity lectern() {
        return minecraft != null && minecraft.level != null
                && minecraft.level.getBlockEntity(pos) instanceof DungeonLecternBlockEntity lectern ? lectern : null;
    }

    private boolean bound() {
        var lectern = lectern();
        return lectern != null && DungeonKeyItem.getInstanceId(lectern.getKeyStack()) != null;
    }

    private StageData stage() {
        var lectern = lectern();
        return lectern == null ? null : ClientDungeonData.getStage((lectern.legacyMap() ? "legacy/" : "") + DungeonKeyItem.resolveStageId(lectern.getKeyStack()));
    }

    private DungeonProgress progress() { return DungeonNodeMapRenderer.progressFromLectern(pos); }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0 || showRoster || !bound()) return false;
        String node = DungeonNodeMapRenderer.hitTest(nodePositions, mouseX, mouseY);
        StageData stage = stage();
        var lectern = lectern();
        if (node == null || stage == null || lectern == null) return false;
        var progress = progress();
        boolean reachable = lectern.isLabelCompleted() ? progress.clearedNodes().contains(node)
                : stage.startNode().equals(node);
        if (reachable) send("enter", node, List.copyOf(selected), true);
        return true;
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float tick) {
        gfx.fill(0, 0, width, height, 0xEB17232A);
        super.render(gfx, mouseX, mouseY, tick);
        if (showRoster) {
            renderRoster(gfx);
            return;
        }
        var stage = stage();
        gfx.drawCenteredString(font, title, sidebar() / 2, 12, 0xFFDDAC);
        if (stage == null) return;
        drawClipped(gfx, Component.literal(stage.displayName()), 8, 29, sidebar() - 16, 0xFFFFFF);
        int routeY = renderRequirements(gfx, formation.info());
        int x = sidebar() + 8;
        nodePositions = DungeonNodeMapRenderer.layout(stage, x, 18, width - x - 8, height - 42);
        DungeonNodeMapRenderer.render(gfx, font, stage, nodePositions, progress(), mouseX, mouseY);
        DungeonNodeMapRenderer.renderLegend(gfx, font, x, height - 18);
        renderRoutes(gfx, stage, mouseX, mouseY, routeY);
    }

    /** 与门共用判定。只读本人装备和当前选择，不掷骰、不锁定路线。 */
    private void renderRoutes(GuiGraphics gfx, StageData stage, int mouseX, int mouseY, int y) {
        if (minecraft == null || minecraft.player == null || lectern() == null || lectern().isLabelCompleted()) return;
        var core = TransformationManager.findTransformedCore(minecraft.player);
        String hull = core.getItem() instanceof ShipCoreItem ship ? ship.getShipType().name() : null;
        int flags = selectedRoles(formation.info());
        var roles = new LinkedHashSet<String>();
        if ((flags & 1) != 0) roles.add("反潜");
        if ((flags & 2) != 0) roles.add("防空");
        if ((flags & StageFormationInfo.RECON) != 0) roles.add("侦察");
        if ((flags & StageFormationInfo.SONAR) != 0) roles.add("声呐");
        var context = new BranchEvaluator.Context(hull, selected.size(), roles,
                id -> "piranportr:depth_charge".equals(id) && (flags & StageFormationInfo.DEPTH) != 0, null);
        String hovered = DungeonNodeMapRenderer.hitTest(nodePositions, mouseX, mouseY);
        var tips = new ArrayList<Component>();
        int number = 0;
        for (var edge : stage.edges()) {
            var from = stage.nodes().get(edge.from());
            int[] start = nodePositions.get(edge.from());
            int[] end = nodePositions.get(edge.to());
            if (from == null || start == null || end == null || edge.to().equals(from.branchDefault())) continue;
            var options = from.branches().stream().filter(rule -> edge.to().equals(rule.to())).toList();
            if (options.isEmpty() || options.stream().anyMatch(rule -> !rule.hasAnyCondition()
                    || rule.chance() != null || rule.openUntilCleared() != null)) continue;
            var label = Component.empty();
            boolean met = false;
            for (var rule : options) {
                if (!label.getSiblings().isEmpty()) label.append(text("route_or"));
                label.append(BranchDoorText.join(BranchDoorText.conditions(rule).stream()
                        .map(BranchDoorText.Line::text).toList()));
                met |= BranchEvaluator.unmetMask(rule, context) == 0;
            }
            // 长连线的正中可能穿过中间节点的标题，给编号留出间距。
            double fraction = Math.abs(end[0] - start[0]) > 72 ? 0.62 : 0.5;
            int x = start[0] + (int) Math.round((end[0] - start[0]) * fraction);
            int mid = start[1] + (int) Math.round((end[1] - start[1]) * fraction);
            int color = met ? 0x82E5AB : 0xFFAB91;
            String marker = Integer.toString(++number);
            gfx.fill(x - 5, mid - 5, x + 5, mid + 5, 0xFF17232A);
            gfx.drawCenteredString(font, marker, x, mid - 4, color);
            var line = Component.literal(marker + "  ").append(label).append(" ").append(text(met ? "met" : "unmet"));
            for (var wrapped : font.split(line, sidebar() - 16)) {
                if (y + 9 > height - (formation.members().isEmpty() ? 80 : 104)) break;
                gfx.drawString(font, wrapped, 8, y, color);
                y += 11;
            }
            if (edge.to().equals(hovered) || (Math.abs(mouseX - x) <= 6 && Math.abs(mouseY - mid) <= 6)) {
                tips.add(line);
            }
        }
        if (!tips.isEmpty()) gfx.renderComponentTooltip(font, tips, mouseX, mouseY);
    }

    private void renderRoster(GuiGraphics gfx) {
        int panel = rosterWidth();
        int x = (width - panel) / 2;
        int size = pageSize();
        gfx.drawCenteredString(font, formation.checkpoint() ? title : text("selected", selected.size()),
                width / 2, 12, 0xFFDDAC);
        for (int i = page * size; i < Math.min((page + 1) * size, formation.members().size()); i++) {
            var member = formation.members().get(i);
            int y = 31 + (i - page * size) * 24;
            var character = ShipGirlRoster.byId(member.character());
            var name = Component.translatable("shipgirl.piranportr." + member.character());
            if (character != null) name.append("  ").append(Component.translatable(
                    "dungeon.piranportr.followers." + character.shipClass()));
            drawClipped(gfx, name, x, y, panel - 88, 0xFFFFFF);
            drawClipped(gfx, text("details", member.level(), member.affection(), member.health(), text(member.status())),
                    x, y + 10, panel - 88, 0xC8DEE5);
        }
    }

    private int selectedRoles(StageFormationInfo info) {
        return formation.members().stream().filter(member -> selected.contains(member.id()))
                .mapToInt(Member::roles).reduce(info.playerRoles(), (first, second) -> first | second);
    }

    private int renderRequirements(GuiGraphics gfx, StageFormationInfo info) {
        int roles = selectedRoles(info);
        var lines = new ArrayList<Component>();
        var enemies = new ArrayList<String>();
        if (info.surface()) enemies.add(text("surface").getString());
        if (info.submarine()) enemies.add(text("submarine").getString());
        if (info.aircraft()) enemies.add(text("air").getString());
        if (!info.shipTypes().isEmpty()) {
            enemies.clear();
            for (String type : info.shipTypes()) enemies.add(Component.translatable("dungeon.piranportr.type." + type).getString());
        }
        if (!enemies.isEmpty()) lines.add(text("enemies", String.join(" / ", enemies)));
        if (info.asw()) lines.add(requirement("asw", (roles & 1) != 0));
        if (info.aa()) lines.add(requirement("aa", (roles & 2) != 0));
        for (String count : info.escorts()) {
            lines.add(requirement("escorts", BranchEvaluator.compare(selected.size(), count), count));
        }
        int y = 43;
        int limit = height - (formation.members().isEmpty() ? 80 : 104);
        for (var line : lines) {
            for (var wrapped : font.split(line, sidebar() - 16)) {
                if (y + 9 > limit) return y;
                gfx.drawString(font, wrapped, 8, y, 0xDCEBF0);
                y += 10;
            }
        }
        return y + 3;
    }

    private Component requirement(String key, boolean met, Object... args) {
        return Component.translatable(KEY + key, args).append(" ").append(text(met ? "met" : "unmet"));
    }

    private void drawClipped(GuiGraphics gfx, Component label, int x, int y, int max, int color) {
        gfx.drawString(font, font.plainSubstrByWidth(label.getString(), max), x, y, color);
    }

    private static Component text(String key, Object... args) { return Component.translatable(KEY + key, args); }

    @Override
    public void onClose() {
        if (showRoster && !formation.checkpoint()) {
            showRoster = false;
            rebuildWidgets();
        } else super.onClose();
    }

    @Override public boolean isPauseScreen() { return false; }
}

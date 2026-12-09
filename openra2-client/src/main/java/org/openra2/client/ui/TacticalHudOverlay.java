package org.openra2.client.ui;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.client.app.TacticalInputController;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.Command;
import org.openra2.core.api.MissionStatus;
import org.openra2.core.api.MissionView;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.BlendMode;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.ScreenPoint;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.scene.CellPlacement;
import org.openra2.renderer.scene.CellTerrainAppearance;
import org.openra2.renderer.scene.FogRenderOptions;
import org.openra2.renderer.scene.IsoSceneBinding;
import org.openra2.renderer.scene.IsoScenePicker;
import org.openra2.renderer.scene.RgbTint;
import org.openra2.renderer.scene.WorldViewIsoScene;
import org.openra2.sim.world.BuildingPlacement;

/**
 * 在主渲染线程无缩放叠加通道（{@link org.openra2.renderer.scene.OverlayRenderPass}）中绘制战术世界 HUD。
 *
 * <p>绘制项包括：选中实体的分档彩色生命条（原版无选择框）、单位→目的地/目标的原版风格指令实线、拖拽框选矩形、出售/维修/停止/警戒回馈标记、建筑放置占地网格实时预览、攻击移动/修理/出售准星以及胜负横幅。所有几何均按世界视口边界严格裁剪且深度
 * {@link #HUD_Z} 低于右侧边栏（{@code 10_000}），绝不遮挡或污染侧边栏像素。
 */
public final class TacticalHudOverlay {

    /** 战术 HUD 起始绘制深度，位于世界之上但低于右侧侧边栏（{@code 10_000}）。 */
    public static final int HUD_Z = 9_000;

    private static final int HEALTH_BAR_Z = HUD_Z + 20;
    private static final int ORDER_LINE_Z = HUD_Z + 40;
    private static final float INFANTRY_BAR_RAISE_PX = 30.0f;
    private static final float INFANTRY_BAR_WIDTH_PX = 18.0f;
    private static final float VEHICLE_BAR_RAISE_PX = 34.0f;
    private static final float VEHICLE_BAR_WIDTH_PX = 34.0f;
    private static final float STRUCTURE_BAR_RAISE_PX = 40.0f;
    private static final int PREVIEW_Z = HUD_Z + 30;
    private static final int MARQUEE_Z = HUD_Z + 50;
    private static final int MARKER_Z = HUD_Z + 80;
    private static final int CURSOR_Z = HUD_Z + 120;
    private static final int BANNER_Z = HUD_Z + 150;
    private static final RgbTint VALID_GHOST_TINT = new RgbTint(0.55f, 1.0f, 0.55f);
    private static final RgbTint INVALID_GHOST_TINT = new RgbTint(1.0f, 0.45f, 0.45f);

    /** 构造战术 HUD 叠加层渲染器。 */
    public TacticalHudOverlay() {}

    /**
     * 基于当前插值帧与输入控制状态向 HUD 绘制计划追加战术反馈精灵。
     *
     * @param builder 绘制计划构建器，不得为 {@code null}
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 帧间插值系数，位于 {@code [0, 1]}
     * @param camera 已定位摄像机，不得为 {@code null}
     * @param scenario 当前场景，不得为 {@code null}
     * @param input 战术输入控制器，不得为 {@code null}
     * @param worldViewportWidth 世界视口宽度（像素，右侧栏边界）
     * @param viewportHeight 窗口高度（像素）
     * @param nowNanos 当前单调纳秒时间戳
     * @param cursorX 指针逻辑 X（像素）
     * @param cursorY 指针逻辑 Y（像素）
     * @param cursorInside 光标是否在窗口客户区内
     * @throws NullPointerException 若任一必选对象为 {@code null}
     */
    public void contribute(
            DrawPlan.Builder builder,
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            PlayableScenario scenario,
            TacticalInputController input,
            int worldViewportWidth,
            int viewportHeight,
            long nowNanos,
            float cursorX,
            float cursorY,
            boolean cursorInside) {
        Objects.requireNonNull(builder, "builder");
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(scenario, "scenario");
        Objects.requireNonNull(input, "input");
        if (worldViewportWidth <= 0 || viewportHeight <= 0) {
            return;
        }

        int localPlayerId = scenario.localPlayerId();
        Rules rules = scenario.rules();
        FogRenderOptions fogOptions =
                FogRenderOptions.forPlayer(
                        localPlayerId,
                        typeId -> rules.hasUnit(typeId) && rules.unit(typeId).isStructure());
        List<IsoScenePicker.EntityScreenBounds> projected =
                IsoScenePicker.projectEntities(
                        previous,
                        current,
                        alpha,
                        camera,
                        scenario.sceneBinding(),
                        scenario.worldAssets(),
                        scenario.terrainAppearance(),
                        fogOptions);
        Map<Integer, IsoScenePicker.EntityScreenBounds> boundsById =
                new HashMap<>(Math.max(16, projected.size() * 2));
        for (int i = 0; i < projected.size(); i++) {
            IsoScenePicker.EntityScreenBounds entity = projected.get(i);
            boundsById.put(entity.entityId(), entity);
            // 原版 RA2 不画选择框：仅对选中实体绘制随单位锚点移动、随缩放等比的生命条。
            if (input.selection().isSelected(entity.entityId())) {
                drawHealthBar(
                        builder, entity, scenario, camera, worldViewportWidth, viewportHeight);
            }
        }

        List<TacticalInputController.OrderLine> lines = input.activeOrderLines(current, nowNanos);
        for (int i = 0; i < lines.size(); i++) {
            drawOrderLine(
                    builder,
                    lines.get(i),
                    boundsById,
                    camera,
                    scenario.terrainAppearance(),
                    worldViewportWidth,
                    viewportHeight);
        }

        input.activeMarquee()
                .ifPresent(
                        rect -> drawMarqueeBox(builder, rect, worldViewportWidth, viewportHeight));

        List<TacticalInputController.OrderMarker> markers = input.activeOrderMarkers(nowNanos);
        for (int i = 0; i < markers.size(); i++) {
            drawOrderMarker(
                    builder, markers.get(i), camera, nowNanos, worldViewportWidth, viewportHeight);
        }

        boolean cursorInWorld =
                cursorInside
                        && cursorX >= 0.0f
                        && cursorX < worldViewportWidth
                        && cursorY >= 0.0f
                        && cursorY < viewportHeight;
        if (cursorInWorld) {
            TacticalInputController.CommandMode mode = input.commandMode();
            if (mode == TacticalInputController.CommandMode.ATTACK_MOVE) {
                drawCrosshair(
                        builder,
                        Math.round(cursorX),
                        Math.round(cursorY),
                        HudOverlayAssets.FRAME_AMBER,
                        HudOverlayAssets.FRAME_RED,
                        worldViewportWidth,
                        viewportHeight);
            } else if (mode == TacticalInputController.CommandMode.SELL_MODE) {
                drawCrosshair(
                        builder,
                        Math.round(cursorX),
                        Math.round(cursorY),
                        HudOverlayAssets.FRAME_YELLOW,
                        HudOverlayAssets.FRAME_AMBER,
                        worldViewportWidth,
                        viewportHeight);
            } else if (mode == TacticalInputController.CommandMode.REPAIR_MODE) {
                drawCrosshair(
                        builder,
                        Math.round(cursorX),
                        Math.round(cursorY),
                        HudOverlayAssets.FRAME_SKY,
                        HudOverlayAssets.FRAME_GREEN,
                        worldViewportWidth,
                        viewportHeight);
            } else if (mode == TacticalInputController.CommandMode.PLACE_BUILDING) {
                int typeId = input.placingTypeId();
                if (typeId != Command.NO_TYPE && scenario.rules().hasUnit(typeId)) {
                    UnitRules placingRules = scenario.rules().unit(typeId);
                    Optional<IsoScenePicker.CursorCell> cursor =
                            IsoScenePicker.cursorCell(
                                    camera,
                                    current.map(),
                                    scenario.terrainAppearance(),
                                    cursorX,
                                    cursorY);
                    cursor.ifPresent(
                            cell ->
                                    drawPlacementPreview(
                                            builder,
                                            current,
                                            scenario,
                                            localPlayerId,
                                            typeId,
                                            TacticalInputController.placementOriginX(
                                                    cell.cellX(), placingRules.footprintWidth()),
                                            TacticalInputController.placementOriginY(
                                                    cell.cellY(), placingRules.footprintHeight()),
                                            camera,
                                            scenario.terrainAppearance(),
                                            worldViewportWidth,
                                            viewportHeight));
                }
            }
        }

        drawMissionBanner(builder, current.mission(), worldViewportWidth, viewportHeight);
    }

    /** 在等距地面绘制建筑占地实时放置预览菱形网格与半透明虚影建筑（绿色合法，红色阻挡/不邻接）。 */
    private static void drawPlacementPreview(
            DrawPlan.Builder builder,
            WorldView world,
            PlayableScenario scenario,
            int playerId,
            int typeId,
            int originX,
            int originY,
            Camera camera,
            CellTerrainAppearance terrain,
            int maxWidth,
            int maxHeight) {
        Rules rules = scenario.rules();
        UnitRules unitRules = rules.unit(typeId);
        if (!unitRules.isStructure()) {
            return;
        }
        int width = unitRules.footprintWidth();
        int height = unitRules.footprintHeight();
        boolean adjacent =
                BuildingPlacement.hasPlacementAdjacency(
                        world, rules, playerId, originX, originY, width, height);
        boolean allValid = adjacent;
        float halfW = Math.max(6.0f, camera.tileWidth() * 0.5f * camera.zoom());
        float halfH = Math.max(3.0f, camera.tileHeight() * 0.5f * camera.zoom());
        for (int dy = 0; dy < height; dy++) {
            for (int dx = 0; dx < width; dx++) {
                int cx = originX + dx;
                int cy = originY + dy;
                boolean cellOk = adjacent && BuildingPlacement.isCellBuildable(world.map(), cx, cy);
                if (!cellOk) {
                    allValid = false;
                }
                int frame = cellOk ? HudOverlayAssets.FRAME_GREEN : HudOverlayAssets.FRAME_RED;
                float wx = terrain == null ? cx : terrain.displayX(cx, cy);
                float wy = terrain == null ? cy : terrain.displayY(cx, cy);
                int elev =
                        (terrain == null || !world.map().inBounds(cx, cy))
                                ? 0
                                : terrain.placement(cx, cy).map(CellPlacement::elevation).orElse(0);
                ScreenPoint center = camera.worldToScreen(wx + 0.5f, wy + 0.5f, elev);
                drawIsoDiamond(
                        builder, center.x(), center.y(), halfW, halfH, frame, maxWidth, maxHeight);
            }
        }
        if (scenario.worldAssets() == scenario.uiAssets()) {
            drawPlacementGhost(
                    builder, scenario, typeId, originX, originY, width, height, camera, terrain,
                    world, allValid, maxWidth, maxHeight);
        }
    }

    /** 绘制与实机相同的地基、主体、阴影和活动动画虚影。只画主体会缺吊臂、雷达和出口坡道。 */
    private static void drawPlacementGhost(
            DrawPlan.Builder builder,
            PlayableScenario scenario,
            int typeId,
            int originX,
            int originY,
            int width,
            int height,
            Camera camera,
            CellTerrainAppearance terrain,
            WorldView world,
            boolean allValid,
            int maxWidth,
            int maxHeight) {
        IsoSceneBinding.SpriteChoice choice = scenario.sceneBinding().choiceFor(typeId);
        float zoom = camera.zoom();
        float rectCenterX = originX + (width - 1) * 0.5f;
        float rectCenterY = originY + (height - 1) * 0.5f;
        float wx = terrain == null ? rectCenterX : terrain.displayX(rectCenterX, rectCenterY);
        float wy = terrain == null ? rectCenterY : terrain.displayY(rectCenterX, rectCenterY);
        int elevCellX = originX + (width - 1) / 2;
        int elevCellY = originY + (height - 1) / 2;
        int elev =
                (terrain == null || !world.map().inBounds(elevCellX, elevCellY))
                        ? 0
                        : terrain.placement(elevCellX, elevCellY)
                                .map(CellPlacement::elevation)
                                .orElse(0);
        ScreenPoint top = camera.worldToScreen(wx, wy, elev);
        RgbTint tint = allValid ? VALID_GHOST_TINT : INVALID_GHOST_TINT;
        int z = PREVIEW_Z + 3;
        List<IsoSceneBinding.StructureLayer> layers = choice.layers();
        for (int i = 0; i < layers.size(); i++) {
            IsoSceneBinding.StructureLayer layer = layers.get(i);
            if (!layer.belowBody()) {
                continue;
            }
            drawGhostSprite(
                    builder,
                    scenario,
                    layer.sprite(),
                    layer.frame(),
                    choice,
                    top,
                    zoom,
                    z,
                    tint,
                    maxWidth,
                    maxHeight);
            z++;
        }
        if (choice.shadowFrameOffset() > 0) {
            drawGhostSprite(
                    builder,
                    scenario,
                    choice.sprite(),
                    choice.frame() + choice.shadowFrameOffset(),
                    choice,
                    top,
                    zoom,
                    z,
                    tint,
                    maxWidth,
                    maxHeight);
            z++;
        }
        drawGhostSprite(
                builder,
                scenario,
                choice.sprite(),
                choice.frame(),
                choice,
                top,
                zoom,
                z,
                tint,
                maxWidth,
                maxHeight);
        z++;
        for (int i = 0; i < layers.size(); i++) {
            IsoSceneBinding.StructureLayer layer = layers.get(i);
            if (layer.belowBody()) {
                continue;
            }
            drawGhostSprite(
                    builder,
                    scenario,
                    layer.sprite(),
                    layer.frame(),
                    choice,
                    top,
                    zoom,
                    z,
                    tint,
                    maxWidth,
                    maxHeight);
            z++;
        }
    }

    /** 按建筑画布中心锚点绘制一张半透明放置虚影。 */
    private static void drawGhostSprite(
            DrawPlan.Builder builder,
            PlayableScenario scenario,
            AssetId spriteId,
            int frame,
            IsoSceneBinding.SpriteChoice choice,
            ScreenPoint top,
            float zoom,
            int z,
            RgbTint tint,
            int maxWidth,
            int maxHeight) {
        ShpSprite sprite = scenario.uiAssets().sprite(spriteId);
        if (sprite.frameCount() <= 0) {
            return;
        }
        int safeFrame = Math.min(Math.max(0, frame), sprite.frameCount() - 1);
        float drawW = sprite.width(safeFrame) * zoom;
        float drawH = sprite.height(safeFrame) * zoom;
        float anchorX = top.x() - drawW * 0.5f + choice.screenOffsetX() * zoom;
        float anchorY = top.y() - drawH * 0.5f + choice.screenOffsetY() * zoom;
        if (anchorX >= maxWidth
                || anchorX + drawW <= 0.0f
                || anchorY >= maxHeight
                || anchorY + drawH <= 0.0f) {
            return;
        }
        builder.addSprite(
                new SpriteDraw(
                        spriteId,
                        safeFrame,
                        anchorX,
                        anchorY,
                        z,
                        choice.palette(),
                        SpriteDraw.NO_FACTION_COLOR,
                        top.y(),
                        BlendMode.ALPHA,
                        0.65f,
                        tint,
                        zoom));
    }

    /** 绘制单个等距菱形边框及中心锚点。 */
    private static void drawIsoDiamond(
            DrawPlan.Builder builder,
            float cx,
            float cy,
            float halfW,
            float halfH,
            int frame,
            int maxWidth,
            int maxHeight) {
        int topX = Math.round(cx);
        int topY = Math.round(cy - halfH);
        int rightX = Math.round(cx + halfW);
        int rightY = Math.round(cy);
        int bottomX = Math.round(cx);
        int bottomY = Math.round(cy + halfH);
        int leftX = Math.round(cx - halfW);
        int leftY = Math.round(cy);
        drawSegment(builder, topX, topY, rightX, rightY, frame, PREVIEW_Z, maxWidth, maxHeight);
        drawSegment(
                builder, rightX, rightY, bottomX, bottomY, frame, PREVIEW_Z, maxWidth, maxHeight);
        drawSegment(builder, bottomX, bottomY, leftX, leftY, frame, PREVIEW_Z, maxWidth, maxHeight);
        drawSegment(builder, leftX, leftY, topX, topY, frame, PREVIEW_Z, maxWidth, maxHeight);
        fillClippedRect(
                builder, topX - 1, rightY - 1, 3, 3, frame, PREVIEW_Z + 1, maxWidth, maxHeight);
    }

    /** 用 Bresenham/线性步进在像素坐标间画 2×2 连续短线段。 */
    private static void drawSegment(
            DrawPlan.Builder builder,
            int x0,
            int y0,
            int x1,
            int y1,
            int frame,
            int z,
            int maxWidth,
            int maxHeight) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        if (steps <= 0) {
            fillClippedRect(builder, x0, y0, 2, 2, frame, z, maxWidth, maxHeight);
            return;
        }
        int stepIncrement = Math.max(1, steps / 14);
        for (int i = 0; i <= steps; i += stepIncrement) {
            int px = x0 + ((x1 - x0) * i) / steps;
            int py = y0 + ((y1 - y0) * i) / steps;
            fillClippedRect(builder, px, py, 2, 2, frame, z, maxWidth, maxHeight);
        }
        fillClippedRect(builder, x1, y1, 2, 2, frame, z, maxWidth, maxHeight);
    }

    /** 若对局已分出胜负，在世界视口上方居中使用程式化像素字块绘制 VICTORY / DEFEAT 横幅。 */
    private static void drawMissionBanner(
            DrawPlan.Builder builder, MissionView mission, int maxWidth, int maxHeight) {
        if (!mission.present()) {
            return;
        }
        MissionStatus status = mission.status();
        if (status != MissionStatus.VICTORY && status != MissionStatus.DEFEAT) {
            return;
        }
        String label = status == MissionStatus.VICTORY ? "VICTORY" : "DEFEAT";
        int borderFrame =
                status == MissionStatus.VICTORY
                        ? HudOverlayAssets.FRAME_GREEN
                        : HudOverlayAssets.FRAME_RED;
        int scale = 2;
        int letterAdvance = 6 * scale;
        int textWidth = label.length() * letterAdvance - scale;
        int bannerW = Math.min(maxWidth - 8, textWidth + 28);
        int bannerH = 26;
        if (bannerW <= 16 || maxHeight < bannerH + 8) {
            return;
        }
        int left = Math.max(4, (maxWidth - bannerW) / 2);
        int top = 12;
        fillClippedRect(
                builder,
                left,
                top,
                bannerW,
                bannerH,
                HudOverlayAssets.FRAME_DARK,
                BANNER_Z,
                maxWidth,
                maxHeight);
        fillClippedRect(
                builder, left, top, bannerW, 2, borderFrame, BANNER_Z + 1, maxWidth, maxHeight);
        fillClippedRect(
                builder,
                left,
                top + bannerH - 2,
                bannerW,
                2,
                borderFrame,
                BANNER_Z + 1,
                maxWidth,
                maxHeight);
        fillClippedRect(
                builder, left, top, 2, bannerH, borderFrame, BANNER_Z + 1, maxWidth, maxHeight);
        fillClippedRect(
                builder,
                left + bannerW - 2,
                top,
                2,
                bannerH,
                borderFrame,
                BANNER_Z + 1,
                maxWidth,
                maxHeight);

        int startX = left + (bannerW - textWidth) / 2;
        int startY = top + (bannerH - 7 * scale) / 2;
        for (int i = 0; i < label.length(); i++) {
            drawBitmapChar(
                    builder,
                    label.charAt(i),
                    startX + i * letterAdvance,
                    startY,
                    scale,
                    HudOverlayAssets.FRAME_WHITE,
                    maxWidth,
                    maxHeight);
        }
    }

    /** 使用内嵌 5×7 点阵描画胜负横幅大字，避免依赖任何外部字体纹理。 */
    private static void drawBitmapChar(
            DrawPlan.Builder builder,
            char ch,
            int originX,
            int originY,
            int scale,
            int frame,
            int maxWidth,
            int maxHeight) {
        int[] rows = glyphRows(ch);
        for (int row = 0; row < rows.length; row++) {
            int bits = rows[row];
            for (int col = 0; col < 5; col++) {
                if ((bits & (1 << (4 - col))) != 0) {
                    fillClippedRect(
                            builder,
                            originX + col * scale,
                            originY + row * scale,
                            scale,
                            scale,
                            frame,
                            BANNER_Z + 2,
                            maxWidth,
                            maxHeight);
                }
            }
        }
    }

    /** 返回 VICTORY / DEFEAT 所需字符的 5×7 点阵行位掩码。 */
    private static int[] glyphRows(char ch) {
        return switch (ch) {
            case 'V' -> new int[] {0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b01010, 0b00100};
            case 'I' -> new int[] {0b01110, 0b00100, 0b00100, 0b00100, 0b00100, 0b00100, 0b01110};
            case 'C' -> new int[] {0b01110, 0b10001, 0b10000, 0b10000, 0b10000, 0b10001, 0b01110};
            case 'T' -> new int[] {0b11111, 0b00100, 0b00100, 0b00100, 0b00100, 0b00100, 0b00100};
            case 'O' -> new int[] {0b01110, 0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b01110};
            case 'R' -> new int[] {0b11110, 0b10001, 0b10001, 0b11110, 0b10100, 0b10010, 0b10001};
            case 'Y' -> new int[] {0b10001, 0b10001, 0b01010, 0b00100, 0b00100, 0b00100, 0b00100};
            case 'D' -> new int[] {0b11110, 0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b11110};
            case 'E' -> new int[] {0b11111, 0b10000, 0b10000, 0b11110, 0b10000, 0b10000, 0b11111};
            case 'F' -> new int[] {0b11111, 0b10000, 0b10000, 0b11110, 0b10000, 0b10000, 0b10000};
            case 'A' -> new int[] {0b01110, 0b10001, 0b10001, 0b11111, 0b10001, 0b10001, 0b10001};
            default -> new int[] {0, 0, 0, 0, 0, 0, 0};
        };
    }

    /**
     * 在实体锚点上方绘制分档彩色生命条与 1px 深色边框。
     *
     * <p>单格单位以所站格中心（脚点）为锚点、按缩放等比上抬固定高度，因此生命条始终贴在头顶且不会随精灵帧尺寸或缩放跳动；多格建筑以占地菱形顶点为锚点上抬。
     */
    private static void drawHealthBar(
            DrawPlan.Builder builder,
            IsoScenePicker.EntityScreenBounds entity,
            PlayableScenario scenario,
            Camera camera,
            int maxWidth,
            int maxHeight) {
        IsoScenePicker.ScreenBox box = entity.box();
        float zoom = camera.zoom();
        int barWidth;
        int top;
        if (isStructure(scenario, entity.typeId())) {
            barWidth = Math.max(16, Math.round(box.width() * 0.6f));
            top = Math.round(box.top() - STRUCTURE_BAR_RAISE_PX * zoom);
        } else if (isInfantry(scenario, entity.typeId())) {
            barWidth = Math.max(8, Math.round(INFANTRY_BAR_WIDTH_PX * zoom));
            top = Math.round(box.centerY() - INFANTRY_BAR_RAISE_PX * zoom);
        } else {
            barWidth = Math.max(12, Math.round(VEHICLE_BAR_WIDTH_PX * zoom));
            top = Math.round(box.centerY() - VEHICLE_BAR_RAISE_PX * zoom);
        }
        int left = Math.round(box.centerX()) - barWidth / 2;
        // 深色外框 4px 高（上下各 1px，左右各 1px）
        fillClippedRect(
                builder,
                left - 1,
                top - 1,
                barWidth + 2,
                4,
                HudOverlayAssets.FRAME_DARK,
                HEALTH_BAR_Z,
                maxWidth,
                maxHeight);
        int health = entity.health();
        int maxHealth = Math.max(1, entity.maxHealth());
        int fillWidth =
                health <= 0 ? 0 : Math.max(1, Math.round((float) barWidth * health / maxHealth));
        fillWidth = Math.min(barWidth, fillWidth);
        if (fillWidth > 0) {
            int colorFrame;
            if ((long) health * 2L > maxHealth) {
                colorFrame = HudOverlayAssets.FRAME_GREEN;
            } else if ((long) health * 4L > maxHealth) {
                colorFrame = HudOverlayAssets.FRAME_YELLOW;
            } else {
                colorFrame = HudOverlayAssets.FRAME_RED;
            }
            fillClippedRect(
                    builder,
                    left,
                    top,
                    fillWidth,
                    2,
                    colorFrame,
                    HEALTH_BAR_Z + 1,
                    maxWidth,
                    maxHeight);
        }
    }

    /** 绘制裁剪到世界视口内的鼠标框选线框。 */
    private static void drawMarqueeBox(
            DrawPlan.Builder builder,
            TacticalInputController.MarqueeRect rect,
            int maxWidth,
            int maxHeight) {
        int left = Math.round(rect.left());
        int top = Math.round(rect.top());
        int right = Math.round(rect.right());
        int bottom = Math.round(rect.bottom());
        int width = Math.max(1, right - left + 1);
        int height = Math.max(1, bottom - top + 1);
        int frame = HudOverlayAssets.FRAME_MARQUEE;
        fillClippedRect(builder, left, top, width, 1, frame, MARQUEE_Z, maxWidth, maxHeight);
        fillClippedRect(builder, left, bottom, width, 1, frame, MARQUEE_Z, maxWidth, maxHeight);
        fillClippedRect(builder, left, top, 1, height, frame, MARQUEE_Z, maxWidth, maxHeight);
        fillClippedRect(builder, right, top, 1, height, frame, MARQUEE_Z, maxWidth, maxHeight);
    }

    /** 绘制世界坐标系中按时间收缩的命令落地回馈标。 */
    private static void drawOrderMarker(
            DrawPlan.Builder builder,
            TacticalInputController.OrderMarker marker,
            Camera camera,
            long nowNanos,
            int maxWidth,
            int maxHeight) {
        ScreenPoint pt = camera.worldToScreen(marker.worldX(), marker.worldY(), marker.elevation());
        int cx = Math.round(pt.x());
        int cy = Math.round(pt.y());
        float progress = marker.progress(nowNanos);
        int radius = Math.max(2, Math.round((1.0f - progress) * 14.0f + 3.0f));
        int frame =
                switch (marker.kind()) {
                    case MOVE -> HudOverlayAssets.FRAME_GREEN;
                    case ATTACK -> HudOverlayAssets.FRAME_RED;
                    case ATTACK_MOVE -> HudOverlayAssets.FRAME_AMBER;
                    case GUARD, STOP -> HudOverlayAssets.FRAME_SKY;
                };
        // 四向向心收敛臂与中心亮点
        int arm = Math.max(3, radius / 2);
        fillClippedRect(builder, cx - radius, cy, arm, 2, frame, MARKER_Z, maxWidth, maxHeight);
        fillClippedRect(
                builder, cx + radius - arm + 1, cy, arm, 2, frame, MARKER_Z, maxWidth, maxHeight);
        fillClippedRect(builder, cx, cy - radius, 2, arm, frame, MARKER_Z, maxWidth, maxHeight);
        fillClippedRect(
                builder, cx, cy + radius - arm + 1, 2, arm, frame, MARKER_Z, maxWidth, maxHeight);
        fillClippedRect(builder, cx - 1, cy - 1, 2, 2, frame, MARKER_Z + 1, maxWidth, maxHeight);
    }

    /** 在攻击移动、出售或维修瞄准模式下围绕指针绘制四向小准星。 */
    private static void drawCrosshair(
            DrawPlan.Builder builder,
            int cx,
            int cy,
            int armFrame,
            int centerFrame,
            int maxWidth,
            int maxHeight) {
        fillClippedRect(builder, cx - 8, cy, 5, 1, armFrame, CURSOR_Z, maxWidth, maxHeight);
        fillClippedRect(builder, cx + 4, cy, 5, 1, armFrame, CURSOR_Z, maxWidth, maxHeight);
        fillClippedRect(builder, cx, cy - 8, 1, 5, armFrame, CURSOR_Z, maxWidth, maxHeight);
        fillClippedRect(builder, cx, cy + 4, 1, 5, armFrame, CURSOR_Z, maxWidth, maxHeight);
        fillClippedRect(builder, cx, cy, 1, 1, centerFrame, CURSOR_Z + 1, maxWidth, maxHeight);
    }

    /** 把实心矩形先裁剪到 {@code [0, maxWidth) × [0, maxHeight)}，再用 64/8/1 分片条高效平铺。 */
    private static void fillClippedRect(
            DrawPlan.Builder builder,
            int x,
            int y,
            int width,
            int height,
            int frame,
            int z,
            int maxWidth,
            int maxHeight) {
        if (width <= 0 || height <= 0 || maxWidth <= 0 || maxHeight <= 0) {
            return;
        }
        int x0 = Math.max(0, x);
        int y0 = Math.max(0, y);
        int x1 = Math.min(maxWidth, x + width);
        int y1 = Math.min(maxHeight, y + height);
        int cw = x1 - x0;
        int ch = y1 - y0;
        if (cw <= 0 || ch <= 0) {
            return;
        }
        if (ch <= 4) {
            for (int row = 0; row < ch; row++) {
                tileHorizontal(builder, x0, y0 + row, cw, frame, z);
            }
            return;
        }
        for (int col = 0; col < cw; col++) {
            tileVertical(builder, x0 + col, y0, ch, frame, z);
        }
    }

    /** 水平方向用 64px / 8px / 1px 条带拼满。 */
    private static void tileHorizontal(
            DrawPlan.Builder builder, int x, int y, int width, int frame, int z) {
        int cursor = x;
        int remaining = width;
        while (remaining > 0) {
            AssetId sprite;
            int step;
            if (remaining >= 64) {
                sprite = HudOverlayAssets.HBAR64_ID;
                step = 64;
            } else if (remaining >= 8) {
                sprite = HudOverlayAssets.HBAR8_ID;
                step = 8;
            } else {
                sprite = HudOverlayAssets.PIXEL_ID;
                step = 1;
            }
            builder.addSprite(
                    new SpriteDraw(
                            sprite,
                            frame,
                            cursor,
                            y,
                            z,
                            HudOverlayAssets.PALETTE_ID,
                            SpriteDraw.NO_FACTION_COLOR));
            cursor += step;
            remaining -= step;
        }
    }

    /** 垂直方向用 64px / 8px / 1px 条带拼满。 */
    private static void tileVertical(
            DrawPlan.Builder builder, int x, int y, int height, int frame, int z) {
        int cursor = y;
        int remaining = height;
        while (remaining > 0) {
            AssetId sprite;
            int step;
            if (remaining >= 64) {
                sprite = HudOverlayAssets.VBAR64_ID;
                step = 64;
            } else if (remaining >= 8) {
                sprite = HudOverlayAssets.VBAR8_ID;
                step = 8;
            } else {
                sprite = HudOverlayAssets.PIXEL_ID;
                step = 1;
            }
            builder.addSprite(
                    new SpriteDraw(
                            sprite,
                            frame,
                            x,
                            cursor,
                            z,
                            HudOverlayAssets.PALETTE_ID,
                            SpriteDraw.NO_FACTION_COLOR));
            cursor += step;
            remaining -= step;
        }
    }

    /** 判断类型是否为建筑。 */
    private static boolean isStructure(PlayableScenario scenario, int typeId) {
        Rules rules = scenario.rules();
        return rules.hasUnit(typeId) && rules.unit(typeId).isStructure();
    }

    /** 判断类型是否绑定了步兵序列动画。 */
    private static boolean isInfantry(PlayableScenario scenario, int typeId) {
        return scenario.sceneBinding().choiceFor(typeId).infantryAnim() != null;
    }

    /** 绘制原版风格单位→目的地/目标的 1px 实线，并在终点画 3×3 方点；起点随单位插值位置每帧刷新。 */
    private static void drawOrderLine(
            DrawPlan.Builder builder,
            TacticalInputController.OrderLine line,
            Map<Integer, IsoScenePicker.EntityScreenBounds> boundsById,
            Camera camera,
            CellTerrainAppearance terrain,
            int maxWidth,
            int maxHeight) {
        IsoScenePicker.EntityScreenBounds unit = boundsById.get(line.unitId());
        if (unit == null) {
            return;
        }
        float endX;
        float endY;
        if (line.targetsEntity()) {
            IsoScenePicker.EntityScreenBounds target = boundsById.get(line.targetEntityId());
            if (target == null) {
                return;
            }
            endX = target.box().centerX();
            endY = target.box().centerY();
        } else {
            int cx = line.targetCellX();
            int cy = line.targetCellY();
            float centre = WorldViewIsoScene.UNIT_DISPLAY_CENTRE_OFFSET;
            float wx = (terrain == null ? cx : terrain.displayX(cx, cy)) + centre;
            float wy = (terrain == null ? cy : terrain.displayY(cx, cy)) + centre;
            int elev =
                    terrain == null
                            ? 0
                            : terrain.placement(cx, cy).map(CellPlacement::elevation).orElse(0);
            ScreenPoint end = camera.worldToScreen(wx, wy, elev);
            endX = end.x();
            endY = end.y();
        }
        int frame =
                switch (line.kind()) {
                    case ATTACK -> HudOverlayAssets.FRAME_RED;
                    case ATTACK_MOVE -> HudOverlayAssets.FRAME_AMBER;
                    default -> HudOverlayAssets.FRAME_GREEN;
                };
        int x0 = Math.round(unit.box().centerX());
        int y0 = Math.round(unit.box().centerY());
        int x1 = Math.round(endX);
        int y1 = Math.round(endY);
        drawPixelLine(builder, x0, y0, x1, y1, frame, ORDER_LINE_Z, maxWidth, maxHeight);
        fillClippedRect(
                builder, x1 - 1, y1 - 1, 3, 3, frame, ORDER_LINE_Z + 1, maxWidth, maxHeight);
    }

    /** 用 Bresenham 光栅化 1px 实线，并把同一行（或同一列）的连续像素合并为单条带以减少精灵数量。 */
    static void drawPixelLine(
            DrawPlan.Builder builder,
            int x0,
            int y0,
            int x1,
            int y1,
            int frame,
            int z,
            int maxWidth,
            int maxHeight) {
        int dx = Math.abs(x1 - x0);
        int dy = -Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        boolean horizontalRuns = dx >= -dy;
        int err = dx + dy;
        int x = x0;
        int y = y0;
        int runStartX = x;
        int runStartY = y;
        while (true) {
            boolean last = x == x1 && y == y1;
            int e2 = 2 * err;
            int nextX = x;
            int nextY = y;
            if (!last) {
                if (e2 >= dy) {
                    err += dy;
                    nextX += sx;
                }
                if (e2 <= dx) {
                    err += dx;
                    nextY += sy;
                }
            }
            boolean runBreaks = last || (horizontalRuns ? nextY != y : nextX != x);
            if (runBreaks) {
                int left = Math.min(runStartX, x);
                int topY = Math.min(runStartY, y);
                int w = Math.abs(x - runStartX) + 1;
                int h = Math.abs(y - runStartY) + 1;
                fillClippedRect(builder, left, topY, w, h, frame, z, maxWidth, maxHeight);
                runStartX = nextX;
                runStartY = nextY;
            }
            if (last) {
                return;
            }
            x = nextX;
            y = nextY;
        }
    }
}

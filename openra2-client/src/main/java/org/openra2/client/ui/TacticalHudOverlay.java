package org.openra2.client.ui;

import java.util.List;
import java.util.Objects;
import org.openra2.client.app.TacticalInputController;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.ScreenPoint;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.scene.IsoScenePicker;

/**
 * 在主渲染线程无缩放叠加通道（{@link org.openra2.renderer.scene.OverlayRenderPass}）中绘制战术世界 HUD。
 *
 * <p>绘制项包括：选中角标（友方白色、敌方红色）、悬停微标、分档彩色生命条、拖拽框选矩形、地面/目标指令回馈标记与攻击移动瞄准准星。所有几何均按世界视口边界严格裁剪且深度 {@link
 * #HUD_Z} 低于右侧边栏（{@code 10_000}），绝不遮挡或污染侧边栏像素。
 */
public final class TacticalHudOverlay {

    /** 战术 HUD 起始绘制深度，位于世界之上但低于右侧侧边栏（{@code 10_000}）。 */
    public static final int HUD_Z = 9_000;

    private static final int HEALTH_BAR_Z = HUD_Z + 20;
    private static final int MARQUEE_Z = HUD_Z + 50;
    private static final int MARKER_Z = HUD_Z + 80;
    private static final int CURSOR_Z = HUD_Z + 120;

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

        List<IsoScenePicker.EntityScreenBounds> projected =
                IsoScenePicker.projectEntities(
                        previous,
                        current,
                        alpha,
                        camera,
                        scenario.sceneBinding(),
                        scenario.worldAssets(),
                        scenario.terrainAppearance());
        int localPlayerId = scenario.localPlayerId();
        int hoveredId = input.hoveredEntityId();

        for (int i = 0; i < projected.size(); i++) {
            IsoScenePicker.EntityScreenBounds entity = projected.get(i);
            IsoScenePicker.ScreenBox box = entity.box();
            if (!box.intersects(
                    -16.0f, -16.0f, worldViewportWidth + 16.0f, viewportHeight + 16.0f)) {
                continue;
            }
            boolean isSelected = input.selection().isSelected(entity.entityId());
            boolean isHovered = entity.entityId() == hoveredId && !isSelected;
            boolean isDamaged = entity.health() < entity.maxHealth();

            if (isSelected) {
                int frame =
                        entity.ownerId() == localPlayerId
                                ? HudOverlayAssets.FRAME_WHITE
                                : HudOverlayAssets.FRAME_RED;
                drawSelectionBrackets(builder, box, frame, 2, worldViewportWidth, viewportHeight);
            } else if (isHovered) {
                drawSelectionBrackets(
                        builder,
                        box,
                        HudOverlayAssets.FRAME_HOVER,
                        1,
                        worldViewportWidth,
                        viewportHeight);
            }
            if (isSelected || isHovered || isDamaged) {
                drawHealthBar(builder, entity, worldViewportWidth, viewportHeight);
            }
        }

        input.activeMarquee()
                .ifPresent(
                        rect -> drawMarqueeBox(builder, rect, worldViewportWidth, viewportHeight));

        List<TacticalInputController.OrderMarker> markers = input.activeOrderMarkers(nowNanos);
        for (int i = 0; i < markers.size(); i++) {
            drawOrderMarker(
                    builder, markers.get(i), camera, nowNanos, worldViewportWidth, viewportHeight);
        }

        if (input.commandMode() == TacticalInputController.CommandMode.ATTACK_MOVE
                && cursorInside
                && cursorX >= 0.0f
                && cursorX < worldViewportWidth
                && cursorY >= 0.0f
                && cursorY < viewportHeight) {
            drawAttackMoveCrosshair(
                    builder,
                    Math.round(cursorX),
                    Math.round(cursorY),
                    worldViewportWidth,
                    viewportHeight);
        }
    }

    /** 绘制选中或悬停单位四角 L 形角标。 */
    private static void drawSelectionBrackets(
            DrawPlan.Builder builder,
            IsoScenePicker.ScreenBox box,
            int frame,
            int thickness,
            int maxWidth,
            int maxHeight) {
        int left = Math.round(box.left());
        int top = Math.round(box.top());
        int right = Math.max(left + 4, Math.round(box.left() + box.width()) - 1);
        int bottom = Math.max(top + 4, Math.round(box.top() + box.height()) - 1);
        int spanW = right - left + 1;
        int spanH = bottom - top + 1;
        int arm =
                thickness == 1
                        ? Math.max(3, Math.min(5, Math.min(spanW, spanH) / 4))
                        : Math.max(4, Math.min(10, Math.min(spanW, spanH) / 4));

        // 左上角
        fillClippedRect(builder, left, top, arm, thickness, frame, HUD_Z, maxWidth, maxHeight);
        fillClippedRect(builder, left, top, thickness, arm, frame, HUD_Z, maxWidth, maxHeight);
        // 右上角
        fillClippedRect(
                builder, right - arm + 1, top, arm, thickness, frame, HUD_Z, maxWidth, maxHeight);
        fillClippedRect(
                builder,
                right - thickness + 1,
                top,
                thickness,
                arm,
                frame,
                HUD_Z,
                maxWidth,
                maxHeight);
        // 左下角
        fillClippedRect(
                builder,
                left,
                bottom - thickness + 1,
                arm,
                thickness,
                frame,
                HUD_Z,
                maxWidth,
                maxHeight);
        fillClippedRect(
                builder, left, bottom - arm + 1, thickness, arm, frame, HUD_Z, maxWidth, maxHeight);
        // 右下角
        fillClippedRect(
                builder,
                right - arm + 1,
                bottom - thickness + 1,
                arm,
                thickness,
                frame,
                HUD_Z,
                maxWidth,
                maxHeight);
        fillClippedRect(
                builder,
                right - thickness + 1,
                bottom - arm + 1,
                thickness,
                arm,
                frame,
                HUD_Z,
                maxWidth,
                maxHeight);
    }

    /** 在实体包围盒正上方绘制分档彩色生命条与 1px 深色边框。 */
    private static void drawHealthBar(
            DrawPlan.Builder builder,
            IsoScenePicker.EntityScreenBounds entity,
            int maxWidth,
            int maxHeight) {
        IsoScenePicker.ScreenBox box = entity.box();
        int barWidth = clampInt(Math.round(box.width() * 0.8f), 16, 48);
        int left = Math.round(box.centerX()) - barWidth / 2;
        int top = Math.max(2, Math.round(box.top()) - 6);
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

    /** 在攻击移动瞄准模式下围绕指针绘制四向小准星。 */
    private static void drawAttackMoveCrosshair(
            DrawPlan.Builder builder, int cx, int cy, int maxWidth, int maxHeight) {
        int frame = HudOverlayAssets.FRAME_AMBER;
        fillClippedRect(builder, cx - 8, cy, 5, 1, frame, CURSOR_Z, maxWidth, maxHeight);
        fillClippedRect(builder, cx + 4, cy, 5, 1, frame, CURSOR_Z, maxWidth, maxHeight);
        fillClippedRect(builder, cx, cy - 8, 1, 5, frame, CURSOR_Z, maxWidth, maxHeight);
        fillClippedRect(builder, cx, cy + 4, 1, 5, frame, CURSOR_Z, maxWidth, maxHeight);
        fillClippedRect(
                builder,
                cx,
                cy,
                1,
                1,
                HudOverlayAssets.FRAME_RED,
                CURSOR_Z + 1,
                maxWidth,
                maxHeight);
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

    /** 钳制整数区间。 */
    private static int clampInt(int value, int min, int max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}

package org.openra2.renderer.api;

import java.util.Objects;
import org.openra2.core.math.Fixed16;

/**
 * 等距摄像机，负责把世界坐标投影到屏幕像素。
 *
 * <p>世界单位为单元格：{@code 1.0} 表示一个单元格的边长。(0, 0) 映射到未平移、未缩放时的屏幕原点附近，投影公式为：
 *
 * <pre>
 * screenX = (worldX - worldY) * (tileWidth / 2) * zoom - originX
 * screenY = (worldX + worldY - elevation) * (tileHeight / 2) * zoom - originY
 * </pre>
 *
 * <p>经典 RA2 单元格使用 {@link #CLASSIC_TILE_WIDTH}×{@link #CLASSIC_TILE_HEIGHT}，在缩放为 1、原点为 0 时退化为 {@code
 * px = (x - y) * 30}、{@code py = (x + y - elevation) * 15}。高度等级来自地图单元格，每个等级抬升半个图块高度（60×30 约定下为 15
 * 像素），使高地和悬崖在屏幕上向上升起。该点是单元格菱形的顶点（顶部），把 60×30 的图块位图贴到屏幕时，应再向左偏移半个图块宽度。未指定高度时按 0 处理，以保持平面投影。
 *
 * <p>本类型不是线程安全的，由客户端主线程持有。位置和缩放可以使用浮点，因为它们只服务于视觉插值，不写回模拟。
 */
public final class Camera {

    /** 经典 RA2 等距单元格在缩放为 1 时的屏幕宽度（像素）。 */
    public static final int CLASSIC_TILE_WIDTH = 60;

    /** 经典 RA2 等距单元格在缩放为 1 时的屏幕高度（像素）。 */
    public static final int CLASSIC_TILE_HEIGHT = 30;

    private final int tileWidth;
    private final int tileHeight;
    private float originX;
    private float originY;
    private float zoom;
    private int viewportWidth;
    private int viewportHeight;

    /**
     * 用图块像素尺寸和视口大小构造摄像机。
     *
     * @param tileWidth 单个单元格在 1.0 缩放、正对投影下的屏幕宽度（像素），必须为正
     * @param tileHeight 单个单元格在 1.0 缩放、正对投影下的屏幕高度（像素），必须为正
     * @param viewportWidth 视口宽度（像素），必须为正
     * @param viewportHeight 视口高度（像素），必须为正
     * @throws IllegalArgumentException 若任一尺寸不是正数
     */
    public Camera(int tileWidth, int tileHeight, int viewportWidth, int viewportHeight) {
        if (tileWidth <= 0 || tileHeight <= 0) {
            throw new IllegalArgumentException(
                    "图块尺寸必须为正: tileWidth=" + tileWidth + ", tileHeight=" + tileHeight);
        }
        if (viewportWidth <= 0 || viewportHeight <= 0) {
            throw new IllegalArgumentException(
                    "视口尺寸必须为正: viewportWidth="
                            + viewportWidth
                            + ", viewportHeight="
                            + viewportHeight);
        }
        this.tileWidth = tileWidth;
        this.tileHeight = tileHeight;
        this.viewportWidth = viewportWidth;
        this.viewportHeight = viewportHeight;
        this.originX = 0.0f;
        this.originY = 0.0f;
        this.zoom = 1.0f;
    }

    /**
     * 创建使用经典 RA2 60×30 菱形投影的摄像机。
     *
     * @param viewportWidth 视口宽度（像素），必须为正
     * @param viewportHeight 视口高度（像素），必须为正
     * @return 摄像机，永不为 {@code null}
     * @throws IllegalArgumentException 若视口尺寸不是正数
     */
    public static Camera classicRa2(int viewportWidth, int viewportHeight) {
        return new Camera(CLASSIC_TILE_WIDTH, CLASSIC_TILE_HEIGHT, viewportWidth, viewportHeight);
    }

    /**
     * 返回图块宽度。
     *
     * @return 图块宽度（像素）
     */
    public int tileWidth() {
        return tileWidth;
    }

    /**
     * 返回图块高度。
     *
     * @return 图块高度（像素）
     */
    public int tileHeight() {
        return tileHeight;
    }

    /**
     * 返回一个高度等级在缩放为 1 时对应的屏幕 Y 偏移（像素）。
     *
     * <p>按 60×30 等距约定，该值等于半个图块高度。
     *
     * @return 每级像素数，恒为正
     */
    public int pixelsPerHeightLevel() {
        return tileHeight / 2;
    }

    /**
     * 返回指定高度等级在当前缩放下应从屏幕 Y 中减去的偏移。
     *
     * @param elevation 单元格高度等级
     * @return 屏幕 Y 偏移，单位为像素
     */
    public float elevationOffset(int elevation) {
        return elevation * (tileHeight / 2.0f) * zoom;
    }

    /**
     * 返回当前视口宽度。
     *
     * @return 视口宽度（像素）
     */
    public int viewportWidth() {
        return viewportWidth;
    }

    /**
     * 返回当前视口高度。
     *
     * @return 视口高度（像素）
     */
    public int viewportHeight() {
        return viewportHeight;
    }

    /**
     * 返回摄像机原点的屏幕 X 偏移。
     *
     * @return 屏幕 X 偏移
     */
    public float originX() {
        return originX;
    }

    /**
     * 返回摄像机原点的屏幕 Y 偏移。
     *
     * @return 屏幕 Y 偏移
     */
    public float originY() {
        return originY;
    }

    /**
     * 返回缩放倍数。
     *
     * @return 缩放倍数，恒为正
     */
    public float zoom() {
        return zoom;
    }

    /**
     * 设置摄像机原点的屏幕偏移。
     *
     * @param originX 屏幕 X 偏移
     * @param originY 屏幕 Y 偏移
     */
    public void setOrigin(float originX, float originY) {
        this.originX = originX;
        this.originY = originY;
    }

    /**
     * 设置缩放倍数。
     *
     * @param zoom 缩放倍数，必须为正且为有限值
     * @throws IllegalArgumentException 若缩放不是正的有限值
     */
    public void setZoom(float zoom) {
        if (!(zoom > 0.0f) || Float.isInfinite(zoom)) {
            throw new IllegalArgumentException("缩放必须是正的有限值: " + zoom);
        }
        this.zoom = zoom;
    }

    /**
     * 更新视口像素尺寸。
     *
     * @param viewportWidth 视口宽度，必须为正
     * @param viewportHeight 视口高度，必须为正
     * @throws IllegalArgumentException 若任一尺寸不是正数
     */
    public void resizeViewport(int viewportWidth, int viewportHeight) {
        if (viewportWidth <= 0 || viewportHeight <= 0) {
            throw new IllegalArgumentException(
                    "视口尺寸必须为正: viewportWidth="
                            + viewportWidth
                            + ", viewportHeight="
                            + viewportHeight);
        }
        this.viewportWidth = viewportWidth;
        this.viewportHeight = viewportHeight;
    }

    /**
     * 返回原点对齐到整数像素的独立副本，供单帧渲染与 HUD 使用。
     *
     * <p>平移与缩放可以累积亚像素原点，但调色盘精灵按最近邻采样：若原点带小数，所有图块与精灵都会落在半像素位置，纹素在像素边界上被重复或丢弃，表现为锯齿与“发虚”。渲染前把原点四舍五入到整数像素，可在
     * 1.0 缩放下保证每个纹素恰好映射一个屏幕像素，同时不影响本摄像机自身的平滑滚屏状态。
     *
     * @return 原点已取整的新摄像机，永不为 {@code null}
     */
    public Camera pixelSnapped() {
        Camera snapped = new Camera(tileWidth, tileHeight, viewportWidth, viewportHeight);
        snapped.zoom = zoom;
        snapped.originX = Math.round(originX);
        snapped.originY = Math.round(originY);
        return snapped;
    }

    /**
     * 把定点世界坐标投影到屏幕。
     *
     * @param worldX 世界 X，不得为 {@code null}
     * @param worldY 世界 Y，不得为 {@code null}
     * @return 屏幕坐标，永不为 {@code null}
     * @throws NullPointerException 若任一坐标为 {@code null}
     */
    public ScreenPoint worldToScreen(Fixed16 worldX, Fixed16 worldY) {
        Objects.requireNonNull(worldX, "worldX");
        Objects.requireNonNull(worldY, "worldY");
        return worldToScreen(FixedConversions.toFloat(worldX), FixedConversions.toFloat(worldY));
    }

    /**
     * 把浮点世界坐标投影到屏幕，供插值后的位置使用。
     *
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @return 屏幕坐标，永不为 {@code null}
     */
    public ScreenPoint worldToScreen(float worldX, float worldY) {
        return worldToScreen(worldX, worldY, 0);
    }

    /**
     * 把浮点世界坐标和单元格高度投影到屏幕。
     *
     * <p>高度每升高一级，屏幕 Y 减去半个图块高度乘以缩放，使高地在画面上向上抬升。
     *
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param elevation 单元格高度等级
     * @return 屏幕坐标，永不为 {@code null}
     */
    public ScreenPoint worldToScreen(float worldX, float worldY, int elevation) {
        float screenX = (worldX - worldY) * (tileWidth / 2.0f) * zoom - originX;
        float screenY = (worldX + worldY - elevation) * (tileHeight / 2.0f) * zoom - originY;
        return new ScreenPoint(screenX, screenY);
    }

    /**
     * 把屏幕坐标反投影到海拔为 0 的世界平面。
     *
     * @param screen 屏幕坐标，不得为 {@code null}
     * @return 世界坐标，永不为 {@code null}
     * @throws NullPointerException 若 {@code screen} 为 {@code null}
     */
    public WorldPoint screenToWorld(ScreenPoint screen) {
        return screenToWorld(screen, 0);
    }

    /**
     * 把屏幕坐标按指定高度等级反投影到世界平面，作为 {@link #worldToScreen(float, float, int)} 的精确逆变换。
     *
     * @param screen 屏幕坐标，不得为 {@code null}
     * @param elevation 目标平面高度等级
     * @return 世界坐标，永不为 {@code null}
     * @throws NullPointerException 若 {@code screen} 为 {@code null}
     */
    public WorldPoint screenToWorld(ScreenPoint screen, int elevation) {
        Objects.requireNonNull(screen, "screen");
        float u = (screen.x() + originX) / zoom;
        float v = (screen.y() + originY) / zoom;
        float xMinusY = u / (tileWidth / 2.0f);
        float xPlusY = v / (tileHeight / 2.0f) + elevation;
        float worldX = (xMinusY + xPlusY) / 2.0f;
        float worldY = (xPlusY - xMinusY) / 2.0f;
        return new WorldPoint(worldX, worldY);
    }

    /**
     * 把世界坐标投影到屏幕，但忽略当前原点偏移。
     *
     * <p>用于在尚未选定原点时计算包围盒，再交给 {@link #centerScreenBounds(float, float, float, float)}。
     *
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @return 未平移的屏幕坐标，永不为 {@code null}
     */
    public ScreenPoint projectUntranslated(float worldX, float worldY) {
        return projectUntranslated(worldX, worldY, 0);
    }

    /**
     * 把世界坐标和单元格高度投影到屏幕，但忽略当前原点偏移。
     *
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param elevation 单元格高度等级
     * @return 未平移的屏幕坐标，永不为 {@code null}
     */
    public ScreenPoint projectUntranslated(float worldX, float worldY, int elevation) {
        float screenX = (worldX - worldY) * (tileWidth / 2.0f) * zoom;
        float screenY = (worldX + worldY - elevation) * (tileHeight / 2.0f) * zoom;
        return new ScreenPoint(screenX, screenY);
    }

    /**
     * 把指定世界坐标处的单元格菱形中心对准视口中心，不改变缩放。
     *
     * <p>用于固定一比一比例的游戏窗口取景：镜头只做平移，不会把整张地图缩小后塞进窗口。
     *
     * @param worldX 世界 X
     * @param worldY 世界 Y
     */
    public void lookAt(float worldX, float worldY) {
        lookAt(worldX, worldY, 0);
    }

    /**
     * 把指定世界坐标和高度处的单元格菱形中心对准视口中心，不改变缩放。
     *
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param elevation 单元格高度等级
     */
    public void lookAt(float worldX, float worldY, int elevation) {
        ScreenPoint top = projectUntranslated(worldX, worldY, elevation);
        float midY = top.y() + (tileHeight / 2.0f) * zoom;
        this.originX = top.x() - viewportWidth / 2.0f;
        this.originY = midY - viewportHeight / 2.0f;
    }

    /**
     * 把在原点为零时得到的屏幕包围盒对齐到视口中心。
     *
     * @param minX 包围盒左缘
     * @param minY 包围盒上缘
     * @param maxX 包围盒右缘，必须不小于 {@code minX}
     * @param maxY 包围盒下缘，必须不小于 {@code minY}
     * @throws IllegalArgumentException 若包围盒宽高为负或不是有限值
     */
    public void centerScreenBounds(float minX, float minY, float maxX, float maxY) {
        if (!Float.isFinite(minX)
                || !Float.isFinite(minY)
                || !Float.isFinite(maxX)
                || !Float.isFinite(maxY)
                || maxX < minX
                || maxY < minY) {
            throw new IllegalArgumentException(
                    "屏幕包围盒必须是有限值且右下不小于左上: (" + minX + "," + minY + ")-(" + maxX + "," + maxY + ")");
        }
        float boundsWidth = maxX - minX;
        float boundsHeight = maxY - minY;
        this.originX = minX - (viewportWidth - boundsWidth) / 2.0f;
        this.originY = minY - (viewportHeight - boundsHeight) / 2.0f;
    }
}

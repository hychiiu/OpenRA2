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
 * screenY = (worldX + worldY) * (tileHeight / 2) * zoom - originY
 * </pre>
 *
 * <p>本类型不是线程安全的，由客户端主线程持有。位置和缩放可以使用浮点，因为它们只服务于视觉插值，不写回模拟。
 */
public final class Camera {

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
        float screenX = (worldX - worldY) * (tileWidth / 2.0f) * zoom - originX;
        float screenY = (worldX + worldY) * (tileHeight / 2.0f) * zoom - originY;
        return new ScreenPoint(screenX, screenY);
    }

    /**
     * 把屏幕坐标反投影到世界平面。
     *
     * @param screen 屏幕坐标，不得为 {@code null}
     * @return 世界坐标，永不为 {@code null}
     * @throws NullPointerException 若 {@code screen} 为 {@code null}
     */
    public WorldPoint screenToWorld(ScreenPoint screen) {
        Objects.requireNonNull(screen, "screen");
        float u = (screen.x() + originX) / zoom;
        float v = (screen.y() + originY) / zoom;
        float xMinusY = u / (tileWidth / 2.0f);
        float xPlusY = v / (tileHeight / 2.0f);
        float worldX = (xMinusY + xPlusY) / 2.0f;
        float worldY = (xPlusY - xMinusY) / 2.0f;
        return new WorldPoint(worldX, worldY);
    }
}

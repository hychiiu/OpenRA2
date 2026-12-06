package org.openra2.client.app;

import java.util.Objects;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.scene.IsoSceneBuilder;

/**
 * 控制等距摄像机在世界视口中的平滑滚动、右键拖拽平移、以光标为锚点的滚轮缩放、地图边界钳制与窗口缩放焦点保持。
 *
 * <p>本类型只维护渲染视口坐标，不依赖 GLFW 且从不修改任何模拟状态。
 */
public final class CameraController {

    /** 默认最小缩放倍数。 */
    public static final float DEFAULT_MIN_ZOOM = 0.5f;

    /** 默认最大缩放倍数。 */
    public static final float DEFAULT_MAX_ZOOM = 3.0f;

    /** 默认键盘与窗口边缘滚屏速度（每秒屏幕像素）。 */
    public static final float DEFAULT_SCROLL_SPEED_PIXELS_PER_SECOND = 640.0f;

    /** 默认窗口边缘触发滚屏的外边距（像素）。 */
    public static final int DEFAULT_EDGE_MARGIN_PIXELS = 16;

    /** 单帧允许参与滚屏积分的最大时间步长（秒），避免断点停顿或卡顿后瞬间漂移过远。 */
    public static final float MAX_FRAME_DELTA_SECONDS = 0.1f;

    private final Camera camera;
    private final float minZoom;
    private final float maxZoom;
    private final float scrollSpeedPixelsPerSecond;
    private final int edgeMarginPixels;

    private boolean hasWorldBounds;
    private float boundsMinX;
    private float boundsMinY;
    private float boundsMaxX;
    private float boundsMaxY;

    /**
     * 使用默认缩放范围与滚屏参数构造摄像机控制器。
     *
     * @param camera 等距摄像机，不得为 {@code null}
     * @throws NullPointerException 若 {@code camera} 为 {@code null}
     */
    public CameraController(Camera camera) {
        this(
                camera,
                DEFAULT_MIN_ZOOM,
                DEFAULT_MAX_ZOOM,
                DEFAULT_SCROLL_SPEED_PIXELS_PER_SECOND,
                DEFAULT_EDGE_MARGIN_PIXELS);
    }

    /**
     * 使用指定参数构造摄像机控制器。
     *
     * @param camera 等距摄像机，不得为 {@code null}
     * @param minZoom 最小缩放倍数，必须为正有限值
     * @param maxZoom 最大缩放倍数，必须不小于 {@code minZoom} 且为有限值
     * @param scrollSpeedPixelsPerSecond 键盘/边缘滚屏速度（像素/秒），必须非负且为有限值
     * @param edgeMarginPixels 窗口边缘滚屏触发宽度（像素），必须非负
     * @throws NullPointerException 若 {@code camera} 为 {@code null}
     * @throws IllegalArgumentException 若任一参数不在合法范围
     */
    public CameraController(
            Camera camera,
            float minZoom,
            float maxZoom,
            float scrollSpeedPixelsPerSecond,
            int edgeMarginPixels) {
        this.camera = Objects.requireNonNull(camera, "camera");
        if (!(minZoom > 0.0f)
                || !(maxZoom >= minZoom)
                || Float.isInfinite(minZoom)
                || Float.isInfinite(maxZoom)) {
            throw new IllegalArgumentException("缩放区间不合法: [" + minZoom + ", " + maxZoom + "]");
        }
        if (!Float.isFinite(scrollSpeedPixelsPerSecond) || scrollSpeedPixelsPerSecond < 0.0f) {
            throw new IllegalArgumentException("滚屏速度必须为非负有限值: " + scrollSpeedPixelsPerSecond);
        }
        if (edgeMarginPixels < 0) {
            throw new IllegalArgumentException("边缘滚屏边距不能为负: " + edgeMarginPixels);
        }
        this.minZoom = minZoom;
        this.maxZoom = maxZoom;
        this.scrollSpeedPixelsPerSecond = scrollSpeedPixelsPerSecond;
        this.edgeMarginPixels = edgeMarginPixels;
        if (camera.zoom() < minZoom) {
            camera.setZoom(minZoom);
        } else if (camera.zoom() > maxZoom) {
            camera.setZoom(maxZoom);
        }
    }

    /**
     * 返回受控的摄像机实例。
     *
     * @return 摄像机，永不为 {@code null}
     */
    public Camera camera() {
        return camera;
    }

    /**
     * 返回允许的最小缩放倍数。
     *
     * @return 最小缩放倍数
     */
    public float minZoom() {
        return minZoom;
    }

    /**
     * 返回允许的最大缩放倍数。
     *
     * @return 最大缩放倍数
     */
    public float maxZoom() {
        return maxZoom;
    }

    /**
     * 设置缩放 1、原点为零下的世界屏幕包围盒作为地图平移钳制边界，并立即对当前原点做一次边界钳制。
     *
     * @param bounds 世界屏幕包围盒，不得为 {@code null}
     * @throws NullPointerException 若 {@code bounds} 为 {@code null}
     * @throws IllegalArgumentException 若包围盒包含非有限值或尺寸为负
     */
    public void setWorldBounds(IsoSceneBuilder.ScreenBounds bounds) {
        Objects.requireNonNull(bounds, "bounds");
        setWorldScreenBounds(bounds.minX(), bounds.minY(), bounds.maxX(), bounds.maxY());
    }

    /**
     * 设置缩放 1、原点为零下的地图可滚动屏幕坐标包围盒，并立即对当前原点做一次边界钳制。
     *
     * @param minX 左边界（缩放 1 像素）
     * @param minY 上边界（缩放 1 像素）
     * @param maxX 右边界（缩放 1 像素），不得小于 {@code minX}
     * @param maxY 下边界（缩放 1 像素），不得小于 {@code minY}
     * @throws IllegalArgumentException 若边界非有限值或右下小于左上
     */
    public void setWorldScreenBounds(float minX, float minY, float maxX, float maxY) {
        if (!Float.isFinite(minX)
                || !Float.isFinite(minY)
                || !Float.isFinite(maxX)
                || !Float.isFinite(maxY)
                || maxX < minX
                || maxY < minY) {
            throw new IllegalArgumentException(
                    "地图边界不合法: (" + minX + "," + minY + ")-(" + maxX + "," + maxY + ")");
        }
        this.hasWorldBounds = true;
        this.boundsMinX = minX;
        this.boundsMinY = minY;
        this.boundsMaxX = maxX;
        this.boundsMaxY = maxY;
        clampToBounds();
    }

    /**
     * 让摄像机对准指定世界坐标及高度的单元格中心，并受地图边界钳制。
     *
     * @param worldX 世界 X 坐标
     * @param worldY 世界 Y 坐标
     * @param elevation 单元格高度等级
     */
    public void lookAt(float worldX, float worldY, int elevation) {
        camera.lookAt(worldX, worldY, elevation);
        clampToBounds();
    }

    /**
     * 按屏幕像素增量平移摄像机，并应用地图边界钳制。
     *
     * @param deltaX 原点 X 增量（正值使镜头向右滚）
     * @param deltaY 原点 Y 增量（正值使镜头向下滚）
     * @throws IllegalArgumentException 若增量为非有限值
     */
    public void panByPixels(float deltaX, float deltaY) {
        if (!Float.isFinite(deltaX) || !Float.isFinite(deltaY)) {
            throw new IllegalArgumentException("平移增量必须是有限值: " + deltaX + "," + deltaY);
        }
        if (deltaX == 0.0f && deltaY == 0.0f) {
            return;
        }
        camera.setOrigin(camera.originX() + deltaX, camera.originY() + deltaY);
        clampToBounds();
    }

    /**
     * 更新世界视口尺寸，同时保持原视口中心对准的地图世界焦点不变，并执行边界钳制。
     *
     * @param worldViewportWidth 新的世界视口宽度（像素），必须为正
     * @param viewportHeight 新的视口高度（像素），必须为正
     * @throws IllegalArgumentException 若任一尺寸非正
     */
    public void resizeViewport(int worldViewportWidth, int viewportHeight) {
        if (worldViewportWidth <= 0 || viewportHeight <= 0) {
            throw new IllegalArgumentException(
                    "视口尺寸必须为正: " + worldViewportWidth + "x" + viewportHeight);
        }
        int oldWidth = camera.viewportWidth();
        int oldHeight = camera.viewportHeight();
        camera.resizeViewport(worldViewportWidth, viewportHeight);
        camera.setOrigin(
                camera.originX() + (oldWidth - worldViewportWidth) * 0.5f,
                camera.originY() + (oldHeight - viewportHeight) * 0.5f);
        clampToBounds();
    }

    /**
     * 以屏幕坐标 {@code (screenX, screenY)} 为锚点按倍率缩放，使光标下方的世界点保持在相同屏幕像素位置，再执行边界钳制。
     *
     * @param screenX 锚点屏幕 X 坐标（像素）
     * @param screenY 锚点屏幕 Y 坐标（像素）
     * @param zoomFactor 缩放倍率，必须为正有限值
     * @throws IllegalArgumentException 若坐标非有限值或倍率非正有限值
     */
    public void zoomAtScreenPoint(float screenX, float screenY, float zoomFactor) {
        if (!Float.isFinite(screenX) || !Float.isFinite(screenY)) {
            throw new IllegalArgumentException("缩放锚点必须是有限值: " + screenX + "," + screenY);
        }
        if (!(zoomFactor > 0.0f) || Float.isInfinite(zoomFactor)) {
            throw new IllegalArgumentException("缩放倍率必须是正的有限值: " + zoomFactor);
        }
        float oldZoom = camera.zoom();
        float newZoom = clamp(oldZoom * zoomFactor, minZoom, maxZoom);
        if (newZoom == oldZoom) {
            return;
        }
        float ratio = newZoom / oldZoom;
        float newOriginX = (camera.originX() + screenX) * ratio - screenX;
        float newOriginY = (camera.originY() + screenY) * ratio - screenY;
        camera.setZoom(newZoom);
        camera.setOrigin(newOriginX, newOriginY);
        clampToBounds();
    }

    /**
     * 按帧耗时、键盘方向状态与窗口边缘光标位置推动摄像机滚动。
     *
     * @param deltaSeconds 本帧耗时（秒），将被安全钳制至 {@code [0, 0.1]}
     * @param left 向左滚动键是否按下
     * @param right 向右滚动键是否按下
     * @param up 向上滚动键是否按下
     * @param down 向下滚动键是否按下
     * @param cursorX 光标所在窗口逻辑 X（像素）
     * @param cursorY 光标所在窗口逻辑 Y（像素）
     * @param cursorInside 光标是否位于窗口内
     * @param windowWidth 完整窗口宽度（含侧边栏）
     * @param windowHeight 完整窗口高度
     * @param edgeScrollEnabled 是否启用窗口边缘滚屏
     * @throws IllegalArgumentException 若 {@code deltaSeconds} 为负或非有限值
     */
    public void updateScroll(
            float deltaSeconds,
            boolean left,
            boolean right,
            boolean up,
            boolean down,
            float cursorX,
            float cursorY,
            boolean cursorInside,
            int windowWidth,
            int windowHeight,
            boolean edgeScrollEnabled) {
        if (!Float.isFinite(deltaSeconds) || deltaSeconds < 0.0f) {
            throw new IllegalArgumentException("帧耗时必须为非负有限值: " + deltaSeconds);
        }
        float dt = Math.min(deltaSeconds, MAX_FRAME_DELTA_SECONDS);
        if (dt == 0.0f) {
            return;
        }
        int dirX = 0;
        int dirY = 0;
        if (left) {
            dirX--;
        }
        if (right) {
            dirX++;
        }
        if (up) {
            dirY--;
        }
        if (down) {
            dirY++;
        }
        if (edgeScrollEnabled && cursorInside && windowWidth > 0 && windowHeight > 0) {
            if (cursorX <= edgeMarginPixels) {
                dirX--;
            } else if (cursorX >= windowWidth - edgeMarginPixels) {
                dirX++;
            }
            if (cursorY <= edgeMarginPixels) {
                dirY--;
            } else if (cursorY >= windowHeight - edgeMarginPixels) {
                dirY++;
            }
        }
        int clampedX = Math.max(-1, Math.min(1, dirX));
        int clampedY = Math.max(-1, Math.min(1, dirY));
        if (clampedX != 0 || clampedY != 0) {
            panByPixels(
                    clampedX * scrollSpeedPixelsPerSecond * dt,
                    clampedY * scrollSpeedPixelsPerSecond * dt);
        }
    }

    /** 把摄像机原点钳制在当前已配置的地图边界之内；地图窄于或矮于视口时在对应轴上居中对齐。 */
    public void clampToBounds() {
        if (!hasWorldBounds) {
            return;
        }
        float zoom = camera.zoom();
        float scaledMinX = boundsMinX * zoom;
        float scaledMaxX = boundsMaxX * zoom;
        float scaledMinY = boundsMinY * zoom;
        float scaledMaxY = boundsMaxY * zoom;
        float mapWidth = scaledMaxX - scaledMinX;
        float mapHeight = scaledMaxY - scaledMinY;
        int vpWidth = camera.viewportWidth();
        int vpHeight = camera.viewportHeight();

        float nextOriginX;
        if (mapWidth <= vpWidth) {
            nextOriginX = scaledMinX - (vpWidth - mapWidth) * 0.5f;
        } else {
            nextOriginX = clamp(camera.originX(), scaledMinX, scaledMaxX - vpWidth);
        }

        float nextOriginY;
        if (mapHeight <= vpHeight) {
            nextOriginY = scaledMinY - (vpHeight - mapHeight) * 0.5f;
        } else {
            nextOriginY = clamp(camera.originY(), scaledMinY, scaledMaxY - vpHeight);
        }
        camera.setOrigin(nextOriginX, nextOriginY);
    }

    /**
     * 把值限制在闭区间 {@code [min, max]} 内。
     *
     * @param value 原值
     * @param min 下界
     * @param max 上界
     * @return 钳制后的值
     */
    private static float clamp(float value, float min, float max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}

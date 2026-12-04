package org.openra2.tools.inspect;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.io.Fixed16Floats;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.vxl.HvaFile;
import org.openra2.assets.vxl.HvaTransform;
import org.openra2.assets.vxl.VoxelPlacement;
import org.openra2.assets.vxl.VxlFile;
import org.openra2.assets.vxl.VxlSection;
import org.openra2.assets.vxl.VxlVoxel;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.math.Fixed16;

/**
 * 把官方地图上的载具 VXL 投影成可放入场景的调色盘 SHP，对齐 ccmaps-net {@code VxlRenderer}。
 *
 * <p>对齐 ccmaps-net {@code VxlRenderer.Render} 的观察矩阵：在载具朝向之后接 {@code
 * RotZ(-45)*RotY(180)*RotX(60)}、平移、LookAt 和正交投影，一体素一像素，再把模型包围盒中心对到单元格中心。注释里的 gamemd {@code
 * RotX(-60)*RotZ(-45)} 并不是这份比较用渲染器实际相乘的矩阵；用错会使汽车和飞机看起来像俯视扁盒子。
 *
 * <p>主体和阴影的落点对齐 {@code VxlRenderer.DrawSection}/{@code DrawShadow}：从最远离观察者的包围盒角出发，按 8.8
 * 定点步进取整，每个体素恰好对应一个像素，后画的盖住先画的（画家算法，无深度测试）。逐体素独立 {@code Math.round} 会在某些朝向留下空洞（例如 CIVP 朝向
 * 96）。离屏绘制仍在官方 400×400 缓冲里完成；写出 SHP 时裁到已画像素（外加 {@link #PADDING}），让可见轮廓的中心落在单元格上。若强制把缓冲中心 (200,200)
 * 当作画布中心，跨距角中心与可见轮廓并不重合，汽车和电机会相对路面整体偏移。
 *
 * <p>这里把同一套朝向和投影写成两帧 SHP：第 0 帧是主体（经 voxels.vpl 按法线换页后的调色盘索引），第 1 帧是落地阴影，供 {@link
 * RetailOfficialMapSupport} 按现有阴影规则叠画。
 */
public final class OfficialVoxelRasterizer {

    /** 官方体素阴影相对底面投影再向右平移的像素，对齐 {@code VxlRenderer.ShadowShiftX}。 */
    public static final float SHADOW_SHIFT_X = 3.0f;

    /** 官方 {@code VxlRenderer} 离屏缓冲边长。 */
    public static final int BUFFER_SIZE = 400;

    /** 官方离屏缓冲中心，Blit 时对到单元格中心。 */
    public static final int BUFFER_CENTER = BUFFER_SIZE / 2;

    /** 裁切画布相对已画像素再向外留的像素，避免边缘被裁掉。 */
    public static final int PADDING = 4;

    /** gamemd Prep_For_Object 扫描包围盒八角的顺序；bit0=max X，bit1=max Y，bit2=max Z。 */
    private static final int[] CORNER_SCAN_ORDER = {3, 1, 0, 2, 7, 5, 4, 6};

    /** 禁止实例化。 */
    private OfficialVoxelRasterizer() {}

    /** 一次投影结果：主体与阴影共享同一画布中心（模型包围盒中心），这样放入场景后对齐单元格中心。 */
    public static final class Raster {

        private final int width;
        private final int height;
        private final byte[] body;
        private final byte[] shadow;

        /**
         * 校验并保存画布。
         *
         * @param width 画布宽
         * @param height 画布高
         * @param body 主体像素，0 表示透明
         * @param shadow 阴影像素，0 表示透明
         * @throws NullPointerException 若像素数组为 {@code null}
         * @throws IllegalArgumentException 若尺寸或长度不合法
         */
        public Raster(int width, int height, byte[] body, byte[] shadow) {
            Objects.requireNonNull(body, "body");
            Objects.requireNonNull(shadow, "shadow");
            if (width <= 0 || height <= 0) {
                throw new IllegalArgumentException("画布尺寸必须为正: " + width + "x" + height);
            }
            int plane = width * height;
            if (body.length != plane || shadow.length != plane) {
                throw new IllegalArgumentException("像素长度必须为 " + plane);
            }
            this.width = width;
            this.height = height;
            this.body = body;
            this.shadow = shadow;
        }

        /**
         * 返回画布宽。
         *
         * @return 宽度
         */
        public int width() {
            return width;
        }

        /**
         * 返回画布高。
         *
         * @return 高度
         */
        public int height() {
            return height;
        }

        /**
         * 返回主体像素数组。
         *
         * @return 主体像素，永不为 {@code null}
         */
        public byte[] body() {
            return body;
        }

        /**
         * 返回阴影像素数组。
         *
         * @return 阴影像素，永不为 {@code null}
         */
        public byte[] shadow() {
            return shadow;
        }

        /**
         * 打包成两帧 SHP，第 0 帧主体、第 1 帧阴影。
         *
         * @param id 精灵标识，不得为 {@code null}
         * @return SHP，永不为 {@code null}
         */
        public ShpFile toSprite(AssetId id) {
            return ShpFile.ofFrames(id, width, height, java.util.List.of(body, shadow));
        }

        /**
         * 判断主体是否至少有一个实心像素。
         *
         * @return 若主体非空返回 {@code true}
         */
        public boolean hasBody() {
            for (int i = 0; i < body.length; i++) {
                if (body[i] != 0) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * 按地图朝向把模型投影成主体和阴影，不使用 VPL 光照（仅测试或缺失 {@code voxels.vpl} 时）。
     *
     * @param model 体素模型，不得为 {@code null}
     * @param animation 配套 HVA，不得为 {@code null}；为空时只使用部件尾部变换
     * @param direction 地图 Direction，0–255，与游戏一样只取低 8 位
     * @return 投影结果，永不为 {@code null}
     */
    public static Raster render(VxlFile model, Optional<HvaFile> animation, int direction) {
        return render(model, animation, direction, Optional.empty());
    }

    /**
     * 按地图朝向把模型投影成主体和阴影。若提供官方 {@code voxels.vpl}，则按 {@link OfficialVoxelLighting} 的页号把每个体素的颜色索引换页，对齐
     * {@code VxlRenderer.DrawSection}。
     *
     * @param model 体素模型，不得为 {@code null}
     * @param animation 配套 HVA，不得为 {@code null}；为空时只使用部件尾部变换
     * @param direction 地图 Direction，0–255，与游戏一样只取低 8 位
     * @param lighting 官方 VPL；为空时写出原始颜色索引
     * @return 投影结果，永不为 {@code null}
     */
    public static Raster render(
            VxlFile model,
            Optional<HvaFile> animation,
            int direction,
            Optional<OfficialVplFile> lighting) {
        return render(model, animation, direction, lighting, 0);
    }

    /**
     * 按地图朝向把模型投影成主体和阴影。阴影只盖官方 {@code ShadowIndex} 指定的那个部件，对齐 {@code VxlRenderer.Render} 里对 {@code
     * DrawShadow} 的调用。
     *
     * @param model 体素模型，不得为 {@code null}
     * @param animation 配套 HVA，不得为 {@code null}；为空时只使用部件尾部变换
     * @param direction 地图 Direction，0–255，与游戏一样只取低 8 位
     * @param lighting 官方 VPL；为空时写出原始颜色索引
     * @param shadowSection 官方 {@code ShadowIndex}，越界时钳到合法部件下标
     * @return 投影结果，永不为 {@code null}
     */
    public static Raster render(
            VxlFile model,
            Optional<HvaFile> animation,
            int direction,
            Optional<OfficialVplFile> lighting,
            int shadowSection) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(animation, "animation");
        Objects.requireNonNull(lighting, "lighting");
        int facing = direction & 0xFF;
        int shadowSectionIndex = 0;
        if (model.sectionCount() > 0) {
            shadowSectionIndex = Math.min(Math.max(shadowSection, 0), model.sectionCount() - 1);
        }
        OfficialVplFile vpl = lighting.orElse(null);
        if (model.sectionCount() == 0 || model.voxelCount() == 0) {
            return emptyRaster();
        }
        float yaw = objectYawRadians(facing);

        // 先投影每个部件的 8 个跨距角，包围盒中心决定 8.8 取整，对齐 Render 里对 corners 的预处理。
        int sectionCount = model.sectionCount();
        float[][][] corners = new float[sectionCount][8][3];
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        boolean anyCorner = false;
        for (int sectionIndex = 0; sectionIndex < sectionCount; sectionIndex++) {
            VxlSection section = model.section(sectionIndex);
            int sizeX = section.sizeX();
            int sizeY = section.sizeY();
            int sizeZ = section.sizeZ();
            for (int corner = 0; corner < 8; corner++) {
                float[] point =
                        projectGrid(
                                model,
                                animation,
                                sectionIndex,
                                (corner & 1) != 0 ? sizeX : 0,
                                (corner & 2) != 0 ? sizeY : 0,
                                (corner & 4) != 0 ? sizeZ : 0,
                                yaw);
                corners[sectionIndex][corner] = point;
                minX = Math.min(minX, point[0]);
                minY = Math.min(minY, point[1]);
                maxX = Math.max(maxX, point[0]);
                maxY = Math.max(maxY, point[1]);
                anyCorner = true;
            }
        }
        if (!anyCorner) {
            return emptyRaster();
        }
        float centerX = (minX + maxX) * 0.5f;
        float centerY = (minY + maxY) * 0.5f;

        byte[] bufferBody = new byte[BUFFER_SIZE * BUFFER_SIZE];
        byte[] bufferShadow = new byte[BUFFER_SIZE * BUFFER_SIZE];
        int[] painted = new int[] {BUFFER_SIZE, BUFFER_SIZE, -1, -1};

        for (int sectionIndex = 0; sectionIndex < sectionCount; sectionIndex++) {
            VxlSection section = model.section(sectionIndex);
            int[] lightingPages = null;
            if (vpl != null) {
                lightingPages = OfficialVoxelLighting.pages(section.normalsMode(), facing);
            }
            drawSection(
                    section,
                    corners[sectionIndex],
                    centerX,
                    centerY,
                    vpl,
                    lightingPages,
                    bufferBody,
                    painted);
        }
        if (sectionCount > 0) {
            drawShadow(
                    model.section(shadowSectionIndex),
                    corners[shadowSectionIndex],
                    bufferShadow,
                    painted);
        }
        return cropBuffer(bufferBody, bufferShadow, painted);
    }

    /** 对齐 {@code VxlRenderer.DrawSection}：从最远离观察者的角出发，按 8.8 步进取整，后写覆盖先写。 */
    private static void drawSection(
            VxlSection section,
            float[][] sectionCorners,
            float centerX,
            float centerY,
            OfficialVplFile vpl,
            int[] lightingPages,
            byte[] bufferBody,
            int[] painted) {
        int sizeX = section.sizeX();
        int sizeY = section.sizeY();
        int sizeZ = section.sizeZ();
        if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0) {
            return;
        }
        int anchor = CORNER_SCAN_ORDER[0];
        for (int i = 0; i < CORNER_SCAN_ORDER.length; i++) {
            int corner = CORNER_SCAN_ORDER[i];
            // 官方 corners[c].Z 越大越远离观察者；我们的 depth 越大越近，取 -depth。
            if (-sectionCorners[corner][2] > -sectionCorners[anchor][2]) {
                anchor = corner;
            }
        }
        boolean maxX = (anchor & 1) != 0;
        boolean maxY = (anchor & 2) != 0;
        boolean maxZ = (anchor & 4) != 0;
        float[] c0 = sectionCorners[anchor];
        float[] cx = sectionCorners[anchor ^ 1];
        float[] cy = sectionCorners[anchor ^ 2];
        float[] cz = sectionCorners[anchor ^ 4];
        int baseX = fixed88ToU16((double) c0[0] + 128.0 - (double) centerX);
        int baseY = fixed88ToU16((double) c0[1] + 128.0 - (double) centerY);
        int stepXx = fixed88ToI16(((double) cx[0] - (double) c0[0]) / sizeX);
        int stepXy = fixed88ToI16(((double) cx[1] - (double) c0[1]) / sizeX);
        int stepYx = fixed88ToI16(((double) cy[0] - (double) c0[0]) / sizeY);
        int stepYy = fixed88ToI16(((double) cy[1] - (double) c0[1]) / sizeY);
        int stepZx = fixed88ToI16(((double) cz[0] - (double) c0[0]) / sizeZ);
        int stepZy = fixed88ToI16(((double) cz[1] - (double) c0[1]) / sizeZ);
        int originX = BUFFER_CENTER - 128 + (int) centerX;
        int originY = BUFFER_CENTER - 128 + (int) centerY;
        List<List<VxlVoxel>> spans = columnSpans(section);
        for (int wy = 0; wy < sizeY; wy++) {
            int dy = maxY ? sizeY - 1 - wy : wy;
            for (int wx = 0; wx < sizeX; wx++) {
                int dx = maxX ? sizeX - 1 - wx : wx;
                List<VxlVoxel> voxels = spans.get(dy * sizeX + dx);
                if (voxels.isEmpty()) {
                    continue;
                }
                int colX = baseX + wx * stepXx + wy * stepYx;
                int colY = baseY + wx * stepXy + wy * stepYy;
                int count = voxels.size();
                for (int i = 0; i < count; i++) {
                    VxlVoxel voxel = voxels.get(maxZ ? count - 1 - i : i);
                    if (voxel.colorIndex() == 0) {
                        continue;
                    }
                    int wz = maxZ ? sizeZ - 1 - voxel.z() : voxel.z();
                    int px = (((colX + wz * stepZx) & 0xFFFF) >> 8) + originX;
                    int py = (((colY + wz * stepZy) & 0xFFFF) >> 8) + originY;
                    int color = voxel.colorIndex();
                    if (vpl != null) {
                        color = vpl.remap(lightingPages[voxel.normalIndex()], color);
                    }
                    if (color != 0) {
                        plot(bufferBody, px, py, (byte) color, painted);
                    }
                }
            }
        }
    }

    /**
     * 对齐 {@code VxlRenderer.DrawShadow}：有体素的列在底面投影上盖 2 像素宽的点，再向右平移 {@link
     * #SHADOW_SHIFT_X}，并以底面自身的包围盒中心做 8.8 取整。
     */
    private static void drawShadow(
            VxlSection section, float[][] sectionCorners, byte[] bufferShadow, int[] painted) {
        int sizeX = section.sizeX();
        int sizeY = section.sizeY();
        if (sizeX <= 0 || sizeY <= 0) {
            return;
        }
        float[] c0 = sectionCorners[0];
        float[] cx = sectionCorners[1];
        float[] cy = sectionCorners[2];
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < 4; i++) {
            float sx = sectionCorners[i][0] + SHADOW_SHIFT_X;
            float sy = sectionCorners[i][1];
            minX = Math.min(minX, sx);
            maxX = Math.max(maxX, sx);
            minY = Math.min(minY, sy);
            maxY = Math.max(maxY, sy);
        }
        float centerX = (minX + maxX) * 0.5f;
        float centerY = (minY + maxY) * 0.5f;
        int baseX =
                fixed88ToU16((double) c0[0] + (double) SHADOW_SHIFT_X + 128.0 - (double) centerX);
        int baseY = fixed88ToU16((double) c0[1] + 128.0 - (double) centerY);
        int stepXx = fixed88ToI16(((double) cx[0] - (double) c0[0]) / sizeX);
        int stepXy = fixed88ToI16(((double) cx[1] - (double) c0[1]) / sizeX);
        int stepYx = fixed88ToI16(((double) cy[0] - (double) c0[0]) / sizeY);
        int stepYy = fixed88ToI16(((double) cy[1] - (double) c0[1]) / sizeY);
        int originX = BUFFER_CENTER - 128 + (int) centerX;
        int originY = BUFFER_CENTER - 128 + (int) centerY;
        List<List<VxlVoxel>> spans = columnSpans(section);
        for (int y = 0; y < sizeY; y++) {
            for (int x = 0; x < sizeX; x++) {
                if (spans.get(y * sizeX + x).isEmpty()) {
                    continue;
                }
                int px = (((baseX + x * stepXx + y * stepYx) & 0xFFFF) >> 8) + originX;
                int py = (((baseY + x * stepXy + y * stepYy) & 0xFFFF) >> 8) + originY;
                plot(bufferShadow, px, py, (byte) 1, painted);
                plot(bufferShadow, px + 1, py, (byte) 1, painted);
            }
        }
    }

    /** 按 (x,y) 列收集体素，顺序与 {@link VxlSection#voxels()} 一致，供画家算法按需反向遍历。 */
    private static List<List<VxlVoxel>> columnSpans(VxlSection section) {
        int sizeX = section.sizeX();
        int sizeY = section.sizeY();
        int cells = sizeX * sizeY;
        List<List<VxlVoxel>> spans = new ArrayList<>(cells);
        for (int i = 0; i < cells; i++) {
            spans.add(new ArrayList<>());
        }
        List<VxlVoxel> voxels = section.voxels();
        for (int i = 0; i < voxels.size(); i++) {
            VxlVoxel voxel = voxels.get(i);
            spans.get(voxel.y() * sizeX + voxel.x()).add(voxel);
        }
        return spans;
    }

    /** 把 400×400 缓冲裁到已画像素（外加边距），使可见轮廓中心成为 SHP 锚点，载具仍对在单元格上。 */
    private static Raster cropBuffer(byte[] bufferBody, byte[] bufferShadow, int[] painted) {
        if (painted[2] < painted[0] || painted[3] < painted[1]) {
            return emptyRaster();
        }
        int cropX = Math.max(0, painted[0] - PADDING);
        int cropY = Math.max(0, painted[1] - PADDING);
        int cropMaxX = Math.min(BUFFER_SIZE - 1, painted[2] + PADDING);
        int cropMaxY = Math.min(BUFFER_SIZE - 1, painted[3] + PADDING);
        int width = cropMaxX - cropX + 1;
        int height = cropMaxY - cropY + 1;
        byte[] body = new byte[width * height];
        byte[] shadow = new byte[width * height];
        for (int y = 0; y < height; y++) {
            int srcY = cropY + y;
            if (srcY < 0 || srcY >= BUFFER_SIZE) {
                continue;
            }
            int srcRow = srcY * BUFFER_SIZE;
            int dstRow = y * width;
            for (int x = 0; x < width; x++) {
                int srcX = cropX + x;
                if (srcX < 0 || srcX >= BUFFER_SIZE) {
                    continue;
                }
                body[dstRow + x] = bufferBody[srcRow + srcX];
                shadow[dstRow + x] = bufferShadow[srcRow + srcX];
            }
        }
        return new Raster(width, height, body, shadow);
    }

    private static void plot(byte[] buffer, int px, int py, byte value, int[] painted) {
        if (px < 0 || py < 0 || px >= BUFFER_SIZE || py >= BUFFER_SIZE) {
            return;
        }
        buffer[py * BUFFER_SIZE + px] = value;
        painted[0] = Math.min(painted[0], px);
        painted[1] = Math.min(painted[1], py);
        painted[2] = Math.max(painted[2], px);
        painted[3] = Math.max(painted[3], py);
    }

    /** 把像素增量写成无符号 16 位 8.8，对齐官方 {@code (int)((float)(double * 256)) & 0xFFFF}。 */
    private static int fixed88ToU16(double pixels) {
        return (int) (float) (pixels * 256.0) & 0xFFFF;
    }

    /** 把每体素步长写成有符号 16 位 8.8，对齐官方 {@code (short)(delta / size * 256)}。 */
    private static int fixed88ToI16(double pixelsPerVoxel) {
        return (short) (int) (pixelsPerVoxel * 256.0);
    }

    /** 把网格坐标（允许取部件尺寸本身，即最远角）经部件变换和 HVA 投到屏幕。 */
    static float[] projectGrid(
            VxlFile model,
            Optional<HvaFile> animation,
            int sectionIndex,
            float gridX,
            float gridY,
            float gridZ,
            float yaw) {
        VxlSection section = model.section(sectionIndex);
        Fixed16[] local =
                section.transform()
                        .apply(
                                Fixed16Floats.toFixed16(gridX),
                                Fixed16Floats.toFixed16(gridY),
                                Fixed16Floats.toFixed16(gridZ));
        int hvaIndex = hvaSectionIndex(model, animation, sectionIndex);
        float x = Fixed16Floats.toFloat(local[0]);
        float y = Fixed16Floats.toFloat(local[1]);
        float z = Fixed16Floats.toFloat(local[2]);
        if (animation.isPresent() && hvaIndex >= 0) {
            HvaTransform transform = animation.get().transform(hvaIndex, 0);
            Fixed16 scale = model.section(0).scale();
            x =
                    Fixed16Floats.toFloat(
                            transform
                                    .linear(0, 0)
                                    .multiply(local[0])
                                    .add(transform.linear(0, 1).multiply(local[1]))
                                    .add(transform.linear(0, 2).multiply(local[2]))
                                    .add(transform.translation(0).multiply(scale)));
            y =
                    Fixed16Floats.toFloat(
                            transform
                                    .linear(1, 0)
                                    .multiply(local[0])
                                    .add(transform.linear(1, 1).multiply(local[1]))
                                    .add(transform.linear(1, 2).multiply(local[2]))
                                    .add(transform.translation(1).multiply(scale)));
            z =
                    Fixed16Floats.toFloat(
                            transform
                                    .linear(2, 0)
                                    .multiply(local[0])
                                    .add(transform.linear(2, 1).multiply(local[1]))
                                    .add(transform.linear(2, 2).multiply(local[2]))
                                    .add(transform.translation(2).multiply(scale)));
        }
        return projectWorld(x, y, z, yaw);
    }

    /**
     * 构造供场景登记的体素载具精灵标识，包含朝向以免不同方向共用一帧。
     *
     * @param image 逻辑图像名（不含扩展名）
     * @param direction 0–255
     * @return 标识，永不为 {@code null}
     */
    public static AssetId spriteId(String image, int direction) {
        Objects.requireNonNull(image, "image");
        String stem = image.strip().toLowerCase(java.util.Locale.ROOT);
        return AssetId.of(
                AssetKind.SHP, "openra2-unit:" + stem + ":d" + (direction & 0xFF) + ".shp");
    }

    /**
     * 为 VXL 部件选择配套 HVA 节：先按名字（忽略大小写），再按部件下标，都对不上则返回 -1，表示只用部件尾部变换。
     *
     * @param model 模型
     * @param animation 动画
     * @param sectionIndex 部件下标
     * @return HVA 节下标，或 -1
     */
    static int hvaSectionIndex(VxlFile model, Optional<HvaFile> animation, int sectionIndex) {
        if (animation.isEmpty()) {
            return -1;
        }
        HvaFile hva = animation.get();
        String name = model.section(sectionIndex).name();
        boolean named = name != null && !name.isBlank();
        if (named) {
            for (int i = 0; i < hva.sectionCount(); i++) {
                if (hva.sectionName(i).equalsIgnoreCase(name)) {
                    return i;
                }
            }
            // 部件有名字但 HVA 里没有同名节（JEEP 的 GUN01）：不要占用别的节的轨道。
            return -1;
        }
        if (sectionIndex < hva.sectionCount()) {
            return sectionIndex;
        }
        int listed = model.section(sectionIndex).index();
        if (listed >= 0 && listed < hva.sectionCount()) {
            return listed;
        }
        return -1;
    }

    /**
     * 把地图 Direction 换成绕 Z 轴的朝向角，对齐 {@code VxlRenderer.Render}：{@code 90 - direction/256*360}。
     *
     * @param direction 0–255
     * @return 弧度
     */
    public static float objectYawRadians(int direction) {
        float degrees = 90.0f - (direction & 0xFF) / 256.0f * 360.0f;
        return (float) Math.toRadians(degrees);
    }

    /**
     * 把网格体素变到屏幕：先 HVA/部件变换，再绕 Z 转到载具朝向，再套 ccmaps-net {@code VxlRenderer} 的观察矩阵。一体素对应一屏幕像素，Y
     * 向下。返回的第三分量越大越靠近观察者，供深度缓冲使用。
     *
     * @param model 模型
     * @param animation 动画
     * @param sectionIndex 部件
     * @param localX 网格 X
     * @param localY 网格 Y
     * @param localZ 网格 Z
     * @param yaw 朝向弧度
     * @return {@code {screenX, screenY, depth}}
     */
    static float[] project(
            VxlFile model,
            Optional<HvaFile> animation,
            int sectionIndex,
            int localX,
            int localY,
            int localZ,
            float yaw) {
        VoxelPlacement.Point world =
                VoxelPlacement.worldPoint(
                        model,
                        animation,
                        0,
                        sectionIndex,
                        hvaSectionIndex(model, animation, sectionIndex),
                        localX,
                        localY,
                        localZ);
        return projectWorld(
                Fixed16Floats.toFloat(world.x()),
                Fixed16Floats.toFloat(world.y()),
                Fixed16Floats.toFloat(world.z()),
                yaw);
    }

    /**
     * 把已经做过 HVA/部件变换的模型点投影到屏幕，供测试锁定官方相机。
     *
     * @param x 模型 X
     * @param y 模型 Y
     * @param z 模型 Z
     * @param yaw 朝向弧度，与 {@link #objectYawRadians(int)} 相同
     * @return {@code {screenX, screenY, depth}}，Y 向下，depth 越大越近
     */
    static float[] projectWorld(float x, float y, float z, float yaw) {
        // 行向量栈，与 VxlRenderer 一致：object * world * trans * lookat * persp。
        // world = RotZ(-45) * RotY(180) * RotX(60)；lookat 从 (0,0,-10) 看向原点、上方向为
        // +Y；正交投影的宽高会在屏幕换算里约掉，一体素仍是一像素。
        float[] object = rotationZ(yaw);
        float[] world =
                multiply(
                        rotationZ((float) Math.toRadians(-45.0)),
                        multiply(
                                rotationY((float) Math.toRadians(180.0)),
                                rotationX((float) Math.toRadians(60.0))));
        float[] trans = translation(0.0f, 0.0f, 10.0f);
        float[] lookat = officialLookAt();
        float[] persp = officialOrtho(400.0f, 400.0f, 1.0f, 400.0f);
        float[] mvp = multiply(object, multiply(world, multiply(trans, multiply(lookat, persp))));
        float[] clip = transformRow(x, y, z, 1.0f, mvp);
        float invW = 1.0f / clip[3];
        float screenX = clip[0] * invW * 200.0f;
        float screenY = -clip[1] * invW * 200.0f;
        // 官方 clip.Z 并非单调远离观察者；取 -clip.Z 让更靠近镜头（例如叠在一起时更高的体素）赢得深度测试。
        float depth = -clip[2] * invW;
        return new float[] {screenX, screenY, depth};
    }

    private static float[] officialLookAt() {
        // CreateLookAt((0,0,-10), origin, +Y)：右手法、行向量。
        return new float[] {
            -1.0f, 0.0f, 0.0f, 0.0f,
            0.0f, 1.0f, 0.0f, 0.0f,
            0.0f, 0.0f, -1.0f, 0.0f,
            0.0f, 0.0f, -10.0f, 1.0f
        };
    }

    private static float[] officialOrtho(float width, float height, float zNear, float zFar) {
        float[] m = identity();
        m[0] = 2.0f / width;
        m[5] = 2.0f / height;
        m[10] = -2.0f / (zFar - zNear);
        m[14] = -(zFar + zNear) / (zFar - zNear);
        return m;
    }

    private static float[] identity() {
        return new float[] {
            1, 0, 0, 0,
            0, 1, 0, 0,
            0, 0, 1, 0,
            0, 0, 0, 1
        };
    }

    private static float[] translation(float x, float y, float z) {
        float[] m = identity();
        m[12] = x;
        m[13] = y;
        m[14] = z;
        return m;
    }

    private static float[] rotationX(float radians) {
        float c = (float) Math.cos(radians);
        float s = (float) Math.sin(radians);
        float[] m = identity();
        m[5] = c;
        m[6] = s;
        m[9] = -s;
        m[10] = c;
        return m;
    }

    private static float[] rotationY(float radians) {
        float c = (float) Math.cos(radians);
        float s = (float) Math.sin(radians);
        float[] m = identity();
        m[0] = c;
        m[2] = -s;
        m[8] = s;
        m[10] = c;
        return m;
    }

    private static float[] rotationZ(float radians) {
        float c = (float) Math.cos(radians);
        float s = (float) Math.sin(radians);
        float[] m = identity();
        m[0] = c;
        m[1] = s;
        m[4] = -s;
        m[5] = c;
        return m;
    }

    /** 行优先 4×4 相乘，{@code result = a * b}，与 {@code MatrixMath.Mul} 相同。 */
    private static float[] multiply(float[] a, float[] b) {
        float[] r = new float[16];
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 4; col++) {
                r[row * 4 + col] =
                        a[row * 4 + 0] * b[0 * 4 + col]
                                + a[row * 4 + 1] * b[1 * 4 + col]
                                + a[row * 4 + 2] * b[2 * 4 + col]
                                + a[row * 4 + 3] * b[3 * 4 + col];
            }
        }
        return r;
    }

    private static float[] transformRow(float x, float y, float z, float w, float[] m) {
        return new float[] {
            x * m[0] + y * m[4] + z * m[8] + w * m[12],
            x * m[1] + y * m[5] + z * m[9] + w * m[13],
            x * m[2] + y * m[6] + z * m[10] + w * m[14],
            x * m[3] + y * m[7] + z * m[11] + w * m[15]
        };
    }

    private static Raster emptyRaster() {
        return new Raster(1, 1, new byte[1], new byte[1]);
    }
}

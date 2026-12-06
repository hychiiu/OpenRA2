package org.openra2.renderer.voxel;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.io.Fixed16Floats;
import org.openra2.assets.vxl.HvaFile;
import org.openra2.assets.vxl.HvaTransform;
import org.openra2.assets.vxl.VoxelPlacement;
import org.openra2.assets.vxl.VplFile;
import org.openra2.assets.vxl.VxlFile;
import org.openra2.assets.vxl.VxlSection;
import org.openra2.assets.vxl.VxlVoxel;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.math.Fixed16;

/**
 * 把 VXL 体素模型按指定朝向与 VPL 光照投影成可进入等距精灵批的双帧光栅结果（主体与落地阴影）。
 *
 * <p>在载具朝向之后接 {@code RotZ(-45)*RotY(180)*RotX(60)}、平移、LookAt 与正交投影（一体素对应一屏幕像素），再把模型包围盒中心对齐到单元格中心。
 *
 * <p>主体与阴影采用 8.8 定点步进与画家算法：从最远离观察者的包围盒角出发推进，确保任意朝向下都不会出现空洞。离屏绘制在 {@link #BUFFER_SIZE}×{@link
 * #BUFFER_SIZE} 缓冲中完成，输出时裁切到可见轮廓并保留 {@link #PADDING} 像素边距。
 */
public final class VoxelRasterizer {

    /** 体素阴影相对底面投影向右平移的像素数。 */
    public static final float SHADOW_SHIFT_X = 3.0f;

    /** 离屏光栅缓冲边长。 */
    public static final int BUFFER_SIZE = 400;

    /** 离屏缓冲中心坐标。 */
    public static final int BUFFER_CENTER = BUFFER_SIZE / 2;

    /** 裁切画布相对已画像素保留的外边距。 */
    public static final int PADDING = 4;

    /** 扫描包围盒八角的顺序；bit0=max X，bit1=max Y，bit2=max Z。 */
    private static final int[] CORNER_SCAN_ORDER = {3, 1, 0, 2, 7, 5, 4, 6};

    /** 禁止实例化。 */
    private VoxelRasterizer() {}

    /**
     * 按地图朝向把体素模型投影成主体与阴影，不使用 VPL 光照。
     *
     * @param model 体素模型，不得为 {@code null}
     * @param animation 配套 HVA，不得为 {@code null}；为空时只使用部件尾部变换
     * @param direction 地图朝向（0–255），只取低 8 位
     * @return 投影结果，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static VoxelRaster render(VxlFile model, Optional<HvaFile> animation, int direction) {
        return render(model, animation, direction, Optional.empty());
    }

    /**
     * 按地图朝向把体素模型投影成主体与阴影，并按可选 {@code voxels.vpl} 对主体索引换页着色。
     *
     * @param model 体素模型，不得为 {@code null}
     * @param animation 配套 HVA，不得为 {@code null}；为空时只使用部件尾部变换
     * @param direction 地图朝向（0–255），只取低 8 位
     * @param lighting VPL 查找表，不得为 {@code null}；为空时写出原始颜色索引
     * @return 投影结果，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static VoxelRaster render(
            VxlFile model, Optional<HvaFile> animation, int direction, Optional<VplFile> lighting) {
        return render(model, animation, direction, lighting, 0);
    }

    /**
     * 按地图朝向把体素模型投影成主体与阴影；阴影只由 {@code shadowSection} 指定的部件生成。
     *
     * @param model 体素模型，不得为 {@code null}
     * @param animation 配套 HVA，不得为 {@code null}；为空时只使用部件尾部变换
     * @param direction 地图朝向（0–255），只取低 8 位
     * @param lighting VPL 查找表，不得为 {@code null}；为空时写出原始颜色索引
     * @param shadowSection 阴影部件下标，越界时钳位到合法部件范围
     * @return 投影结果，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static VoxelRaster render(
            VxlFile model,
            Optional<HvaFile> animation,
            int direction,
            Optional<VplFile> lighting,
            int shadowSection) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(animation, "animation");
        Objects.requireNonNull(lighting, "lighting");
        int facing = direction & 0xFF;
        int shadowSectionIndex = 0;
        if (model.sectionCount() > 0) {
            shadowSectionIndex = Math.min(Math.max(shadowSection, 0), model.sectionCount() - 1);
        }
        VplFile vpl = lighting.orElse(null);
        if (model.sectionCount() == 0 || model.voxelCount() == 0) {
            return emptyRaster();
        }
        float yaw = objectYawRadians(facing);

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
                lightingPages = VoxelLighting.pages(section.normalsMode(), facing);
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

    /**
     * 构造供场景登记的体素单位精灵标识，包含朝向以确保不同方向不共用同一帧。
     *
     * @param image 逻辑图像名（不含扩展名），不得为 {@code null}
     * @param direction 朝向 0–255
     * @return 标识，永不为 {@code null}
     * @throws NullPointerException 若 {@code image} 为 {@code null}
     */
    public static AssetId spriteId(String image, int direction) {
        Objects.requireNonNull(image, "image");
        String stem = image.strip().toLowerCase(Locale.ROOT);
        return AssetId.of(
                AssetKind.SHP, "openra2-unit:" + stem + ":d" + (direction & 0xFF) + ".shp");
    }

    /**
     * 把地图朝向转换为绕 Z 轴的弧度角：{@code 90 - direction/256*360}。
     *
     * @param direction 朝向 0–255
     * @return 弧度
     */
    public static float objectYawRadians(int direction) {
        float degrees = 90.0f - (direction & 0xFF) / 256.0f * 360.0f;
        return (float) Math.toRadians(degrees);
    }

    /**
     * 按 8.8 定点步进从最远包围盒角向观察者绘制一个体素部件。
     *
     * @param section 待光栅化的 VXL 体素部件，不可为 {@code null}
     * @param sectionCorners 部件包围盒 8 个顶点的屏幕投影坐标，不可为 {@code null}
     * @param centerX 投影参考中心 X 坐标（像素）
     * @param centerY 投影参考中心 Y 坐标（像素）
     * @param vpl 可选 VPL 光照表，可为 {@code null}
     * @param lightingPages 各法线索引对应的 VPL 页号查找表，不可为 {@code null}
     * @param bufferBody 离屏本体颜色索引缓冲，不可为 {@code null}
     * @param painted 记录已绘制像素外接矩形的 {@code [minX, minY, maxX, maxY]} 数组
     */
    private static void drawSection(
            VxlSection section,
            float[][] sectionCorners,
            float centerX,
            float centerY,
            VplFile vpl,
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
     * 在底面投影上生成 2 像素宽的体素阴影，并向右平移 {@link #SHADOW_SHIFT_X}。
     *
     * @param section 待投影阴影的 VXL 体素部件，不可为 {@code null}
     * @param sectionCorners 部件包围盒顶点的屏幕投影坐标，不可为 {@code null}
     * @param bufferShadow 离屏阴影遮罩缓冲，不可为 {@code null}
     * @param painted 记录已绘制像素外接矩形的 {@code [minX, minY, maxX, maxY]} 数组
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

    /**
     * 按 {@code (x, y)} 列收集体素，保持原始扫描顺序。
     *
     * @param section 待提取列跨度的 VXL 体素部件，不可为 {@code null}
     * @return 长度为 {@code sizeX * sizeY} 的列体素列表，永不为 {@code null}
     */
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

    /**
     * 把离屏缓冲裁切到已绘制像素外接矩形并保留 {@link #PADDING} 像素边距。
     *
     * @param bufferBody 离屏本体颜色索引缓冲，不可为 {@code null}
     * @param bufferShadow 离屏阴影遮罩缓冲，不可为 {@code null}
     * @param painted 已绘制区域的 {@code [minX, minY, maxX, maxY]} 包围框数组
     * @return 裁切后的体素光栅化结果，永不为 {@code null}
     */
    private static VoxelRaster cropBuffer(byte[] bufferBody, byte[] bufferShadow, int[] painted) {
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
        return new VoxelRaster(width, height, body, shadow);
    }

    /**
     * 在离屏缓冲的指定像素写入索引值并扩展已绘制外接矩形。
     *
     * @param buffer 目标离屏字节缓冲，不可为 {@code null}
     * @param px 缓冲内横坐标（像素）
     * @param py 缓冲内纵坐标（像素）
     * @param value 待写入的索引或遮罩值
     * @param painted 记录已绘制区域边界的 {@code [minX, minY, maxX, maxY]} 数组
     */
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

    /**
     * 将像素偏移量转换为 16 位无符号 8.8 定点数。
     *
     * @param pixels 像素坐标或偏移值
     * @return 低 16 位无符号 8.8 定点整数
     */
    private static int fixed88ToU16(double pixels) {
        return (int) (float) (pixels * 256.0) & 0xFFFF;
    }

    /**
     * 将单步体素像素增量转换为 16 位有符号 8.8 定点数。
     *
     * @param pixelsPerVoxel 每个体素格对应的屏幕像素步长
     * @return 有符号 16 位 8.8 定点步长
     */
    private static int fixed88ToI16(double pixelsPerVoxel) {
        return (short) (int) (pixelsPerVoxel * 256.0);
    }

    /**
     * 把网格坐标（含包围盒最远角）经部件变换与 HVA 变换投影到屏幕。
     *
     * @param model VXL 体素模型资产，不可为 {@code null}
     * @param animation 可选 HVA 动画资产，不可为 {@code null}
     * @param sectionIndex VXL 部件索引
     * @param gridX 部件体素网格 X 坐标
     * @param gridY 部件体素网格 Y 坐标
     * @param gridZ 部件体素网格 Z 坐标
     * @param yaw 物体绕 Z 轴的渲染偏航角（弧度）
     * @return 投影结果 {@code {screenX, screenY, depth}}，永不为 {@code null}
     */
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
     * 为 VXL 部件匹配配套 HVA 节下标；名字不匹配且已命名时返回 -1。
     *
     * @param model 体素模型
     * @param animation HVA 动画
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
     * 把局部网格体素坐标投影到屏幕，返回 {@code {screenX, screenY, depth}}。
     *
     * @param model VXL 体素模型资产，不可为 {@code null}
     * @param animation 可选 HVA 动画资产，不可为 {@code null}
     * @param sectionIndex VXL 部件索引
     * @param localX 部件局部网格 X 坐标
     * @param localY 部件局部网格 Y 坐标
     * @param localZ 部件局部网格 Z 坐标
     * @param yaw 物体绕 Z 轴的渲染偏航角（弧度）
     * @return 投影结果 {@code {screenX, screenY, depth}}，永不为 {@code null}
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
     * 把经过部件与骨架变换后的模型点投影到屏幕，返回 {@code {screenX, screenY, depth}}。
     *
     * @param x 世界变换前的模型 X 坐标
     * @param y 世界变换前的模型 Y 坐标
     * @param z 世界变换前的模型 Z 坐标
     * @param yaw 物体绕 Z 轴的渲染偏航角（弧度）
     * @return 投影结果 {@code {screenX, screenY, depth}}，永不为 {@code null}
     */
    static float[] projectWorld(float x, float y, float z, float yaw) {
        float[] object = rotationZ(yaw);
        float[] world =
                multiply(
                        rotationZ((float) Math.toRadians(-45.0)),
                        multiply(
                                rotationY((float) Math.toRadians(180.0)),
                                rotationX((float) Math.toRadians(60.0))));
        float[] trans = translation(0.0f, 0.0f, 10.0f);
        float[] lookat = isometricLookAt();
        float[] persp = isometricOrtho(400.0f, 400.0f, 1.0f, 400.0f);
        float[] mvp = multiply(object, multiply(world, multiply(trans, multiply(lookat, persp))));
        float[] clip = transformRow(x, y, z, 1.0f, mvp);
        float invW = 1.0f / clip[3];
        float screenX = clip[0] * invW * 200.0f;
        float screenY = -clip[1] * invW * 200.0f;
        float depth = -clip[2] * invW;
        return new float[] {screenX, screenY, depth};
    }

    /**
     * 返回用于 RA2 等距体素渲染的固定相机观察矩阵（行优先 4×4）。
     *
     * @return 长度为 16 的等距观察矩阵，永不为 {@code null}
     */
    private static float[] isometricLookAt() {
        return new float[] {
            -1.0f, 0.0f, 0.0f, 0.0f,
            0.0f, 1.0f, 0.0f, 0.0f,
            0.0f, 0.0f, -1.0f, 0.0f,
            0.0f, 0.0f, -10.0f, 1.0f
        };
    }

    /**
     * 构造与引擎体素投影画幅一致的正交投影矩阵（行优先 4×4）。
     *
     * @param width 视景体宽度
     * @param height 视景体高度
     * @param zNear 近裁剪面距离
     * @param zFar 远裁剪面距离
     * @return 长度为 16 的正交投影矩阵，永不为 {@code null}
     */
    private static float[] isometricOrtho(float width, float height, float zNear, float zFar) {
        float[] m = identity();
        m[0] = 2.0f / width;
        m[5] = 2.0f / height;
        m[10] = -2.0f / (zFar - zNear);
        m[14] = -(zFar + zNear) / (zFar - zNear);
        return m;
    }

    /**
     * 生成 4×4 单位矩阵（行优先，长度 16）。
     *
     * @return 4×4 单位矩阵数组，永不为 {@code null}
     */
    private static float[] identity() {
        return new float[] {
            1, 0, 0, 0,
            0, 1, 0, 0,
            0, 0, 1, 0,
            0, 0, 0, 1
        };
    }

    /**
     * 构造三维平移变换矩阵（行优先 4×4）。
     *
     * @param x X 轴平移量
     * @param y Y 轴平移量
     * @param z Z 轴平移量
     * @return 长度为 16 的平移矩阵，永不为 {@code null}
     */
    private static float[] translation(float x, float y, float z) {
        float[] m = identity();
        m[12] = x;
        m[13] = y;
        m[14] = z;
        return m;
    }

    /**
     * 构造绕 X 轴旋转的 4×4 行优先变换矩阵。
     *
     * @param radians 旋转角度（弧度）
     * @return 长度为 16 的旋转矩阵，永不为 {@code null}
     */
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

    /**
     * 构造绕 Y 轴旋转的 4×4 行优先变换矩阵。
     *
     * @param radians 旋转角度（弧度）
     * @return 长度为 16 的旋转矩阵，永不为 {@code null}
     */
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

    /**
     * 构造绕 Z 轴旋转的 4×4 行优先变换矩阵。
     *
     * @param radians 旋转角度（弧度）
     * @return 长度为 16 的旋转矩阵，永不为 {@code null}
     */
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

    /**
     * 计算两个 4×4 行优先矩阵的乘积 {@code a * b}。
     *
     * @param a 左矩阵（长度 16），不可为 {@code null}
     * @param b 右矩阵（长度 16），不可为 {@code null}
     * @return 结果矩阵数组，永不为 {@code null}
     */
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

    /**
     * 使用行向量左乘 4×4 变换矩阵。
     *
     * @param x 齐次向量 X 分量
     * @param y 齐次向量 Y 分量
     * @param z 齐次向量 Z 分量
     * @param w 齐次向量 W 分量
     * @param m 4×4 行优先变换矩阵（长度 16），不可为 {@code null}
     * @return 变换后的四维齐次向量，永不为 {@code null}
     */
    private static float[] transformRow(float x, float y, float z, float w, float[] m) {
        return new float[] {
            x * m[0] + y * m[4] + z * m[8] + w * m[12],
            x * m[1] + y * m[5] + z * m[9] + w * m[13],
            x * m[2] + y * m[6] + z * m[10] + w * m[14],
            x * m[3] + y * m[7] + z * m[11] + w * m[15]
        };
    }

    /**
     * 返回 1×1 全透明空白体素光栅结果。
     *
     * @return 占位用的空体素光栅实例，永不为 {@code null}
     */
    private static VoxelRaster emptyRaster() {
        return new VoxelRaster(1, 1, new byte[1], new byte[1]);
    }
}

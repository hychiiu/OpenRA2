package org.openra2.assets.vxl;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.openra2.core.math.Fixed16;

/**
 * VXL 中的一个部件（limb / section），包含网格尺寸、尾部变换和已解码的体素。
 *
 * <p>体素按 Y、X、Z 递增的稳定顺序存放，与文件中跨距表的列顺序一致。坐标是部件局部网格坐标，原点在网格的 {@code (0, 0, 0)}。
 */
public final class VxlSection {

    /** 部件名称的固定字段长度。 */
    public static final int NAME_LENGTH = 16;

    private final String name;
    private final int index;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final Fixed16 scale;
    private final HvaTransform transform;
    private final Fixed16[] minBounds;
    private final Fixed16[] maxBounds;
    private final int normalsMode;
    private final VxlVoxel[] voxels;

    /**
     * 用已解码的体素构造部件。
     *
     * @param name 名称，不得为 {@code null}，编码后必须能放入 16 字节字段
     * @param index 部件编号，必须为非负
     * @param sizeX X 方向网格尺寸，必须为正且不超过 255
     * @param sizeY Y 方向网格尺寸，必须为正且不超过 255
     * @param sizeZ Z 方向网格尺寸，必须为正且不超过 255
     * @param scale 尾部尺度，不得为 {@code null}
     * @param transform 尾部 3×4 变换，不得为 {@code null}
     * @param minBounds 包围盒最小角，长度为 3，不得为 {@code null}
     * @param maxBounds 包围盒最大角，长度为 3，不得为 {@code null}
     * @param normalsMode 法线表模式，位于 {@code [0, 255]}
     * @param voxels 体素列表，不得为 {@code null}；同一格子不能出现两次，坐标必须落在网格内
     * @return 部件，永不为 {@code null}
     * @throws NullPointerException 若任一引用参数或其中元素为 {@code null}
     * @throws IllegalArgumentException 若尺寸、名称、坐标或重复体素不合法
     */
    public static VxlSection of(
            String name,
            int index,
            int sizeX,
            int sizeY,
            int sizeZ,
            Fixed16 scale,
            HvaTransform transform,
            Fixed16[] minBounds,
            Fixed16[] maxBounds,
            int normalsMode,
            List<VxlVoxel> voxels) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(scale, "scale");
        Objects.requireNonNull(transform, "transform");
        Objects.requireNonNull(minBounds, "minBounds");
        Objects.requireNonNull(maxBounds, "maxBounds");
        Objects.requireNonNull(voxels, "voxels");
        if (name.length() > NAME_LENGTH) {
            throw new IllegalArgumentException("部件名称超过 " + NAME_LENGTH + " 个字符: " + name);
        }
        if (index < 0) {
            throw new IllegalArgumentException("部件编号不能为负: " + index);
        }
        requireDimension(sizeX, "sizeX");
        requireDimension(sizeY, "sizeY");
        requireDimension(sizeZ, "sizeZ");
        if (normalsMode < 0 || normalsMode > 255) {
            throw new IllegalArgumentException("法线模式必须位于 [0, 255]: " + normalsMode);
        }
        Fixed16[] min = copyBounds(minBounds, "minBounds");
        Fixed16[] max = copyBounds(maxBounds, "maxBounds");
        boolean[] occupied = new boolean[sizeX * sizeY * sizeZ];
        List<VxlVoxel> sorted = new ArrayList<>(voxels.size());
        for (int i = 0; i < voxels.size(); i++) {
            VxlVoxel voxel = Objects.requireNonNull(voxels.get(i), "voxels[" + i + "]");
            if (voxel.x() >= sizeX || voxel.y() >= sizeY || voxel.z() >= sizeZ) {
                throw new IllegalArgumentException(
                        "体素 (" + voxel.x() + ", " + voxel.y() + ", " + voxel.z() + ") 超出网格 " + sizeX
                                + "x" + sizeY + "x" + sizeZ);
            }
            int cell = cellIndex(voxel.x(), voxel.y(), voxel.z(), sizeX, sizeZ);
            if (occupied[cell]) {
                throw new IllegalArgumentException(
                        "网格 (" + voxel.x() + ", " + voxel.y() + ", " + voxel.z() + ") 上有重复体素");
            }
            occupied[cell] = true;
            sorted.add(voxel);
        }
        sorted.sort(
                (left, right) -> {
                    int byY = Integer.compare(left.y(), right.y());
                    if (byY != 0) {
                        return byY;
                    }
                    int byX = Integer.compare(left.x(), right.x());
                    if (byX != 0) {
                        return byX;
                    }
                    return Integer.compare(left.z(), right.z());
                });
        return new VxlSection(
                name,
                index,
                sizeX,
                sizeY,
                sizeZ,
                scale,
                transform,
                min,
                max,
                normalsMode,
                sorted.toArray(VxlVoxel[]::new));
    }

    private VxlSection(
            String name,
            int index,
            int sizeX,
            int sizeY,
            int sizeZ,
            Fixed16 scale,
            HvaTransform transform,
            Fixed16[] minBounds,
            Fixed16[] maxBounds,
            int normalsMode,
            VxlVoxel[] voxels) {
        this.name = name;
        this.index = index;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.scale = scale;
        this.transform = transform;
        this.minBounds = minBounds;
        this.maxBounds = maxBounds;
        this.normalsMode = normalsMode;
        this.voxels = voxels;
    }

    /**
     * 返回部件名称。
     *
     * @return 名称，永不为 {@code null}
     */
    public String name() {
        return name;
    }

    /**
     * 返回部件编号。
     *
     * @return 非负编号
     */
    public int index() {
        return index;
    }

    /**
     * 返回 X 方向网格尺寸。
     *
     * @return 正的尺寸
     */
    public int sizeX() {
        return sizeX;
    }

    /**
     * 返回 Y 方向网格尺寸。
     *
     * @return 正的尺寸
     */
    public int sizeY() {
        return sizeY;
    }

    /**
     * 返回 Z 方向网格尺寸。
     *
     * @return 正的尺寸
     */
    public int sizeZ() {
        return sizeZ;
    }

    /**
     * 返回尾部尺度。
     *
     * @return 尺度，永不为 {@code null}
     */
    public Fixed16 scale() {
        return scale;
    }

    /**
     * 返回尾部 3×4 变换。
     *
     * @return 变换，永不为 {@code null}
     */
    public HvaTransform transform() {
        return transform;
    }

    /**
     * 返回包围盒最小角的指定轴分量。
     *
     * @param axis 0 表示 X，1 表示 Y，2 表示 Z
     * @return 分量，永不为 {@code null}
     * @throws IllegalArgumentException 若轴越界
     */
    public Fixed16 minBound(int axis) {
        return bound(minBounds, axis);
    }

    /**
     * 返回包围盒最大角的指定轴分量。
     *
     * @param axis 0 表示 X，1 表示 Y，2 表示 Z
     * @return 分量，永不为 {@code null}
     * @throws IllegalArgumentException 若轴越界
     */
    public Fixed16 maxBound(int axis) {
        return bound(maxBounds, axis);
    }

    /**
     * 返回法线表模式。
     *
     * @return 位于 {@code [0, 255]} 的模式
     */
    public int normalsMode() {
        return normalsMode;
    }

    /**
     * 返回本部件的体素数量。
     *
     * @return 非负数量
     */
    public int voxelCount() {
        return voxels.length;
    }

    /**
     * 返回指定下标的体素。
     *
     * @param index 体素下标，必须位于 {@code [0, voxelCount())}
     * @return 体素，永不为 {@code null}
     * @throws IllegalArgumentException 若下标越界
     */
    public VxlVoxel voxel(int index) {
        checkVoxelIndex(index);
        return voxels[index];
    }

    /**
     * 返回本部件全部体素的副本列表，顺序与内部存储一致。
     *
     * @return 列表，永不为 {@code null}
     */
    public List<VxlVoxel> voxels() {
        return List.of(voxels);
    }

    /**
     * 用尾部变换把网格坐标映射到部件局部空间。
     *
     * @param x 网格 X
     * @param y 网格 Y
     * @param z 网格 Z
     * @return 长度为 3 的局部坐标，永不为 {@code null}
     * @throws IllegalArgumentException 若坐标越出网格
     * @throws ArithmeticException 若定点运算溢出
     */
    public Fixed16[] toLocalSpace(int x, int y, int z) {
        if (x < 0 || x >= sizeX || y < 0 || y >= sizeY || z < 0 || z >= sizeZ) {
            throw new IllegalArgumentException(
                    "网格坐标 (" + x + ", " + y + ", " + z + ") 超出 " + sizeX + "x" + sizeY + "x"
                            + sizeZ);
        }
        return transform.apply(Fixed16.fromInt(x), Fixed16.fromInt(y), Fixed16.fromInt(z));
    }

    /**
     * 计算跨距表下标：先 Y 后 X，与文件列顺序一致。
     *
     * @param x X
     * @param y Y
     * @param sizeX 宽
     * @return 下标
     */
    static int spanIndex(int x, int y, int sizeX) {
        return y * sizeX + x;
    }

    /**
     * 计算占用标记下标。
     *
     * @param x X
     * @param y Y
     * @param z Z
     * @param sizeX 宽
     * @param sizeZ 高
     * @return 下标
     */
    static int cellIndex(int x, int y, int z, int sizeX, int sizeZ) {
        return (y * sizeX + x) * sizeZ + z;
    }

    /**
     * 校验网格边长。
     *
     * @param value 边长
     * @param label 参数名
     */
    private static void requireDimension(int value, String label) {
        if (value <= 0 || value > 255) {
            throw new IllegalArgumentException(label + " 必须位于 [1, 255]: " + value);
        }
    }

    /**
     * 复制长度为 3 的包围盒向量。
     *
     * @param values 原数组
     * @param label 参数名
     * @return 副本
     */
    private static Fixed16[] copyBounds(Fixed16[] values, String label) {
        if (values.length != 3) {
            throw new IllegalArgumentException(label + " 必须包含 3 个分量，实际为 " + values.length);
        }
        Fixed16[] copy = new Fixed16[3];
        for (int i = 0; i < 3; i++) {
            copy[i] = Objects.requireNonNull(values[i], label + "[" + i + "]");
        }
        return copy;
    }

    /**
     * 读取包围盒分量。
     *
     * @param values 数组
     * @param axis 轴
     * @return 分量
     */
    private static Fixed16 bound(Fixed16[] values, int axis) {
        if (axis < 0 || axis >= 3) {
            throw new IllegalArgumentException("包围盒轴越界: " + axis);
        }
        return values[axis];
    }

    /**
     * 校验体素下标。
     *
     * @param index 下标
     */
    private void checkVoxelIndex(int index) {
        if (index < 0 || index >= voxels.length) {
            throw new IllegalArgumentException("体素下标越界: " + index);
        }
    }
}

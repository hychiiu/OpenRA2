package org.openra2.renderer.voxel;

/**
 * 为体素法线计算 {@code voxels.vpl} 光照查找页号。
 *
 * <p>基础光方向为 {@code -X} 再绕 Z 轴旋转 45°，即 {@code (-√2/2, -√2/2, 0)}。载具朝向再将这束光绕 Z 轴旋转 {@code
 * τ·direction/256 - 45°}。漫反射是光与法线点积的正部；高光使用观察方向 {@code +Z} 与光的半程向量，强度系数为 3。页号为 {@code
 * clamp((diffuse + specular) · 16, 0, 255)}，向零取整。未使用的页保持 0，索引 253–255 固定为 16。
 */
public final class VoxelLighting {

    /** 高光强度系数。 */
    public static final float SPECULAR_STRENGTH = 3.0f;

    /** 漫反射与高光之和的页号缩放倍率。 */
    public static final float PAGE_SCALE = 16.0f;

    /** 法线索引 253–255 固定写入的页号。 */
    public static final int FORCED_HIGH_INDEX_PAGE = 16;

    /** 页表长度，与法线索引 0–255 对应。 */
    public static final int PAGE_TABLE_SIZE = 256;

    /** 禁止实例化。 */
    private VoxelLighting() {}

    /**
     * 为指定法线模式和地图朝向预计算 256 个 VPL 页号。
     *
     * @param normalsMode VXL {@code NormalsMode}
     * @param direction 地图朝向（0–255），只取低 8 位
     * @return 长度为 256 的页号表，永不为 {@code null}
     */
    public static int[] pages(int normalsMode, int direction) {
        int facing = direction & 0xFF;
        float[] light = lightVector(facing);
        float halfwayX = light[0];
        float halfwayY = light[1];
        float halfwayZ = light[2] + 1.0f;
        float invLength =
                1.0f
                        / (float)
                                Math.sqrt(
                                        halfwayX * halfwayX
                                                + halfwayY * halfwayY
                                                + halfwayZ * halfwayZ);
        halfwayX *= invLength;
        halfwayY *= invLength;
        halfwayZ *= invLength;
        int[] pages = new int[PAGE_TABLE_SIZE];
        int count = VoxelNormals.count(normalsMode);
        float[] normal = new float[3];
        for (int i = 0; i < count; i++) {
            VoxelNormals.vector(normalsMode, i, normal);
            pages[i] =
                    pageForNormal(
                            normal[0], normal[1], normal[2], light, halfwayX, halfwayY, halfwayZ);
        }
        pages[253] = FORCED_HIGH_INDEX_PAGE;
        pages[254] = FORCED_HIGH_INDEX_PAGE;
        pages[255] = FORCED_HIGH_INDEX_PAGE;
        return pages;
    }

    /**
     * 为任意单位法线计算 VPL 页号。
     *
     * @param normalX 法线 X
     * @param normalY 法线 Y
     * @param normalZ 法线 Z
     * @param direction 地图朝向（0–255），只取低 8 位
     * @return 页号，位于 {@code [0, 255]}
     */
    public static int pageFor(float normalX, float normalY, float normalZ, int direction) {
        float[] light = lightVector(direction & 0xFF);
        float halfwayX = light[0];
        float halfwayY = light[1];
        float halfwayZ = light[2] + 1.0f;
        float invLength =
                1.0f
                        / (float)
                                Math.sqrt(
                                        halfwayX * halfwayX
                                                + halfwayY * halfwayY
                                                + halfwayZ * halfwayZ);
        halfwayX *= invLength;
        halfwayY *= invLength;
        halfwayZ *= invLength;
        return pageForNormal(normalX, normalY, normalZ, light, halfwayX, halfwayY, halfwayZ);
    }

    /**
     * 计算指定朝向下的世界光方向向量。
     *
     * @param facing 朝向 0–255
     * @return 长度为 3 的光方向向量
     */
    static float[] lightVector(int facing) {
        float invSqrt2 = (float) Math.sqrt(0.5);
        float rotationFromFacing = (float) (Math.PI * 2.0 * facing / 256.0);
        float angle = rotationFromFacing - ((float) Math.PI) / 4.0f;
        return rotateZ(-invSqrt2, -invSqrt2, 0.0f, angle);
    }

    /**
     * 根据法线方向、光照方向与半程向量计算漫反射加高光后的 VPL 调色盘页号。
     *
     * @param normalX 体素法线 X 分量
     * @param normalY 体素法线 Y 分量
     * @param normalZ 体素法线 Z 分量
     * @param light 归一化光照方向向量（长度至少为 3）
     * @param halfwayX 观察与光照的半程向量 X 分量
     * @param halfwayY 观察与光照的半程向量 Y 分量
     * @param halfwayZ 观察与光照的半程向量 Z 分量
     * @return 钳位在 {@code [0, 255]} 范围内的 VPL 光照表页索引
     */
    private static int pageForNormal(
            float normalX,
            float normalY,
            float normalZ,
            float[] light,
            float halfwayX,
            float halfwayY,
            float halfwayZ) {
        float diffuse = normalX * light[0] + normalY * light[1] + normalZ * light[2];
        if (diffuse < 0.0f) {
            diffuse = 0.0f;
        }
        float halfwayDot = normalX * halfwayX + normalY * halfwayY + normalZ * halfwayZ;
        float specular =
                halfwayDot / (SPECULAR_STRENGTH - halfwayDot * SPECULAR_STRENGTH + halfwayDot);
        if (specular < 0.0f) {
            specular = 0.0f;
        }
        float scaled = (diffuse + specular) * PAGE_SCALE;
        if (scaled < 0.0f) {
            return 0;
        }
        if (scaled > 255.0f) {
            return 255;
        }
        return (int) scaled;
    }

    /**
     * 绕 Z 轴按指定弧度旋转三维向量。
     *
     * @param x 输入向量 X 分量
     * @param y 输入向量 Y 分量
     * @param z 输入向量 Z 分量
     * @param angle 绕 Z 轴逆时针旋转角度（弧度）
     * @return 旋转后的三维浮点向量 {@code {x, y, z}}，永不为 {@code null}
     */
    private static float[] rotateZ(float x, float y, float z, float angle) {
        float cosine = (float) Math.cos(angle);
        float sine = (float) Math.sin(angle);
        return new float[] {x * cosine - y * sine, x * sine + y * cosine, z};
    }
}

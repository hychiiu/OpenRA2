package org.openra2.tools.inspect;

/**
 * 按官方 {@code VxlRenderer.PreCalculateVplLighting} 为每个法线算出 {@code voxels.vpl} 页号。
 *
 * <p>YR 的基础光方向是 {@code -X} 再绕 Z 轴转 45°，得到 {@code (-√2/2, -√2/2, 0)}。载具朝向再把这束光绕 Z 轴转 {@code
 * τ·direction/256 - 45°}。漫反射是光与法线点积的正部；高光用观察方向 {@code +Z} 与光的半程向量，强度系数为 3。页号为 {@code clamp((diffuse
 * + specular) · 16, 0, 255)}，向零取整。法线表填不满的页保持 0，索引 253–255 固定为 16，与官方数组写入顺序一致。
 */
public final class OfficialVoxelLighting {

    /** 官方高光强度系数 {@code specularStrength}。 */
    public static final float SPECULAR_STRENGTH = 3.0f;

    /** 漫反射与高光之和再乘的页号缩放。 */
    public static final float PAGE_SCALE = 16.0f;

    /** 法线索引 253–255 被强制写到的页号。 */
    public static final int FORCED_HIGH_INDEX_PAGE = 16;

    /** 页表长度，与法线索引 0–255 对应。 */
    public static final int PAGE_TABLE_SIZE = 256;

    /** 禁止实例化。 */
    private OfficialVoxelLighting() {}

    /**
     * 为指定法线模式和地图朝向预计算 256 个 VPL 页号。
     *
     * @param normalsMode VXL {@code NormalsMode}
     * @param direction 地图 Direction，只取低 8 位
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
        int count = OfficialVoxelNormals.count(normalsMode);
        float[] normal = new float[3];
        for (int i = 0; i < count; i++) {
            OfficialVoxelNormals.vector(normalsMode, i, normal);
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
     * 为任意单位法线计算页号，供测试锁定公式。朝向与 {@link #pages(int, int)} 使用同一束 YR 光。
     *
     * @param normalX 法线 X
     * @param normalY 法线 Y
     * @param normalZ 法线 Z
     * @param direction 地图 Direction，只取低 8 位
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
     * YR 基础光 {@code RotZ(45°) · -X}，再绕 Z 轴转 {@code τ·facing/256 - 45°}，对齐 {@code
     * PreCalculateVplLighting} 在 {@code EngineType.YurisRevenge} 下的变换。
     *
     * @param facing 0–255
     * @return 长度为 3 的光方向
     */
    static float[] lightVector(int facing) {
        float invSqrt2 = (float) Math.sqrt(0.5);
        float rotationFromFacing = (float) (Math.PI * 2.0 * facing / 256.0);
        float angle = rotationFromFacing - ((float) Math.PI) / 4.0f;
        return rotateZ(-invSqrt2, -invSqrt2, 0.0f, angle);
    }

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
     * 行向量乘绕 Z 轴旋转矩阵 {@code [c s 0; -s c 0; 0 0 1]}，对齐官方 {@code TransformNormal}。
     *
     * @param x 向量 X
     * @param y 向量 Y
     * @param z 向量 Z
     * @param angle 弧度
     * @return 旋转后的向量
     */
    private static float[] rotateZ(float x, float y, float z, float angle) {
        float cosine = (float) Math.cos(angle);
        float sine = (float) Math.sin(angle);
        return new float[] {x * cosine - y * sine, x * sine + y * cosine, z};
    }
}

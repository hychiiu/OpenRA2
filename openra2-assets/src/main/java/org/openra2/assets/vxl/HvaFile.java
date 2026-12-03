package org.openra2.assets.vxl;

import java.util.List;
import java.util.Objects;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.io.Fixed16Floats;
import org.openra2.assets.io.LittleEndianInput;
import org.openra2.assets.io.LittleEndianOutput;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.math.Fixed16;

/**
 * 已解析的 TS/RA2 HVA（Hierarchical Voxel Animation）文件。
 *
 * <p>文件以 24 字节头部开始，内含 16 字节内部名称以及帧数、节数；随后是每节 16 字节名称，再按帧、按节存放 3×4 行优先矩阵（每个矩阵 12 个小端浮点，共 48 字节）。HVA
 * 必须与配套 VXL 拥有相同数量、相同顺序的部件才能正确放置多部件模型。
 *
 * <p>对外只暴露定点平移与 3×3 线性分量，见 {@link VoxelAnimation}。与 VXL 尺度合成世界坐标的方式见 {@link VoxelPlacement}。
 */
public final class HvaFile implements VoxelAnimation {

    /** 头部长度（内部名称 + 两个计数）。 */
    public static final int HEADER_SIZE = 24;

    /** 内部名称与节名称的字段长度。 */
    public static final int NAME_LENGTH = 16;

    /** 允许的最大帧数。 */
    public static final int MAX_FRAME_COUNT = 4096;

    /** 允许的最大节数。 */
    public static final int MAX_SECTION_COUNT = VxlFile.MAX_SECTION_COUNT;

    private final AssetId id;
    private final String internalName;
    private final String[] sectionNames;
    private final HvaTransform[][] transforms;

    /**
     * 从资源字节解析 HVA。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param bytes 文件字节，不得为 {@code null}
     * @return 解析结果，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws AssetFormatException 若头部、节表或矩阵数据不合法
     */
    public static HvaFile parse(AssetId id, AssetBytes bytes) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.size() < HEADER_SIZE) {
            throw new AssetFormatException("HVA 文件过短，无法容纳 " + HEADER_SIZE + " 字节头部：" + id.name());
        }
        LittleEndianInput input = new LittleEndianInput(bytes);
        String internalName = input.readAsciiZ(NAME_LENGTH);
        int frameCount = readCount(input, "帧数", MAX_FRAME_COUNT, id);
        int sectionCount = readCount(input, "节数", MAX_SECTION_COUNT, id);
        long expected =
                (long) HEADER_SIZE
                        + (long) sectionCount * NAME_LENGTH
                        + (long) frameCount * sectionCount * HvaTransform.COMPONENT_COUNT * 4L;
        if (bytes.size() < expected) {
            throw new AssetFormatException(
                    "HVA 文件被截断，需要 " + expected + " 字节，实际为 " + bytes.size() + "：" + id.name());
        }
        if (bytes.size() > expected) {
            throw new AssetFormatException(
                    "HVA 文件在矩阵之后仍有 " + (bytes.size() - expected) + " 个多余字节：" + id.name());
        }
        String[] names = new String[sectionCount];
        for (int i = 0; i < sectionCount; i++) {
            names[i] = input.readAsciiZ(NAME_LENGTH);
        }
        HvaTransform[][] transforms = new HvaTransform[frameCount][sectionCount];
        for (int frame = 0; frame < frameCount; frame++) {
            for (int section = 0; section < sectionCount; section++) {
                Fixed16[] components = new Fixed16[HvaTransform.COMPONENT_COUNT];
                for (int i = 0; i < components.length; i++) {
                    components[i] = Fixed16Floats.toFixed16(input.readF32());
                }
                transforms[frame][section] = HvaTransform.of(components);
            }
        }
        return new HvaFile(id, internalName, names, transforms);
    }

    /**
     * 用内部名称、节名和逐帧变换构造动画。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param internalName 内部名称，不得为 {@code null}，长度不得超过 {@link #NAME_LENGTH}
     * @param sectionNames 节名，不得为 {@code null} 或空
     * @param transforms 尺寸为 {@code [帧数][节数]} 的变换表，不得为 {@code null}
     * @return 动画，永不为 {@code null}
     * @throws NullPointerException 若任一引用参数或其中元素为 {@code null}
     * @throws IllegalArgumentException 若名称过长、数组为空或尺寸不一致
     */
    public static HvaFile of(
            AssetId id,
            String internalName,
            List<String> sectionNames,
            HvaTransform[][] transforms) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(internalName, "internalName");
        Objects.requireNonNull(sectionNames, "sectionNames");
        Objects.requireNonNull(transforms, "transforms");
        requireName(internalName, "internalName");
        if (sectionNames.isEmpty()) {
            throw new IllegalArgumentException("HVA 至少需要一个节");
        }
        if (sectionNames.size() > MAX_SECTION_COUNT) {
            throw new IllegalArgumentException("HVA 节数超出上限 " + MAX_SECTION_COUNT);
        }
        if (transforms.length == 0 || transforms.length > MAX_FRAME_COUNT) {
            throw new IllegalArgumentException(
                    "HVA 帧数必须位于 [1, " + MAX_FRAME_COUNT + "]: " + transforms.length);
        }
        String[] names = new String[sectionNames.size()];
        for (int i = 0; i < sectionNames.size(); i++) {
            names[i] = Objects.requireNonNull(sectionNames.get(i), "sectionNames[" + i + "]");
            requireName(names[i], "sectionNames[" + i + "]");
        }
        HvaTransform[][] copy = new HvaTransform[transforms.length][names.length];
        for (int frame = 0; frame < transforms.length; frame++) {
            HvaTransform[] row =
                    Objects.requireNonNull(transforms[frame], "transforms[" + frame + "]");
            if (row.length != names.length) {
                throw new IllegalArgumentException(
                        "第 " + frame + " 帧有 " + row.length + " 个变换，与节数 " + names.length + " 不一致");
            }
            for (int section = 0; section < names.length; section++) {
                copy[frame][section] =
                        Objects.requireNonNull(
                                row[section], "transforms[" + frame + "][" + section + "]");
            }
        }
        return new HvaFile(id, internalName, names, copy);
    }

    /**
     * 把本动画写成 HVA 字节。
     *
     * @return 文件字节，永不为 {@code null}
     */
    public AssetBytes toAssetBytes() {
        LittleEndianOutput output = new LittleEndianOutput();
        output.writeAsciiZ(internalName, NAME_LENGTH);
        output.writeI32(frameCount());
        output.writeI32(sectionCount());
        for (String name : sectionNames) {
            output.writeAsciiZ(name, NAME_LENGTH);
        }
        for (int frame = 0; frame < frameCount(); frame++) {
            for (int section = 0; section < sectionCount(); section++) {
                for (Fixed16 value : transforms[frame][section].toArray()) {
                    output.writeF32(Fixed16Floats.toFloat(value));
                }
            }
        }
        return new AssetBytes(output.toByteArray());
    }

    /**
     * 返回头部中的内部名称。
     *
     * @return 名称，永不为 {@code null}
     */
    public String internalName() {
        return internalName;
    }

    /**
     * 返回指定节在指定帧的完整 3×4 变换。
     *
     * @param section 节下标，必须位于 {@code [0, sectionCount())}
     * @param frame 帧下标，必须位于 {@code [0, frameCount())}
     * @return 变换，永不为 {@code null}
     * @throws IllegalArgumentException 若下标越界
     */
    public HvaTransform transform(int section, int frame) {
        checkBounds(section, frame);
        return transforms[frame][section];
    }

    private HvaFile(
            AssetId id, String internalName, String[] sectionNames, HvaTransform[][] transforms) {
        this.id = id;
        this.internalName = internalName;
        this.sectionNames = sectionNames;
        this.transforms = transforms;
    }

    @Override
    public AssetId id() {
        return id;
    }

    @Override
    public int sectionCount() {
        return sectionNames.length;
    }

    @Override
    public int frameCount() {
        return transforms.length;
    }

    @Override
    public Fixed16 translationX(int section, int frame) {
        return transform(section, frame).translation(0);
    }

    @Override
    public Fixed16 translationY(int section, int frame) {
        return transform(section, frame).translation(1);
    }

    @Override
    public Fixed16 translationZ(int section, int frame) {
        return transform(section, frame).translation(2);
    }

    @Override
    public String sectionName(int section) {
        if (section < 0 || section >= sectionCount()) {
            throw new IllegalArgumentException("节下标越界: " + section);
        }
        return sectionNames[section];
    }

    @Override
    public Fixed16 rotation(int section, int frame, int row, int column) {
        return transform(section, frame).linear(row, column);
    }

    /**
     * 读取并校验正计数。
     *
     * @param input 输入
     * @param label 字段名
     * @param max 上限
     * @param id 标识
     * @return 计数
     */
    private static int readCount(LittleEndianInput input, String label, int max, AssetId id) {
        int value = input.readI32();
        if (value <= 0 || value > max) {
            throw new AssetFormatException(
                    "HVA " + label + " 必须位于 [1, " + max + "]: " + value + "：" + id.name());
        }
        return value;
    }

    /**
     * 校验名称长度。
     *
     * @param name 名称
     * @param label 参数名
     */
    private static void requireName(String name, String label) {
        if (name.length() > NAME_LENGTH) {
            throw new IllegalArgumentException(label + " 超过 " + NAME_LENGTH + " 个字符: " + name);
        }
    }

    /**
     * 校验节、帧下标。
     *
     * @param section 节
     * @param frame 帧
     */
    private void checkBounds(int section, int frame) {
        if (section < 0 || section >= sectionCount()) {
            throw new IllegalArgumentException("节下标越界: " + section);
        }
        if (frame < 0 || frame >= frameCount()) {
            throw new IllegalArgumentException("帧下标越界: " + frame);
        }
    }
}

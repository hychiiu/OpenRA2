package org.openra2.assets.vxl;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.io.Fixed16Floats;
import org.openra2.assets.io.LittleEndianInput;
import org.openra2.assets.io.LittleEndianOutput;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.pal.Palette;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.math.Fixed16;

/**
 * 已解析的 TS/RA2 VXL 体素模型。
 *
 * <p>文件依次是 802 字节头部（签名 {@code Voxel Animation}、部件计数、体数据长度、256 色调色盘）、每个部件 28
 * 字节的名称头、一块共享的跨距体数据，以及每个部件 92 字节的尾部（跨距偏移、尺度、3×4 变换、包围盒、网格尺寸和法线模式）。每列沿 Z
 * 轴用“跳过空格、写入连续实心体素、再重复体素数”的方式编码，空列的起止偏移为 -1。
 *
 * <p>{@link VoxelModel} 把全部部件的体素按部件顺序再按 Y、X、Z 展开；多部件模型的局部坐标仍是各部件自己的网格坐标，世界坐标需结合尾部变换和配套 {@link
 * HvaFile}，见 {@link VoxelPlacement}。
 */
public final class VxlFile implements VoxelModel {

    /** 文件签名，位于 16 字节字段中，并以 0 结尾。 */
    public static final String SIGNATURE = "Voxel Animation";

    /** 头部长度，含调色盘。 */
    public static final int HEADER_SIZE = 802;

    /** 单个部件头的长度。 */
    public static final int LIMB_HEADER_SIZE = 28;

    /** 单个部件尾的长度。 */
    public static final int LIMB_TAILER_SIZE = 92;

    /** 空跨距在起止表中的标记。 */
    public static final int EMPTY_SPAN = -1;

    /** 头部中通常出现的标记值 {@code 0x1F10}。 */
    public static final int HEADER_MARKER = 0x1F10;

    /** 允许的最大部件数。 */
    public static final int MAX_SECTION_COUNT = 256;

    /** 允许的最大体数据长度。 */
    public static final int MAX_BODY_SIZE = 16 * 1024 * 1024;

    /** 写出时使用的默认法线模式。 */
    public static final int DEFAULT_NORMALS_MODE = 2;

    private final AssetId id;
    private final PalFile embeddedPalette;
    private final VxlSection[] sections;
    private final int[] prefixCounts;

    /**
     * 从资源字节解析 VXL。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param bytes 文件字节，不得为 {@code null}
     * @return 解析结果，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws AssetFormatException 若签名、计数、跨距或体素数据不合法
     */
    public static VxlFile parse(AssetId id, AssetBytes bytes) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.size() < HEADER_SIZE) {
            throw new AssetFormatException("VXL 文件过短，无法容纳 " + HEADER_SIZE + " 字节头部：" + id.name());
        }
        LittleEndianInput input = new LittleEndianInput(bytes);
        String signature = input.readAsciiZ(16);
        if (!SIGNATURE.equals(signature)) {
            throw new AssetFormatException("不是 VXL 文件（签名应为 \"Voxel Animation\"）：" + id.name());
        }
        input.readU32(); // 公开布局中通常为 1，不参与解码。
        int headerCount = readCount(input, "部件头数量", id);
        int tailerCount = readCount(input, "部件尾数量", id);
        long bodySizeValue = input.readU32();
        input.readU16(); // 公开布局中通常为 0x1F10。
        byte[] paletteBytes = input.readBytes(Palette.SIZE * 3);
        PalFile palette =
                PalFile.parse(
                        AssetId.of(AssetKind.PAL, id.name() + "#palette"),
                        new AssetBytes(paletteBytes));
        if (bodySizeValue > MAX_BODY_SIZE) {
            throw new AssetFormatException(
                    "VXL 体数据长度超出上限 " + MAX_BODY_SIZE + ": " + bodySizeValue + "：" + id.name());
        }
        int bodySize = (int) bodySizeValue;
        long minSize =
                (long) HEADER_SIZE
                        + (long) headerCount * LIMB_HEADER_SIZE
                        + bodySize
                        + (long) tailerCount * LIMB_TAILER_SIZE;
        if (bytes.size() < minSize) {
            throw new AssetFormatException(
                    "VXL 文件被截断，至少需要 " + minSize + " 字节，实际为 " + bytes.size() + "：" + id.name());
        }
        LimbHeader[] headers = new LimbHeader[headerCount];
        for (int i = 0; i < headerCount; i++) {
            String name = input.readAsciiZ(VxlSection.NAME_LENGTH);
            int number = input.readI32();
            input.readI32();
            input.readI32();
            headers[i] = new LimbHeader(name, number);
        }
        AssetBytes body = input.readAssetBytes(bodySize);
        LimbTailer[] tailers = new LimbTailer[tailerCount];
        for (int i = 0; i < tailerCount; i++) {
            tailers[i] = readTailer(input, id, i);
        }
        if (input.hasRemaining()) {
            throw new AssetFormatException(
                    "VXL 文件在全部部件尾之后仍有 " + input.remaining() + " 个多余字节：" + id.name());
        }
        VxlSection[] sections = new VxlSection[headerCount];
        boolean[] usedTailers = new boolean[tailerCount];
        for (int i = 0; i < headerCount; i++) {
            int tailerIndex = headers[i].number;
            if (tailerIndex < 0 || tailerIndex >= tailerCount) {
                throw new AssetFormatException(
                        "VXL 部件 "
                                + i
                                + " 的编号 "
                                + tailerIndex
                                + " 超出尾部数量 "
                                + tailerCount
                                + "："
                                + id.name());
            }
            if (usedTailers[tailerIndex]) {
                throw new AssetFormatException("VXL 多个部件引用了同一段尾部 " + tailerIndex + "：" + id.name());
            }
            usedTailers[tailerIndex] = true;
            sections[i] = decodeSection(headers[i], tailers[tailerIndex], body, id);
        }
        return new VxlFile(id, palette, sections);
    }

    /**
     * 用嵌入调色盘和部件列表构造模型，并按规范布局写出。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param embeddedPalette 嵌入调色盘，不得为 {@code null}
     * @param sections 部件，不得为 {@code null} 或空；编号应互不相同
     * @return 模型，永不为 {@code null}
     * @throws NullPointerException 若任一参数或其中部件为 {@code null}
     * @throws IllegalArgumentException 若没有部件，或部件数超出上限
     */
    public static VxlFile of(AssetId id, PalFile embeddedPalette, List<VxlSection> sections) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(embeddedPalette, "embeddedPalette");
        Objects.requireNonNull(sections, "sections");
        if (sections.isEmpty()) {
            throw new IllegalArgumentException("VXL 至少需要一个部件");
        }
        if (sections.size() > MAX_SECTION_COUNT) {
            throw new IllegalArgumentException("VXL 部件数超出上限 " + MAX_SECTION_COUNT);
        }
        VxlSection[] copy = new VxlSection[sections.size()];
        boolean[] used = new boolean[sections.size()];
        for (int i = 0; i < sections.size(); i++) {
            VxlSection section = Objects.requireNonNull(sections.get(i), "sections[" + i + "]");
            if (section.index() < 0 || section.index() >= sections.size()) {
                throw new IllegalArgumentException(
                        "部件编号应位于 [0, " + sections.size() + "): " + section.index());
            }
            if (used[section.index()]) {
                throw new IllegalArgumentException("重复的部件编号: " + section.index());
            }
            used[section.index()] = true;
            copy[i] = section;
        }
        return new VxlFile(id, embeddedPalette, copy);
    }

    /**
     * 把本模型写成规范布局的 VXL 字节。
     *
     * @return 文件字节，永不为 {@code null}
     */
    public AssetBytes toAssetBytes() {
        List<byte[]> bodies = new ArrayList<>(sections.length);
        LimbTailer[] tailers = new LimbTailer[sections.length];
        int bodyCursor = 0;
        for (int i = 0; i < sections.length; i++) {
            EncodedBody encoded = encodeSection(sections[i]);
            bodies.add(encoded.bytes);
            tailers[i] =
                    new LimbTailer(
                            bodyCursor,
                            bodyCursor + encoded.spanCount * 4,
                            bodyCursor + encoded.spanCount * 8,
                            sections[i].scale(),
                            sections[i].transform(),
                            new Fixed16[] {
                                sections[i].minBound(0),
                                sections[i].minBound(1),
                                sections[i].minBound(2)
                            },
                            new Fixed16[] {
                                sections[i].maxBound(0),
                                sections[i].maxBound(1),
                                sections[i].maxBound(2)
                            },
                            sections[i].sizeX(),
                            sections[i].sizeY(),
                            sections[i].sizeZ(),
                            sections[i].normalsMode());
            bodyCursor += encoded.bytes.length;
        }
        LittleEndianOutput output = new LittleEndianOutput();
        output.writeAsciiZ(SIGNATURE, 16);
        output.writeU32(1);
        output.writeU32(sections.length);
        output.writeU32(sections.length);
        output.writeU32(bodyCursor);
        output.writeU16(HEADER_MARKER);
        output.writeBytes(embeddedPalette.toAssetBytes().toByteArray());
        for (VxlSection section : sections) {
            output.writeAsciiZ(section.name(), VxlSection.NAME_LENGTH);
            output.writeI32(section.index());
            output.writeI32(1);
            output.writeI32(0);
        }
        for (byte[] body : bodies) {
            output.writeBytes(body);
        }
        // 尾部按部件编号排列，以便编号能直接索引对应尾部。
        LimbTailer[] ordered = new LimbTailer[tailers.length];
        for (int i = 0; i < sections.length; i++) {
            ordered[sections[i].index()] = tailers[i];
        }
        for (LimbTailer tailer : ordered) {
            writeTailer(output, tailer);
        }
        return new AssetBytes(output.toByteArray());
    }

    /**
     * 返回文件内嵌的调色盘。游戏通常会改用单位调色盘，但查看器在未提供外部 PAL 时可以使用它。
     *
     * @return 调色盘，永不为 {@code null}
     */
    public PalFile embeddedPalette() {
        return embeddedPalette;
    }

    /**
     * 返回部件数量。
     *
     * @return 正的数量
     */
    public int sectionCount() {
        return sections.length;
    }

    /**
     * 返回指定部件。
     *
     * @param index 部件下标，必须位于 {@code [0, sectionCount())}
     * @return 部件，永不为 {@code null}
     * @throws IllegalArgumentException 若下标越界
     */
    public VxlSection section(int index) {
        if (index < 0 || index >= sections.length) {
            throw new IllegalArgumentException("部件下标越界: " + index);
        }
        return sections[index];
    }

    /**
     * 返回全部部件的不可变列表，顺序与文件中的部件头一致。
     *
     * @return 列表，永不为 {@code null}
     */
    public List<VxlSection> sections() {
        return List.of(sections);
    }

    /**
     * 返回指定扁平体素所属的部件下标。
     *
     * @param index 扁平体素下标，必须位于 {@code [0, voxelCount())}
     * @return 部件下标
     * @throws IllegalArgumentException 若下标越界
     */
    public int sectionIndexOfVoxel(int index) {
        checkVoxelIndex(index);
        for (int section = 0; section < sections.length; section++) {
            if (index < prefixCounts[section + 1]) {
                return section;
            }
        }
        throw new IllegalArgumentException("体素下标越界: " + index);
    }

    /**
     * 返回指定扁平体素的法线索引。
     *
     * @param index 扁平体素下标，必须位于 {@code [0, voxelCount())}
     * @return 位于 {@code [0, 255]} 的法线索引
     * @throws IllegalArgumentException 若下标越界
     */
    public int normalIndex(int index) {
        return voxelAt(index).normalIndex();
    }

    private VxlFile(AssetId id, PalFile embeddedPalette, VxlSection[] sections) {
        this.id = id;
        this.embeddedPalette = embeddedPalette;
        this.sections = sections;
        this.prefixCounts = new int[sections.length + 1];
        for (int i = 0; i < sections.length; i++) {
            prefixCounts[i + 1] = prefixCounts[i] + sections[i].voxelCount();
        }
    }

    @Override
    public AssetId id() {
        return id;
    }

    @Override
    public int voxelCount() {
        return prefixCounts[sections.length];
    }

    @Override
    public int localX(int index) {
        return voxelAt(index).x();
    }

    @Override
    public int localY(int index) {
        return voxelAt(index).y();
    }

    @Override
    public int localZ(int index) {
        return voxelAt(index).z();
    }

    @Override
    public int colorIndex(int index) {
        return voxelAt(index).colorIndex();
    }

    /**
     * 按扁平下标取出体素。
     *
     * @param index 下标
     * @return 体素
     */
    private VxlVoxel voxelAt(int index) {
        checkVoxelIndex(index);
        int section = sectionIndexOfVoxel(index);
        return sections[section].voxel(index - prefixCounts[section]);
    }

    /**
     * 校验扁平体素下标。
     *
     * @param index 下标
     */
    private void checkVoxelIndex(int index) {
        if (index < 0 || index >= voxelCount()) {
            throw new IllegalArgumentException("体素下标越界: " + index);
        }
    }

    /**
     * 读取并校验正的 32 位计数。
     *
     * @param input 输入
     * @param label 字段名
     * @param id 标识
     * @return 计数值
     */
    private static int readCount(LittleEndianInput input, String label, AssetId id) {
        long value = input.readU32();
        if (value <= 0 || value > MAX_SECTION_COUNT) {
            throw new AssetFormatException(
                    "VXL "
                            + label
                            + " 必须位于 [1, "
                            + MAX_SECTION_COUNT
                            + "]: "
                            + value
                            + "："
                            + id.name());
        }
        return (int) value;
    }

    /**
     * 读取一个 92 字节部件尾。
     *
     * @param input 输入
     * @param id 标识
     * @param index 尾部下标
     * @return 尾部
     */
    private static LimbTailer readTailer(LittleEndianInput input, AssetId id, int index) {
        int spanStart = input.readI32();
        int spanEnd = input.readI32();
        int spanData = input.readI32();
        Fixed16 scale = Fixed16Floats.toFixed16(input.readF32());
        Fixed16[] matrix = new Fixed16[HvaTransform.COMPONENT_COUNT];
        for (int i = 0; i < matrix.length; i++) {
            matrix[i] = Fixed16Floats.toFixed16(input.readF32());
        }
        Fixed16[] min = new Fixed16[3];
        Fixed16[] max = new Fixed16[3];
        for (int i = 0; i < 3; i++) {
            min[i] = Fixed16Floats.toFixed16(input.readF32());
        }
        for (int i = 0; i < 3; i++) {
            max[i] = Fixed16Floats.toFixed16(input.readF32());
        }
        int sizeX = input.readU8();
        int sizeY = input.readU8();
        int sizeZ = input.readU8();
        int normalsMode = input.readU8();
        if (sizeX == 0 || sizeY == 0 || sizeZ == 0) {
            throw new AssetFormatException(
                    "VXL 部件尾 "
                            + index
                            + " 的网格尺寸必须为正: "
                            + sizeX
                            + "x"
                            + sizeY
                            + "x"
                            + sizeZ
                            + "："
                            + id.name());
        }
        return new LimbTailer(
                spanStart,
                spanEnd,
                spanData,
                scale,
                HvaTransform.of(matrix),
                min,
                max,
                sizeX,
                sizeY,
                sizeZ,
                normalsMode);
    }

    /**
     * 写出一个部件尾。
     *
     * @param output 输出
     * @param tailer 尾部
     */
    private static void writeTailer(LittleEndianOutput output, LimbTailer tailer) {
        output.writeI32(tailer.spanStartOffset);
        output.writeI32(tailer.spanEndOffset);
        output.writeI32(tailer.spanDataOffset);
        output.writeF32(Fixed16Floats.toFloat(tailer.scale));
        for (Fixed16 value : tailer.transform.toArray()) {
            output.writeF32(Fixed16Floats.toFloat(value));
        }
        for (int axis = 0; axis < 3; axis++) {
            output.writeF32(Fixed16Floats.toFloat(tailer.minBounds[axis]));
        }
        for (int axis = 0; axis < 3; axis++) {
            output.writeF32(Fixed16Floats.toFloat(tailer.maxBounds[axis]));
        }
        output.writeU8(tailer.sizeX);
        output.writeU8(tailer.sizeY);
        output.writeU8(tailer.sizeZ);
        output.writeU8(tailer.normalsMode);
    }

    /**
     * 按尾部给出的跨距表解码一个部件。
     *
     * @param header 部件头
     * @param tailer 部件尾
     * @param body 共享体数据
     * @param id 标识
     * @return 部件
     */
    private static VxlSection decodeSection(
            LimbHeader header, LimbTailer tailer, AssetBytes body, AssetId id) {
        int spanCount = tailer.sizeX * tailer.sizeY;
        int[] starts =
                readSpanTable(body, tailer.spanStartOffset, spanCount, "起始", id, header.name);
        int[] ends = readSpanTable(body, tailer.spanEndOffset, spanCount, "结束", id, header.name);
        List<VxlVoxel> voxels = new ArrayList<>();
        for (int y = 0; y < tailer.sizeY; y++) {
            for (int x = 0; x < tailer.sizeX; x++) {
                int span = VxlSection.spanIndex(x, y, tailer.sizeX);
                decodeSpan(
                        body,
                        starts[span],
                        ends[span],
                        tailer.spanDataOffset,
                        x,
                        y,
                        tailer.sizeZ,
                        voxels,
                        id,
                        header.name);
            }
        }
        return VxlSection.of(
                header.name,
                header.number,
                tailer.sizeX,
                tailer.sizeY,
                tailer.sizeZ,
                tailer.scale,
                tailer.transform,
                tailer.minBounds,
                tailer.maxBounds,
                tailer.normalsMode,
                voxels);
    }

    /**
     * 读取一张跨距偏移表。
     *
     * @param body 体数据
     * @param offset 表起始
     * @param count 项数
     * @param label 字段名
     * @param id 标识
     * @param sectionName 部件名
     * @return 偏移数组
     */
    private static int[] readSpanTable(
            AssetBytes body, int offset, int count, String label, AssetId id, String sectionName) {
        long end = (long) offset + (long) count * 4L;
        if (offset < 0 || end > body.size()) {
            throw new AssetFormatException(
                    "VXL 部件 "
                            + sectionName
                            + " 的跨距"
                            + label
                            + "表偏移 "
                            + offset
                            + " 超出体数据 "
                            + body.size()
                            + " 字节："
                            + id.name());
        }
        LittleEndianInput input = new LittleEndianInput(body);
        input.seek(offset);
        int[] table = new int[count];
        for (int i = 0; i < count; i++) {
            table[i] = input.readI32();
        }
        return table;
    }

    /**
     * 解码一列沿 Z 轴的跨距。起止偏移相对于跨距数据区；-1 表示空列。
     *
     * @param body 体数据
     * @param start 起始偏移，或 {@link #EMPTY_SPAN}
     * @param end 结束偏移（含），或 {@link #EMPTY_SPAN}
     * @param dataOffset 跨距数据区在体数据中的偏移
     * @param x 列 X
     * @param y 列 Y
     * @param sizeZ 列高
     * @param voxels 输出
     * @param id 标识
     * @param sectionName 部件名
     */
    private static void decodeSpan(
            AssetBytes body,
            int start,
            int end,
            int dataOffset,
            int x,
            int y,
            int sizeZ,
            List<VxlVoxel> voxels,
            AssetId id,
            String sectionName) {
        if (start == EMPTY_SPAN && end == EMPTY_SPAN) {
            return;
        }
        if (start == EMPTY_SPAN || end == EMPTY_SPAN) {
            throw new AssetFormatException(
                    "VXL 部件 " + sectionName + " 在 (" + x + ", " + y + ") 的跨距起止不一致：" + id.name());
        }
        if (start < 0 || end < start) {
            throw new AssetFormatException(
                    "VXL 部件 "
                            + sectionName
                            + " 在 ("
                            + x
                            + ", "
                            + y
                            + ") 的跨距偏移不合法: "
                            + start
                            + ".."
                            + end
                            + "："
                            + id.name());
        }
        long absolute = (long) dataOffset + start;
        long absoluteEnd = (long) dataOffset + end;
        if (absolute > Integer.MAX_VALUE || absoluteEnd >= body.size()) {
            throw new AssetFormatException("VXL 部件 " + sectionName + " 的跨距数据越出体数据：" + id.name());
        }
        LittleEndianInput input = new LittleEndianInput(body);
        input.seek((int) absolute);
        int z = 0;
        while (z < sizeZ) {
            int skip = input.readU8();
            z += skip;
            if (z > sizeZ) {
                throw new AssetFormatException(
                        "VXL 部件 "
                                + sectionName
                                + " 在 ("
                                + x
                                + ", "
                                + y
                                + ") 跳过 "
                                + skip
                                + " 后超出高度 "
                                + sizeZ
                                + "："
                                + id.name());
            }
            int count = input.readU8();
            if (z + count > sizeZ) {
                throw new AssetFormatException(
                        "VXL 部件 "
                                + sectionName
                                + " 在 ("
                                + x
                                + ", "
                                + y
                                + ") 的连续体素超出高度："
                                + id.name());
            }
            for (int i = 0; i < count; i++) {
                int color = input.readU8();
                int normal = input.readU8();
                voxels.add(new VxlVoxel(x, y, z + i, color, normal));
            }
            int trailing = input.readU8();
            if (trailing != count) {
                throw new AssetFormatException(
                        "VXL 部件 "
                                + sectionName
                                + " 在 ("
                                + x
                                + ", "
                                + y
                                + ") 的尾部计数是 "
                                + trailing
                                + "，与 "
                                + count
                                + " 不一致："
                                + id.name());
            }
            z += count;
        }
        int last = input.position() - 1;
        if (last != absoluteEnd) {
            throw new AssetFormatException(
                    "VXL 部件 "
                            + sectionName
                            + " 在 ("
                            + x
                            + ", "
                            + y
                            + ") 的跨距实际结束于 "
                            + (last - dataOffset)
                            + "，声明为 "
                            + end
                            + "："
                            + id.name());
        }
    }

    /**
     * 把一个部件编码为跨距起始表、结束表和跨距数据。
     *
     * @param section 部件
     * @return 编码结果
     */
    private static EncodedBody encodeSection(VxlSection section) {
        int spanCount = section.sizeX() * section.sizeY();
        VxlVoxel[][][] grid = new VxlVoxel[section.sizeX()][section.sizeY()][section.sizeZ()];
        for (VxlVoxel voxel : section.voxels()) {
            grid[voxel.x()][voxel.y()][voxel.z()] = voxel;
        }
        int[] starts = new int[spanCount];
        int[] ends = new int[spanCount];
        LittleEndianOutput data = new LittleEndianOutput();
        for (int y = 0; y < section.sizeY(); y++) {
            for (int x = 0; x < section.sizeX(); x++) {
                int span = VxlSection.spanIndex(x, y, section.sizeX());
                int before = data.size();
                encodeColumn(data, grid[x][y], section.sizeZ());
                if (data.size() == before) {
                    starts[span] = EMPTY_SPAN;
                    ends[span] = EMPTY_SPAN;
                } else {
                    starts[span] = before;
                    ends[span] = data.size() - 1;
                }
            }
        }
        LittleEndianOutput body = new LittleEndianOutput();
        for (int start : starts) {
            body.writeI32(start);
        }
        for (int end : ends) {
            body.writeI32(end);
        }
        body.writeBytes(data.toByteArray());
        return new EncodedBody(body.toByteArray(), spanCount);
    }

    /**
     * 把一列体素写成可双向读取的跨距段。若整列为空则不写任何字节。
     *
     * @param output 跨距数据
     * @param column 按 Z 排列的体素，空格为 {@code null}
     * @param sizeZ 列高
     */
    private static void encodeColumn(LittleEndianOutput output, VxlVoxel[] column, int sizeZ) {
        boolean empty = true;
        for (int z = 0; z < sizeZ; z++) {
            if (column[z] != null) {
                empty = false;
                break;
            }
        }
        if (empty) {
            return;
        }
        int z = 0;
        while (z < sizeZ) {
            int skipStart = z;
            while (z < sizeZ && column[z] == null) {
                z++;
            }
            int skip = z - skipStart;
            if (z == sizeZ) {
                // 以零长度实心段收尾，使跨距覆盖整列高度，从而可以从两端读取。
                output.writeU8(skip);
                output.writeU8(0);
                output.writeU8(0);
                return;
            }
            int runStart = z;
            while (z < sizeZ && column[z] != null) {
                z++;
            }
            int count = z - runStart;
            output.writeU8(skip);
            output.writeU8(count);
            for (int i = 0; i < count; i++) {
                VxlVoxel voxel = column[runStart + i];
                output.writeU8(voxel.colorIndex());
                output.writeU8(voxel.normalIndex());
            }
            output.writeU8(count);
        }
    }

    /**
     * 部件头中的名称与编号。
     *
     * @param name 名称
     * @param number 编号
     */
    private record LimbHeader(String name, int number) {}

    /** 解码过程中使用的尾部字段。 */
    private static final class LimbTailer {

        final int spanStartOffset;
        final int spanEndOffset;
        final int spanDataOffset;
        final Fixed16 scale;
        final HvaTransform transform;
        final Fixed16[] minBounds;
        final Fixed16[] maxBounds;
        final int sizeX;
        final int sizeY;
        final int sizeZ;
        final int normalsMode;

        LimbTailer(
                int spanStartOffset,
                int spanEndOffset,
                int spanDataOffset,
                Fixed16 scale,
                HvaTransform transform,
                Fixed16[] minBounds,
                Fixed16[] maxBounds,
                int sizeX,
                int sizeY,
                int sizeZ,
                int normalsMode) {
            this.spanStartOffset = spanStartOffset;
            this.spanEndOffset = spanEndOffset;
            this.spanDataOffset = spanDataOffset;
            this.scale = scale;
            this.transform = transform;
            this.minBounds = minBounds;
            this.maxBounds = maxBounds;
            this.sizeX = sizeX;
            this.sizeY = sizeY;
            this.sizeZ = sizeZ;
            this.normalsMode = normalsMode;
        }
    }

    /** 一个部件编码后的体数据。 */
    private static final class EncodedBody {

        final byte[] bytes;
        final int spanCount;

        EncodedBody(byte[] bytes, int spanCount) {
            this.bytes = bytes;
            this.spanCount = spanCount;
        }
    }
}

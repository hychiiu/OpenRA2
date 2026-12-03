package org.openra2.tools.inspect;

import java.util.List;
import java.util.Objects;
import org.openra2.assets.aud.AudFile;
import org.openra2.assets.csf.CsfFile;
import org.openra2.assets.fnt.FntFile;
import org.openra2.assets.mix.MixFile;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.vxl.HvaFile;
import org.openra2.assets.vxl.VxlFile;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetIndex;

/**
 * 基于已实现格式解析器的资源查看器。
 *
 * <p>只描述索引中的逻辑资源，不加载或捆绑原版游戏文件。根据已实现的解析器报告格式摘要。
 */
public final class StandardAssetInspector implements AssetInspector {

    /** 构造查看器。 */
    public StandardAssetInspector() {}

    @Override
    public List<AssetId> list(AssetIndex index) {
        Objects.requireNonNull(index, "index");
        return index.ids();
    }

    @Override
    public String describe(AssetIndex index, AssetId id) {
        Objects.requireNonNull(index, "index");
        Objects.requireNonNull(id, "id");
        AssetBytes bytes = index.require(id);
        return switch (id.kind()) {
            case MIX -> describeMix(id, bytes);
            case SHP -> describeShp(id, bytes);
            case PAL -> describePal(id, bytes);
            case TMP -> describeTmp(id, bytes);
            case CSF -> describeCsf(id, bytes);
            case VXL -> describeVxl(id, bytes);
            case HVA -> describeHva(id, bytes);
            case AUD -> describeAud(id, bytes);
            case FNT -> describeFnt(id, bytes);
        };
    }

    /**
     * 描述 MIX 容器。
     *
     * @param id 标识
     * @param bytes 字节
     * @return 说明
     */
    private static String describeMix(AssetId id, AssetBytes bytes) {
        MixFile mix = MixFile.parse(id, bytes);
        return "MIX "
                + id.name()
                + " entries="
                + mix.entryCount()
                + " extended="
                + mix.extended()
                + " encrypted="
                + mix.encrypted()
                + " checksum="
                + mix.hasChecksum();
    }

    /**
     * 描述 SHP 精灵。
     *
     * @param id 标识
     * @param bytes 字节
     * @return 说明
     */
    private static String describeShp(AssetId id, AssetBytes bytes) {
        ShpFile shp = ShpFile.parse(id, bytes);
        return "SHP "
                + id.name()
                + " frames="
                + shp.frameCount()
                + " canvas="
                + shp.canvasWidth()
                + "x"
                + shp.canvasHeight();
    }

    /**
     * 描述调色盘。
     *
     * @param id 标识
     * @param bytes 字节
     * @return 说明
     */
    private static String describePal(AssetId id, AssetBytes bytes) {
        PalFile pal = PalFile.parse(id, bytes);
        return "PAL " + id.name() + " colors=256 sixBitSource=" + pal.sixBitSource();
    }

    /**
     * 描述 FONT 点阵字。
     *
     * @param id 标识
     * @param bytes 字节
     * @return 说明
     */
    private static String describeFnt(AssetId id, AssetBytes bytes) {
        FntFile font = FntFile.parse(id, bytes);
        return "FNT "
                + id.name()
                + " glyphs="
                + font.characterCount()
                + " canvas="
                + font.maxWidth()
                + "x"
                + font.maxHeight();
    }

    /**
     * 描述地形模板。
     *
     * @param id 标识
     * @param bytes 字节
     * @return 说明
     */
    private static String describeTmp(AssetId id, AssetBytes bytes) {
        TmpFile tmp = TmpFile.parse(id, bytes);
        return "TMP "
                + id.name()
                + " grid="
                + tmp.tilesX()
                + "x"
                + tmp.tilesY()
                + " tile="
                + tmp.tileWidth()
                + "x"
                + tmp.tileHeight()
                + " present="
                + tmp.tiles().size();
    }

    /**
     * 描述字符串表。
     *
     * @param id 标识
     * @param bytes 字节
     * @return 说明
     */
    private static String describeCsf(AssetId id, AssetBytes bytes) {
        CsfFile csf = CsfFile.parse(id, bytes);
        return "CSF "
                + id.name()
                + " size="
                + csf.size()
                + " version="
                + csf.version()
                + " language="
                + csf.languageCode();
    }

    /**
     * 描述体素模型。
     *
     * @param id 标识
     * @param bytes 字节
     * @return 说明
     */
    private static String describeVxl(AssetId id, AssetBytes bytes) {
        VxlFile model = VxlFile.parse(id, bytes);
        return "VXL "
                + id.name()
                + " sections="
                + model.sectionCount()
                + " voxels="
                + model.voxelCount();
    }

    /**
     * 描述体素动画。
     *
     * @param id 标识
     * @param bytes 字节
     * @return 说明
     */
    private static String describeHva(AssetId id, AssetBytes bytes) {
        HvaFile animation = HvaFile.parse(id, bytes);
        return "HVA "
                + id.name()
                + " sections="
                + animation.sectionCount()
                + " frames="
                + animation.frameCount();
    }

    /**
     * 描述音频样本。
     *
     * @param id 标识
     * @param bytes 字节
     * @return 说明
     */
    private static String describeAud(AssetId id, AssetBytes bytes) {
        AudFile sample = AudFile.parse(id, bytes);
        return "AUD "
                + id.name()
                + " rate="
                + sample.sampleRate()
                + " channels="
                + sample.channelCount()
                + " frames="
                + sample.frameCount()
                + " codec="
                + sample.codec();
    }
}

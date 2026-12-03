package org.openra2.tools.inspect;

import java.util.List;
import java.util.Objects;
import org.openra2.assets.csf.CsfFile;
import org.openra2.assets.mix.MixFile;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetIndex;

/**
 * 基于已实现格式解析器的资源查看器。
 *
 * <p>只描述索引中的逻辑资源，不加载或捆绑原版游戏文件。尚未在本节点实现解析的种类只会报告原始字节长度。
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
            case VXL, HVA, AUD ->
                    id.kind() + " " + id.name() + "（本节点尚未解析，原始字节 " + bytes.size() + "）";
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
}

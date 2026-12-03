package org.openra2.renderer.scene;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

/**
 * 从本机原版 MIX 装配等距场景资源。
 *
 * <p>温带地面使用 {@code isotemp.mix} 中的 TMP 与 {@code cache.mix} 中的 {@code isotem.pal}。步兵使用 {@code
 * conquer.mix} 的 {@code gi.shp}，盟军发电厂和兵营使用温带建造动画 {@code gtpowrmk.shp}、{@code gtpilemk.shp}
 * 的落成帧（本资源包中没有独立的 {@code gtpowr.shp} / {@code gtpile.shp}）。单位与建筑共用 {@code
 * unittem.pal}。本类型只在运行时读取零售文件，不会把它们写入仓库。
 */
public final class RetailSceneAssets {

    /** 打包后的温带地形模板标识。 */
    public static final AssetId TILESET_ID = AssetId.of(AssetKind.TMP, "retail-temperate.tmp");

    /** 单位与建筑调色盘标识。 */
    public static final AssetId UNIT_PALETTE_ID = AssetId.of(AssetKind.PAL, "unittem.pal");

    /** 地形调色盘标识。 */
    public static final AssetId TERRAIN_PALETTE_ID = AssetId.of(AssetKind.PAL, "isotem.pal");

    /** 盟军大兵精灵标识。 */
    public static final AssetId GI_SPRITE_ID = AssetId.of(AssetKind.SHP, "gi.shp");

    /** 盟军发电厂精灵标识。 */
    public static final AssetId POWER_PLANT_SPRITE_ID = AssetId.of(AssetKind.SHP, "gtpowrmk.shp");

    /** 盟军兵营精灵标识。 */
    public static final AssetId BARRACKS_SPRITE_ID = AssetId.of(AssetKind.SHP, "gtpilemk.shp");

    /**
     * 与合成放置规则一致的步兵类型标识。
     *
     * <p>这里只为预览绑定精灵，并不导入原版 INI。
     */
    public static final int SOLDIER_TYPE_ID = 1;

    /** 与合成放置规则一致的发电厂类型标识。 */
    public static final int POWER_PLANT_TYPE_ID = 2;

    /** 与合成放置规则一致的兵营类型标识。 */
    public static final int BARRACKS_TYPE_ID = 3;

    /** 放置场景中直接训练的步兵类型标识。 */
    public static final int PLACEMENT_SOLDIER_TYPE_ID = 4;

    /** 棋盘浅色格对应的模板列，使用 {@code clear01.tem}。 */
    public static final int CLEAR_COLUMN = 0;

    /** 棋盘深色格对应的模板列，使用 {@code green01.tem}。 */
    public static final int GREEN_COLUMN = 1;

    /** 障碍格对应的模板列，使用 {@code ruff01.tem}。 */
    public static final int BLOCKED_COLUMN = 2;

    /** 禁止实例化。 */
    private RetailSceneAssets() {}

    /**
     * 打开零售目录并装配世界资源。
     *
     * @param directory 零售目录，不得为 {@code null}
     * @return 资源包，永不为 {@code null}
     * @throws NullPointerException 若 {@code directory} 为 {@code null}
     * @throws IOException 若读取失败
     * @throws AssetFormatException 若条目缺失或格式不合法
     * @throws IllegalStateException 若目录不可用
     */
    public static Bundle load(Path directory) throws IOException {
        return load(RetailMixLibrary.open(directory));
    }

    /**
     * 从已打开的 MIX 库装配世界资源。
     *
     * @param library MIX 库，不得为 {@code null}
     * @return 资源包，永不为 {@code null}
     * @throws NullPointerException 若 {@code library} 为 {@code null}
     * @throws AssetFormatException 若条目缺失或格式不合法
     */
    public static Bundle load(RetailMixLibrary library) {
        Objects.requireNonNull(library, "library");
        List<RetailMixLibrary.LocatedEntry> used = new ArrayList<>();
        PalFile unitPalette = parsePalette(library, "unittem.pal", UNIT_PALETTE_ID, used);
        PalFile terrainPalette = parsePalette(library, "isotem.pal", TERRAIN_PALETTE_ID, used);
        TmpFile tileset = packTileset(library, used);
        ShpFile gi = parseSprite(library, "gi.shp", GI_SPRITE_ID, used);
        ShpFile powerPlant = parseSprite(library, "gtpowrmk.shp", POWER_PLANT_SPRITE_ID, used);
        ShpFile barracks = parseSprite(library, "gtpilemk.shp", BARRACKS_SPRITE_ID, used);
        int powerFrame = completedBuildupFrame(powerPlant);
        int barracksFrame = completedBuildupFrame(barracks);
        MemorySceneAssets assets =
                MemorySceneAssets.builder()
                        .addPalette(unitPalette)
                        .addPalette(terrainPalette)
                        .addTileset(tileset)
                        .addSprite(gi)
                        .addSprite(powerPlant)
                        .addSprite(barracks)
                        .build();
        IsoSceneBinding binding =
                IsoSceneBinding.builder()
                        .tileset(TILESET_ID)
                        .terrainPalette(TERRAIN_PALETTE_ID)
                        .maxTileColumn(BLOCKED_COLUMN)
                        .defaultSprite(GI_SPRITE_ID, 0, UNIT_PALETTE_ID)
                        .mapType(SOLDIER_TYPE_ID, GI_SPRITE_ID, 0, UNIT_PALETTE_ID)
                        .mapType(PLACEMENT_SOLDIER_TYPE_ID, GI_SPRITE_ID, 0, UNIT_PALETTE_ID)
                        .mapType(
                                POWER_PLANT_TYPE_ID,
                                POWER_PLANT_SPRITE_ID,
                                powerFrame,
                                UNIT_PALETTE_ID)
                        .mapType(
                                BARRACKS_TYPE_ID,
                                BARRACKS_SPRITE_ID,
                                barracksFrame,
                                UNIT_PALETTE_ID)
                        .singleSpriteBuildings(true)
                        .build();
        return new Bundle(assets, binding, List.copyOf(used), powerFrame, barracksFrame);
    }

    /**
     * 读取并解析一个调色盘。
     *
     * @param library MIX 库
     * @param entryName 文件名
     * @param id 逻辑标识
     * @param used 已用条目
     * @return 调色盘
     */
    private static PalFile parsePalette(
            RetailMixLibrary library,
            String entryName,
            AssetId id,
            List<RetailMixLibrary.LocatedEntry> used) {
        RetailMixLibrary.LocatedEntry entry = library.require(entryName);
        used.add(entry);
        return PalFile.parse(id, entry.bytes());
    }

    /**
     * 读取并解析一个精灵。
     *
     * @param library MIX 库
     * @param entryName 文件名
     * @param id 逻辑标识
     * @param used 已用条目
     * @return 精灵
     */
    private static ShpFile parseSprite(
            RetailMixLibrary library,
            String entryName,
            AssetId id,
            List<RetailMixLibrary.LocatedEntry> used) {
        RetailMixLibrary.LocatedEntry entry = library.require(entryName);
        used.add(entry);
        return ShpFile.parse(id, entry.bytes());
    }

    /**
     * 把清地、绿地和崎岖图块打成三列模板，对应合成地图的地形标识 0/1/2。
     *
     * @param library MIX 库
     * @param used 已用条目
     * @return 模板
     */
    private static TmpFile packTileset(
            RetailMixLibrary library, List<RetailMixLibrary.LocatedEntry> used) {
        TmpTile clear = firstTile(library, "clear01.tem", CLEAR_COLUMN, used);
        TmpTile green = firstTile(library, "green01.tem", GREEN_COLUMN, used);
        TmpTile rough = firstTile(library, "ruff01.tem", BLOCKED_COLUMN, used);
        // 额外读取铺装与水域以便验收时核对条目，不加入默认模板列。
        used.add(library.require("pave01.tem"));
        used.add(library.require("water01.tem"));
        if (clear.width() != green.width()
                || clear.height() != green.height()
                || clear.width() != rough.width()
                || clear.height() != rough.height()) {
            throw new AssetFormatException(
                    "温带 TMP 图块尺寸不一致: "
                            + clear.width()
                            + "x"
                            + clear.height()
                            + " / "
                            + green.width()
                            + "x"
                            + green.height()
                            + " / "
                            + rough.width()
                            + "x"
                            + rough.height());
        }
        return TmpFile.ofTiles(
                TILESET_ID, 3, 1, clear.width(), clear.height(), List.of(clear, green, rough));
    }

    /**
     * 读取一个 TMP 的左上图块并搬到目标列。
     *
     * @param library MIX 库
     * @param entryName 文件名
     * @param column 目标列
     * @param used 已用条目
     * @return 图块
     */
    private static TmpTile firstTile(
            RetailMixLibrary library,
            String entryName,
            int column,
            List<RetailMixLibrary.LocatedEntry> used) {
        RetailMixLibrary.LocatedEntry entry = library.require(entryName);
        used.add(entry);
        TmpFile file = TmpFile.parse(AssetId.of(AssetKind.TMP, entryName), entry.bytes());
        TmpTile tile =
                file.tileAt(0, 0)
                        .orElseThrow(
                                () -> new AssetFormatException("TMP 没有 (0,0) 图块: " + entryName));
        return tile.relocatedTo(AssetId.of(AssetKind.TMP, entryName + "#" + column), column, 0);
    }

    /**
     * 在建造动画中选取落成帧：取第一段动画里不透明像素最多的最后一帧，后面明显变小的帧视为另一段动画。
     *
     * @param sprite 精灵，不得为 {@code null}
     * @return 帧下标，恒为非负
     * @throws NullPointerException 若 {@code sprite} 为 {@code null}
     * @throws AssetFormatException 若全部帧为空
     */
    public static int completedBuildupFrame(ShpSprite sprite) {
        Objects.requireNonNull(sprite, "sprite");
        if (sprite.frameCount() <= 0) {
            throw new AssetFormatException("精灵没有帧: " + sprite.id().name());
        }
        int[] opaque = new int[sprite.frameCount()];
        int peak = 0;
        for (int frame = 0; frame < sprite.frameCount(); frame++) {
            opaque[frame] = opaqueCount(sprite, frame);
            if (opaque[frame] > peak) {
                peak = opaque[frame];
            }
        }
        if (peak <= 0) {
            throw new AssetFormatException("精灵全部帧都是空的: " + sprite.id().name());
        }
        int threshold = peak / 2;
        int chosen = 0;
        for (int frame = 0; frame < sprite.frameCount(); frame++) {
            if (opaque[frame] < threshold && frame > 0) {
                break;
            }
            if (opaque[frame] >= peak) {
                chosen = frame;
            }
        }
        return chosen;
    }

    /**
     * 统计一帧中的不透明像素。
     *
     * @param sprite 精灵
     * @param frame 帧下标
     * @return 数量
     */
    private static int opaqueCount(ShpSprite sprite, int frame) {
        int width = sprite.width(frame);
        int height = sprite.height(frame);
        int count = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (sprite.colorIndex(frame, x, y) != 0) {
                    count++;
                }
            }
        }
        return count;
    }

    /**
     * 已装配的原版世界资源。
     *
     * @param assets 资源表，永不为 {@code null}
     * @param binding 场景绑定，永不为 {@code null}
     * @param entries 实际用到的 MIX 条目，永不为 {@code null}
     * @param powerPlantFrame 发电厂落成帧
     * @param barracksFrame 兵营落成帧
     */
    public record Bundle(
            MemorySceneAssets assets,
            IsoSceneBinding binding,
            List<RetailMixLibrary.LocatedEntry> entries,
            int powerPlantFrame,
            int barracksFrame) {

        /**
         * 校验资源表、绑定和条目列表不得为 {@code null}，且落成帧非负。
         *
         * @throws NullPointerException 若资源表、绑定或条目列表为 {@code null}
         * @throws IllegalArgumentException 若落成帧为负
         */
        public Bundle {
            Objects.requireNonNull(assets, "assets");
            Objects.requireNonNull(binding, "binding");
            Objects.requireNonNull(entries, "entries");
            entries = List.copyOf(entries);
            if (powerPlantFrame < 0 || barracksFrame < 0) {
                throw new IllegalArgumentException(
                        "落成帧不能为负: " + powerPlantFrame + "," + barracksFrame);
            }
        }
    }
}

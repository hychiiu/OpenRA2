package org.openra2.client.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.fnt.FntFile;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.shp.ShpFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.scene.MemorySceneAssets;

/**
 * 从本机零售 MIX 加载盟军侧边栏铬件、生产图标、调色盘与点阵字，并注册到场景资源表。
 *
 * <p>只在运行时读取，不会把原版文件写入仓库。温带验收使用 {@code sidec01.mix} 与 {@code cameo.pal} / {@code sidebar.pal}，不用苏联
 * {@code sidec02} 或雪地调色盘。任一必需界面条目缺失时抛出异常，调用方不得回退合成文字侧边栏作为原版验收。
 */
public final class RetailUiAssets {

    /** 原版侧边栏宽度。 */
    public static final int SIDEBAR_WIDTH = 168;

    /** 盟军侧边栏调色盘标识。 */
    public static final AssetId SIDEBAR_PALETTE_ID = AssetId.of(AssetKind.PAL, "sidebar.pal");

    /** 生产图标调色盘标识。 */
    public static final AssetId CAMEO_PALETTE_ID = AssetId.of(AssetKind.PAL, "cameo.pal");

    /** 中段面板，承载修理、出售与页签（{@code side1.shp}）。 */
    public static final AssetId SIDE1_ID = AssetId.of(AssetKind.SHP, "side1.shp");

    /** 已占用的生产图标行底板。 */
    public static final AssetId SIDE2_ID = AssetId.of(AssetKind.SHP, "side2.shp");

    /** 空闲生产图标行底板。 */
    public static final AssetId SIDE2B_ID = AssetId.of(AssetKind.SHP, "side2b.shp");

    /** 图标列底部的收口铬件。 */
    public static final AssetId SIDE3_ID = AssetId.of(AssetKind.SHP, "side3.shp");

    /** 图标列页脚铬件。 */
    public static final AssetId ADDON_ID = AssetId.of(AssetKind.SHP, "addon.shp");

    /** 侧边栏顶部按钮条。 */
    public static final AssetId TOP_ID = AssetId.of(AssetKind.SHP, "top.shp");

    /** 资金条。 */
    public static final AssetId CREDITS_ID = AssetId.of(AssetKind.SHP, "credits.shp");

    /** 页签底图（原版盟军布局不使用，仅在资源存在时保留加载）。 */
    public static final AssetId TABS_ID = AssetId.of(AssetKind.SHP, "tabs.shp");

    /** 建筑页签。 */
    public static final AssetId TAB00_ID = AssetId.of(AssetKind.SHP, "tab00.shp");

    /** 防御页签。 */
    public static final AssetId TAB01_ID = AssetId.of(AssetKind.SHP, "tab01.shp");

    /** 步兵页签。 */
    public static final AssetId TAB02_ID = AssetId.of(AssetKind.SHP, "tab02.shp");

    /** 载具页签。 */
    public static final AssetId TAB03_ID = AssetId.of(AssetKind.SHP, "tab03.shp");

    /** 电力条顶标。 */
    public static final AssetId POWER_ID = AssetId.of(AssetKind.SHP, "power.shp");

    /** 电力格。 */
    public static final AssetId POWERP_ID = AssetId.of(AssetKind.SHP, "powerp.shp");

    /** 雷达框。 */
    public static final AssetId RADAR_ID = AssetId.of(AssetKind.SHP, "radar.shp");

    /** 修理按钮。 */
    public static final AssetId REPAIR_ID = AssetId.of(AssetKind.SHP, "repair.shp");

    /** 出售按钮。 */
    public static final AssetId SELL_ID = AssetId.of(AssetKind.SHP, "sell.shp");

    /** 选项按钮。 */
    public static final AssetId OPTBTN_ID = AssetId.of(AssetKind.SHP, "optbtn.shp");

    /** 外交按钮。 */
    public static final AssetId DIPLOBTN_ID = AssetId.of(AssetKind.SHP, "diplobtn.shp");

    /** 向上翻页按钮。 */
    public static final AssetId SCROLL_UP_ID = AssetId.of(AssetKind.SHP, "r-up.shp");

    /** 向下翻页按钮。 */
    public static final AssetId SCROLL_DOWN_ID = AssetId.of(AssetKind.SHP, "r-dn.shp");

    /** 生产进度时钟（{@code gclock2.shp}，55 帧）。 */
    public static final AssetId CLOCK_ID = AssetId.of(AssetKind.SHP, "gclock2.shp");

    /** 资金条数字字体（由 {@code grad6fnt.fnt} 转换）。 */
    public static final AssetId CREDITS_FONT_ID = AssetId.of(AssetKind.SHP, "grad6fnt.shp");

    /** 说明文字字体（由 {@code 12metfnt.fnt} 转换）。 */
    public static final AssetId LABEL_FONT_ID = AssetId.of(AssetKind.SHP, "12metfnt.shp");

    /** 加载原版侧边栏所必需的 MIX 条目。 */
    public static final List<String> REQUIRED_ENTRIES =
            List.of(
                    "sidebar.pal",
                    "cameo.pal",
                    "side1.shp",
                    "side2.shp",
                    "credits.shp",
                    "power.shp",
                    "powerp.shp",
                    "grad6fnt.fnt");

    /** 存在则加载的附加界面条目。 */
    public static final List<String> OPTIONAL_ENTRIES =
            List.of(
                    "side2b.shp",
                    "side3.shp",
                    "addon.shp",
                    "top.shp",
                    "tabs.shp",
                    "tab00.shp",
                    "tab01.shp",
                    "tab02.shp",
                    "tab03.shp",
                    "radar.shp",
                    "radar01.shp",
                    "repair.shp",
                    "sell.shp",
                    "optbtn.shp",
                    "diplobtn.shp",
                    "r-up.shp",
                    "r-dn.shp",
                    "gclock2.shp",
                    "darken.shp",
                    "12metfnt.fnt");

    private RetailUiAssets() {}

    /**
     * 类型标识与艺术表中的生产图标文件名。
     *
     * @param typeId 规则表中的类型标识
     * @param fileName MIX 内图标文件名，例如 {@code powricon.shp}
     */
    public record CameoBinding(int typeId, String fileName) {

        /**
         * 校验文件名。
         *
         * @throws NullPointerException 若文件名为 {@code null}
         * @throws IllegalArgumentException 若文件名为空白
         */
        public CameoBinding {
            Objects.requireNonNull(fileName, "fileName");
            if (fileName.isBlank()) {
                throw new IllegalArgumentException("生产图标文件名不能为空白");
            }
            fileName = fileName.toLowerCase(Locale.ROOT);
        }
    }

    /**
     * 已注册的原版界面资源与皮肤。
     *
     * @param assets 含世界与界面资源的表
     * @param skin 原版侧边栏皮肤
     * @param cameosByType 类型到图标精灵的映射
     * @param entries 实际打开的零售条目摘要，用于命令行报告
     */
    public record Bundle(
            MemorySceneAssets assets,
            RetailSidebarSkin skin,
            Map<Integer, AssetId> cameosByType,
            List<RetailMixLibrary.LocatedEntry> entries) {

        /**
         * 校验字段。
         *
         * @throws NullPointerException 若任一字段为 {@code null}
         */
        public Bundle {
            Objects.requireNonNull(assets, "assets");
            Objects.requireNonNull(skin, "skin");
            Objects.requireNonNull(cameosByType, "cameosByType");
            Objects.requireNonNull(entries, "entries");
            cameosByType = Map.copyOf(cameosByType);
            entries = List.copyOf(entries);
        }
    }

    /**
     * 把原版侧边栏资源加入已有世界资源表。
     *
     * @param library 已打开的零售 MIX 库，不得为 {@code null}
     * @param worldBuilder 已含世界调色盘与精灵的构建器，不得为 {@code null}
     * @param bindings 场景需要的生产图标，不得为 {@code null}
     * @return 资源包，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws AssetFormatException 若必需的原版界面条目缺失或无法解析
     */
    public static Bundle load(
            RetailMixLibrary library,
            MemorySceneAssets.Builder worldBuilder,
            List<CameoBinding> bindings) {
        return load(library, worldBuilder, bindings, Map.of());
    }

    /**
     * 把原版侧边栏资源加入已有世界资源表，并提供各类型的生产总帧数供进度时钟使用。
     *
     * <p>总帧数只用于界面叠画，不会写入存档。某类型缺失或非正时，对应图标不画时钟，以免用剩余帧数臆造进度。
     *
     * @param library 已打开的零售 MIX 库，不得为 {@code null}
     * @param worldBuilder 已含世界调色盘与精灵的构建器，不得为 {@code null}
     * @param bindings 场景需要的生产图标，不得为 {@code null}
     * @param productionTicksByType 类型标识到生产总逻辑帧的映射，不得为 {@code null}
     * @return 资源包，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws AssetFormatException 若必需的原版界面条目缺失或无法解析
     */
    public static Bundle load(
            RetailMixLibrary library,
            MemorySceneAssets.Builder worldBuilder,
            List<CameoBinding> bindings,
            Map<Integer, Integer> productionTicksByType) {
        Objects.requireNonNull(library, "library");
        Objects.requireNonNull(worldBuilder, "worldBuilder");
        Objects.requireNonNull(bindings, "bindings");
        Objects.requireNonNull(productionTicksByType, "productionTicksByType");
        List<RetailMixLibrary.LocatedEntry> entries = new ArrayList<>();
        PalFile sidebarPal = requirePal(library, "sidebar.pal", SIDEBAR_PALETTE_ID, entries);
        PalFile cameoPal = requirePal(library, "cameo.pal", CAMEO_PALETTE_ID, entries);
        worldBuilder.addPalette(sidebarPal);
        worldBuilder.addPalette(cameoPal);

        ShpFile side1 = requireShp(library, "side1.shp", SIDE1_ID, entries);
        if (side1.canvasWidth() != SIDEBAR_WIDTH) {
            throw new AssetFormatException(
                    "side1.shp 宽度应为 " + SIDEBAR_WIDTH + "，实际为 " + side1.canvasWidth());
        }
        worldBuilder.addSprite(side1);
        worldBuilder.addSprite(requireShp(library, "side2.shp", SIDE2_ID, entries));
        worldBuilder.addSprite(requireShp(library, "credits.shp", CREDITS_ID, entries));
        worldBuilder.addSprite(requireShp(library, "power.shp", POWER_ID, entries));
        worldBuilder.addSprite(requireShp(library, "powerp.shp", POWERP_ID, entries));
        addOptionalShp(library, "side2b.shp", SIDE2B_ID, worldBuilder, entries);
        addOptionalShp(library, "side3.shp", SIDE3_ID, worldBuilder, entries);
        addOptionalShp(library, "addon.shp", ADDON_ID, worldBuilder, entries);
        addOptionalShp(library, "top.shp", TOP_ID, worldBuilder, entries);
        addOptionalShp(library, "tabs.shp", TABS_ID, worldBuilder, entries);
        addOptionalShp(library, "tab00.shp", TAB00_ID, worldBuilder, entries);
        addOptionalShp(library, "tab01.shp", TAB01_ID, worldBuilder, entries);
        addOptionalShp(library, "tab02.shp", TAB02_ID, worldBuilder, entries);
        addOptionalShp(library, "tab03.shp", TAB03_ID, worldBuilder, entries);
        addOptionalShp(library, "radar.shp", RADAR_ID, worldBuilder, entries);
        addOptionalShp(library, "repair.shp", REPAIR_ID, worldBuilder, entries);
        addOptionalShp(library, "sell.shp", SELL_ID, worldBuilder, entries);
        addOptionalShp(library, "optbtn.shp", OPTBTN_ID, worldBuilder, entries);
        addOptionalShp(library, "diplobtn.shp", DIPLOBTN_ID, worldBuilder, entries);
        addOptionalShp(library, "r-up.shp", SCROLL_UP_ID, worldBuilder, entries);
        addOptionalShp(library, "r-dn.shp", SCROLL_DOWN_ID, worldBuilder, entries);
        ShpFile clock = addOptionalShp(library, "gclock2.shp", CLOCK_ID, worldBuilder, entries);
        if (addOptionalShp(library, "mouse.sha", RetailMouseCursor.SPRITE_ID, worldBuilder, entries)
                == null) {
            addOptionalShp(
                    library, "mouse.shp", RetailMouseCursor.SPRITE_ID, worldBuilder, entries);
        }
        Optional<RetailMixLibrary.LocatedEntry> mousePalette = library.find("mousepal.pal");
        if (mousePalette.isPresent()) {
            entries.add(mousePalette.get());
            worldBuilder.addPalette(
                    PalFile.parse(RetailMouseCursor.PALETTE_ID, mousePalette.get().bytes()));
        }
        int clockFrameCount = clock == null ? 0 : clock.frameCount();
        addOptionalShp(
                library,
                "darken.shp",
                AssetId.of(AssetKind.SHP, "darken.shp"),
                worldBuilder,
                entries);

        FntFile creditsFont =
                FntFile.parse(
                        AssetId.of(AssetKind.FNT, "grad6fnt.fnt"),
                        requireEntry(library, "grad6fnt.fnt", entries).bytes());
        worldBuilder.addSprite(creditsFont.toShp(CREDITS_FONT_ID));

        FntFile labelFont = null;
        Optional<RetailMixLibrary.LocatedEntry> met = library.find("12metfnt.fnt");
        if (met.isPresent()) {
            entries.add(met.get());
            labelFont = FntFile.parse(AssetId.of(AssetKind.FNT, "12metfnt.fnt"), met.get().bytes());
            worldBuilder.addSprite(labelFont.toShp(LABEL_FONT_ID, coverageRamp(sidebarPal)));
        }

        LinkedHashMap<Integer, AssetId> cameos = new LinkedHashMap<>();
        LinkedHashMap<String, AssetId> loadedCameos = new LinkedHashMap<>();
        for (int i = 0; i < bindings.size(); i++) {
            CameoBinding binding = Objects.requireNonNull(bindings.get(i), "bindings[" + i + "]");
            AssetId spriteId = loadedCameos.get(binding.fileName());
            if (spriteId == null) {
                Optional<RetailMixLibrary.LocatedEntry> found = library.find(binding.fileName());
                if (found.isEmpty()) {
                    continue;
                }
                entries.add(found.get());
                spriteId = cameoId(binding.fileName());
                worldBuilder.addSprite(ShpFile.parse(spriteId, found.get().bytes()));
                loadedCameos.put(binding.fileName(), spriteId);
            }
            cameos.put(binding.typeId(), spriteId);
        }

        java.util.LinkedHashSet<AssetId> available = new java.util.LinkedHashSet<>();
        available.add(SIDE1_ID);
        available.add(SIDE2_ID);
        available.add(CREDITS_ID);
        available.add(POWER_ID);
        available.add(POWERP_ID);
        available.add(CREDITS_FONT_ID);
        if (labelFont != null) {
            available.add(LABEL_FONT_ID);
        }
        for (String optional :
                List.of(
                        "side2b.shp",
                        "side3.shp",
                        "addon.shp",
                        "top.shp",
                        "tabs.shp",
                        "tab00.shp",
                        "tab01.shp",
                        "tab02.shp",
                        "tab03.shp",
                        "radar.shp",
                        "repair.shp",
                        "sell.shp",
                        "optbtn.shp",
                        "diplobtn.shp",
                        "r-up.shp",
                        "r-dn.shp",
                        "gclock2.shp")) {
            if (library.find(optional).isPresent()) {
                available.add(AssetId.of(AssetKind.SHP, optional));
            }
        }
        available.addAll(cameos.values());
        RetailSidebarSkin skin =
                new RetailSidebarSkin(
                        creditsFont,
                        labelFont,
                        cameos,
                        available,
                        productionTicksByType,
                        clockFrameCount);
        return new Bundle(worldBuilder.build(), skin, cameos, entries);
    }

    /**
     * 返回生产图标在资源表中的标识。
     *
     * @param fileName 文件名，不得为 {@code null}
     * @return 标识，永不为 {@code null}
     */
    public static AssetId cameoId(String fileName) {
        Objects.requireNonNull(fileName, "fileName");
        return AssetId.of(AssetKind.SHP, "cameo/" + fileName.toLowerCase(Locale.ROOT));
    }

    /**
     * 读取必需条目。
     *
     * @param library 库
     * @param name 文件名
     * @param entries 已打开条目
     * @return 条目
     * @throws AssetFormatException 若找不到
     */
    private static RetailMixLibrary.LocatedEntry requireEntry(
            RetailMixLibrary library, String name, List<RetailMixLibrary.LocatedEntry> entries) {
        RetailMixLibrary.LocatedEntry entry;
        try {
            entry = library.require(name);
        } catch (AssetFormatException ex) {
            throw new AssetFormatException("原版侧边栏缺少必需条目: " + name, ex);
        }
        entries.add(entry);
        return entry;
    }

    /**
     * 读取并解析必需调色盘。
     *
     * @param library 库
     * @param name 文件名
     * @param id 标识
     * @param entries 已打开条目
     * @return 调色盘
     */
    private static PalFile requirePal(
            RetailMixLibrary library,
            String name,
            AssetId id,
            List<RetailMixLibrary.LocatedEntry> entries) {
        return PalFile.parse(id, requireEntry(library, name, entries).bytes());
    }

    /**
     * 读取并解析必需精灵。
     *
     * @param library 库
     * @param name 文件名
     * @param id 标识
     * @param entries 已打开条目
     * @return 精灵
     */
    private static ShpFile requireShp(
            RetailMixLibrary library,
            String name,
            AssetId id,
            List<RetailMixLibrary.LocatedEntry> entries) {
        return ShpFile.parse(id, requireEntry(library, name, entries).bytes());
    }

    /**
     * 若存在则注册可选精灵。
     *
     * @param library 库
     * @param name 文件名
     * @param id 标识
     * @param builder 资源构建器
     * @param entries 已打开条目
     * @return 解析后的精灵；条目不存在时为 {@code null}
     */
    private static ShpFile addOptionalShp(
            RetailMixLibrary library,
            String name,
            AssetId id,
            MemorySceneAssets.Builder builder,
            List<RetailMixLibrary.LocatedEntry> entries) {
        Optional<RetailMixLibrary.LocatedEntry> found = library.find(name);
        if (found.isEmpty()) {
            return null;
        }
        entries.add(found.get());
        ShpFile shp = ShpFile.parse(id, found.get().bytes());
        builder.addSprite(shp);
        return shp;
    }

    /**
     * 为 4 级覆盖字体从侧边栏调色盘挑选由暗到亮的可见下标，不另造合成黄字色。
     *
     * @param palette 侧边栏调色盘
     * @return 覆盖值到下标的映射，长度为 5（下标 0 保持透明）
     */
    private static int[] coverageRamp(PalFile palette) {
        int[] chosen = new int[] {0, 0, 0, 0, 0};
        int filled = 0;
        for (int index = 1; index < 256 && filled < 4; index++) {
            int green = palette.green(index);
            int red = palette.red(index);
            int blue = palette.blue(index);
            int luma = red + green + blue;
            if (luma < 180) {
                continue;
            }
            if (green >= red && green >= blue) {
                filled++;
                chosen[filled] = index;
            }
        }
        if (filled < 4) {
            for (int index = 1; index < 256 && filled < 4; index++) {
                if (palette.red(index) + palette.green(index) + palette.blue(index) < 240) {
                    continue;
                }
                boolean used = false;
                for (int i = 1; i <= filled; i++) {
                    if (chosen[i] == index) {
                        used = true;
                        break;
                    }
                }
                if (used) {
                    continue;
                }
                filled++;
                chosen[filled] = index;
            }
        }
        if (filled == 0) {
            chosen[1] = 2;
            chosen[2] = 3;
            chosen[3] = 4;
            chosen[4] = 5;
        } else {
            while (filled < 4) {
                chosen[filled + 1] = chosen[filled];
                filled++;
            }
        }
        return chosen;
    }
}

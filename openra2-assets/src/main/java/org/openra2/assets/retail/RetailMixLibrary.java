package org.openra2.assets.retail;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.mix.MixEntry;
import org.openra2.assets.mix.MixFile;
import org.openra2.assets.mix.MixNameHash;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

/**
 * 打开本机 {@code ra2.mix} 及其常见内嵌 MIX、并列的扩展包与语言包，以及尤里的复仇 {@code ra2md.mix} 中的剧场包，按 RA2 文件名哈希查找条目。
 *
 * <p>查找只在运行时进行，不会把条目写到仓库或工作树。查找优先顺序为：{@link #NESTED_ARCHIVES}、{@link
 * #THEATER_NESTED_ARCHIVES}、{@link #SIDE_ARCHIVES}（含语言包中的图标容器），最后是 {@code ra2md.mix} 内的 {@link
 * #YR_NESTED_ARCHIVES}。把尤里的复仇包放在 {@code expandmd01.mix} 之后，以免未打补丁的 {@code localmd.mix} 盖住扩展包里的
 * {@code rulesmd.ini}。
 */
public final class RetailMixLibrary {

    /** 预览、规则导入与侧边栏需要打开的内嵌 MIX 文件名，按查找优先顺序排列。 */
    public static final List<String> NESTED_ARCHIVES =
            List.of(
                    "cache.mix",
                    "isotemp.mix",
                    "temperat.mix",
                    "conquer.mix",
                    "generic.mix",
                    "isogen.mix",
                    "local.mix",
                    "audio.mix",
                    "sidec01.mix");

    /** {@code ra2.mix} 中其余剧场等距包与物件包。温带包已在 {@link #NESTED_ARCHIVES} 里；此处补上雪地、城市以及对应的物件 MIX。 */
    public static final List<String> THEATER_NESTED_ARCHIVES =
            List.of(
                    "isosnow.mix",
                    "isourb.mix",
                    "snow.mix",
                    "urban.mix",
                    "tem.mix",
                    "sno.mix",
                    "urb.mix");

    /** 与 {@code ra2.mix} 并列的尤里的复仇主包，内含新城市、沙漠、月球等剧场资源。 */
    public static final String YR_PRIMARY_MIX = "ra2md.mix";

    /**
     * {@code ra2md.mix} 中需要打开的内嵌 MIX。包含剧场图块表（{@code localmd.mix} 里的 {@code urbannmd.ini}
     * 等）、剧场调色盘、YR 物件包（{@code conqmd.mix} / {@code genermd.mix} / {@code isogenmd.mix}，其中有 {@code
     * NewTheater} 的通用 {@code cg*} 建筑图），以及 {@code isoubn.mix} / {@code isodes.mix} / {@code
     * isolun.mix} 和它们的 {@code *md} 补丁包。
     */
    public static final List<String> YR_NESTED_ARCHIVES =
            List.of(
                    "cachemd.mix",
                    "localmd.mix",
                    "audmd.mix",
                    "conqmd.mix",
                    "genermd.mix",
                    "isogenmd.mix",
                    "isotemmd.mix",
                    "isosnomd.mix",
                    "isourbmd.mix",
                    "isoubn.mix",
                    "isoubnmd.mix",
                    "isodes.mix",
                    "isodesmd.mix",
                    "isolun.mix",
                    "isolunmd.mix",
                    "desert.mix",
                    "des.mix",
                    "lunar.mix",
                    "lun.mix",
                    "urbann.mix",
                    "ubn.mix",
                    "snowmd.mix");

    /** 零售目录根下、与 {@code ra2.mix} 并列的扩展包与语言包。 */
    public static final List<String> SIDE_ARCHIVES =
            List.of("expandmd01.mix", "langmd.mix", "language.mix");

    /** 从并列语言包中再解开的图标与音频容器。尤里的复仇 {@code cameomd.mix} / {@code audmd.mix} 排在原版之前，同名条目以扩展包为准。 */
    public static final List<String> SIDE_NESTED_ARCHIVES =
            List.of("cameomd.mix", "cameo.mix", "audmd.mix", "audio.mix");

    /** 温带地形与调色盘、单位和建筑精灵的稳定文件名。 */
    public static final List<String> PREVIEW_ENTRIES =
            List.of(
                    "unittem.pal",
                    "isotem.pal",
                    "clear01.tem",
                    "green01.tem",
                    "pave01.tem",
                    "ruff01.tem",
                    "water01.tem",
                    "gi.shp",
                    "cons.shp",
                    "gtpowr.shp",
                    "gtpile.shp",
                    "gtpowr_a.shp",
                    "gtpile_a.shp",
                    "gtpowrmk.shp",
                    "gtpilemk.shp",
                    "ggpowr.shp",
                    "ggpile.shp",
                    "ggpowr_a.shp",
                    "ggpile_a.shp",
                    "ggpowrmk.shp",
                    "ggpilemk.shp",
                    "rules.ini",
                    "art.ini",
                    "rulesmd.ini",
                    "artmd.ini");

    /** 零售音效与语音配置及 BAG/IDX 音频容器文件名。 */
    public static final List<String> AUDIO_ENTRIES =
            List.of(
                    "sound.ini",
                    "soundmd.ini",
                    "eva.ini",
                    "evamd.ini",
                    "audio.bag",
                    "audio.idx",
                    "audiomd.bag",
                    "audiomd.idx");

    /** 盟军侧边栏界面、生产图标、字体与对应调色盘的稳定文件名。不包含苏联 {@code sidec02} 或雪地资源。 */
    public static final List<String> UI_ENTRIES =
            List.of(
                    "sidebar.pal",
                    "cameo.pal",
                    "side1.shp",
                    "side2.shp",
                    "side2b.shp",
                    "side3.shp",
                    "addon.shp",
                    "top.shp",
                    "credits.shp",
                    "tabs.shp",
                    "tab00.shp",
                    "tab01.shp",
                    "tab02.shp",
                    "tab03.shp",
                    "powerp.shp",
                    "power.shp",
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
                    "powricon.shp",
                    "brrkicon.shp",
                    "giicon.shp",
                    "giuico.shp",
                    "12metfnt.fnt",
                    "grad6fnt.fnt");

    private final Path directory;
    private final List<OpenedArchive> archives;

    /**
     * 打开目录中的 {@code ra2.mix} 以及能够解析的内嵌 MIX。
     *
     * @param directory 已验证的零售目录，不得为 {@code null}
     * @return 库，永不为 {@code null}
     * @throws NullPointerException 若 {@code directory} 为 {@code null}
     * @throws IOException 若读取失败
     * @throws AssetFormatException 若 MIX 格式不合法
     * @throws IllegalStateException 若缺少 {@code ra2.mix}
     */
    public static RetailMixLibrary open(Path directory) throws IOException {
        Path root = RetailPaths.require(directory);
        List<String> names = new ArrayList<>();
        names.addAll(NESTED_ARCHIVES);
        names.addAll(THEATER_NESTED_ARCHIVES);
        names.addAll(YR_NESTED_ARCHIVES);
        names.add(YR_PRIMARY_MIX);
        names.addAll(PREVIEW_ENTRIES);
        names.addAll(AUDIO_ENTRIES);
        names.addAll(UI_ENTRIES);
        names.addAll(SIDE_ARCHIVES);
        names.addAll(SIDE_NESTED_ARCHIVES);
        Path ra2Path = root.resolve(RetailPaths.PRIMARY_MIX);
        MixFile ra2 =
                MixFile.parse(
                        AssetId.of(AssetKind.MIX, RetailPaths.PRIMARY_MIX),
                        AssetBytes.read(ra2Path),
                        names);
        List<OpenedArchive> archives = new ArrayList<>();
        openNestedArchives(ra2, NESTED_ARCHIVES, names, archives);
        openNestedArchives(ra2, THEATER_NESTED_ARCHIVES, names, archives);
        openSideArchives(root, names, archives);
        openExpansionArchives(root, names, archives);
        if (archives.isEmpty()) {
            throw new AssetFormatException("在 " + RetailPaths.PRIMARY_MIX + " 中找不到预览所需的内嵌 MIX");
        }
        return new RetailMixLibrary(root, List.copyOf(archives));
    }

    /**
     * 用已打开的档案构造库。
     *
     * @param directory 零售目录
     * @param archives 已打开的档案，先内嵌后根包也可，查找按列表顺序
     */
    private RetailMixLibrary(Path directory, List<OpenedArchive> archives) {
        this.directory = directory;
        this.archives = archives;
    }

    /**
     * 返回打开时所依据的零售目录。
     *
     * @return 目录，永不为 {@code null}
     */
    public Path directory() {
        return directory;
    }

    /**
     * 返回已打开的档案名，顺序与查找顺序一致。
     *
     * @return 名称列表，永不为 {@code null}
     */
    public List<String> openedArchiveNames() {
        List<String> names = new ArrayList<>(archives.size());
        for (int i = 0; i < archives.size(); i++) {
            names.add(archives.get(i).name);
        }
        return List.copyOf(names);
    }

    /**
     * 按文件名查找第一条命中的条目。
     *
     * @param entryName MIX 内文件名，不得为 {@code null}
     * @return 命中结果；找不到时为空
     * @throws NullPointerException 若 {@code entryName} 为 {@code null}
     */
    public Optional<LocatedEntry> find(String entryName) {
        Objects.requireNonNull(entryName, "entryName");
        // 零售 MIX 的条目标识是 TS/RA2 CRC-32。不能再回退到 TD/RA1 循环哈希，否则会把无关条目当成命中。
        for (int i = 0; i < archives.size(); i++) {
            OpenedArchive archive = archives.get(i);
            Optional<AssetBytes> bytes = archive.mix.find(entryName, MixNameHash.CRC32);
            if (bytes.isEmpty()) {
                continue;
            }
            String idHex = hexId(archive.mix, entryName);
            return Optional.of(new LocatedEntry(archive.name, entryName, bytes.get(), idHex));
        }
        return Optional.empty();
    }

    /**
     * 按文件名读取条目，找不到时抛出异常。
     *
     * @param entryName MIX 内文件名，不得为 {@code null}
     * @return 命中结果，永不为 {@code null}
     * @throws NullPointerException 若 {@code entryName} 为 {@code null}
     * @throws AssetFormatException 若所有已打开档案中都没有该名称
     */
    public LocatedEntry require(String entryName) {
        return find(entryName)
                .orElseThrow(() -> new AssetFormatException("在已打开的原版 MIX 中找不到条目: " + entryName));
    }

    /**
     * 按候选文件名顺序查找第一条命中的条目。
     *
     * @param entryNames 候选文件名，不得为 {@code null}
     * @return 命中结果；全部找不到时为空
     * @throws NullPointerException 若 {@code entryNames} 或其元素为 {@code null}
     */
    public Optional<LocatedEntry> findFirst(List<String> entryNames) {
        Objects.requireNonNull(entryNames, "entryNames");
        for (int i = 0; i < entryNames.size(); i++) {
            Optional<LocatedEntry> found = find(entryNames.get(i));
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    /**
     * 按候选文件名读取第一条命中的条目，全部找不到时抛出异常。
     *
     * @param entryNames 候选文件名，不得为 {@code null} 或空
     * @return 命中结果，永不为 {@code null}
     * @throws NullPointerException 若 {@code entryNames} 为 {@code null}
     * @throws AssetFormatException 若全部候选都不存在
     */
    public LocatedEntry requireFirst(List<String> entryNames) {
        Objects.requireNonNull(entryNames, "entryNames");
        return findFirst(entryNames)
                .orElseThrow(() -> new AssetFormatException("在已打开的原版 MIX 中找不到任一候选: " + entryNames));
    }

    /**
     * 在零售目录根下查找散落的同名文件，例如游戏选项 {@code RA2MD.INI}。
     *
     * @param fileName 文件名，不得为 {@code null}
     * @return 命中结果；不是可读普通文件时为空
     * @throws NullPointerException 若 {@code fileName} 为 {@code null}
     * @throws IOException 若读取失败
     */
    public Optional<LocatedEntry> findLooseFile(String fileName) throws IOException {
        Objects.requireNonNull(fileName, "fileName");
        Path loose = directory.resolve(fileName);
        if (!Files.isRegularFile(loose) || !Files.isReadable(loose)) {
            return Optional.empty();
        }
        AssetBytes bytes = AssetBytes.read(loose);
        return Optional.of(new LocatedEntry(fileName, fileName, bytes, "loose"));
    }

    /**
     * 从已打开的父 MIX 中解开指定的内嵌包。某一项不存在时跳过，以便在只有原版 {@code ra2.mix}、没有尤里的复仇主包的目录里仍能加载温带资源。
     *
     * @param parent 父档案
     * @param nestedNames 要解开的内嵌文件名
     * @param names 需要解析的文件名，传给子档案
     * @param archives 已打开档案列表
     */
    private static void openNestedArchives(
            MixFile parent,
            List<String> nestedNames,
            List<String> names,
            List<OpenedArchive> archives) {
        for (int i = 0; i < nestedNames.size(); i++) {
            String nestedName = nestedNames.get(i);
            Optional<AssetBytes> inner = parent.find(nestedName, MixNameHash.CRC32);
            if (inner.isEmpty()) {
                continue;
            }
            MixFile child =
                    MixFile.parse(AssetId.of(AssetKind.MIX, nestedName), inner.get(), names);
            archives.add(new OpenedArchive(nestedName, child));
        }
    }

    /**
     * 打开并列的 {@code ra2md.mix} 并解开其中的剧场包。目录里没有该文件时保持静默，不把缺失当成错误。
     *
     * @param root 零售目录
     * @param names 需要解析的文件名
     * @param archives 已打开档案列表
     * @throws IOException 若读取失败
     */
    private static void openExpansionArchives(
            Path root, List<String> names, List<OpenedArchive> archives) throws IOException {
        Path path = root.resolve(YR_PRIMARY_MIX);
        if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
            return;
        }
        MixFile yr =
                MixFile.parse(
                        AssetId.of(AssetKind.MIX, YR_PRIMARY_MIX), AssetBytes.read(path), names);
        openNestedArchives(yr, YR_NESTED_ARCHIVES, names, archives);
    }

    /**
     * 打开与 {@code ra2.mix} 并列的扩展包。
     *
     * @param root 零售目录
     * @param names 需要解析的文件名
     * @param archives 已打开档案列表
     * @throws IOException 若读取失败
     */
    private static void openSideArchives(
            Path root, List<String> names, List<OpenedArchive> archives) throws IOException {
        for (int i = 0; i < SIDE_ARCHIVES.size(); i++) {
            String fileName = SIDE_ARCHIVES.get(i);
            Path path = root.resolve(fileName);
            if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
                continue;
            }
            MixFile mix =
                    MixFile.parse(
                            AssetId.of(AssetKind.MIX, fileName), AssetBytes.read(path), names);
            for (int j = 0; j < SIDE_NESTED_ARCHIVES.size(); j++) {
                String nestedName = SIDE_NESTED_ARCHIVES.get(j);
                Optional<AssetBytes> inner = mix.find(nestedName, MixNameHash.CRC32);
                if (inner.isEmpty()) {
                    continue;
                }
                String archiveName = fileName + "/" + nestedName;
                MixFile child =
                        MixFile.parse(AssetId.of(AssetKind.MIX, archiveName), inner.get(), names);
                archives.add(new OpenedArchive(archiveName, child));
            }
            archives.add(new OpenedArchive(fileName, mix));
        }
    }

    /**
     * 读取条目对应的十六进制标识，找不到时返回问号。
     *
     * @param mix 档案
     * @param entryName 文件名
     * @return 十六进制标识
     */
    private static String hexId(MixFile mix, String entryName) {
        long crc = MixNameHash.CRC32.hash(entryName);
        List<MixEntry> entries = mix.entries();
        for (int i = 0; i < entries.size(); i++) {
            MixEntry entry = entries.get(i);
            if (entry.id() == crc) {
                return MixEntry.hexId(entry.id());
            }
        }
        return "????????";
    }

    /**
     * 一次成功的 MIX 查找结果。
     *
     * @param archiveName 所在 MIX 的文件名，永不为 {@code null}
     * @param entryName 条目文件名，永不为 {@code null}
     * @param bytes 条目字节，永不为 {@code null}
     * @param entryIdHex 目录中的十六进制标识
     */
    public record LocatedEntry(
            String archiveName, String entryName, AssetBytes bytes, String entryIdHex) {

        /** 校验记录字段不得为 {@code null}。 */
        public LocatedEntry {
            Objects.requireNonNull(archiveName, "archiveName");
            Objects.requireNonNull(entryName, "entryName");
            Objects.requireNonNull(bytes, "bytes");
            Objects.requireNonNull(entryIdHex, "entryIdHex");
        }

        /**
         * 返回条目大小。
         *
         * @return 字节数
         */
        public int size() {
            return bytes.size();
        }

        /**
         * 返回便于日志输出的摘要。
         *
         * @return 摘要，永不为 {@code null}
         */
        public String summary() {
            return archiveName + "::" + entryName + " id=" + entryIdHex + " size=" + size();
        }
    }

    /**
     * 已打开的一个 MIX。
     *
     * @param name 文件名
     * @param mix 解析结果
     */
    private record OpenedArchive(String name, MixFile mix) {}
}

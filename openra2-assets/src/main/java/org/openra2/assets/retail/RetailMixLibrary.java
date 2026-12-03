package org.openra2.assets.retail;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.mix.MixEntry;
import org.openra2.assets.mix.MixFile;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

/**
 * 打开本机 {@code ra2.mix} 及其常见内嵌 MIX，按 RA2 文件名哈希查找条目。
 *
 * <p>查找只在运行时进行，不会把条目写到仓库或工作树。内嵌包优先顺序见 {@link #NESTED_ARCHIVES}。
 */
public final class RetailMixLibrary {

    /** 预览需要打开的内嵌 MIX 文件名，按查找优先顺序排列。 */
    public static final List<String> NESTED_ARCHIVES =
            List.of("cache.mix", "isotemp.mix", "conquer.mix");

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
                    "gtpowrmk.shp",
                    "gtpilemk.shp",
                    "gapowr.shp",
                    "gapile.shp");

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
        names.addAll(PREVIEW_ENTRIES);
        Path ra2Path = root.resolve(RetailPaths.PRIMARY_MIX);
        MixFile ra2 =
                MixFile.parse(
                        AssetId.of(AssetKind.MIX, RetailPaths.PRIMARY_MIX),
                        AssetBytes.read(ra2Path),
                        names);
        List<OpenedArchive> archives = new ArrayList<>();
        for (int i = 0; i < NESTED_ARCHIVES.size(); i++) {
            String nestedName = NESTED_ARCHIVES.get(i);
            Optional<AssetBytes> inner = ra2.find(nestedName);
            if (inner.isEmpty()) {
                continue;
            }
            MixFile child =
                    MixFile.parse(AssetId.of(AssetKind.MIX, nestedName), inner.get(), names);
            archives.add(new OpenedArchive(nestedName, child));
        }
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
        for (int i = 0; i < archives.size(); i++) {
            OpenedArchive archive = archives.get(i);
            Optional<AssetBytes> bytes = archive.mix.find(entryName);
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
     * 读取条目对应的十六进制标识，找不到时返回问号。
     *
     * @param mix 档案
     * @param entryName 文件名
     * @return 十六进制标识
     */
    private static String hexId(MixFile mix, String entryName) {
        List<MixEntry> entries = mix.entries();
        for (int i = 0; i < entries.size(); i++) {
            MixEntry entry = entries.get(i);
            if (entryName.equals(entry.directoryName())) {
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

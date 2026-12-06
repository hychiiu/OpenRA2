package org.openra2.assets.retail;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.mix.MixEntry;
import org.openra2.assets.mix.MixFile;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

/**
 * 在零售目录中查找官方地图正文。
 *
 * <p>会扫描 {@code maps/} 与零售根目录下的 {@code .mmx}/{@code .yro}/{@code .map}/{@code .mpr}，以及这两处目录中的
 * {@code mapsmd*.mix}。{@code .mmx} 与 {@code .yro} 是 MIX 包装，读取其中体积最大的条目作为地图
 * INI。本定位器只在运行时读取，不会复制或写出地图文件。
 */
public final class RetailMapLocator {

    /** 本节点在缺少 {@code --map} 参数时按顺序尝试的温带官方图。 */
    public static final List<String> DEFAULT_CANDIDATES =
            List.of("IsleLand", "Unrepent", "RiverRam", "EB2");

    /** 地图目录名。 */
    public static final String MAPS_DIRECTORY = "maps";

    /** 包装地图的扩展名。 */
    private static final List<String> LOOSE_EXTENSIONS = List.of(".yro", ".mmx", ".map", ".mpr");

    /** 战役包中常见的文件名后缀，用于按哈希还原条目。 */
    private static final List<String> CAMPAIGN_SUFFIXES =
            List.of("", ".map", ".mpr", "md.map", "umd.map", "smd.map", "tmd.map");

    /** 禁止实例化。 */
    private RetailMapLocator() {}

    /**
     * 一份已经定位到正文的零售地图。
     *
     * @param logicalName 逻辑名
     * @param sourceLabel 来源说明，相对于零售目录
     * @param body 地图 INI 字节
     */
    public record LocatedMap(String logicalName, String sourceLabel, AssetBytes body) {

        /**
         * 校验定位结果。
         *
         * @throws NullPointerException 若任一字段为 {@code null}
         * @throws IllegalArgumentException 若名称为空白
         */
        public LocatedMap {
            Objects.requireNonNull(logicalName, "logicalName");
            Objects.requireNonNull(sourceLabel, "sourceLabel");
            Objects.requireNonNull(body, "body");
            if (logicalName.isBlank() || sourceLabel.isBlank()) {
                throw new IllegalArgumentException("地图逻辑名或来源不能为空白");
            }
        }
    }

    /**
     * 按默认候选列表加载第一张找得到的官方地图。
     *
     * @param retailDirectory 零售目录，不得为 {@code null}
     * @return 定位结果，永不为 {@code null}
     * @throws NullPointerException 若 {@code retailDirectory} 为 {@code null}
     * @throws IOException 若读取失败
     * @throws IllegalStateException 若所有默认候选都不存在
     */
    public static LocatedMap requireDefault(Path retailDirectory) throws IOException {
        Objects.requireNonNull(retailDirectory, "retailDirectory");
        List<String> missing = new ArrayList<>();
        for (int i = 0; i < DEFAULT_CANDIDATES.size(); i++) {
            String name = DEFAULT_CANDIDATES.get(i);
            Optional<LocatedMap> found = find(retailDirectory, name);
            if (found.isPresent()) {
                return found.get();
            }
            missing.add(name);
        }
        throw new IllegalStateException(
                "零售目录 "
                        + retailDirectory
                        + " 中找不到默认温带官方地图（已尝试 "
                        + String.join("、", missing)
                        + "）。Incomplete 安装可能缺少 maps/ 或根目录下的 .yro/.mmx。");
    }

    /**
     * 按名称加载一张官方地图，找不到时抛出异常。
     *
     * @param retailDirectory 零售目录，不得为 {@code null}
     * @param mapName 逻辑名或文件名，不得为 {@code null} 或空白
     * @return 定位结果，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若名称为空白
     * @throws IllegalStateException 若找不到该地图
     * @throws IOException 若读取失败
     */
    public static LocatedMap require(Path retailDirectory, String mapName) throws IOException {
        return find(retailDirectory, mapName)
                .orElseThrow(
                        () ->
                                new IllegalStateException(
                                        "未在零售目录 "
                                                + retailDirectory
                                                + " 的 maps/、根目录与 mapsmd*.mix 中找到地图 "
                                                + mapName
                                                + "。"));
    }

    /**
     * 按名称查找一张官方地图。
     *
     * @param retailDirectory 零售目录，不得为 {@code null}
     * @param mapName 逻辑名或文件名，不得为 {@code null} 或空白
     * @return 定位结果；找不到时为空
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若名称为空白
     * @throws IOException 若读取失败
     */
    public static Optional<LocatedMap> find(Path retailDirectory, String mapName)
            throws IOException {
        Objects.requireNonNull(retailDirectory, "retailDirectory");
        Objects.requireNonNull(mapName, "mapName");
        String logical = stripExtension(mapName.strip());
        if (logical.isEmpty()) {
            throw new IllegalArgumentException("地图名称不能为空白");
        }
        Path maps = retailDirectory.resolve(MAPS_DIRECTORY);
        Optional<LocatedMap> looseInMaps = findLoose(retailDirectory, maps, logical);
        if (looseInMaps.isPresent()) {
            return looseInMaps;
        }
        Optional<LocatedMap> looseInRoot = findLoose(retailDirectory, retailDirectory, logical);
        if (looseInRoot.isPresent()) {
            return looseInRoot;
        }
        Optional<LocatedMap> campaignInMaps = findInCampaignMixes(retailDirectory, maps, logical);
        if (campaignInMaps.isPresent()) {
            return campaignInMaps;
        }
        return findInCampaignMixes(retailDirectory, retailDirectory, logical);
    }

    /**
     * 在指定目录中查找松散或 MIX 包装的地图文件。
     *
     * @param retailRoot 零售根目录，用于生成相对来源说明
     * @param searchDirectory 待扫描的目录
     * @param logical 逻辑名
     * @return 定位结果
     * @throws IOException 若读取目录或地图文件失败
     */
    private static Optional<LocatedMap> findLoose(
            Path retailRoot, Path searchDirectory, String logical) throws IOException {
        if (!Files.isDirectory(searchDirectory)) {
            return Optional.empty();
        }
        List<Path> matches = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(searchDirectory)) {
            for (Path path : stream) {
                String fileName = path.getFileName().toString();
                if (fileName.startsWith("._") || Files.isDirectory(path)) {
                    continue;
                }
                if (nameMatches(fileName, logical) && hasLooseExtension(fileName)) {
                    matches.add(path);
                }
            }
        }
        matches.sort(
                Comparator.comparing(
                        path -> path.getFileName().toString().toLowerCase(Locale.ROOT)));
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        Path path = matches.get(0);
        return Optional.of(readMapFile(logical, relativeLabel(retailRoot, path), path));
    }

    /**
     * 在指定目录的战役 MIX 中按常见文件名查找。
     *
     * @param retailRoot 零售根目录，用于生成相对来源说明
     * @param searchDirectory 待扫描的目录
     * @param logical 逻辑名
     * @return 定位结果
     * @throws IOException 若读取目录或 MIX 档案失败
     */
    private static Optional<LocatedMap> findInCampaignMixes(
            Path retailRoot, Path searchDirectory, String logical) throws IOException {
        if (!Files.isDirectory(searchDirectory)) {
            return Optional.empty();
        }
        List<Path> mixes = new ArrayList<>();
        try (DirectoryStream<Path> stream =
                Files.newDirectoryStream(searchDirectory, "mapsmd*.mix")) {
            for (Path path : stream) {
                if (!path.getFileName().toString().startsWith("._")) {
                    mixes.add(path);
                }
            }
        }
        mixes.sort(
                Comparator.comparing(
                        path -> path.getFileName().toString().toLowerCase(Locale.ROOT)));
        List<String> candidates = campaignNames(logical);
        for (int i = 0; i < mixes.size(); i++) {
            Path mixPath = mixes.get(i);
            MixFile mix =
                    MixFile.parse(
                            AssetId.of(AssetKind.MIX, mixPath.getFileName().toString()),
                            AssetBytes.read(mixPath),
                            candidates);
            for (int j = 0; j < candidates.size(); j++) {
                Optional<AssetBytes> body = mix.find(candidates.get(j));
                if (body.isPresent()) {
                    String label = relativeLabel(retailRoot, mixPath) + "::" + candidates.get(j);
                    return Optional.of(new LocatedMap(logical, label, body.get()));
                }
            }
        }
        return Optional.empty();
    }

    /**
     * 读取一个地图文件；若是 MIX 包装则取出最大的条目。
     *
     * @param logical 逻辑名
     * @param label 来源说明
     * @param path 文件路径
     * @return 定位结果
     */
    private static LocatedMap readMapFile(String logical, String label, Path path)
            throws IOException {
        String fileName = path.getFileName().toString().toLowerCase(Locale.ROOT);
        AssetBytes bytes = AssetBytes.read(path);
        if (fileName.endsWith(".mmx") || fileName.endsWith(".yro")) {
            MixFile mix =
                    MixFile.parse(AssetId.of(AssetKind.MIX, path.getFileName().toString()), bytes);
            MixEntry chosen = null;
            List<MixEntry> entries = mix.entries();
            for (int i = 0; i < entries.size(); i++) {
                MixEntry entry = entries.get(i);
                if (chosen == null || entry.size() > chosen.size()) {
                    chosen = entry;
                }
            }
            if (chosen == null || chosen.size() <= 0) {
                throw new IllegalStateException(label + " 是空的 MIX 包装地图");
            }
            String entryLabel = label + "::" + chosen.directoryName();
            return new LocatedMap(logical, entryLabel, chosen.bytes());
        }
        return new LocatedMap(logical, label, bytes);
    }

    /**
     * 构造战役包中可能出现的文件名。
     *
     * @param logical 逻辑名
     * @return 候选名列表
     */
    private static List<String> campaignNames(String logical) {
        String base = logical.toLowerCase(Locale.ROOT);
        List<String> names = new ArrayList<>();
        for (int i = 0; i < CAMPAIGN_SUFFIXES.size(); i++) {
            String suffix = CAMPAIGN_SUFFIXES.get(i);
            if (suffix.isEmpty()) {
                names.add(base);
            } else if (base.endsWith(suffix)) {
                names.add(base);
            } else {
                names.add(base + suffix);
            }
        }
        return names;
    }

    /**
     * 去掉已知地图扩展名。
     *
     * @param name 名称
     * @return 逻辑名
     */
    static String stripExtension(String name) {
        String folded = name;
        int slash = Math.max(folded.lastIndexOf('/'), folded.lastIndexOf('\\'));
        if (slash >= 0) {
            folded = folded.substring(slash + 1);
        }
        String lower = folded.toLowerCase(Locale.ROOT);
        for (int i = 0; i < LOOSE_EXTENSIONS.size(); i++) {
            String extension = LOOSE_EXTENSIONS.get(i);
            if (lower.endsWith(extension)) {
                return folded.substring(0, folded.length() - extension.length());
            }
        }
        return folded;
    }

    /**
     * 判断文件名是否匹配逻辑名。
     *
     * @param fileName 文件名
     * @param logical 逻辑名
     * @return 若匹配返回 {@code true}
     */
    private static boolean nameMatches(String fileName, String logical) {
        return stripExtension(fileName).equalsIgnoreCase(logical);
    }

    /**
     * 判断是否为受支持的松散地图扩展名。
     *
     * @param fileName 文件名
     * @return 若支持返回 {@code true}
     */
    private static boolean hasLooseExtension(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        for (int i = 0; i < LOOSE_EXTENSIONS.size(); i++) {
            if (lower.endsWith(LOOSE_EXTENSIONS.get(i))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 生成相对于零售目录的来源说明。
     *
     * @param retail 零售目录，可能为 {@code null}
     * @param path 文件
     * @return 说明
     */
    private static String relativeLabel(Path retail, Path path) {
        if (retail != null) {
            try {
                Path relative = retail.toAbsolutePath().relativize(path.toAbsolutePath());
                return relative.toString().replace('\\', '/');
            } catch (IllegalArgumentException ex) {
                return path.getFileName().toString();
            }
        }
        return path.getFileName().toString();
    }
}

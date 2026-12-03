package org.openra2.tools.inspect;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.csf.CsfEntry;
import org.openra2.assets.csf.CsfFile;
import org.openra2.assets.mix.MixEntry;
import org.openra2.assets.mix.MixFile;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

/**
 * OpenRA2 资源查看器的命令行入口。
 *
 * <p>本工具只读取调用方指定的文件，用于检查自有或合成夹具，不会搜索或捆绑原版游戏资源。从 MIX 中取出某个条目时，把路径写成 {@code 容器.mix::条目名}。
 *
 * <pre>
 * 用法:
 *   inspect list    &lt;mix文件&gt; [--names &lt;名称列表&gt;]
 *   inspect extract &lt;mix文件&gt; &lt;条目名&gt; &lt;输出文件&gt; [--names &lt;名称列表&gt;]
 *   inspect shp-png &lt;shp文件&gt; &lt;pal文件&gt; &lt;输出目录&gt;
 *   inspect tmp-png &lt;tmp文件&gt; &lt;pal文件&gt; &lt;输出目录&gt;
 *   inspect pal-png &lt;pal文件&gt; &lt;输出png&gt;
 *   inspect csf-list &lt;csf文件&gt;
 *
 * 示例:
 *   ./gradlew :openra2-tools:run --args="list fixtures/demo.mix --names fixtures/names.txt"
 *   ./gradlew :openra2-tools:run --args="extract fixtures/demo.mix units.shp /tmp/units.shp"
 *   ./gradlew :openra2-tools:run --args="shp-png demo.mix::units.shp unittem.pal /tmp/shp"
 * </pre>
 */
public final class InspectApplication {

    /** 参数或用法错误时的退出码。 */
    public static final int EXIT_USAGE = 2;

    /** 运行失败时的退出码。 */
    public static final int EXIT_FAILURE = 1;

    /** 成功时的退出码。 */
    public static final int EXIT_SUCCESS = 0;

    /** MIX 内条目的分隔符。 */
    public static final String MIX_ENTRY_SEPARATOR = "::";

    /**
     * 启动命令行查看器。
     *
     * @param args 命令行参数，不得为 {@code null}
     */
    public static void main(String[] args) {
        PrintWriter standardOut;
        PrintWriter standardError;
        // CHECKSTYLE:OFF
        // 这里是面向用户的命令行输出，不是程序日志。
        standardOut = new PrintWriter(System.out, true, StandardCharsets.UTF_8);
        standardError = new PrintWriter(System.err, true, StandardCharsets.UTF_8);
        // CHECKSTYLE:ON
        int code = new InspectApplication().run(args, standardOut, standardError);
        standardOut.flush();
        standardError.flush();
        System.exit(code);
    }

    /** 构造查看器。 */
    public InspectApplication() {}

    /**
     * 执行一条查看命令并把文本写到给定输出。
     *
     * @param args 参数，不得为 {@code null}
     * @param out 标准输出，不得为 {@code null}
     * @param error 错误输出，不得为 {@code null}
     * @return 退出码
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public int run(String[] args, PrintWriter out, PrintWriter error) {
        Objects.requireNonNull(args, "args");
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(error, "error");
        if (args.length == 0) {
            printUsage(error);
            return EXIT_USAGE;
        }
        try {
            String command = args[0];
            return switch (command) {
                case "list" -> runList(args, out);
                case "extract" -> runExtract(args, out);
                case "shp-png" -> runShpPng(args, out);
                case "tmp-png" -> runTmpPng(args, out);
                case "pal-png" -> runPalPng(args, out);
                case "csf-list" -> runCsfList(args, out);
                case "help", "-h", "--help" -> {
                    printUsage(out);
                    yield EXIT_SUCCESS;
                }
                default -> {
                    error.println("未知命令: " + command);
                    printUsage(error);
                    yield EXIT_USAGE;
                }
            };
        } catch (IllegalArgumentException | AssetFormatException exception) {
            error.println(exception.getMessage());
            return EXIT_FAILURE;
        } catch (IOException exception) {
            error.println("读写文件失败: " + exception.getMessage());
            return EXIT_FAILURE;
        }
    }

    /**
     * 列出 MIX 中的条目。
     *
     * @param args 参数
     * @param out 输出
     * @return 退出码
     * @throws IOException 若读取失败
     */
    private int runList(String[] args, PrintWriter out) throws IOException {
        ParsedArgs parsed = parseNamed(args, 1, 1, "list <mix文件> [--names <名称列表>]");
        MixFile mix = readMix(Path.of(parsed.positional.get(0)), parsed.namesFile);
        out.println("name\tsize\tid");
        for (String name : mix.entryNames()) {
            AssetBytes bytes =
                    mix.find(name)
                            .orElseThrow(() -> new AssetFormatException("列出的条目无法再次查找: " + name));
            Optional<MixEntry> entry =
                    mix.entries().stream()
                            .filter(item -> item.directoryName().equals(name))
                            .findFirst();
            String idHex = entry.map(item -> MixEntry.hexId(item.id())).orElse("????????");
            out.println(name + "\t" + bytes.size() + "\t" + idHex);
        }
        out.println(
                "entries="
                        + mix.entryCount()
                        + " extended="
                        + mix.extended()
                        + " encrypted="
                        + mix.encrypted()
                        + " checksum="
                        + mix.hasChecksum());
        return EXIT_SUCCESS;
    }

    /**
     * 从 MIX 中提取一个条目。
     *
     * @param args 参数
     * @param out 输出
     * @return 退出码
     * @throws IOException 若读写失败
     */
    private int runExtract(String[] args, PrintWriter out) throws IOException {
        ParsedArgs parsed = parseNamed(args, 3, 3, "extract <mix文件> <条目名> <输出文件> [--names <名称列表>]");
        MixFile mix = readMix(Path.of(parsed.positional.get(0)), parsed.namesFile);
        String entryName = parsed.positional.get(1);
        Path output = Path.of(parsed.positional.get(2));
        AssetBytes bytes =
                mix.find(entryName)
                        .orElseThrow(
                                () -> new IllegalArgumentException("MIX 中不存在条目: " + entryName));
        Path parent = output.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.write(output, bytes.toByteArray());
        out.println("wrote " + output + " (" + bytes.size() + " bytes)");
        return EXIT_SUCCESS;
    }

    /**
     * 把 SHP 与 PAL 渲成逐帧 PNG。
     *
     * @param args 参数
     * @param out 输出
     * @return 退出码
     * @throws IOException 若读写失败
     */
    private int runShpPng(String[] args, PrintWriter out) throws IOException {
        ParsedArgs parsed = parseNamed(args, 3, 3, "shp-png <shp文件> <pal文件> <输出目录>");
        AssetBytes shpBytes = readMaybeFromMix(parsed.positional.get(0), parsed.namesFile);
        AssetBytes palBytes = readMaybeFromMix(parsed.positional.get(1), parsed.namesFile);
        Path outputDirectory = Path.of(parsed.positional.get(2));
        ShpFile shp = ShpFile.parse(idFromPath(parsed.positional.get(0), AssetKind.SHP), shpBytes);
        PalFile pal = PalFile.parse(idFromPath(parsed.positional.get(1), AssetKind.PAL), palBytes);
        String prefix = stripExtension(idFromPath(parsed.positional.get(0), AssetKind.SHP).name());
        int written = IndexedPngWriter.writeShpFrames(shp, pal, outputDirectory, prefix);
        out.println("wrote " + written + " PNG files to " + outputDirectory);
        return EXIT_SUCCESS;
    }

    /**
     * 把 TMP 与 PAL 渲成图块 PNG。
     *
     * @param args 参数
     * @param out 输出
     * @return 退出码
     * @throws IOException 若读写失败
     */
    private int runTmpPng(String[] args, PrintWriter out) throws IOException {
        ParsedArgs parsed = parseNamed(args, 3, 3, "tmp-png <tmp文件> <pal文件> <输出目录>");
        AssetBytes tmpBytes = readMaybeFromMix(parsed.positional.get(0), parsed.namesFile);
        AssetBytes palBytes = readMaybeFromMix(parsed.positional.get(1), parsed.namesFile);
        Path outputDirectory = Path.of(parsed.positional.get(2));
        TmpFile tmp = TmpFile.parse(idFromPath(parsed.positional.get(0), AssetKind.TMP), tmpBytes);
        PalFile pal = PalFile.parse(idFromPath(parsed.positional.get(1), AssetKind.PAL), palBytes);
        String prefix = stripExtension(idFromPath(parsed.positional.get(0), AssetKind.TMP).name());
        int written = IndexedPngWriter.writeTmpTiles(tmp, pal, outputDirectory, prefix);
        out.println("wrote " + written + " PNG files to " + outputDirectory);
        return EXIT_SUCCESS;
    }

    /**
     * 把 PAL 渲成色板 PNG。
     *
     * @param args 参数
     * @param out 输出
     * @return 退出码
     * @throws IOException 若读写失败
     */
    private int runPalPng(String[] args, PrintWriter out) throws IOException {
        ParsedArgs parsed = parseNamed(args, 2, 2, "pal-png <pal文件> <输出png>");
        AssetBytes palBytes = readMaybeFromMix(parsed.positional.get(0), parsed.namesFile);
        Path output = Path.of(parsed.positional.get(1));
        PalFile pal = PalFile.parse(idFromPath(parsed.positional.get(0), AssetKind.PAL), palBytes);
        IndexedPngWriter.writePaletteSwatch(pal, output);
        out.println("wrote " + output);
        return EXIT_SUCCESS;
    }

    /**
     * 列出 CSF 中的字符串。
     *
     * @param args 参数
     * @param out 输出
     * @return 退出码
     * @throws IOException 若读取失败
     */
    private int runCsfList(String[] args, PrintWriter out) throws IOException {
        ParsedArgs parsed = parseNamed(args, 1, 1, "csf-list <csf文件>");
        AssetBytes bytes = readMaybeFromMix(parsed.positional.get(0), parsed.namesFile);
        CsfFile table = CsfFile.parse(idFromPath(parsed.positional.get(0), AssetKind.CSF), bytes);
        out.println(
                "version="
                        + table.version()
                        + " language="
                        + table.languageCode()
                        + " size="
                        + table.size());
        for (String key : table.keys()) {
            CsfEntry entry =
                    table.findEntry(key)
                            .orElseThrow(() -> new AssetFormatException("列出的键无法再次查找: " + key));
            out.print(key);
            out.print('\t');
            out.print(entry.value().replace("\r", "\\r").replace("\n", "\\n"));
            entry.extra().ifPresent(extra -> out.print("\t" + extra));
            out.println();
        }
        return EXIT_SUCCESS;
    }

    /**
     * 解析位置参数与可选的 {@code --names}。
     *
     * @param args 全部参数
     * @param min 最少位置参数个数
     * @param max 最多位置参数个数
     * @param usage 用法片段
     * @return 解析结果
     */
    private static ParsedArgs parseNamed(String[] args, int min, int max, String usage) {
        List<String> positional = new ArrayList<>();
        Path namesFile = null;
        for (int i = 1; i < args.length; i++) {
            if ("--names".equals(args[i])) {
                if (i + 1 >= args.length) {
                    throw new IllegalArgumentException("缺少 --names 参数值。用法: inspect " + usage);
                }
                namesFile = Path.of(args[i + 1]);
                i++;
                continue;
            }
            if (args[i].startsWith("-")) {
                throw new IllegalArgumentException("未知选项 " + args[i] + "。用法: inspect " + usage);
            }
            positional.add(args[i]);
        }
        if (positional.size() < min || positional.size() > max) {
            throw new IllegalArgumentException("参数个数不正确。用法: inspect " + usage);
        }
        return new ParsedArgs(positional, namesFile);
    }

    /**
     * 读取 MIX 并应用可选名称列表。
     *
     * @param path 文件路径
     * @param namesFile 名称列表，可以为 {@code null}
     * @return 容器
     * @throws IOException 若读取失败
     */
    private static MixFile readMix(Path path, Path namesFile) throws IOException {
        AssetBytes bytes = new AssetBytes(Files.readAllBytes(path));
        MixFile mix = MixFile.parse(AssetId.of(AssetKind.MIX, fileName(path)), bytes);
        if (namesFile != null) {
            mix = mix.withNames(readNameList(namesFile));
        }
        return mix;
    }

    /**
     * 读取普通文件，或 {@code mix::条目} 指向的条目。
     *
     * @param token 路径或 mix 内引用
     * @param namesFile 名称列表，可以为 {@code null}
     * @return 字节
     * @throws IOException 若读取失败
     */
    private static AssetBytes readMaybeFromMix(String token, Path namesFile) throws IOException {
        int separator = token.indexOf(MIX_ENTRY_SEPARATOR);
        if (separator < 0) {
            return new AssetBytes(Files.readAllBytes(Path.of(token)));
        }
        Path mixPath = Path.of(token.substring(0, separator));
        String entryName = token.substring(separator + MIX_ENTRY_SEPARATOR.length());
        if (entryName.isBlank()) {
            throw new IllegalArgumentException("MIX 条目名不能为空白: " + token);
        }
        MixFile mix = readMix(mixPath, namesFile);
        return mix.find(entryName)
                .orElseThrow(() -> new IllegalArgumentException("MIX 中不存在条目: " + entryName));
    }

    /**
     * 从路径或 {@code mix::条目} 构造逻辑标识。
     *
     * @param token 路径或引用
     * @param kind 资源种类
     * @return 标识
     */
    private static AssetId idFromPath(String token, AssetKind kind) {
        int separator = token.indexOf(MIX_ENTRY_SEPARATOR);
        String name =
                separator < 0
                        ? fileName(Path.of(token))
                        : token.substring(separator + MIX_ENTRY_SEPARATOR.length());
        return AssetId.of(kind, name);
    }

    /**
     * 读取一行一个名称的列表文件，忽略空行以及以 {@code #} 开头的注释。
     *
     * @param path 列表路径
     * @return 名称列表
     * @throws IOException 若读取失败
     */
    private static List<String> readNameList(Path path) throws IOException {
        List<String> names = new ArrayList<>();
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            names.add(trimmed);
        }
        return names;
    }

    /**
     * 取路径的文件名。
     *
     * @param path 路径
     * @return 文件名
     */
    private static String fileName(Path path) {
        Path name = path.getFileName();
        if (name == null) {
            throw new IllegalArgumentException("路径没有文件名: " + path);
        }
        return name.toString();
    }

    /**
     * 去掉最后一个扩展名。
     *
     * @param fileName 文件名
     * @return 不带扩展名的部分
     */
    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot <= 0) {
            return fileName;
        }
        return fileName.substring(0, dot);
    }

    /**
     * 打印用法。
     *
     * @param writer 输出
     */
    private static void printUsage(PrintWriter writer) {
        writer.println("OpenRA2 资源查看器");
        writer.println("用法:");
        writer.println("  inspect list    <mix文件> [--names <名称列表>]");
        writer.println("  inspect extract <mix文件> <条目名> <输出文件> [--names <名称列表>]");
        writer.println("  inspect shp-png <shp文件> <pal文件> <输出目录>");
        writer.println("  inspect tmp-png <tmp文件> <pal文件> <输出目录>");
        writer.println("  inspect pal-png <pal文件> <输出png>");
        writer.println("  inspect csf-list <csf文件>");
        writer.println("可把 shp/pal/tmp/csf 参数写成  mix文件::条目名  以读取容器内文件。");
    }

    /**
     * 已解析的命令参数。
     *
     * @param positional 位置参数
     * @param namesFile 可选名称列表
     */
    private record ParsedArgs(List<String> positional, Path namesFile) {}
}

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
import org.openra2.assets.aud.AudFile;
import org.openra2.assets.csf.CsfEntry;
import org.openra2.assets.csf.CsfFile;
import org.openra2.assets.mix.MixEntry;
import org.openra2.assets.mix.MixFile;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.vxl.HvaFile;
import org.openra2.assets.vxl.VxlFile;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.api.RenderException;

/**
 * OpenRA2 资源查看器的命令行入口。
 *
 * <p>本工具默认只读取调用方指定的文件，用于检查自有或合成夹具，不会把原版游戏资源打包进仓库。{@code retail-png} 与 {@code sim-png --retail}
 * 会在本机查找零售目录并读取原版规则与完成态建筑图（环境变量 {@code OPENRA2_RETAIL}、系统属性 {@code openra2.retail}、{@code
 * openra2-local.properties} 或默认的 {@code /workspace/yr-retail}），运行时读取其中的 MIX，找不到时失败并说明原因。从 MIX
 * 中取出某个条目时，把路径写成 {@code 容器.mix::条目名}。
 *
 * <pre>
 * 用法:
 *   inspect list    &lt;mix文件&gt; [--names &lt;名称列表&gt;]
 *   inspect extract &lt;mix文件&gt; &lt;条目名&gt; &lt;输出文件&gt; [--names &lt;名称列表&gt;]
 *   inspect shp-png &lt;shp文件&gt; &lt;pal文件&gt; &lt;输出目录&gt;
 *   inspect tmp-png &lt;tmp文件&gt; &lt;pal文件&gt; &lt;输出目录&gt;
 *   inspect pal-png &lt;pal文件&gt; &lt;输出png&gt;
 *   inspect csf-list &lt;csf文件&gt;
 *   inspect vxl-png  &lt;vxl文件&gt; &lt;pal文件|-&gt; &lt;输出png&gt; [--hva &lt;hva文件&gt;] [--frame &lt;帧&gt;]
 *   inspect aud-wav  &lt;aud文件&gt; &lt;输出wav&gt;
 *   inspect aud-info &lt;aud文件&gt;
 *   inspect scene-png &lt;输出png&gt; [--backend software|vulkan] [--width 宽] [--height 高] [--zoom 缩放]
 *   inspect scene-window [--width 宽] [--height 高] [--zoom 缩放]
 *   inspect sim-png &lt;输出png&gt; [--scenario move|path|attack|produce|place] [--ticks 帧数] [--width 宽] [--height 高] [--zoom 缩放] [--sidebar] [--retail] [--retail-dir 目录]
 *   inspect sidebar-png &lt;输出png&gt; [与 sim-png 相同的可选参数]
 *   inspect place-png &lt;输出png&gt; [与 sim-png 相同的可选参数，默认场景 place 并叠画侧边栏]
 *   inspect retail-png &lt;输出png&gt; [与 sim-png 相同的可选参数，默认场景 place、叠画原版侧边栏并加载本机原版 TMP/SHP/PAL]
 *   inspect save-roundtrip &lt;输出文件&gt; [--scenario move|path|attack|produce|place] [--ticks 帧数] [--continue-ticks 续步帧数]
 *   inspect audio-cues [--scenario attack|produce|move] [--ticks 帧数]
 *   inspect mission-png &lt;输出png&gt; [--mission first-strike|recon] [--ticks 帧数] [--width 宽] [--height 高]
 *   inspect lockstep-png &lt;输出png&gt; [--ticks 帧数] [--width 宽] [--height 高]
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
                case "vxl-png" -> runVxlPng(args, out);
                case "aud-wav" -> runAudWav(args, out);
                case "aud-info" -> runAudInfo(args, out);
                case "scene-png" -> new IsoSceneCommand().runPng(args, out);
                case "scene-window" -> new IsoSceneCommand().runWindow(args, out);
                case "sim-png" -> new SimPngCommand().run(args, out);
                case "sidebar-png" -> new SimPngCommand().run(withSidebarFlag(args), out);
                case "place-png" -> new SimPngCommand().run(withPlaceFlags(args), out);
                case "retail-png" -> new SimPngCommand().run(withRetailFlags(args), out);
                case "save-roundtrip" -> new SaveRoundtripCommand().run(args, out);
                case "audio-cues" -> new AudioCuesCommand().run(args, out);
                case "mission-png" -> new MissionPngCommand().run(args, out);
                case "lockstep-png" -> new LockstepPngCommand().run(args, out);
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
        } catch (IllegalArgumentException
                | IllegalStateException
                | AssetFormatException
                | RenderException exception) {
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
     * 把 VXL 体素投影成等距 PNG。调色盘参数写成 {@code -} 时改用文件内嵌调色盘。
     *
     * @param args 参数
     * @param out 输出
     * @return 退出码
     * @throws IOException 若读写失败
     */
    private int runVxlPng(String[] args, PrintWriter out) throws IOException {
        ParsedArgs parsed =
                parseNamed(
                        args,
                        3,
                        3,
                        "vxl-png <vxl文件> <pal文件|-> <输出png> [--hva <hva文件>] [--frame <帧>]",
                        true);
        AssetBytes vxlBytes = readMaybeFromMix(parsed.positional.get(0), parsed.namesFile);
        VxlFile vxl = VxlFile.parse(idFromPath(parsed.positional.get(0), AssetKind.VXL), vxlBytes);
        PalFile pal;
        if ("-".equals(parsed.positional.get(1))) {
            pal = vxl.embeddedPalette();
        } else {
            AssetBytes palBytes = readMaybeFromMix(parsed.positional.get(1), parsed.namesFile);
            pal = PalFile.parse(idFromPath(parsed.positional.get(1), AssetKind.PAL), palBytes);
        }
        Optional<HvaFile> animation = Optional.empty();
        int frame = 0;
        if (parsed.hvaFile != null) {
            HvaFile hva =
                    HvaFile.parse(
                            idFromPath(parsed.hvaFile, AssetKind.HVA),
                            readMaybeFromMix(parsed.hvaFile, parsed.namesFile));
            if (hva.sectionCount() < vxl.sectionCount()) {
                throw new IllegalArgumentException(
                        "HVA 节数 " + hva.sectionCount() + " 少于 VXL 部件数 " + vxl.sectionCount());
            }
            animation = Optional.of(hva);
            frame = parsed.frame == null ? 0 : parsed.frame;
            if (frame < 0 || frame >= hva.frameCount()) {
                throw new IllegalArgumentException(
                        "HVA 帧 " + frame + " 越界，有效范围为 [0, " + hva.frameCount() + ")");
            }
        } else if (parsed.frame != null) {
            throw new IllegalArgumentException("指定 --frame 时必须同时提供 --hva");
        }
        Path output = Path.of(parsed.positional.get(2));
        VoxelPreviewRenderer.writePng(vxl, pal, animation, frame, output);
        out.println(
                "wrote "
                        + output
                        + " sections="
                        + vxl.sectionCount()
                        + " voxels="
                        + vxl.voxelCount()
                        + " frame="
                        + frame);
        return EXIT_SUCCESS;
    }

    /**
     * 把 AUD 解码为 16 位 PCM WAV。
     *
     * @param args 参数
     * @param out 输出
     * @return 退出码
     * @throws IOException 若读写失败
     */
    private int runAudWav(String[] args, PrintWriter out) throws IOException {
        ParsedArgs parsed = parseNamed(args, 2, 2, "aud-wav <aud文件> <输出wav>", false);
        AssetBytes bytes = readMaybeFromMix(parsed.positional.get(0), parsed.namesFile);
        AudFile aud = AudFile.parse(idFromPath(parsed.positional.get(0), AssetKind.AUD), bytes);
        Path output = Path.of(parsed.positional.get(1));
        PcmWavWriter.write(aud, output);
        out.println(describeAud(aud) + " wrote " + output);
        return EXIT_SUCCESS;
    }

    /**
     * 打印 AUD 的采样率和长度，不写文件。
     *
     * @param args 参数
     * @param out 输出
     * @return 退出码
     * @throws IOException 若读取失败
     */
    private int runAudInfo(String[] args, PrintWriter out) throws IOException {
        ParsedArgs parsed = parseNamed(args, 1, 1, "aud-info <aud文件>", false);
        AssetBytes bytes = readMaybeFromMix(parsed.positional.get(0), parsed.namesFile);
        AudFile aud = AudFile.parse(idFromPath(parsed.positional.get(0), AssetKind.AUD), bytes);
        out.println(describeAud(aud));
        return EXIT_SUCCESS;
    }

    /**
     * 生成 AUD 的一行摘要。
     *
     * @param aud 样本
     * @return 摘要
     */
    private static String describeAud(AudFile aud) {
        return "AUD "
                + aud.id().name()
                + " rate="
                + aud.sampleRate()
                + " channels="
                + aud.channelCount()
                + " frames="
                + aud.frameCount()
                + " codec="
                + aud.codec();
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
        return parseNamed(args, min, max, usage, false);
    }

    /**
     * 解析位置参数与可选选项。
     *
     * @param args 全部参数
     * @param min 最少位置参数个数
     * @param max 最多位置参数个数
     * @param usage 用法片段
     * @param allowVoxelOptions 是否接受 {@code --hva} 与 {@code --frame}
     * @return 解析结果
     */
    private static ParsedArgs parseNamed(
            String[] args, int min, int max, String usage, boolean allowVoxelOptions) {
        List<String> positional = new ArrayList<>();
        Path namesFile = null;
        String hvaFile = null;
        Integer frame = null;
        for (int i = 1; i < args.length; i++) {
            if ("--names".equals(args[i])) {
                if (i + 1 >= args.length) {
                    throw new IllegalArgumentException("缺少 --names 参数值。用法: inspect " + usage);
                }
                namesFile = Path.of(args[i + 1]);
                i++;
                continue;
            }
            if ("--hva".equals(args[i])) {
                if (!allowVoxelOptions) {
                    throw new IllegalArgumentException("未知选项 --hva。用法: inspect " + usage);
                }
                if (i + 1 >= args.length) {
                    throw new IllegalArgumentException("缺少 --hva 参数值。用法: inspect " + usage);
                }
                hvaFile = args[i + 1];
                i++;
                continue;
            }
            if ("--frame".equals(args[i])) {
                if (!allowVoxelOptions) {
                    throw new IllegalArgumentException("未知选项 --frame。用法: inspect " + usage);
                }
                if (i + 1 >= args.length) {
                    throw new IllegalArgumentException("缺少 --frame 参数值。用法: inspect " + usage);
                }
                try {
                    frame = Integer.valueOf(args[i + 1]);
                } catch (NumberFormatException exception) {
                    throw new IllegalArgumentException("帧号不是整数: " + args[i + 1], exception);
                }
                i++;
                continue;
            }
            if (args[i].startsWith("-") && !"-".equals(args[i])) {
                throw new IllegalArgumentException("未知选项 " + args[i] + "。用法: inspect " + usage);
            }
            positional.add(args[i]);
        }
        if (positional.size() < min || positional.size() > max) {
            throw new IllegalArgumentException("参数个数不正确。用法: inspect " + usage);
        }
        return new ParsedArgs(positional, namesFile, hvaFile, frame);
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

    /**
     * 把 sidebar-png 改写为带 {@code --sidebar} 的 sim-png 参数。
     *
     * @param args 原始参数
     * @return 改写后的参数
     */
    private static String[] withSidebarFlag(String[] args) {
        String[] rewritten = new String[args.length + 1];
        rewritten[0] = "sim-png";
        System.arraycopy(args, 1, rewritten, 1, args.length - 1);
        rewritten[args.length] = "--sidebar";
        return rewritten;
    }

    /**
     * 把 place-png 改写为带 {@code --scenario place} 与 {@code --sidebar} 的 sim-png 参数。
     *
     * <p>若调用方已经指定了场景或侧边栏，则保留已有参数，不再重复追加。
     *
     * @param args 原始参数
     * @return 改写后的参数
     */
    private static String[] withPlaceFlags(String[] args) {
        boolean hasScenario = false;
        boolean hasSidebar = false;
        for (int i = 1; i < args.length; i++) {
            if ("--scenario".equals(args[i])) {
                hasScenario = true;
            } else if ("--sidebar".equals(args[i])) {
                hasSidebar = true;
            }
        }
        int extra = (hasScenario ? 0 : 2) + (hasSidebar ? 0 : 1);
        String[] rewritten = new String[args.length + extra];
        rewritten[0] = "sim-png";
        System.arraycopy(args, 1, rewritten, 1, args.length - 1);
        int index = args.length;
        if (!hasScenario) {
            rewritten[index++] = "--scenario";
            rewritten[index++] = "place";
        }
        if (!hasSidebar) {
            rewritten[index] = "--sidebar";
        }
        return rewritten;
    }

    /**
     * 把 retail-png 改写为带原版资源开关的 sim-png 参数。
     *
     * <p>默认场景为 place、叠画侧边栏，并使用更大的视口。若调用方已经指定了这些参数，则保留已有值。
     *
     * @param args 原始参数
     * @return 改写后的参数
     */
    private static String[] withRetailFlags(String[] args) {
        boolean hasScenario = false;
        boolean hasSidebar = false;
        boolean hasRetail = false;
        boolean hasWidth = false;
        boolean hasHeight = false;
        for (int i = 1; i < args.length; i++) {
            if ("--scenario".equals(args[i])) {
                hasScenario = true;
            } else if ("--sidebar".equals(args[i])) {
                hasSidebar = true;
            } else if ("--retail".equals(args[i]) || "--retail-dir".equals(args[i])) {
                hasRetail = true;
            } else if ("--width".equals(args[i])) {
                hasWidth = true;
            } else if ("--height".equals(args[i])) {
                hasHeight = true;
            }
        }
        int extra =
                (hasScenario ? 0 : 2)
                        + (hasSidebar ? 0 : 1)
                        + (hasRetail ? 0 : 1)
                        + (hasWidth ? 0 : 2)
                        + (hasHeight ? 0 : 2);
        String[] rewritten = new String[args.length + extra];
        rewritten[0] = "sim-png";
        System.arraycopy(args, 1, rewritten, 1, args.length - 1);
        int index = args.length;
        if (!hasScenario) {
            rewritten[index++] = "--scenario";
            rewritten[index++] = "place";
        }
        if (!hasSidebar) {
            rewritten[index++] = "--sidebar";
        }
        if (!hasRetail) {
            rewritten[index++] = "--retail";
        }
        if (!hasWidth) {
            rewritten[index++] = "--width";
            rewritten[index++] = Integer.toString(SimPngCommand.DEFAULT_RETAIL_WIDTH);
        }
        if (!hasHeight) {
            rewritten[index++] = "--height";
            rewritten[index++] = Integer.toString(SimPngCommand.DEFAULT_RETAIL_HEIGHT);
        }
        return rewritten;
    }

    private static void printUsage(PrintWriter writer) {
        writer.println("OpenRA2 资源查看器");
        writer.println("用法:");
        writer.println("  inspect list    <mix文件> [--names <名称列表>]");
        writer.println("  inspect extract <mix文件> <条目名> <输出文件> [--names <名称列表>]");
        writer.println("  inspect shp-png <shp文件> <pal文件> <输出目录>");
        writer.println("  inspect tmp-png <tmp文件> <pal文件> <输出目录>");
        writer.println("  inspect pal-png <pal文件> <输出png>");
        writer.println("  inspect csf-list <csf文件>");
        writer.println(
                "  inspect vxl-png  <vxl文件> <pal文件|-> <输出png> [--hva <hva文件>] [--frame <帧>]");
        writer.println("  inspect aud-wav  <aud文件> <输出wav>");
        writer.println("  inspect aud-info <aud文件>");
        writer.println(
                "  inspect scene-png <输出png> [--backend software|vulkan] [--width 宽] [--height 高] [--zoom 缩放]");
        writer.println("  inspect scene-window [--width 宽] [--height 高] [--zoom 缩放]");
        writer.println(
                "  inspect sim-png <输出png> [--scenario move|path|attack|produce|place] [--ticks 帧数] [--width 宽] [--height 高] [--zoom 缩放] [--sidebar] [--retail] [--retail-dir 目录]");
        writer.println("  inspect sidebar-png <输出png> [与 sim-png 相同的可选参数]");
        writer.println("  inspect place-png <输出png> [与 sim-png 相同的可选参数，默认场景 place 并叠画侧边栏]");
        writer.println(
                "  inspect retail-png <输出png> [与 sim-png 相同的可选参数，默认场景 place、叠画原版侧边栏并用本机原版 TMP/SHP/PAL]");
        writer.println(
                "  inspect save-roundtrip <输出文件> [--scenario move|path|attack|produce|place] [--ticks 帧数] [--continue-ticks 续步帧数]");
        writer.println("  inspect audio-cues [--scenario attack|produce|move] [--ticks 帧数]");
        writer.println(
                "  inspect mission-png <输出png> [--mission first-strike|recon] [--ticks 帧数] [--width 宽] [--height 高]");
        writer.println("  inspect lockstep-png <输出png> [--ticks 帧数] [--width 宽] [--height 高]");
        writer.println("可把资源参数写成  mix文件::条目名  以读取容器内文件。vxl-png 的调色盘写成 - 时使用 VXL 内嵌调色盘。");
        writer.println("scene-png 默认使用软件渲染导出合成等距小地图；scene-window 需要可用的 Vulkan 设备和显示服务器。");
        writer.println(
                "sim-png 在合成地图上跑模拟（默认 move：把单位从 (1,1) 移到 (3,3)；也可用 path/attack/produce/place）并把快照渲成 PNG。--sidebar 或 sidebar-png 在没有原版资源时叠画合成侧边栏。place-png 默认跑放置场景并叠画侧边栏。retail-png 或 sim-png --retail 会从本机原版资源读取温带 TMP、单位/建筑 SHP、调色盘；叠加侧边栏时加载盟军原版界面与生产图标，不会退回合成黄字。place 场景还会运行时导入 rules.ini / art.ini / rulesmd.ini。缺少零售目录或原版界面条目时失败，不会退回合成绿格子。资源目录由 OPENRA2_RETAIL、openra2.retail、openra2-local.properties 或 /workspace/yr-retail 决定。");
        writer.println("save-roundtrip 写出再读回二进制存档并校验校验和；audio-cues 用记录式引擎列出声音提示，不打开声卡。");
        writer.println("mission-png 跑完一条合成任务并报告胜负；lockstep-png 用两个独立模拟做进程内锁步对账后导出画面。");
    }

    /**
     * 已解析的命令参数。
     *
     * @param positional 位置参数
     * @param namesFile 可选名称列表
     * @param hvaFile 可选 HVA 路径或 mix 内引用
     * @param frame 可选动画帧
     */
    private record ParsedArgs(
            List<String> positional, Path namesFile, String hvaFile, Integer frame) {}
}

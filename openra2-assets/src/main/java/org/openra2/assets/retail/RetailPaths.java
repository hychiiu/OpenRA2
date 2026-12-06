package org.openra2.assets.retail;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;

/**
 * 定位本机原版尤里的复仇资源目录。
 *
 * <p>目录必须包含可读的 {@code ra2.mix}。本类型只返回路径，不会复制或打包其中的文件。
 */
public final class RetailPaths {

    /** 覆盖资源目录的环境变量名。 */
    public static final String ENV_VARIABLE = "OPENRA2_RETAIL";

    /** 覆盖资源目录的系统属性名。 */
    public static final String SYSTEM_PROPERTY = "openra2.retail";

    /** 本地配置文件名，必须被 git 忽略。 */
    public static final String LOCAL_PROPERTIES = "openra2-local.properties";

    /** 本地配置中的目录键。 */
    public static final String LOCAL_DIRECTORY_KEY = "retail.dir";

    /** 本工作区默认的零售目录。 */
    public static final Path DEFAULT_DIRECTORY = Path.of("/workspace/yr-retail");

    /** 用于确认目录可用的主 MIX 文件名。 */
    public static final String PRIMARY_MIX = "ra2.mix";

    /** 打包发行版常见的游戏本体子目录名。 */
    private static final String GAME_SUBDIRECTORY = "Game";

    /** 禁止实例化。 */
    private RetailPaths() {}

    /**
     * 按约定顺序查找可用的零售目录。
     *
     * @return 目录；找不到时为空
     */
    public static Optional<Path> find() {
        return find(Path.of("").toAbsolutePath());
    }

    /**
     * 从给定工作目录起按约定顺序查找可用的零售目录。
     *
     * @param workingDirectory 用于读取本地配置的工作目录，不得为 {@code null}
     * @return 目录；找不到时为空
     * @throws NullPointerException 若 {@code workingDirectory} 为 {@code null}
     */
    public static Optional<Path> find(Path workingDirectory) {
        Objects.requireNonNull(workingDirectory, "workingDirectory");
        Optional<Path> fromEnv = existingDirectory(System.getenv(ENV_VARIABLE));
        if (fromEnv.isPresent()) {
            return fromEnv;
        }
        Optional<Path> fromProperty = existingDirectory(System.getProperty(SYSTEM_PROPERTY));
        if (fromProperty.isPresent()) {
            return fromProperty;
        }
        Optional<Path> fromLocal = directoryInLocalProperties(workingDirectory);
        if (fromLocal.isPresent()) {
            return fromLocal;
        }
        if (looksLikeRetail(DEFAULT_DIRECTORY)) {
            return Optional.of(DEFAULT_DIRECTORY);
        }
        return Optional.empty();
    }

    /**
     * 判断目录是否包含可读的 {@code ra2.mix}。
     *
     * @param directory 候选目录，不得为 {@code null}
     * @return 若可用则为 {@code true}
     * @throws NullPointerException 若 {@code directory} 为 {@code null}
     */
    public static boolean looksLikeRetail(Path directory) {
        Objects.requireNonNull(directory, "directory");
        Path mix = directory.resolve(PRIMARY_MIX);
        return Files.isDirectory(directory) && Files.isRegularFile(mix) && Files.isReadable(mix);
    }

    /**
     * 返回已定位的零售目录，找不到时抛出带原因的异常。
     *
     * @return 目录，永不为 {@code null}
     * @throws IllegalStateException 若本机没有可用的零售目录
     */
    public static Path require() {
        return find().orElseThrow(
                        () ->
                                new IllegalStateException(
                                        "未找到原版资源目录（例如 GitHub CI 无 "
                                                + DEFAULT_DIRECTORY
                                                + "）。请设置环境变量 "
                                                + ENV_VARIABLE
                                                + "、系统属性 "
                                                + SYSTEM_PROPERTY
                                                + "，或在 "
                                                + LOCAL_PROPERTIES
                                                + " 中写入 "
                                                + LOCAL_DIRECTORY_KEY
                                                + "。"));
    }

    /**
     * 把给定路径规范为可用零售目录（支持直接指向游戏根目录，或包含 {@code Game/ra2.mix} 的上级安装目录）。
     *
     * @param directory 候选目录，不得为 {@code null}
     * @return 目录
     * @throws NullPointerException 若 {@code directory} 为 {@code null}
     * @throws IllegalStateException 若该路径及其 {@code Game/} 子目录都不是可用零售目录
     */
    public static Path require(Path directory) {
        Objects.requireNonNull(directory, "directory");
        return resolveRetailRoot(directory)
                .orElseThrow(
                        () ->
                                new IllegalStateException(
                                        "不是可用的原版资源目录（缺少可读的 " + PRIMARY_MIX + "）: " + directory));
    }

    /**
     * 解析目录或其 {@code Game/} 子目录中的可用零售根目录。
     *
     * @param directory 候选目录，不得为 {@code null}
     * @return 解析到的零售根目录；均不可用时为空
     */
    private static Optional<Path> resolveRetailRoot(Path directory) {
        if (looksLikeRetail(directory)) {
            return Optional.of(directory);
        }
        Path nested = directory.resolve(GAME_SUBDIRECTORY);
        return looksLikeRetail(nested) ? Optional.of(nested) : Optional.empty();
    }

    /**
     * 把文本路径转换成已验证的零售目录（支持直接命中或命中 {@code Game/} 子目录）。
     *
     * @param raw 路径文本，可以为 {@code null}
     * @return 目录；无效时为空
     */
    private static Optional<Path> existingDirectory(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        Path directory = Path.of(raw.trim());
        return resolveRetailRoot(directory);
    }

    /**
     * 读取工作目录下被忽略的本地配置。
     *
     * @param workingDirectory 工作目录
     * @return 目录；没有或无效时为空
     */
    private static Optional<Path> directoryInLocalProperties(Path workingDirectory) {
        Path file = workingDirectory.resolve(LOCAL_PROPERTIES);
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(file)) {
            properties.load(input);
        } catch (IOException exception) {
            return Optional.empty();
        }
        String raw = properties.getProperty(LOCAL_DIRECTORY_KEY);
        return existingDirectory(raw);
    }
}

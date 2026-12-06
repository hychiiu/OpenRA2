package org.openra2.client.app;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.retail.RetailPaths;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.client.scenario.RetailScenarioLoader;
import org.openra2.client.scenario.SyntheticScenarioLoader;
import org.openra2.renderer.api.RenderException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 桌面实时客户端程序入口。
 *
 * <p>在 macOS 上运行时，需要为 JVM 传入 {@code -XstartOnFirstThread}，Gradle {@code :openra2-client:run}
 * 已自动配置该参数。默认优先探测本机零售 RA2/YR 目录并加载官方地图；找不到零售目录或指定 {@code --synthetic} 时回退内置合成沙盒场景。
 */
public final class DesktopClientMain {

    private static final Logger LOGGER = LoggerFactory.getLogger(DesktopClientMain.class);

    /** 禁止实例化。 */
    private DesktopClientMain() {}

    /**
     * 桌面客户端启动入口。
     *
     * @param args 命令行参数
     */
    public static void main(String[] args) {
        int code = run(args);
        if (code != 0) {
            System.exit(code);
        }
    }

    /**
     * 解析参数并启动桌面实时窗口主循环，返回退出码以便测试复用。
     *
     * @param args 命令行参数，不得为 {@code null}
     * @return 正常退出返回 0，参数非法或运行环境不满足时返回非 0
     */
    static int run(String[] args) {
        DesktopLaunchOptions options;
        try {
            options = DesktopLaunchOptions.parse(args);
        } catch (IllegalArgumentException exception) {
            LOGGER.error("启动参数非法: {}", exception.getMessage());
            LOGGER.info("{}", DesktopLaunchOptions.usage());
            return 2;
        }
        if (options.helpRequested()) {
            LOGGER.info("{}", DesktopLaunchOptions.usage());
            return 0;
        }
        PlayableScenario scenario;
        try {
            scenario = resolveScenario(options);
        } catch (IOException
                | AssetFormatException
                | IllegalStateException
                | IllegalArgumentException exception) {
            LOGGER.error("无法加载可玩场景: {}", exception.getMessage(), exception);
            return 1;
        }
        try (DesktopGameApplication app = new DesktopGameApplication(scenario, options)) {
            app.run();
            return 0;
        } catch (RenderException | IllegalStateException exception) {
            LOGGER.error("无法运行实时 Vulkan 客户端: {}", exception.getMessage(), exception);
            return 1;
        }
    }

    /**
     * 按命令行启动选项选择内置合成沙盒场景或官方零售地图场景。
     *
     * @param options 已校验的启动选项，不得为 {@code null}
     * @return 装配完毕的可玩场景，永不为 {@code null}
     * @throws NullPointerException 若 {@code options} 为 {@code null}
     * @throws IOException 若读取零售资源失败
     * @throws AssetFormatException 若零售资产或规则解析失败
     * @throws IllegalStateException 若显式指定的零售目录无效、找不到地图或缺少必需界面条目
     */
    static PlayableScenario resolveScenario(DesktopLaunchOptions options) throws IOException {
        Objects.requireNonNull(options, "options");
        if (options.forceSynthetic()) {
            LOGGER.info("已指定 --synthetic，加载内置合成沙盒场景");
            return SyntheticScenarioLoader.defaultScenario();
        }
        if (options.retailDirectory() != null) {
            PlayableScenario scenario =
                    RetailScenarioLoader.load(
                            RetailPaths.require(options.retailDirectory()), options.mapName());
            LOGGER.info("已从显式零售目录加载官方场景: {} ({})", scenario.mapName(), scenario.theaterName());
            return scenario;
        }
        if (options.mapName() != null) {
            PlayableScenario scenario =
                    RetailScenarioLoader.load(RetailPaths.require(), options.mapName());
            LOGGER.info("已加载指定官方地图: {} ({})", scenario.mapName(), scenario.theaterName());
            return scenario;
        }
        Optional<Path> discovered = RetailPaths.find();
        if (discovered.isPresent()) {
            PlayableScenario scenario = RetailScenarioLoader.load(discovered.get(), null);
            LOGGER.info(
                    "已自动发现本机零售目录 {}，加载默认官方场景: {} ({})",
                    discovered.get(),
                    scenario.mapName(),
                    scenario.theaterName());
            return scenario;
        }
        LOGGER.info("未发现本机零售目录，启动内置合成沙盒场景（可传入 --retail-dir 指定原版目录）");
        return SyntheticScenarioLoader.defaultScenario();
    }
}

package org.openra2.client.app;

import org.openra2.client.scenario.PlayableScenario;
import org.openra2.client.scenario.SyntheticScenarioLoader;
import org.openra2.renderer.api.RenderException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 桌面实时客户端程序入口。
 *
 * <p>在 macOS 上运行时，需要为 JVM 传入 {@code -XstartOnFirstThread}，Gradle {@code :openra2-client:run}
 * 已自动配置该参数。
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
        if (!options.forceSynthetic()
                && (options.mapName() != null || options.retailDirectory() != null)) {
            LOGGER.info("零售官方地图运行时加载接口将在 M13-1b 通过 mods/yr SPI 接入，本阶段先启动内置合成沙盒场景");
        }
        PlayableScenario scenario = SyntheticScenarioLoader.defaultScenario();
        try (DesktopGameApplication app = new DesktopGameApplication(scenario, options)) {
            app.run();
            return 0;
        } catch (RenderException | IllegalStateException exception) {
            LOGGER.error("无法运行实时 Vulkan 客户端: {}", exception.getMessage(), exception);
            return 1;
        }
    }
}

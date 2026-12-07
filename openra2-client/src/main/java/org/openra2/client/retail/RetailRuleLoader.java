package org.openra2.client.retail;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.core.api.AssetBytes;
import org.openra2.mod.retail.RetailContentProvider;
import org.openra2.mod.retail.RetailRuleBundle;

/**
 * 在运行时从本机零售 MIX 与散落 INI 读取规则及艺术文档字节，并通过 {@link RetailContentProvider} SPI 解析为只读规则束。
 *
 * <p>本类型只负责 I/O 提取，不直接触碰具体内容包的 INI 语法解析器。
 */
public final class RetailRuleLoader {

    /** 对象规则与艺术文档在 MIX 内的默认查找顺序。 */
    public static final List<String> RULE_AND_ART_NAMES =
            List.of("rules.ini", "rulesmd.ini", "art.ini", "artmd.ini");

    /** 零售音频与 EVA 语音配置文档在 MIX 内的默认查找顺序。 */
    public static final List<String> AUDIO_INI_NAMES =
            List.of("sound.ini", "soundmd.ini", "eva.ini", "evamd.ini");

    /** 零售目录根下可能存在的游戏选项文件名。 */
    public static final String GAME_OPTIONS_NAME = "RA2MD.INI";

    /** 禁止实例化。 */
    private RetailRuleLoader() {}

    /**
     * 从已打开的零售 MIX 库读取规则与艺术文档并通过内容提供者完整导入，产出引擎规则与视觉规则束。
     *
     * @param library 已打开的零售 MIX 库，不得为 {@code null}
     * @param provider 零售内容提供者，不得为 {@code null}
     * @return 规则与视觉规则束，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IOException 若读取松散文件失败
     * @throws AssetFormatException 若找不到 {@code rules.ini} 或 {@code rulesmd.ini}
     * @throws IllegalArgumentException 若规则文本无法转换为合法规则
     */
    public static RetailRuleBundle load(RetailMixLibrary library, RetailContentProvider provider)
            throws IOException {
        Objects.requireNonNull(library, "library");
        Objects.requireNonNull(provider, "provider");
        Map<String, AssetBytes> documents = collectDocuments(library, true);
        if (!documents.containsKey("rules.ini") && !documents.containsKey("rulesmd.ini")) {
            throw new AssetFormatException("在已打开的原版 MIX 中找不到 rules.ini 或 rulesmd.ini");
        }
        return provider.loadRules(documents);
    }

    /**
     * 仅加载用于地图静物、覆层与光照查表的可选视觉规则束（规则文档缺失时返回安全空规则束而不报错）。
     *
     * @param library 已打开的零售 MIX 库，不得为 {@code null}
     * @param provider 零售内容提供者，不得为 {@code null}
     * @return 视觉规则束，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IOException 若读取失败
     */
    public static RetailRuleBundle loadVisual(
            RetailMixLibrary library, RetailContentProvider provider) throws IOException {
        Objects.requireNonNull(library, "library");
        Objects.requireNonNull(provider, "provider");
        return provider.loadVisualRules(collectDocuments(library, false));
    }

    /** 按顺序从零售库提取规则、艺术、音频及可选游戏选项文档字节。 */
    private static Map<String, AssetBytes> collectDocuments(
            RetailMixLibrary library, boolean includeGameOptions) throws IOException {
        LinkedHashMap<String, AssetBytes> documents = new LinkedHashMap<>();
        for (int i = 0; i < RULE_AND_ART_NAMES.size(); i++) {
            String name = RULE_AND_ART_NAMES.get(i);
            library.find(name).ifPresent(entry -> documents.put(name, entry.bytes()));
        }
        for (int i = 0; i < AUDIO_INI_NAMES.size(); i++) {
            String name = AUDIO_INI_NAMES.get(i);
            library.find(name).ifPresent(entry -> documents.put(name, entry.bytes()));
        }
        if (includeGameOptions) {
            library.findLooseFile(GAME_OPTIONS_NAME)
                    .ifPresent(entry -> documents.put(GAME_OPTIONS_NAME, entry.bytes()));
        }
        return Collections.unmodifiableMap(documents);
    }
}

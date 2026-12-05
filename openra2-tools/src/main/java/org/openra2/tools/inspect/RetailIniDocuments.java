package org.openra2.tools.inspect;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.mod.yr.ini.CompositeIniSource;
import org.openra2.mod.yr.ini.ImportedIniContent;
import org.openra2.mod.yr.ini.StandardIniRulesImporter;

/**
 * 在运行时从本机零售 MIX（以及目录里已有的散落 INI）组装规则来源。
 *
 * <p>默认读取 {@code local.mix} 中的 {@code rules.ini} / {@code art.ini}，以及 {@code expandmd01.mix} 中的
 * {@code rulesmd.ini} / {@code artmd.ini}（若存在）。散落的 {@code RA2MD.INI} 会被打开，但导入器将其视为游戏选项并跳过。本类型不把 INI
 * 正文写入仓库。
 */
public final class RetailIniDocuments {

    /** 对象规则与艺术文档的查找顺序。 */
    public static final List<String> RULE_AND_ART_NAMES =
            List.of("rules.ini", "rulesmd.ini", "art.ini", "artmd.ini");

    /** 零售目录根下可能存在的游戏选项文件名。 */
    public static final String GAME_OPTIONS_NAME = "RA2MD.INI";

    /** 禁止实例化。 */
    private RetailIniDocuments() {}

    /**
     * 从已打开的零售库加载并导入规则与艺术表。
     *
     * @param library MIX 库，不得为 {@code null}
     * @return 导入结果，永不为 {@code null}
     * @throws NullPointerException 若 {@code library} 为 {@code null}
     * @throws IOException 若读取失败
     * @throws AssetFormatException 若找不到规则文档
     * @throws IllegalArgumentException 若文本无法转换为合法规则
     */
    public static ImportedIniContent load(RetailMixLibrary library) throws IOException {
        Objects.requireNonNull(library, "library");
        LinkedHashMap<String, String> documents = new LinkedHashMap<>();
        for (int i = 0; i < RULE_AND_ART_NAMES.size(); i++) {
            String name = RULE_AND_ART_NAMES.get(i);
            library.find(name)
                    .ifPresent(
                            entry ->
                                    documents.put(
                                            name,
                                            CompositeIniSource.latin1Text(
                                                    entry.bytes().toByteArray())));
        }
        library.findLooseFile(GAME_OPTIONS_NAME)
                .ifPresent(
                        entry ->
                                documents.put(
                                        GAME_OPTIONS_NAME,
                                        CompositeIniSource.latin1Text(
                                                entry.bytes().toByteArray())));
        if (!documents.containsKey("rules.ini") && !documents.containsKey("rulesmd.ini")) {
            throw new AssetFormatException("在已打开的原版 MIX 中找不到 rules.ini 或 rulesmd.ini");
        }
        return new StandardIniRulesImporter().importAll(new CompositeIniSource(documents));
    }
}

package org.openra2.mod.yr.ini;

import java.io.IOException;
import org.openra2.core.api.Rules;

/**
 * 将原版风格的规则文本转换为引擎内部 {@link Rules} 的契约。
 *
 * <p>转换逻辑只属于 YR 内容包。框架、core 与 simulation 都不感知 INI。实现必须在运行时读取调用方提供的文本，不得把原版 INI 正文写入仓库。
 */
public interface IniRulesImporter {

    /**
     * 读取来源并转换为不可变规则表。
     *
     * @param source 规则文本来源，不得为 {@code null}
     * @return 规则表，永不为 {@code null}
     * @throws NullPointerException 若 {@code source} 为 {@code null}
     * @throws IOException 若读取失败
     * @throws IllegalArgumentException 若文本可以读取但无法转换为合法规则
     */
    Rules importRules(IniSource source) throws IOException;

    /**
     * 读取来源并同时返回规则表、艺术表和实际用到的文档名。
     *
     * @param source 规则与艺术文本来源，不得为 {@code null}
     * @return 导入结果，永不为 {@code null}
     * @throws NullPointerException 若 {@code source} 为 {@code null}
     * @throws IOException 若读取失败
     * @throws IllegalArgumentException 若文本可以读取但无法转换为合法规则
     */
    ImportedIniContent importAll(IniSource source) throws IOException;
}

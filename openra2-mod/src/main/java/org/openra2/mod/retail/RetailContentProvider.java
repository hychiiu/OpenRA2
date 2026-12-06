package org.openra2.mod.retail;

import java.util.Map;
import org.openra2.core.api.AssetBytes;

/**
 * 原版零售内容包的服务提供者接口（SPI）。
 *
 * <p>具体内容包通过 {@link java.util.ServiceLoader} 实现本接口，把原版 INI 文本与地图文档转为发动机无关的 {@link
 * RetailRuleBundle}、{@link RetailMapSpec} 与 {@link RetailTheaterTileset}。
 */
public interface RetailContentProvider {

    /**
     * 返回本提供者对应的内容包标识，例如 {@code yr}。
     *
     * @return 内容包标识，不得为 {@code null} 或空白
     */
    String modId();

    /**
     * 解析并导入完整规则与艺术文档束，产出可用于模拟推进的 {@link org.openra2.core.api.Rules} 与视觉规则。
     *
     * @param documents 以小写或原文件名为键的原始文档字节映射，不得为 {@code null}
     * @return 规则束（包含非空 {@link RetailRuleBundle#rules()}），永不为 {@code null}
     * @throws NullPointerException 若 {@code documents} 或其键值为 {@code null}
     * @throws IllegalArgumentException 若缺少必需规则文件或规则不合法
     */
    RetailRuleBundle loadRules(Map<String, AssetBytes> documents);

    /**
     * 解析地图静物、覆层与光照所需的可选视觉规则文档（不强制产出完整可玩模拟 {@link org.openra2.core.api.Rules}）。
     *
     * @param documents 以文件名为键的原始 INI 字节映射，不得为 {@code null}
     * @return 视觉规则束，永不为 {@code null}
     * @throws NullPointerException 若 {@code documents} 或其键值为 {@code null}
     * @throws IllegalArgumentException 若文本语法非法
     */
    RetailRuleBundle loadVisualRules(Map<String, AssetBytes> documents);

    /**
     * 解析官方地图文件正文，提取全图边界、战区、地形包、物件与出生点等结构化规格。
     *
     * @param logicalName 逻辑名，例如 {@code IsleLand}，不得为 {@code null} 或空白
     * @param sourceLabel 来源说明，例如 {@code maps/IsleLand.yro}，不得为 {@code null} 或空白
     * @param body 地图正文字节，不得为 {@code null}
     * @return 结构化地图规格，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若缺少必要节或格式不合法
     */
    RetailMapSpec parseMap(String logicalName, String sourceLabel, AssetBytes body);

    /**
     * 解析战区图块表 INI（如 {@code temperat.ini} / {@code urbannmd.ini}）。
     *
     * @param profile 对应战区描述，不得为 {@code null}
     * @param iniBytes 图块表 INI 字节，不得为 {@code null}
     * @return 战区图块表实例，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若格式不合法或缺少图块节
     */
    RetailTheaterTileset parseTheaterTileset(RetailTheaterProfile profile, AssetBytes iniBytes);
}

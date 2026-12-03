package org.openra2.mod.yr.ini;

import java.io.IOException;
import java.io.Reader;
import java.util.List;

/**
 * 一组原版风格规则或艺术文本的来源。
 *
 * <p>本接口只提供字符流，不解释 INI 语法。调用方或导入器必须关闭返回的读取器。多份文档时，{@link #documentNames()} 给出合并顺序，{@link
 * #openDocument(String)} 按名称打开；只有一份文档时，默认名称是 {@code rules}，并由导入器同时当作规则与艺术来源。
 */
public interface IniSource {

    /**
     * 打开默认（第一份）文档的字符流。
     *
     * @return 字符流，永不为 {@code null}，由调用方关闭
     * @throws IOException 若无法打开来源
     */
    Reader open() throws IOException;

    /**
     * 返回按合并顺序排列的文档名。默认只包含 {@code rules}。
     *
     * @return 名称列表，永不为 {@code null} 或空
     */
    default List<String> documentNames() {
        return List.of("rules");
    }

    /**
     * 打开指定名称的文档。默认实现忽略名称并调用 {@link #open()}。
     *
     * @param name 文档名，不得为 {@code null}
     * @return 字符流，永不为 {@code null}，由调用方关闭
     * @throws IOException 若无法打开来源
     */
    default Reader openDocument(String name) throws IOException {
        return open();
    }
}

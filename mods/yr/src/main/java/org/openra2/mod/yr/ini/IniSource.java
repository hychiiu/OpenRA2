package org.openra2.mod.yr.ini;

import java.io.IOException;
import java.io.Reader;

/**
 * 一组原版风格规则文本的来源。
 *
 * <p>本接口只提供字符流，不解释 INI 语法。调用方必须关闭返回的读取器。
 */
public interface IniSource {

    /**
     * 打开规则文本的字符流。
     *
     * @return 字符流，永不为 {@code null}，由调用方关闭
     * @throws IOException 若无法打开来源
     */
    Reader open() throws IOException;
}

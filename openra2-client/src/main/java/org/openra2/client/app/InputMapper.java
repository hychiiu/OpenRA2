package org.openra2.client.app;

import java.util.Optional;
import org.openra2.core.api.Command;

/**
 * 把一次输入事件映射为模拟指令的契约。
 *
 * <p>映射结果如果形成指令，必须带上当前逻辑帧与玩家标识。AI 与人类走同一条 {@link Command} 路径。
 */
public interface InputMapper {

    /**
     * 尝试把输入事件转换为指令。
     *
     * @param event 输入事件，不得为 {@code null}
     * @param context 映射上下文，不得为 {@code null}
     * @return 对应指令；若该事件不产生指令则为空
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    Optional<Command> map(InputEvent event, InputContext context);
}

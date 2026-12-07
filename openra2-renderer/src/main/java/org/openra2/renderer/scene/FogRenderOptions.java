package org.openra2.renderer.scene;

import java.util.Objects;
import java.util.function.IntPredicate;

/**
 * 等距场景装配时的战争迷雾可视化策略选项，解耦观察者玩家标识与「建筑在探索区半暗保留、可移动敌军必须在当前视野内可见」的规则判别。
 *
 * @param viewerPlayerId 当前观察玩家标识；启用时须对应世界中的合法玩家
 * @param enabled 为 {@code true} 时按 {@code viewerPlayerId} 裁剪黑幕、迷雾变暗与隐藏敌方动态单位
 * @param isStructureType 判断 {@code typeId} 是否为建筑的谓词，不得为 {@code null}
 */
public record FogRenderOptions(int viewerPlayerId, boolean enabled, IntPredicate isStructureType) {

    /**
     * 校验迷雾渲染选项。
     *
     * @throws NullPointerException 若 {@code isStructureType} 为 {@code null}
     */
    public FogRenderOptions {
        Objects.requireNonNull(isStructureType, "isStructureType");
    }

    /**
     * 返回关闭迷雾渲染、全图明晰可见的默认选项。
     *
     * @return 默认关闭选项，永不为 {@code null}
     */
    public static FogRenderOptions disabled() {
        return new FogRenderOptions(-1, false, typeId -> false);
    }

    /**
     * 为指定观察玩家构造开启战争迷雾裁剪的选项。
     *
     * @param viewerPlayerId 观察者玩家标识，必须非负
     * @param isStructureType 判断实体类型是否为建筑的谓词，不得为 {@code null}
     * @return 开启迷雾渲染的选项，永不为 {@code null}
     * @throws IllegalArgumentException 若 {@code viewerPlayerId} 为负
     * @throws NullPointerException 若 {@code isStructureType} 为 {@code null}
     */
    public static FogRenderOptions forPlayer(int viewerPlayerId, IntPredicate isStructureType) {
        if (viewerPlayerId < 0) {
            throw new IllegalArgumentException("观察者玩家标识必须非负: " + viewerPlayerId);
        }
        return new FogRenderOptions(viewerPlayerId, true, isStructureType);
    }
}

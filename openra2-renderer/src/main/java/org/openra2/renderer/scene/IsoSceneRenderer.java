package org.openra2.renderer.scene;

import org.openra2.renderer.api.RenderException;

/**
 * 把等距绘制计划渲到一块 ARGB 画布。
 *
 * <p>软件实现始终可用。Vulkan 实现在探测到可用设备时走 GPU 批绘制，否则不得假装已经验证过 GPU 路径。
 */
public interface IsoSceneRenderer extends AutoCloseable {

    /**
     * 渲染一帧并返回画布。
     *
     * @param request 请求，不得为 {@code null}
     * @return 画布，永不为 {@code null}，尺寸与请求一致
     * @throws NullPointerException 若 {@code request} 为 {@code null}
     * @throws RenderException 若资源缺失或后端无法完成绘制
     * @throws IllegalStateException 若渲染器已经关闭
     */
    ArgbImage render(IsoRenderRequest request);

    /**
     * 返回后端名称，例如 {@code software} 或 {@code vulkan}。
     *
     * @return 名称，永不为 {@code null}
     */
    String backendName();

    /**
     * 判断本实现是否把精灵批提交给 GPU。
     *
     * @return 若走 GPU 返回 {@code true}
     */
    boolean usesGpu();

    /**
     * 释放渲染器持有的资源。重复关闭必须是安全的。
     *
     * @throws IllegalStateException 若当前有未结束的 GPU 帧
     */
    @Override
    void close();
}

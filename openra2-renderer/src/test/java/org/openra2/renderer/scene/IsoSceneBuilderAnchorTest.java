package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 整数缩放下插值位移必须保留亚像素，同时奇数尺寸的半纹素偏差仍对齐。 */
final class IsoSceneBuilderAnchorTest {

    @Test
    void integerZoomKeepsFractionalMotionAndSnapsOddExtentBias() {
        float evenMoving = IsoSceneBuilder.pixelStableComponent(100.4f, 32.0f, 0.0f, 1.0f, true);
        assertEquals(84.4f, evenMoving, 0.001f);

        float oddStill = IsoSceneBuilder.pixelStableComponent(100.0f, 31.0f, 0.0f, 1.0f, true);
        assertEquals(85.0f, oddStill, 0.001f);

        float beforeBoundary =
                IsoSceneBuilder.pixelStableComponent(100.9f, 31.0f, 0.0f, 1.0f, true);
        float afterBoundary = IsoSceneBuilder.pixelStableComponent(101.0f, 31.0f, 0.0f, 1.0f, true);
        assertEquals(0.1f, afterBoundary - beforeBoundary, 0.001f);

        float unsnapped = IsoSceneBuilder.pixelStableComponent(100.4f, 31.0f, 0.0f, 1.5f, false);
        assertEquals(100.4f - 15.5f, unsnapped, 0.001f);
    }
}

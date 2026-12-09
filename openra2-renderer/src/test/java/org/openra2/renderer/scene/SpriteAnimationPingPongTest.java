package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 折返动画在区间末端回走，而不是从末帧跳回首帧。 */
final class SpriteAnimationPingPongTest {

    @Test
    void pingPongReversesAtTheLoopEnds() {
        SpriteAnimation anim = new SpriteAnimation(0, 4, 0, 1.0f, true);
        assertEquals(0, anim.frameAt(0.0));
        assertEquals(1, anim.frameAt(1.0));
        assertEquals(3, anim.frameAt(3.0));
        assertEquals(2, anim.frameAt(4.0));
        assertEquals(0, anim.frameAt(6.0));
        assertEquals(1, anim.frameAt(7.0));
    }
}

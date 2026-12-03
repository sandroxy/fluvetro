package com.sandrox.fluvetro;

import org.junit.Test;
import static org.junit.Assert.*;

public final class PressMotionTest {
    @Test public void ordinaryPressReleasesWithoutAnySelectionPosition() {
        PressMotion motion = new PressMotion();
        motion.setPressed(true, 48);
        for (int i = 0; i < 30; i++) motion.step(1.0 / 60);
        assertTrue(motion.progress() > .99f);
        motion.setPressed(false, 48);
        for (int i = 0; i < 240; i++) motion.step(1.0 / 60);
        assertFalse(motion.running()); assertEquals(0, motion.progress(), 0); assertEquals(0, motion.glow.value, 0);
    }

    @Test public void interruptedPressCannotReplayAfterRestoration() {
        PressMotion motion = new PressMotion();
        motion.setPressed(true, 48); motion.step(.08); motion.stop();
        assertFalse(motion.running()); motion.step(1);
        assertEquals(0, motion.progress(), 0); assertEquals(1, motion.scaleX.value, 0);
    }

    @Test public void selectorAndOrdinaryPressShareTheSameSpringTrajectory() {
        PressMotion surface = new PressMotion(); SelectionMotion selection = new SelectionMotion(4);
        surface.setPressed(true, 62); selection.hold(62);
        for (int i = 0; i < 60; i++) {
            double seconds = i % 7 == 0 ? .04 : 1.0 / 120;
            surface.step(seconds); selection.step(seconds);
            assertEquals(surface.press.value, selection.press.value, 0);
            assertEquals(surface.scaleX.value, selection.scaleX.value, 0);
            assertEquals(surface.scaleY.value, selection.scaleY.value, 0);
            assertEquals(surface.glow.value, selection.glow.value, 0);
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void oneChoiceCannotMasqueradeAsAnOrdinarySurface() { new SelectionMotion(1); }

    @Test(expected = IllegalArgumentException.class)
    public void invalidCommittedSelectionIsRejected() { new SelectionMotion(3).sync(3, false, 48); }
}

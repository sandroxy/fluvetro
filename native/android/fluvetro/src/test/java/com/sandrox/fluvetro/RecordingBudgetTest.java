package com.sandrox.fluvetro;

import org.junit.Test;
import static org.junit.Assert.*;

public final class RecordingBudgetTest {
    @Test public void admissionIncludesMarginsAndReplacesReservationsAtomically() {
        RecordingBudget budget = new RecordingBudget(); Object surface = new Object();
        assertTrue(budget.reserve(surface, 1080, 180)); assertEquals(1144L * 244, budget.pixels());
        assertTrue(budget.reserve(surface, 1080, 180)); assertEquals(1144L * 244, budget.pixels());
        assertTrue(budget.reserve(surface, 720, 160)); assertEquals(784L * 224, budget.pixels());
        assertFalse(budget.reserve(surface, Integer.MAX_VALUE, Integer.MAX_VALUE));
        assertEquals(784L * 224, budget.pixels());
        budget.release(surface); budget.release(surface); assertEquals(0, budget.pixels());
    }

    @Test public void sharedBudgetCannotBeMultipliedByCreatingMoreSurfaceOwners() {
        RecordingBudget budget = new RecordingBudget(); Object first = new Object();
        assertTrue(budget.reserve(first, 700_000, RecordingBudget.MAX_SESSION_PIXELS - 100_000, 1024, 768));
        long before = budget.pixels();
        for (int i = 0; i < 20; i++) assertFalse(budget.reserve(new Object(), 1024, 512));
        assertEquals(before, budget.pixels());
        budget.release(first); assertTrue(budget.reserve(new Object(), 1024, 512));
    }

    @Test public void nodeAndEdgeLimitsRemainIndependentOfTotalBudget() {
        RecordingBudget budget = new RecordingBudget(); Object surface = new Object();
        assertTrue(budget.reserve(surface, 2048 - 64, 1024 - 64));
        assertEquals(RecordingBudget.MAX_NODE_PIXELS, budget.pixels());
        assertFalse(budget.reserve(surface, 2048 - 64, 1025 - 64));
        assertFalse(budget.reserve(surface, 4096, 1));
        assertFalse(budget.reserve(surface, 1, 4096));
        assertFalse(budget.reserve(surface, 0, 100));
        assertFalse(budget.reserve(surface, 10, Long.MAX_VALUE, 1, 1));
        assertEquals(RecordingBudget.MAX_NODE_PIXELS, budget.pixels());
    }

    @Test public void aFullWidthBarAndLiveSegmentFitTogetherAcrossDisplayDensities() {
        for (int[] display : new int[][] {{1080, 2400, 420}, {1080, 2400, 440},
                                         {1080, 2400, 480}, {1440, 3200, 560}, {1440, 3200, 640}}) {
            RecordingBudget budget = new RecordingBudget();
            budget.resize(display[0], display[1]);
            float d = display[2] / 160f;
            int width = display[0] - 2 * Math.round(16 * d);
            Object bar = new Object(), segment = new Object();
            for (int height = Math.round(62 * d); height <= Math.round(72 * d); height++) {
                assertTrue("Bar at " + d + "x, height " + height,
                    GlassGeometry.reserve(budget, bar, width, height, d, 4, 0, 0));
                assertTrue("Segment at " + d + "x",
                    GlassGeometry.reserve(budget, segment, Math.round(224 * d), Math.round(48 * d), d, 3, 0, 0));
            }
        }
    }

    @Test public void admissionUsesTheSharedEnvelopeInsteadOfASelectorCutoff() {
        RecordingBudget budget = new RecordingBudget(); Object selection = new Object();
        assertTrue(GlassGeometry.reserve(budget, selection, 992, 171, 2.75f, 4, 0, 0));
        assertTrue(budget.pixels() > 2_900_000);
        assertTrue(budget.pixels() <= budget.pixelLimit());
        assertTrue(GlassGeometry.reserve(budget, selection, 1360, 250, 4, 4, 0, 0));
        long before = budget.pixels();
        assertFalse(GlassGeometry.reserve(budget, new Object(), 2016, 1400, 4, 4, 0, 0));
        assertFalse(GlassGeometry.reserve(budget, selection, 1360, 2500, 4, 4, 0, 0));
        assertEquals(before, budget.pixels());
        assertFalse(GlassGeometry.reserve(budget, selection, 992, 171, 2.75f, 4, Integer.MAX_VALUE, 0));
    }

    @Test public void priorityIsStableAndWaitingGrantsReturnWithoutPolling() {
        RecordingBudget budget = new RecordingBudget();
        budget.resize(1080, 2400);
        int[] signals = new int[2];
        RecordingBudget.Request a = new RecordingBudget.Request(() -> signals[0]++);
        RecordingBudget.Request b = new RecordingBudget.Request(() -> signals[1]++);
        long demand = budget.pixelLimit() / 2 + 1;
        assertTrue(budget.reserve(a, 800_000, demand, 1000, 800));
        assertFalse(budget.reserve(b, 800_000, demand, 1000, 800));
        budget.rank(a, RecordingBudget.Priority.NORMAL, true);
        budget.rank(b, RecordingBudget.Priority.HIGH, false);
        assertTrue(a.granted); assertFalse(b.granted);
        budget.rank(a, RecordingBudget.Priority.NORMAL, false);
        assertFalse(a.granted); assertTrue(b.granted);
        for (int i = 0; i < 40; i++) assertFalse(budget.reserve(a, 800_000, demand, 1000, 800));
        assertArrayEquals(new int[]{1, 1}, signals);
        budget.release(b);
        assertTrue(a.granted); assertEquals(2, signals[0]);
        assertEquals(demand, budget.pixels());
        budget.resize(1440, 3200);
        assertTrue(budget.reserve(b, 800_000, demand, 1000, 800));
        assertEquals(demand * 2, budget.pixels());
        budget.resize(1080, 2400);
        assertFalse(a.granted); assertTrue(b.granted);
        budget.clear(); assertEquals(0, budget.pixels());
    }

    @Test public void ordinarySurfacesUseNoSelectorSlotsAndShareTheSameBudget() {
        RecordingBudget budget = new RecordingBudget(); Object selection = new Object(), circle = new Object(), rectangle = new Object();
        assertTrue(GlassGeometry.reserve(budget, selection, 992, 171, 2.75f, 4, 0, 0));
        long before = budget.pixels();
        assertTrue(GlassGeometry.reserve(budget, circle, 132, 132, 2.75f, 0, 0, 0));
        assertTrue(GlassGeometry.reserve(budget, rectangle, 264, 132, 2.75f, 0, 0, 0));
        assertTrue(budget.pixels() > before);
        assertTrue(budget.pixels() <= RecordingBudget.MAX_SESSION_PIXELS);
        assertFalse(GlassGeometry.reserve(budget, new Object(), 132, 132, 2.75f, 1, 0, 0));
        assertFalse(GlassGeometry.reserve(budget, new Object(), 132, 132, Float.NaN, 0, 0, 0));
        assertFalse(GlassGeometry.reserve(budget, new Object(), 132, 132, Float.POSITIVE_INFINITY, 0, 0, 0));
        budget.clear(); assertEquals(0, budget.pixels());
    }
}

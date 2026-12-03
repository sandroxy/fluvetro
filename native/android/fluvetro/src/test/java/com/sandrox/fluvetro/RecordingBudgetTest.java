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
        assertTrue(budget.reserve(surface, 1024 - 64, 768 - 64));
        assertEquals(RecordingBudget.MAX_NODE_PIXELS, budget.pixels());
        assertFalse(budget.reserve(surface, 1024 - 64, 769 - 64));
        assertFalse(budget.reserve(surface, 4096, 1));
        assertFalse(budget.reserve(surface, 1, 4096));
        assertFalse(budget.reserve(surface, 0, 100));
        assertFalse(budget.reserve(surface, 10, Long.MAX_VALUE, 1, 1));
        assertEquals(RecordingBudget.MAX_NODE_PIXELS, budget.pixels());
    }

    @Test public void selectionRecipeRetainsItsConservativeRecordingBudget() {
        RecordingBudget budget = new RecordingBudget(); Object selection = new Object();
        assertTrue(GlassGeometry.reserve(budget, selection, 992, 171, 2.75f, 4, 0, 0));
        assertTrue(budget.pixels() > 2_900_000);
        assertTrue(budget.pixels() <= RecordingBudget.MAX_SELECTION_PIXELS);
        long before = budget.pixels();
        assertFalse(GlassGeometry.reserve(budget, new Object(), 992, 171, 2.75f, 4, 0, 0));
        assertFalse(GlassGeometry.reserve(budget, selection, 1360, 250, 4, 4, 0, 0));
        assertEquals(before, budget.pixels());
        assertFalse(GlassGeometry.reserve(budget, selection, 992, 171, 2.75f, 4, Integer.MAX_VALUE, 0));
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

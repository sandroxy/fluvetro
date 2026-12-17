package com.sandrox.fluvetro;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.sandrox.fluvetro.testing.TestWindow;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 33)
public final class MaterialLifecycleTest {
    @Test public void independentSurfacesShareBudgetAndUnsubscribeIndividually() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            main(() -> {
                assertEquals(4, host.source.connections);
                assertTrue(host.session.budget().pixels() > 0);
                assertTrue(host.session.budget().pixels() <= RecordingBudget.MAX_SESSION_PIXELS);
                host.pill.setVisibility(View.GONE);
                assertEquals(3, host.source.connections);
            });
            int[] before = new int[1]; main(() -> before[0] = host.source.recordings);
            main(host::changeBackground);
            await(() -> host.source.recordings > before[0] && host.circle.material().isMaterialReady());
            main(() -> host.pill.setVisibility(View.VISIBLE)); awaitReady(host);
            main(() -> assertEquals(4, host.source.connections));
        } finally { finish(host); }
    }

    @Test public void newDemandDoesNotInterruptSelectionAndWaitingControlsRecover() throws Exception {
        MaterialTestActivity host = start();
        Object reservation = new Object();
        try {
            awaitReady(host);
            main(() -> {
                host.pill.setVisibility(View.GONE);
                host.circle.setVisibility(View.GONE);
                host.rectangle.setVisibility(View.GONE);
                RecordingBudget budget = host.session.budget();
                assertTrue(budget.reserve(reservation, 400_000, budget.pixelLimit() - budget.pixels(), 800, 500));
                host.choices.material.setPriority(RecordingBudget.Priority.LOW);
                touch(host.choices, MotionEvent.ACTION_DOWN, 0, host.choices.getHeight() / 2f);
                touch(host.choices, MotionEvent.ACTION_MOVE, 1, host.choices.getHeight() / 2f);
                host.pill.material().setPriority(RecordingBudget.Priority.HIGH);
                host.pill.setVisibility(View.VISIBLE);
            });
            await(() -> host.pill.material().status() == MaterialStatus.BUDGET_EXCEEDED);
            main(() -> {
                assertTrue(host.choices.material.isPreviewing());
                touch(host.choices, MotionEvent.ACTION_UP, 1, host.choices.getHeight() / 2f);
                assertEquals(1, host.choices.commits);
            });
            await(() -> host.pill.material().isMaterialReady()
                && host.choices.material.status() == MaterialStatus.BUDGET_EXCEEDED);
            main(() -> {
                assertNull(host.choices.material.renderer);
                host.session.budget().release(reservation);
            });
            await(() -> host.choices.material.isMaterialReady() && host.pill.material().isMaterialReady());
            main(() -> {
                assertEquals(1, host.choices.commits);
                assertEquals(1, host.choices.material.selectedIndex());
            });
        } finally { finish(host); }
    }

    @Test public void backgroundTransitionReleasesRecordingsWithoutPoisoningTheWindow() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            main(() -> {
                host.session.onTrimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND);
                assertNull(host.session.failure());
                assertEquals(0, host.session.budget().pixels());
                host.session.refresh();
            });
            awaitReady(host);
        } finally { finish(host); }
    }

    @Test public void temporaryDetachRestoresOnFirstDrawAndDoesNotReplayPress() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            main(() -> {
                host.pill.setPressed(true);
                host.pill.onStartTemporaryDetach();
                assertFalse(host.pill.material().isMaterialReady()); assertFalse(host.pill.isPressed());
                host.pill.onFinishTemporaryDetach();
                assertFalse(host.pill.material().isMaterialReady());
            });
            await(() -> host.pill.material().isMaterialReady());
            main(() -> {
                assertEquals(0, host.pill.material().motion.progress(), 0);
                host.root.removeView(host.circle); assertEquals(3, host.source.connections);
                host.root.addView(host.circle, host.positioned(48, 48, 204, 120));
            });
            awaitReady(host);
        } finally { finish(host); }
    }

    @Test public void policyRecoveryAndFailureLockHaveDifferentLifetimes() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            main(() -> {
                host.session.thermalChanged(3);
                assertEquals(GlassSession.State.POLICY_RESTRICTED, host.session.state());
                assertNull(host.session.failure()); assertEquals(0, host.session.budget().pixels());
                host.session.thermalChanged(2); assertFalse(host.session.allowed());
                host.session.thermalChanged(1);
            });
            awaitReady(host);
            main(() -> {
                host.pill.material().renderer.release();
                host.pill.material().renderer = new GlassMaterial.Renderer() {
                    @Override public void draw(Canvas canvas, GlassMaterial material) { throw new IllegalStateException("test rendering failure"); }
                    @Override public void drawOverflow(Canvas canvas) { }
                    @Override public void release() { }
                };
                host.pill.invalidate();
            });
            await(() -> host.session.state() == GlassSession.State.FAILED);
            main(() -> {
                assertEquals(GlassSession.Failure.RENDERING, host.session.failure());
                assertEquals(0, host.session.budget().pixels()); assertEquals(0, host.source.connections);
                assertEquals(MaterialStatus.FAILED, host.circle.material().status());
                host.session.setEnabled(false); host.session.setEnabled(true);
                assertEquals(GlassSession.State.FAILED, host.session.state()); assertFalse(host.session.allowed());
            });
        } finally { finish(host); }
    }

    @Test public void sourceUpdatesMovementAndRestHaveSeparateRecordingBehavior() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host); frame(host.pill); frame(host.pill);
            int[] before = new int[1]; main(() -> before[0] = host.source.recordings);
            frame(host.pill); frame(host.pill);
            main(() -> assertEquals("A still surface must reuse its source", before[0], host.source.recordings));
            main(host::changeBackground); await(() -> host.source.recordings > before[0]);
            main(() -> { before[0] = host.source.recordings; host.pill.setTranslationX(host.dp(10)); });
            await(() -> host.source.recordings > before[0]);
            main(() -> { before[0] = host.source.recordings; host.changeBackground(); host.pill.setTranslationX(host.dp(20)); });
            await(() -> host.source.recordings > before[0]);
            main(() -> assertTrue(host.pill.material().isMaterialReady()));
        } finally { finish(host); }
    }

    @Test public void scrollingAnUnrelatedBranchDoesNotRerecordSharedGlass() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            View[] sibling = new View[1];
            main(() -> {
                sibling[0] = new View(host);
                host.root.addView(sibling[0], host.positioned(64, 48, 16, 400));
            });
            frame(host.root); frame(host.root);
            int[] before = new int[1];
            main(() -> {
                before[0] = host.source.recordings;
                sibling[0].scrollBy(0, host.dp(16));
            });
            frame(host.root); frame(host.pill);
            main(() -> {
                assertTrue(allReady(host));
                assertEquals("An independent scroll must not invalidate four static recordings",
                    before[0], host.source.recordings);
                host.background.scrollBy(host.dp(12), 0);
            });
            frame(host.root);
            main(() -> assertEquals("A source scroll must reach all four subscribers",
                before[0] + 4, host.source.recordings));
        } finally { finish(host); }
    }

    @Test public void repeatedMountAndRemovalReturnSubscriptionsAndBudgetToBaseline() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            long[] baseline = new long[1];
            main(() -> baseline[0] = host.session.budget().pixels());
            for (int cycle = 0; cycle < 16; cycle++) {
                GlassLayout[] added = new GlassLayout[1];
                main(() -> {
                    added[0] = new GlassLayout(host, host.session, host.source,
                        new GlassAppearance(false, 0xFF000000, 0xFF0000FF));
                    host.root.addView(added[0], host.positioned(72, 48, 12, 50));
                });
                await(() -> added[0].material().isMaterialReady());
                main(() -> {
                    assertTrue(host.session.budget().pixels() > baseline[0]);
                    assertEquals(5, host.source.connections);
                    added[0].setPressed(true);
                    host.root.removeView(added[0]);
                    assertEquals(4, host.source.connections);
                    assertEquals(baseline[0], host.session.budget().pixels());
                    added[0].close();
                    assertEquals(MaterialStatus.CLOSED, added[0].material().status());
                });
            }
            frame(host.root);
            main(() -> {
                assertTrue(allReady(host));
                assertEquals(4, host.source.connections);
                assertEquals(baseline[0], host.session.budget().pixels());
            });
        } finally { finish(host); }
    }

    @Test public void nativeSelectionPreviewsCancelsAndCommitsOnce() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            for (int direction : new int[] {View.LAYOUT_DIRECTION_LTR, View.LAYOUT_DIRECTION_RTL}) {
                main(() -> { host.choices.setLayoutDirection(direction); host.choices.getChildAt(0).performClick(); });
                await(() -> host.choices.material.isMaterialReady() && !host.choices.material.motion.running());
                main(() -> {
                    MaterialTestActivity.Choices group = host.choices;
                    int before = group.commits;
                    touch(group, MotionEvent.ACTION_DOWN, 0, group.getHeight() / 2f);
                    touch(group, MotionEvent.ACTION_MOVE, 2, group.getHeight() / 2f);
                    assertTrue(group.material.isPreviewing()); assertEquals(0, group.material.selectedIndex());
                    touch(group, MotionEvent.ACTION_CANCEL, 2, group.getHeight() / 2f);
                    assertEquals(before, group.commits); assertEquals(0, group.material.selectedIndex());
                });
                await(() -> !host.choices.material.motion.running());
                main(() -> {
                    MaterialTestActivity.Choices group = host.choices; int before = group.commits;
                    touch(group, MotionEvent.ACTION_DOWN, 0, group.getHeight() / 2f);
                    touch(group, MotionEvent.ACTION_MOVE, 1, group.getHeight() / 2f);
                    touch(group, MotionEvent.ACTION_UP, 2, -group.getHeight());
                    assertEquals(2, group.material.selectedIndex()); assertEquals(before + 1, group.commits);
                    assertTrue(group.getChildAt(2).isSelected());
                });
                await(() -> !host.choices.material.motion.running());
            }
        } finally { finish(host); }
    }

    @Test public void handingADragToAnotherFingerDoesNotJumpOrCommitTwice() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            main(() -> {
                MaterialTestActivity.Choices group = host.choices;
                long down = SystemClock.uptimeMillis();
                fingerEvent(group, down, MotionEvent.ACTION_DOWN, 0, -1);
                fingerEvent(group, down, MotionEvent.ACTION_MOVE, 1, -1);
                fingerEvent(group, down, MotionEvent.ACTION_MOVE, 1, -1);
                assertEquals(1, group.material.previewTargetIndex());
                fingerEvent(group, down, MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), 1, 0);
                fingerEvent(group, down, MotionEvent.ACTION_POINTER_UP, 1, 0);
                fingerEvent(group, down, MotionEvent.ACTION_MOVE, -1, 0);
                assertEquals(1, group.material.previewTargetIndex());
                assertEquals(0, group.commits);
                fingerEvent(group, down, MotionEvent.ACTION_UP, -1, 1);
                assertEquals(2, group.material.selectedIndex());
                assertEquals(1, group.commits);
                assertFalse(group.material.isPreviewing());
            });
        } finally { finish(host); }
    }

    // Each argument gives a finger's current slot. A negative slot means the finger is absent.
    private static void fingerEvent(MaterialTestActivity.Choices group, long down, int action, int first, int second) {
        int count = first >= 0 && second >= 0 ? 2 : 1;
        MotionEvent.PointerProperties[] ids = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] positions = new MotionEvent.PointerCoords[count];
        for (int i = 0; i < count; i++) {
            int id = first < 0 ? 1 : i;
            View item = group.getChildAt(id == 0 ? first : second);
            ids[i] = new MotionEvent.PointerProperties();
            ids[i].id = id; ids[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            positions[i] = new MotionEvent.PointerCoords();
            positions[i].x = item.getLeft() + item.getWidth() / 2f; positions[i].y = group.getHeight() / 2f;
        }
        MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, count, ids, positions,
            0, 0, 1, 1, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0);
        try { group.dispatchTouchEvent(event); }
        finally { event.recycle(); }
    }

    @Test public void dragCanRestartFromTheCommittedItemDuringRebound() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            MaterialTestActivity.Choices group = host.choices;
            for (int direction : new int[] {View.LAYOUT_DIRECTION_LTR, View.LAYOUT_DIRECTION_RTL}) {
                main(() -> { group.setLayoutDirection(direction); group.getChildAt(0).performClick(); });
                await(() -> group.material.isMaterialReady() && !group.material.motion.running());
                main(() -> {
                    float y = group.getHeight() / 2f;
                    touch(group, MotionEvent.ACTION_DOWN, 0, y);
                    touch(group, MotionEvent.ACTION_MOVE, 1, y);
                    touch(group, MotionEvent.ACTION_MOVE, 2, y);
                });
                await(() -> group.material.previewTargetIndex() == 2 && !group.material.motion.running());
                main(() -> {
                    int before = group.commits;
                    float y = group.getHeight() / 2f;
                    touch(group, MotionEvent.ACTION_CANCEL, 2, y);
                    assertEquals(0, group.material.selectedIndex());
                    assertFalse(group.material.isPreviewing());
                    // Restart before the first rebound frame, with the lens still over the last item.
                    touch(group, MotionEvent.ACTION_DOWN, 0, y);
                    assertTrue(group.material.isPreviewing());
                    touch(group, MotionEvent.ACTION_MOVE, 1, y);
                    touch(group, MotionEvent.ACTION_UP, 2, y);
                    assertEquals(2, group.material.selectedIndex());
                    assertEquals(before + 1, group.commits);
                });
            }
        } finally { finish(host); }
    }

    @Test public void releasePoliciesUseFinalPointerAndUnscaledLayoutInBothDirections() throws Exception {
        MaterialTestActivity host = start();
        try {
            MaterialTestActivity.Choices group = host.choices;
            awaitReady(host);
            for (int direction : new int[] {View.LAYOUT_DIRECTION_LTR, View.LAYOUT_DIRECTION_RTL}) {
                main(() -> { group.setLayoutDirection(direction); group.getChildAt(0).performClick(); });
                await(() -> group.material.isMaterialReady() && !group.material.motion.running());
                main(() -> {
                    GlassSelection binding = group.material;
                    View first = group.getChildAt(0), second = group.getChildAt(1);
                    float y = group.getHeight() / 2f;
                    int before = group.commits;
                    binding.setDragReleasePolicy(GlassSelection.DragReleasePolicy.INSIDE);
                    for (float outside : new float[] {-1, group.getHeight()}) {
                        touch(group, MotionEvent.ACTION_DOWN, 0, y);
                        touch(group, MotionEvent.ACTION_MOVE, 1, y);
                        touch(group, MotionEvent.ACTION_UP, 1, outside);
                    }
                    touch(group, MotionEvent.ACTION_DOWN, 0, y);
                    touch(group, MotionEvent.ACTION_MOVE, 1, y);
                    touchAt(group, MotionEvent.ACTION_UP, direction == View.LAYOUT_DIRECTION_RTL ? -1 : group.getWidth(), y);
                    assertEquals(before, group.commits);
                    assertFalse(binding.isPreviewing());

                    touch(group, MotionEvent.ACTION_DOWN, 0, y);
                    touch(group, MotionEvent.ACTION_MOVE, 1, y);
                    touch(group, MotionEvent.ACTION_MOVE, 1, -y);
                    assertTrue(binding.isPreviewing());
                    assertEquals(1, binding.previewTargetIndex());
                    binding.setDragReleasePolicy(GlassSelection.DragReleasePolicy.INSIDE);
                    touch(group, MotionEvent.ACTION_UP, 1, 0);
                    assertEquals(1, binding.selectedIndex());
                    assertEquals(before + 1, group.commits);

                    touch(group, MotionEvent.ACTION_DOWN, 1, y);
                    touch(group, MotionEvent.ACTION_MOVE, 2, y);
                    binding.setDragReleasePolicy(GlassSelection.DragReleasePolicy.HIT_ITEM);
                    assertFalse(binding.isPreviewing());
                    touch(group, MotionEvent.ACTION_UP, 2, y);
                    touch(group, MotionEvent.ACTION_DOWN, 1, y);
                    touch(group, MotionEvent.ACTION_MOVE, 2, y);
                    touch(group, MotionEvent.ACTION_UP, 2, first.getBottom());
                    first.setEnabled(false);
                    touch(group, MotionEvent.ACTION_DOWN, 1, y);
                    touch(group, MotionEvent.ACTION_MOVE, 0, y);
                    touch(group, MotionEvent.ACTION_UP, 0, y);
                    first.setEnabled(true);
                    assertEquals(before + 1, group.commits);
                    assertEquals(1, binding.selectedIndex());

                    // Cross the item edge without moving the preview by half a slot.
                    boolean rtl = direction == View.LAYOUT_DIRECTION_RTL;
                    float edge = rtl ? second.getRight() : second.getLeft();
                    float offset = second.getWidth() * (rtl ? -.18f : .18f);
                    touchAt(group, MotionEvent.ACTION_DOWN, edge + offset, y);
                    touchAt(group, MotionEvent.ACTION_MOVE, edge - offset, y);
                    touchAt(group, MotionEvent.ACTION_MOVE, edge - offset, y);
                    assertEquals(1, binding.previewTargetIndex());
                    touchAt(group, MotionEvent.ACTION_UP, edge - offset, first.getTop());
                    assertEquals(0, binding.selectedIndex());
                    assertEquals(before + 2, group.commits);
                });
            }
        } finally { finish(host); }
    }

    @Test public void resolvingTheSameLayoutDirectionKeepsSelectionInputLive() throws Exception {
        MaterialTestActivity host = start();
        try {
            MaterialTestActivity.Choices group = host.choices;
            awaitReady(host);
            for (int direction : new int[] {View.LAYOUT_DIRECTION_LTR, View.LAYOUT_DIRECTION_RTL}) {
                main(() -> { group.setLayoutDirection(direction); group.getChildAt(0).performClick(); });
                await(() -> group.material.isMaterialReady() && !group.material.motion.running());
                main(() -> {
                    float y = group.getHeight() / 2f;
                    int before = group.commits;
                    touch(group, MotionEvent.ACTION_DOWN, 0, y);
                    touch(group, MotionEvent.ACTION_MOVE, 1, y);
                    touch(group, MotionEvent.ACTION_UP, 2, y);
                    assertEquals(2, group.material.selectedIndex());
                    // A framework can resolve RTL again while measuring the newly selected page.
                    group.onRtlPropertiesChanged(direction);
                    assertTrue("Repeated resolution must not drop the next down", group.material.isMaterialReady());
                    touch(group, MotionEvent.ACTION_DOWN, 2, y);
                    touch(group, MotionEvent.ACTION_MOVE, 1, y);
                    group.onRtlPropertiesChanged(direction);
                    assertTrue(group.material.isPreviewing());
                    touch(group, MotionEvent.ACTION_UP, 0, y);
                    assertEquals(0, group.material.selectedIndex());
                    assertEquals(before + 2, group.commits);

                    touch(group, MotionEvent.ACTION_DOWN, 0, y);
                    touch(group, MotionEvent.ACTION_MOVE, 1, y);
                    assertTrue(group.material.isPreviewing());
                    int opposite = direction == View.LAYOUT_DIRECTION_LTR ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR;
                    group.setLayoutDirection(opposite);
                    group.onRtlPropertiesChanged(opposite);
                    assertFalse(group.material.isPreviewing());
                    assertEquals(before + 2, group.commits);
                    assertEquals(0, group.material.selectedIndex());
                });
            }
            await(() -> group.material.isMaterialReady());
        } finally { finish(host); }
    }

    @Test public void softwareFallbackAndRecursiveSourcesCannotReportRendered() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            main(() -> {
                Bitmap image = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
                try {
                    assertFalse(host.pill.material().draw(new Canvas(image)));
                    assertEquals(MaterialStatus.UNSUPPORTED, host.pill.material().status());
                } finally { image.recycle(); }
                BackdropSource.Connection cycle = new ViewBackdrop(host.root, host.getWindow(), 0).connect(host.pill, () -> { });
                try { assertEquals(BackdropSource.Availability.UNSUPPORTED, cycle.availability()); }
                finally { cycle.close(); }
                host.session.close();
                assertEquals(0, host.source.connections); assertEquals(0, host.session.budget().pixels());
                assertEquals(MaterialStatus.CLOSED, host.pill.material().status());
            });
        } finally { finish(host); }
    }

    @Test public void verticalDragDisabledChoicesAndReflowKeepNativeAuthority() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            main(() -> {
                MaterialTestActivity.Choices group = host.choices;
                touch(group, MotionEvent.ACTION_DOWN, 0, group.getHeight() / 2f);
                touch(group, MotionEvent.ACTION_MOVE, 0, group.getHeight() * 2);
                assertFalse(group.material.isPreviewing()); assertEquals(0, group.commits);
                touch(group, MotionEvent.ACTION_CANCEL, 0, group.getHeight() * 2);
            });
            await(() -> !host.choices.material.motion.running());
            main(() -> {
                MaterialTestActivity.Choices group = host.choices; group.getChildAt(2).setEnabled(false);
                touch(group, MotionEvent.ACTION_DOWN, 0, group.getHeight() / 2f);
                touch(group, MotionEvent.ACTION_MOVE, 1, group.getHeight() / 2f);
                touch(group, MotionEvent.ACTION_UP, 2, group.getHeight() / 2f);
                assertEquals(0, group.material.selectedIndex()); assertEquals(0, group.commits);
                group.getChildAt(2).setEnabled(true);
                for (int index = 0; index < group.getChildCount(); index++) {
                    group.getChildAt(index).setLayoutParams(new android.widget.LinearLayout.LayoutParams(-1, host.dp(48)));
                }
                group.setOrientation(android.widget.LinearLayout.VERTICAL);
                group.setLayoutParams(host.positioned(300, 160, 24, 330));
            });
            await(() -> host.choices.material.status() == MaterialStatus.UNSUPPORTED);
            main(() -> {
                assertEquals(GlassSession.State.AVAILABLE, host.session.state());
                host.choices.getChildAt(1).performClick();
                assertEquals(1, host.choices.material.selectedIndex()); assertEquals(1, host.choices.commits);
                assertTrue(host.pill.material().isMaterialReady());
            });
        } finally { finish(host); }
    }

    @Test public void disablingDuringADragCannotCommitOrLeaveAPreview() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            main(() -> {
                MaterialTestActivity.Choices group = host.choices;
                float y = group.getHeight() / 2f;
                touch(group, MotionEvent.ACTION_DOWN, 0, y);
                touch(group, MotionEvent.ACTION_MOVE, 1, y);
                assertTrue(group.material.isPreviewing());
                group.setEnabled(false);
                touch(group, MotionEvent.ACTION_UP, 2, y);
                assertEquals(0, group.commits);
                assertEquals(0, group.material.selectedIndex());
                assertFalse(group.material.isPreviewing());
            });
        } finally { finish(host); }
    }

    @Test public void holdingASettledSurfaceKeepsOverflowWithoutRerecordingItsBackdrop() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            main(() -> host.pill.material().setOverflow(host.root, host.root));
            awaitReady(host); frame(host.pill);
            int[] recorded = new int[1];
            main(() -> {
                recorded[0] = host.source.recordings;
                host.pill.drawableHotspotChanged(24, 20);
                host.pill.setPressed(true);
            });
            await(() -> host.pill.material().motion.progress() == 1 && !host.pill.material().motion.running());
            frame(host.pill);
            main(() -> {
                assertTrue(host.pill.material().marginX > 0);
                assertEquals(recorded[0], host.source.recordings);
                host.pill.setPressed(false);
            });
            await(() -> !host.pill.material().motion.running());
            frame(host.pill);
            main(() -> assertEquals(0, host.pill.material().marginX));
        } finally { finish(host); }
    }

    @Test public void nonOverlappingAndHiddenBackdropsCannotReportLivePixels() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            main(() -> host.background.setClipBounds(new android.graphics.Rect(0, 0, host.dp(70), host.background.getHeight())));
            frame(host.root); frame(host.root);
            main(() -> {
                assertTrue(host.pill.material().isMaterialReady());
                assertEquals(MaterialStatus.NOT_READY, host.circle.material().status());
                host.background.setClipBounds(null);
            });
            awaitReady(host);
            main(() -> host.background.setVisibility(View.INVISIBLE));
            frame(host.root); frame(host.root);
            main(() -> {
                assertEquals(MaterialStatus.NOT_READY, host.pill.material().status());
                host.background.setVisibility(View.VISIBLE);
            });
            awaitReady(host);
        } finally { finish(host); }
    }

    static void awaitReady(MaterialTestActivity host) throws Exception {
        try { await(() -> allReady(host)); }
        catch (AssertionError failure) {
            main(() -> {
                String detail = "session=" + host.session.state() + ", failure=" + host.session.failure()
                    + ", cause=" + host.session.failureCause() + ", connections=" + host.source.connections
                    + ", budget=" + host.session.budget().pixels() + ", statuses=" + host.pill.material().status()
                    + "," + host.circle.material().status() + "," + host.rectangle.material().status() + "," + host.choices.material.status();
                throw new AssertionError(detail, host.session.failureCause());
            });
        }
    }
    static boolean allReady(MaterialTestActivity host) {
        return host.pill.material().isMaterialReady() && host.circle.material().isMaterialReady()
            && host.rectangle.material().isMaterialReady() && host.choices.material.isMaterialReady();
    }
    static MaterialTestActivity start() {
        return TestWindow.launch(MaterialTestActivity.class);
    }
    static void finish(MaterialTestActivity host) { main(host::finish); InstrumentationRegistry.getInstrumentation().waitForIdleSync(); }
    static void main(Runnable action) { InstrumentationRegistry.getInstrumentation().runOnMainSync(action); }
    static void await(BooleanSupplier condition) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 6000; boolean[] ready = new boolean[1];
        do { main(() -> ready[0] = condition.getAsBoolean()); if (ready[0]) return; Thread.sleep(20); } while (SystemClock.uptimeMillis() < deadline);
        fail("Native material condition did not become true");
    }
    static void frame(View view) throws Exception {
        CountDownLatch committed = new CountDownLatch(1);
        main(() -> { view.getViewTreeObserver().registerFrameCommitCallback(committed::countDown); view.invalidate(); });
        assertTrue(committed.await(5, TimeUnit.SECONDS));
    }
    private static void touch(MaterialTestActivity.Choices group, int action, int index, float y) {
        View child = group.getChildAt(index);
        touchAt(group, action, child.getLeft() + child.getWidth() / 2f, y);
    }

    private static void touchAt(MaterialTestActivity.Choices group, int action, float x, float y) {
        long now = SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(now, now, action, x, y, 0);
        try { group.dispatchTouchEvent(event); }
        finally { event.recycle(); }
    }
}

package com.sandrox.fluvetro.controls;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.TextureView;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.View;
import android.widget.LinearLayout;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.sandrox.fluvetro.testing.TestWindow;
import com.sandrox.fluvetro.GlassSession;
import com.sandrox.fluvetro.RecordingBudget;
import com.sandrox.fluvetro.SurfaceBackdrop;
import com.sandrox.fluvetro.MaterialStatus;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static com.sandrox.fluvetro.controls.ControlsActivity.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 33)
public final class ControlIntegrationTest {
    private ControlsActivity host;
    @Before public void start() throws Exception {
        host = TestWindow.launch(ControlsActivity.class);
        ready();
    }
    @After public void finish() { if (host != null) main(host::finish); }
    private void ready() throws Exception {
        await(() -> host.surface.status() == MaterialStatus.RENDERED && host.choices.status() == MaterialStatus.RENDERED);
    }

    @Test public void nativeAndAdaptedSurfacePixelsMatchAndReactToChildInvalidation() throws Exception {
        for (boolean dark : new boolean[] {false, true}) {
            main(() -> {
                host.reference.setVisibility(View.GONE);
                host.surface.configure("{" + APPEARANCE.replace("false", Boolean.toString(dark)) + "}");
                host.surface.setVisibility(View.VISIBLE);
            });
            ready(); int[] adapted = pixels(host.surface);
            main(() -> {
                host.surface.setVisibility(View.GONE);
                host.reference.material().setAppearance(new com.sandrox.fluvetro.GlassAppearance(dark, 0xFF102040, 0xFF005BCD));
                host.reference.setVisibility(View.VISIBLE);
            });
            await(() -> host.reference.material().isMaterialReady());
            assertArrayEquals(adapted, pixels(host.reference));
        }
        main(() -> { host.reference.setVisibility(View.GONE); host.surface.setVisibility(View.VISIBLE); });
        ready(); int[] before = pixels(host.surface);
        main(() -> host.band.setBackgroundColor(0xFF35B965));
        assertFalse("An invalidated native descendant must update the optical recording", Arrays.equals(before, pixels(host.surface)));
    }

    @Test public void missingDuplicateReplacedAndReattachedSourcesHaveDistinctOutcomes() throws Exception {
        assertTrue(GlassSource.isValidName("a.b_c-9"));
        assertFalse(GlassSource.isValidName(null));
        assertFalse(GlassSource.isValidName("invalid name"));
        assertFalse(GlassSource.isValidName(""));
        GlassSource[] second = new GlassSource[1];
        main(() -> second[0] = new GlassSource(host.background, "scene"));
        await(() -> host.surface.status() == MaterialStatus.UNSUPPORTED && host.choices.status() == MaterialStatus.UNSUPPORTED);
        main(() -> { host.background.removeView(host.marker); second[0].close(); });
        await(() -> host.surface.status() == MaterialStatus.NOT_READY);
        main(() -> host.background.addView(host.marker)); ready();
        main(() -> host.surface.setPresented(false));
        await(() -> host.surface.status() == MaterialStatus.DISABLED && host.choices.status() == MaterialStatus.RENDERED);
        main(() -> host.surface.setPresented(true)); ready();
        main(() -> {
            GlassSession shared = WindowBindings.forView(host.root).session;
            assertTrue(shared.budget().pixels() > 0);
            shared.fail(GlassSession.Failure.RENDERING);
            assertEquals(MaterialStatus.FAILED, host.surface.status());
            assertEquals(MaterialStatus.FAILED, host.choices.status());
            assertEquals(0, shared.budget().pixels());
            host.root.removeView(host.surface); host.surface.close();
            host.surface = host.add(ACTION, 160, 54, 80);
            assertEquals(MaterialStatus.FAILED, host.surface.status());
        });
    }

    @Test public void textureSamplingIsAnExplicitPerControlChoice() throws Exception {
        TextureView[] texture = new TextureView[1];
        main(() -> {
            texture[0] = new TextureView(host);
            host.background.addView(texture[0], host.bounds(340, 300, 0, 0));
        });
        await(() -> texture[0].isAvailable() && host.surface.status() == MaterialStatus.UNSUPPORTED);
        main(() -> {
            Canvas canvas = texture[0].lockCanvas(null);
            assertNotNull(canvas);
            try { canvas.drawColor(Color.GREEN); }
            finally { texture[0].unlockCanvasAndPost(canvas); }
            host.surface.configure("{" + APPEARANCE + ",\"allowTextures\":true,\"priority\":\"high\"}");
        });
        await(() -> host.surface.status() == MaterialStatus.RENDERED
            && host.choices.status() == MaterialStatus.UNSUPPORTED);
        int[] image = pixels(host.surface);
        int center = image[image.length / 2 + host.surface.getWidth() / 2];
        assertTrue(Color.green(center) > Color.red(center));
        main(() -> {
            host.surface.configure(ACTION);
            host.surface.configure("{" + APPEARANCE + ",\"priority\":\"highest\"}");
            host.surface.configure("{" + APPEARANCE + ",\"allowTextures\":1}");
            assertEquals(2, Collections.frequency(host.events, "error:-1:INVALID_CONFIGURATION"));
            assertEquals("Action", host.surface.getContentDescription());
        });
        await(() -> host.surface.status() == MaterialStatus.UNSUPPORTED);
        main(() -> host.background.removeView(texture[0]));
        ready();
    }

    @Test public void waitingControlKeepsNativeClicksAndRecoversInTheSameWindow() throws Exception {
        Object reservation = new Object();
        main(() -> {
            host.surface.setPresented(false);
            RecordingBudget budget = WindowBindings.forView(host.root).session.budget();
            assertTrue(budget.reserve(reservation, 200_000, budget.pixelLimit() - budget.pixels(), 400, 500));
            host.surface.configure(ACTION.replace("\"label\"", "\"priority\":\"low\",\"label\""));
            host.surface.setPresented(true);
        });
        await(() -> host.surface.status() == MaterialStatus.BUDGET_EXCEEDED);
        main(() -> {
            host.surface.performClick();
            assertTrue(host.events.contains("press:-1:BUDGET_EXCEEDED"));
            host.surface.configure(ACTION.replace("\"label\"", "\"priority\":\"high\",\"label\""));
        });
        await(() -> host.surface.status() == MaterialStatus.RENDERED
            && host.choices.status() == MaterialStatus.BUDGET_EXCEEDED);
        main(() -> WindowBindings.forView(host.root).session.budget().release(reservation));
        ready();
    }

    @Test public void lateProviderFailureIsReportedWithoutLosingNativeInput() throws Exception {
        main(() -> host.surface.configure(ACTION.replace("scene", "late")));
        await(() -> host.surface.status() == MaterialStatus.NOT_READY);
        main(() -> {
            RuntimeException reason = new IllegalStateException("Provider was closed");
            try (GlassSource source = new GlassSource(host.background, "late", (target, changed) -> {
                throw reason;
            })) {
                source.invalidate();
                GlassSession session = WindowBindings.forView(host.surface).session;
                assertEquals(GlassSession.Failure.INITIALIZATION, session.failure());
                assertSame(reason, session.failureCause());
                assertEquals(MaterialStatus.FAILED, host.choices.status());
                assertEquals(0L, session.budget().pixels());
                host.surface.performClick();
                assertTrue(host.events.contains("press:-1:FAILED"));
            }
        });
    }

    @Test public void namedNativeProviderCarriesAsyncPreparationThroughFrameworkBindings() throws Exception {
        android.view.SurfaceView[] video = new android.view.SurfaceView[1];
        SurfaceBackdrop[] feed = new SurfaceBackdrop[1];
        GlassSource[] registration = new GlassSource[1];
        main(() -> {
            video[0] = new android.view.SurfaceView(host);
            host.root.addView(video[0], 0, host.bounds(340, 300, 0, 0));
            feed[0] = new SurfaceBackdrop(video[0], host.getWindow(), Color.WHITE);
            registration[0] = new GlassSource(video[0], "settled", feed[0]);
            host.surface.configure("{" + APPEARANCE.replace("scene", "settled") + "}");
        });
        try {
            await(() -> video[0].getHolder().getSurface().isValid() && host.surface.status() == MaterialStatus.NOT_READY);
            main(() -> {
                Canvas canvas = video[0].getHolder().lockCanvas();
                assertNotNull(canvas);
                try { canvas.drawColor(Color.GREEN); }
                finally { video[0].getHolder().unlockCanvasAndPost(canvas); }
                feed[0].frameAvailable();
            });
            ready();
            int[] image = pixels(host.surface);
            int center = image[image.length / 2 + host.surface.getWidth() / 2];
            assertTrue(Color.green(center) > Color.red(center));
            main(() -> feed[0].beginUpdate());
            await(() -> host.surface.status() == MaterialStatus.NOT_READY);
        } finally {
            main(() -> { registration[0].close(); feed[0].close(); });
        }
    }

    @Test public void nativeInputCommitsOnceAndInvalidConfigurationIsAtomic() throws Exception {
        main(() -> {
            host.surface.performClick();
            assertTrue(host.events.contains("press:-1:RENDERED"));
            host.surface.configure("{" + APPEARANCE + ",\"blur\":10}");
            assertTrue(host.events.contains("error:-1:INVALID_CONFIGURATION"));
            assertEquals("Action", host.surface.getContentDescription());
            host.choices.configure("{" + APPEARANCE + ",\"items\":[\"One\"],\"selected\":0}");
            assertTrue(host.events.contains("error:0:INVALID_CONFIGURATION")); assertEquals(3, host.choices.getChildCount());
            touch(MotionEvent.ACTION_DOWN, 0); touch(MotionEvent.ACTION_MOVE, 2);
            assertTrue(host.choices.getChildAt(0).isSelected()); touch(MotionEvent.ACTION_CANCEL, 2);
            assertTrue(host.choices.getChildAt(0).isSelected());
        });
        frame();
        main(() -> {
            touch(MotionEvent.ACTION_DOWN, 0); touch(MotionEvent.ACTION_MOVE, 1); touch(MotionEvent.ACTION_UP, 2);
            assertTrue(host.choices.getChildAt(2).isSelected());
            assertEquals(1, Collections.frequency(host.events, "change:2:RENDERED"));
            host.choices.configure(SELECTOR);
            assertTrue(host.choices.getChildAt(0).isSelected());
            host.choices.configure(SELECTOR.replace("\"Two\"", "{\"text\":\"Two\",\"enabled\":false}"));
            host.choices.getChildAt(1).performClick();
            assertTrue(host.choices.getChildAt(0).isSelected());
        });
    }

    @Test public void changingReleasePolicyPreservesChildrenAndRejectsInvalidSnapshots() throws Exception {
        String inside = "{\"dragReleasePolicy\":\"inside\"," + SELECTOR.substring(1);
        main(() -> {
            View original = host.choices.getChildAt(0);
            host.choices.configure(inside);
            for (String value : new String[] {"true", "null", "\"hititem\""}) {
                host.choices.configure("{\"dragReleasePolicy\":" + value + "," + SELECTOR.substring(1));
            }
            host.choices.configure("{\"dragReleasePolicy\":\"preview\"," + ACTION.substring(1));
            assertEquals(4, Collections.frequency(host.events, "error:0:INVALID_CONFIGURATION"));
            touch(MotionEvent.ACTION_DOWN, 0);
            touch(MotionEvent.ACTION_MOVE, 1);
            touch(MotionEvent.ACTION_UP, 1, -1);
            assertTrue(original.isSelected());
            touch(MotionEvent.ACTION_DOWN, 0);
            touch(MotionEvent.ACTION_MOVE, 1);
            host.choices.configure(inside.replace("inside", "hitItem"));
            touch(MotionEvent.ACTION_UP, 1);
            assertTrue(original.isSelected());
            assertSame(original, host.choices.getChildAt(0));
        });
        frame();
        main(() -> {
            touch(MotionEvent.ACTION_DOWN, 0);
            touch(MotionEvent.ACTION_MOVE, 1);
            touch(MotionEvent.ACTION_UP, 1, 1);
            assertTrue(host.choices.getChildAt(0).isSelected());
            host.choices.configure(inside);
            touch(MotionEvent.ACTION_DOWN, 0);
            touch(MotionEvent.ACTION_MOVE, 1);
            touch(MotionEvent.ACTION_UP, 1, 1);
            assertEquals(1, Collections.frequency(host.events, "change:1:RENDERED"));
            host.choices.configure(SELECTOR);
            touch(MotionEvent.ACTION_DOWN, 0);
            touch(MotionEvent.ACTION_MOVE, 2);
            touch(MotionEvent.ACTION_UP, 2, -1);
            assertEquals(1, Collections.frequency(host.events, "change:2:RENDERED"));
        });
    }

    @Test public void groupDisableDimsSelectedAndUnselectedLabelsAndRestoresOnResume() throws Exception {
        main(() -> {
            host.choices.configure(SELECTOR);
            android.widget.Button selected = (android.widget.Button) host.choices.getChildAt(0);
            android.widget.Button other = (android.widget.Button) host.choices.getChildAt(1);
            int selectedColor = selected.getCurrentTextColor(), otherColor = other.getCurrentTextColor();
            host.choices.configure("{\"enabled\":false," + SELECTOR.substring(1));
            assertEquals(MaterialStatus.DISABLED, host.choices.status());
            assertTrue(Color.alpha(selected.getCurrentTextColor()) < Color.alpha(selectedColor));
            assertTrue(Color.alpha(other.getCurrentTextColor()) < Color.alpha(otherColor));
            host.choices.configure(SELECTOR);
            host.choices.setPresented(false);
            assertTrue(Color.alpha(selected.getCurrentTextColor()) < Color.alpha(selectedColor));
            host.choices.setPresented(true);
            assertEquals(selectedColor, selected.getCurrentTextColor());
            assertEquals(otherColor, other.getCurrentTextColor());
        });
    }

    @Test public void disabledChoicesDimTheirTextAndIconInGlassAndFallback() throws Exception {
        String enabled = SELECTOR.replace("\"Two\"", "{\"text\":\"Two\",\"icon\":\"control_icon\"}");
        String disabled = enabled.replace("\"text\":\"Two\"", "\"text\":\"Two\",\"enabled\":false");
        for (MaterialStatus mode : new MaterialStatus[] { MaterialStatus.RENDERED, MaterialStatus.NOT_READY }) {
            main(() -> {
                if (mode == MaterialStatus.NOT_READY) host.background.removeView(host.marker);
                host.choices.configure(enabled);
            });
            await(() -> host.choices.status() == mode);
            View label = host.choices.getChildAt(1);
            int[] normal = pixels(label);
            main(() -> host.choices.configure(disabled));
            int[] dimmed = pixels(label);
            main(() -> {
                assertEquals(mode, host.choices.status());
                assertFalse(label.isEnabled());
                label.performClick();
                assertTrue(host.choices.getChildAt(0).isSelected());
                android.widget.Button button = (android.widget.Button) label;
                int alpha = Color.alpha(button.getCurrentTextColor());
                assertTrue("Disabled text should remain visible at reduced opacity", alpha > 0 && alpha < 255);
                Rect icon = button.getCompoundDrawables()[1].getBounds();
                int center = icon.centerY() * label.getWidth() + label.getWidth() / 2;
                assertNotEquals("The disabled icon must change in the window", normal[center], dimmed[center]);
                int text = icon.bottom * label.getWidth();
                assertFalse("The label must change below the icon", Arrays.equals(
                    Arrays.copyOfRange(normal, text, normal.length), Arrays.copyOfRange(dimmed, text, dimmed.length)));
                host.choices.configure(enabled);
            });
            assertArrayEquals("Re-enabling restores the original pixels", normal, pixels(label));
        }
    }

    @Test public void clearingAnAttachedControlReportsWithdrawalOnceAndAllowsReconfiguration() throws Exception {
        await(() -> host.events.contains("status:-1:RENDERED"));
        main(() -> {
            host.events.clear();
            host.surface.clear();
            host.surface.clear();
            assertEquals(MaterialStatus.NOT_READY, host.surface.status());
        });
        frame();
        main(() -> {
            assertEquals(1, Collections.frequency(host.events, "status:-1:NOT_READY"));
            assertFalse(host.events.contains("status:-1:RENDERED"));
            host.surface.configure(ACTION);
        });
        await(() -> host.events.contains("status:-1:RENDERED"));
        main(() -> {
            host.events.clear();
            host.surface.clear();
            host.surface.close();
        });
        frame();
        main(() -> assertTrue("A closed control must not send a pending status", host.events.isEmpty()));
    }

    @Test public void clearingDuringLayoutCannotForwardAnOldHeightToTheNextConfiguration() throws Exception {
        main(() -> {
            host.events.clear();
            GlassControl control = host.choices;
            int w = View.MeasureSpec.makeMeasureSpec(control.getWidth(), View.MeasureSpec.EXACTLY);
            int h = View.MeasureSpec.makeMeasureSpec(control.getHeight(), View.MeasureSpec.EXACTLY);
            String larger = SELECTOR.replace("\"selected\"", "\"textSize\":18,\"selected\"");
            control.configure(larger);
            control.measure(w, h);
            control.clear();
            control.configure(larger.replace("\"selected\":0", "\"selected\":1"));
            control.measure(w, h);
        });
        frame();
        main(() -> {
            int layouts = 0;
            for (String event : host.events) {
                if (event.startsWith("layout:")) {
                    assertTrue(event, event.startsWith("layout:1:"));
                    layouts++;
                }
            }
            assertEquals("The old binding must not report the new binding's height", 1, layouts);
        });
    }

    @Test public void disabledSelectionKeepsItsStateAndDoesNotTrapOtherChoices() throws Exception {
        for (boolean dark : new boolean[] {false, true}) {
            String config = SELECTOR.replace("\"dark\":false", "\"dark\":" + dark);
            String firstDisabled = config.replace("\"One\"", "{\"text\":\"One\",\"enabled\":false}");
            String allDisabled = firstDisabled.replace("\"Two\"", "{\"text\":\"Two\",\"enabled\":false}")
                .replace("\"Three\"", "{\"text\":\"Three\",\"enabled\":false}");
            main(() -> host.choices.configure(firstDisabled));
            frame();
            main(() -> {
                android.widget.Button first = (android.widget.Button) host.choices.getChildAt(0);
                android.view.accessibility.AccessibilityNodeInfo node = first.createAccessibilityNodeInfo();
                assertTrue(node.isSelected());
                assertFalse(node.isEnabled());
                assertTrue(Color.alpha(first.getCurrentTextColor()) < 255);
                host.choices.getChildAt(2).performClick();
                assertTrue(host.choices.getChildAt(2).isSelected());
                host.choices.configure(allDisabled);
                host.events.clear();
                for (int i = 0; i < 3; i++) {
                    View option = host.choices.getChildAt(i);
                    assertFalse(option.isEnabled());
                    option.performClick();
                }
                assertTrue(first.isSelected());
                assertTrue(host.events.isEmpty());
                host.choices.configure(config.replace("\"Two\"", "{\"text\":\"Two\",\"enabled\":false}"));
            });
            frame();
            main(() -> {
                touch(MotionEvent.ACTION_DOWN, 0);
                touch(MotionEvent.ACTION_MOVE, 1);
                touch(MotionEvent.ACTION_UP, 1);
                assertTrue(host.choices.getChildAt(0).isSelected());
                touch(MotionEvent.ACTION_DOWN, 0);
                touch(MotionEvent.ACTION_MOVE, 1);
                touch(MotionEvent.ACTION_UP, 2);
                assertTrue(host.choices.getChildAt(2).isSelected());
                assertEquals(1, Collections.frequency(host.events, "change:2:RENDERED"));
            });
        }
    }

    @Test public void hiddenControlsCancelPendingInputAndRecoverAfterRemount() throws Exception {
        main(() -> {
            touch(MotionEvent.ACTION_DOWN, 0); touch(MotionEvent.ACTION_MOVE, 2);
            host.choices.setPresented(false);
            assertFalse(host.choices.getChildAt(2).isEnabled());
            host.choices.getChildAt(2).performClick();
            host.choices.setPresented(true);
            touch(MotionEvent.ACTION_UP, 2);
            assertTrue(host.choices.getChildAt(0).isSelected());
            host.surface.configure(ACTION.replace("false", "false, \"active\":false"));
            assertFalse(host.surface.isEnabled());
            host.surface.performClick();
            host.surface.clear();
            assertFalse(host.surface.isClickable());
            assertEquals(0, host.surface.getChildCount());
            host.surface.configure(ACTION);
            host.marker.setSourceName("invalid name");
        });
        await(() -> host.surface.status() == MaterialStatus.NOT_READY);
        main(() -> host.marker.setSourceName("scene")); ready();
        main(() -> {
            assertFalse(host.events.contains("press:-1:DISABLED"));
            assertTrue(host.choices.getChildAt(2).isEnabled());
            assertTrue(host.choices.getChildAt(0).isSelected());
        });
    }

    @Test public void stackedContentCentersWithoutShrinkingNativeTargets() throws Exception {
        main(() -> host.choices.configure(SELECTOR.replace("\"One\"", "{\"text\":\"One\",\"icon\":\"control_icon\"}")));
        frame();
        main(() -> {
            android.widget.Button first = (android.widget.Button) host.choices.getChildAt(0);
            android.graphics.drawable.Drawable icon = first.getCompoundDrawables()[1];
            assertNotNull(icon);
            int spare = first.getHeight() - first.getLayout().getHeight() - icon.getIntrinsicHeight();
            assertTrue(spare > 0);
            assertEquals(spare / 2, icon.getBounds().top);
            assertEquals(host.choices.getHeight() - 2 * host.dp(4), first.getHeight());
        });
    }

    @Test public void frameworkLayoutCannotEraseTheInsetOfAConfiguredSelection() throws Exception {
        main(() -> {
            host.choices.setPadding(0, 0, 0, 0);
            host.choices.requestLayout();
        });
        frame();
        main(() -> {
            View first = host.choices.getChildAt(0);
            assertEquals(host.dp(4), first.getLeft());
            assertEquals(host.dp(4), first.getTop());
            assertEquals(host.choices.getHeight() - 2 * host.dp(4), first.getHeight());
            assertTrue(first.isSelected());
            assertEquals(MaterialStatus.RENDERED, host.choices.status());
        });
    }

    @Test public void reflowPreservesFullLabelsAndReturnsToEnhancedHorizontalLayout() throws Exception {
        main(() -> host.choices.configure(SELECTOR.replace("Two", "A much longer label for accessibility")));
        await(() -> host.choices.getOrientation() == LinearLayout.VERTICAL && host.choices.status() == MaterialStatus.UNSUPPORTED && host.height > 56);
        main(() -> {
            assertEquals("A much longer label for accessibility", ((android.widget.Button) host.choices.getChildAt(1)).getText().toString());
            host.choices.getChildAt(1).performClick();
            assertTrue(host.choices.getChildAt(1).isSelected());
            host.choices.configure(SELECTOR);
        });
        ready();
    }

    private void touch(int action, int index) {
        touch(action, index, host.choices.getHeight() / 2f);
    }
    private void touch(int action, int index, float y) {
        View child = host.choices.getChildAt(index); long now = SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(now, now, action, child.getLeft() + child.getWidth() / 2f, y, 0);
        try { host.choices.dispatchTouchEvent(event); } finally { event.recycle(); }
    }
    private static void main(Runnable action) { InstrumentationRegistry.getInstrumentation().runOnMainSync(action); }
    private void await(BooleanSupplier condition) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 5000; boolean[] ready = new boolean[1];
        do { main(() -> ready[0] = condition.getAsBoolean()); if (ready[0]) return; Thread.sleep(20); } while (SystemClock.uptimeMillis() < deadline);
        main(() -> fail("Expected window state, saw " + host.surface.status() + ", " + host.choices.status() + ", events=" + host.events));
    }
    private void frame() throws Exception {
        CountDownLatch committed = new CountDownLatch(1);
        main(() -> { host.root.getViewTreeObserver().registerFrameCommitCallback(committed::countDown); host.root.invalidate(); });
        assertTrue(committed.await(5, TimeUnit.SECONDS));
    }
    private int[] pixels(View view) throws Exception {
        frame();
        Bitmap[] image = new Bitmap[1]; CountDownLatch copied = new CountDownLatch(1); int[] result = {-1};
        main(() -> {
            int[] position = new int[2]; view.getLocationInWindow(position);
            Rect bounds = new Rect(position[0], position[1], position[0] + view.getWidth(), position[1] + view.getHeight());
            image[0] = Bitmap.createBitmap(bounds.width(), bounds.height(), Bitmap.Config.ARGB_8888);
            PixelCopy.request(host.getWindow(), bounds, image[0], code -> { result[0] = code; copied.countDown(); }, new Handler(Looper.getMainLooper()));
        });
        assertTrue(copied.await(5, TimeUnit.SECONDS));
        try {
            assertEquals(PixelCopy.SUCCESS, result[0]);
            int w = image[0].getWidth(), h = image[0].getHeight();
            int[] values = new int[w * h]; image[0].getPixels(values, 0, w, 0, 0, w, h); return values;
        } finally { image[0].recycle(); }
    }
}

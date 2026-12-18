package com.sandrox.fluvetro;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.RuntimeShader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.Gravity;
import android.view.WindowManager;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import static com.sandrox.fluvetro.MaterialLifecycleTest.*;
import static org.junit.Assert.*;

/** Actual window pixels, independent from source recording counters or shader fingerprints. */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 33)
public final class MaterialPixelsTest {
    @Test public void surfaceKeepsOriginalContentAndCompositesExplicitTint() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            main(() -> {
                host.pill.removeAllViews();
                host.pill.material().setAppearance(new GlassAppearance(false, Color.RED, Color.BLUE, Color.GREEN));
            });
            frame(host.root);
            assertEquals(Color.GREEN, centerPixel(host));
            main(() -> {
                View child = new View(host);
                child.setBackgroundColor(Color.BLUE);
                host.pill.addView(child, -1, -1);
            });
            frame(host.root);
            assertEquals(Color.RED, centerPixel(host));
            main(() -> host.pill.material().setPreserveContentColors(true));
            frame(host.root);
            assertEquals(Color.BLUE, centerPixel(host));
            main(() -> host.pill.material().setPreserveContentColors(false));
            frame(host.root);
            assertEquals(Color.RED, centerPixel(host));
        } finally { finish(host); }
    }

    private static int centerPixel(MaterialTestActivity host) throws Exception {
        int w = host.pill.getWidth(), h = host.pill.getHeight();
        return pixels(host, host.pill)[h / 2 * w + w / 2];
    }

    @Test public void liveSourceAndMovingSurfaceChangePixelsInBothAppearances() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            for (boolean dark : new boolean[] {false, true}) {
                main(() -> {
                    GlassAppearance appearance = new GlassAppearance(dark, dark ? Color.WHITE : Color.DKGRAY, 0xFF7654D5);
                    host.pill.material().setAppearance(appearance); host.choices.material.setAppearance(appearance);
                });
                frame(host.root);
                int[] still = pixels(host, host.pill), stillSelection = pixels(host, host.choices);
                frame(host.root);
                assertArrayEquals("A still surface must produce stable pixels", still, pixels(host, host.pill));
                assertArrayEquals("A still selection must produce stable pixels", stillSelection, pixels(host, host.choices));

                main(host::changeBackground); frame(host.root);
                int[] changed = pixels(host, host.pill);
                assertChanged(still, changed);
                assertChanged(stillSelection, pixels(host, host.choices));

                main(() -> host.pill.setTranslationX(host.pill.getTranslationX() + host.dp(9)));
                frame(host.root); frame(host.root);
                int[] moved = pixels(host, host.pill); assertChanged(changed, moved);

                main(() -> { host.changeBackground(); host.pill.setTranslationX(host.pill.getTranslationX() + host.dp(7)); });
                frame(host.root); frame(host.root);
                int[] both = pixels(host, host.pill); assertChanged(moved, both);

                main(() -> { host.pill.material().release(); host.pill.invalidate(); });
                await(() -> host.pill.material().isMaterialReady()); frame(host.root);
                assertArrayEquals("Recreating recordings must preserve the same static composition", both, pixels(host, host.pill));
            }
        } finally { finish(host); }
    }

    @Test public void clippedParentReplaysOnlyTheMissingShadowAtRest() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            // Changing clipChildren also clips the other surfaces' shadows.
            main(() -> {
                host.circle.setVisibility(View.INVISIBLE);
                host.rectangle.setVisibility(View.INVISIBLE);
                host.choices.setVisibility(View.INVISIBLE);
            });
            frame(host.root);
            int margin = host.dp(10);
            int[] reference = pixels(host, host.pill, margin);
            main(() -> { host.root.setClipChildren(true); host.pill.invalidate(); });
            frame(host.root);
            int[] clipped = pixels(host, host.pill, margin);
            assertChanged(reference, clipped);
            main(() -> host.pill.material().setOverflow(host.root, host.root));
            await(() -> host.pill.material().isMaterialReady()); frame(host.root);
            int[] restored = pixels(host, host.pill, margin);
            assertOverflowPixels(host.pill, margin, reference, clipped, restored);
            main(() -> host.pill.material().setOverflow(null, null));
            await(() -> host.pill.material().isMaterialReady()); frame(host.root);
            assertArrayEquals("Removing overflow must remove the shadow", clipped, pixels(host, host.pill, margin));
        } finally { finish(host); }
    }

    @Test public void heldSelectorReplaysTheFullShadowAtTheEdgeAndCenter() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            compareHeld(host, host.choices.material, 0, false);
            compareHeld(host, host.choices.material, 1, true);
            compareHeld(host, host.choices.material, 2, false);
        } finally { finish(host); }
    }

    @Test public void heldSurfacesReplayTheFullShadowForEveryShape() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            compareHeld(host, host.pill.material(), -1, false);
            compareHeld(host, host.circle.material(), -1, true);
            compareHeld(host, host.rectangle.material(), -1, false);
        } finally { finish(host); }
    }

    // Use the actual unclipped rendering as the reference, including pixels beyond the hit box.
    private static void compareHeld(MaterialTestActivity host, GlassMaterial material, int slot, boolean dark)
            throws Exception {
        View target = material.view;
        main(() -> {
            for (View view : new View[] {host.choices, host.pill, host.circle, host.rectangle}) {
                view.setVisibility(view == target ? View.VISIBLE : View.INVISIBLE);
            }
            material.setAppearance(new GlassAppearance(dark, dark ? Color.WHITE : Color.DKGRAY, 0xFF7654D5));
        });
        int margin = host.dp(20);
        int[] reference = heldPixels(host, material, slot, margin, WindowMode.UNCLIPPED);
        int[] clipped = heldPixels(host, material, slot, margin, WindowMode.CLIPPED);
        int[] restored = heldPixels(host, material, slot, margin, WindowMode.REPLAY);
        assertChanged(reference, clipped);
        assertOverflowPixels(target, margin, reference, clipped, restored);
    }

    private static void assertOverflowPixels(View target, int margin, int[] reference, int[] clipped, int[] restored) {
        int width = target.getWidth() + 2 * margin;
        int height = target.getHeight() + 2 * margin;
        assertEquals(reference.length, clipped.length);
        assertEquals(reference.length, restored.length);
        for (int i = 0; i < reference.length; i++) {
            int x = i % width, y = i / width;
            if (x >= margin && x < width - margin && y >= margin && y < height - margin) {
                assertEquals("Overflow changed the control", clipped[i], restored[i]);
                continue;
            }
            if (reference[i] == restored[i]) continue;
            // Separate clips can round an 8-bit channel of the blurred edge by one level.
            for (int channel = 0; channel < 32; channel += 8) {
                int expected = (reference[i] >>> channel) & 255;
                int actual = (restored[i] >>> channel) & 255;
                if (Math.abs(expected - actual) > 1) {
                    fail("Shadow differs outside the clip at (" + (x - margin) + ", " + (y - margin)
                        + ") expected " + Integer.toHexString(reference[i]) + ", clipped "
                        + Integer.toHexString(clipped[i]) + ", replayed " + Integer.toHexString(restored[i]));
                }
            }
        }
    }

    private enum WindowMode { UNCLIPPED, CLIPPED, REPLAY }

    private static int[] heldPixels(MaterialTestActivity host, GlassMaterial material, int slot, int margin,
                                    WindowMode mode) throws Exception {
        main(() -> {
            material.view.setPressed(false);
            host.root.setClipChildren(mode != WindowMode.UNCLIPPED);
            ViewGroup owner = mode == WindowMode.REPLAY ? host.root : null;
            material.setOverflow(owner, owner);
        });
        await(material::isMaterialReady);
        main(() -> {
            if (material instanceof GlassSelection) {
                SelectionMotion motion = (SelectionMotion) material.motion;
                motion.hold(material.getHeight() / material.density);
                motion.position.snap(slot);
                pose((GlassSelection) material, 1);
            } else {
                material.view.setPressed(true);
            }
            material.invalidate();
        });
        await(() -> material.isMaterialReady() && material.held() && material.motion.progress() == 1
            && !material.motion.running());
        frame(host.root);
        return pixels(host, material.view, margin);
    }

    @Test public void cachedAndFreshPressCompositionsMatchInLightAndDark() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            for (boolean dark : new boolean[] {false, true}) {
                for (float press : new float[] {0, .5f, 1}) {
                    main(() -> {
                        host.choices.material.setAppearance(new GlassAppearance(dark, dark ? Color.WHITE : Color.DKGRAY, 0xFF7654D5));
                        pose(host.choices.material, press); host.choices.invalidate();
                    });
                    frame(host.root);
                    int[] initial = pixels(host, host.choices);
                    // Change only the live source, keeping the transform, ink and optical parameters fixed.
                    main(host::changeBackground); frame(host.root);
                    int[] cached = pixels(host, host.choices);
                    assertChanged(initial, cached);
                    main(() -> { host.choices.material.release(); pose(host.choices.material, press); host.choices.invalidate(); });
                    await(() -> host.choices.material.isMaterialReady()); frame(host.root);
                    assertArrayEquals("Reused layers must reflect the same source, uniforms and blend order", cached, pixels(host, host.choices));
                }
            }
        } finally { finish(host); }
    }

    @Test public void sourceClipChangesAreLiveAndOutlineClipsAreExplicitlyUnsupported() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host); frame(host.root); int[] before = pixels(host, host.pill);
            main(() -> host.background.setClipBounds(new Rect(0, 0, host.dp(70), host.background.getHeight())));
            frame(host.root); frame(host.root); assertChanged(before, pixels(host, host.pill));
            main(() -> host.background.setClipBounds(null));
            frame(host.root); frame(host.root); assertArrayEquals(before, pixels(host, host.pill));
            main(() -> { host.background.setClipToOutline(true); host.backdrop.invalidate(); });
            await(() -> host.pill.material().status() == MaterialStatus.UNSUPPORTED);
            main(() -> assertEquals(GlassSession.State.AVAILABLE, host.session.state()));
            main(() -> { host.background.setClipToOutline(false); host.backdrop.invalidate(); });
            awaitReady(host);
        } finally { finish(host); }
    }

    @Test public void movingTheWindowPreservesSourceCoordinatesAndClipping() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            main(() -> host.background.setClipBounds(new Rect(0, 0, host.dp(90), host.background.getHeight())));
            frame(host.root); frame(host.root); int[] before = pixels(host, host.pill);
            int[] previous = new int[2]; main(() -> host.pill.getLocationOnScreen(previous));
            main(() -> {
                WindowManager.LayoutParams attributes = host.getWindow().getAttributes();
                attributes.gravity = Gravity.TOP | Gravity.LEFT;
                attributes.width = host.getWindow().getDecorView().getWidth() - host.dp(40);
                attributes.height = host.getWindow().getDecorView().getHeight() - host.dp(100);
                attributes.x = host.dp(20); attributes.y = host.dp(50);
                host.getWindow().setAttributes(attributes);
            });
            await(() -> {
                int[] current = new int[2]; host.pill.getLocationOnScreen(current);
                return current[0] != previous[0] || current[1] != previous[1];
            });
            // Only the left 90 dp of the source remains visible. The circle
            // lies entirely outside it even after the window moves.
            await(() -> host.pill.material().isMaterialReady()
                && host.circle.material().status() == MaterialStatus.NOT_READY);
            frame(host.root); frame(host.root);
            assertArrayEquals("Window offsets must not move the source clip inside the material", before, pixels(host, host.pill));
        } finally { finish(host); }
    }

    @Test public void partialShaderInitializationLocksTheSharedSessionWithoutRetry() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host); int[] attempts = new int[1];
            main(() -> {
                host.pill.material().renderer.release();
                host.pill.material().renderer = new OpticalRenderer(program -> {
                    if (++attempts[0] == 2) throw new IllegalStateException("test partial shader initialization");
                    return new RuntimeShader(program);
                });
                host.pill.invalidate();
            });
            await(() -> host.session.state() == GlassSession.State.FAILED);
            main(() -> {
                assertEquals(2, attempts[0]); assertNotNull(host.session.failureCause());
                assertEquals(0, host.source.connections); assertEquals(0, host.session.budget().pixels());
                assertNull(host.pill.material().renderer); assertNull(host.choices.material.renderer);
                host.session.setEnabled(false); host.session.setEnabled(true);
                host.pill.material().setMaterialVisible(false); host.pill.material().setMaterialVisible(true);
            });
            frame(host.root);
            main(() -> { assertEquals(2, attempts[0]); assertEquals(MaterialStatus.FAILED, host.pill.material().status()); });
        } finally { finish(host); }
    }

    @Test public void nativeRippleCannotReplayAHiddenPress() throws Exception {
        MaterialTestActivity host = start();
        try {
            awaitReady(host);
            main(() -> {
                GradientDrawable content = new GradientDrawable(); content.setColor(0xFFE4E1EC); content.setCornerRadius(host.dp(24));
                host.pill.setBackground(new PressFeedback(new RippleDrawable(ColorStateList.valueOf(0x887654D5), content, null)));
                host.pill.material().setMaterialVisible(false);
            });
            frame(host.root); int[] before = pixels(host, host.pill);
            main(() -> {
                PressFeedback feedback = (PressFeedback) host.pill.getBackground();
                Drawable ripple = feedback.getDrawable(0);
                // Hide before the native ripple gets its first draw.
                host.pill.setPressed(true); host.pill.setVisibility(View.INVISIBLE);
                assertFalse(host.pill.isPressed()); assertNotSame(ripple, feedback.getDrawable(0));
                assertNull(feedback.getConstantState()); host.pill.setVisibility(View.VISIBLE);
            });
            for (int index = 0; index < 8; index++) {
                frame(host.root);
                assertArrayEquals("Restoring native drawing must not play the old press", before, pixels(host, host.pill));
            }
            // A queued ripple may submit a transparent first buffer. Verify
            // that stale-feedback disposal did not suppress a real new press.
            main(() -> host.pill.setPressed(true));
            boolean changed = false;
            for (int index = 0; index < 8 && !changed; index++) {
                frame(host.root);
                changed = !java.util.Arrays.equals(before, pixels(host, host.pill));
            }
            main(() -> host.pill.setPressed(false));
            assertTrue("Holding a visible control must still show feedback", changed);
        } finally { finish(host); }
    }

    private static void pose(GlassSelection material, float press) {
        material.motion.press.snap(press); material.motion.glow.snap(press);
        double scale = 1 + (((material.getHeight() / material.density + 14) / (material.getHeight() / material.density - 8)) - 1) * press;
        material.motion.scaleX.snap(scale); material.motion.scaleY.snap(scale);
    }

    static int[] pixels(MaterialTestActivity host, View view) throws Exception {
        return pixels(host, view, 0);
    }

    private static int[] pixels(MaterialTestActivity host, View view, int margin) throws Exception {
        Bitmap[] image = new Bitmap[1]; CountDownLatch copied = new CountDownLatch(1); int[] result = new int[1];
        main(() -> {
            int[] location = new int[2]; view.getLocationInWindow(location);
            Rect bounds = new Rect(location[0], location[1], location[0] + view.getWidth(), location[1] + view.getHeight());
            bounds.inset(-margin, -margin);
            image[0] = Bitmap.createBitmap(bounds.width(), bounds.height(), Bitmap.Config.ARGB_8888);
            PixelCopy.request(host.getWindow(), bounds, image[0], status -> { result[0] = status; copied.countDown(); }, new Handler(Looper.getMainLooper()));
        });
        try {
            assertTrue("Window copy must finish", copied.await(5, TimeUnit.SECONDS)); assertEquals(PixelCopy.SUCCESS, result[0]);
            int[] values = new int[image[0].getWidth() * image[0].getHeight()];
            image[0].getPixels(values, 0, image[0].getWidth(), 0, 0, image[0].getWidth(), image[0].getHeight());
            return values;
        } finally { if (image[0] != null) image[0].recycle(); }
    }

    private static void assertChanged(int[] before, int[] after) {
        assertEquals(before.length, after.length); int changed = 0;
        for (int index = 0; index < before.length; index++) if (before[index] != after[index]) changed++;
        assertTrue("The live backdrop must change visible material pixels", changed > before.length / 20);
    }
}

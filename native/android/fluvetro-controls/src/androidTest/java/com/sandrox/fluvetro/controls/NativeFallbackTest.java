package com.sandrox.fluvetro.controls;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.widget.Button;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.sandrox.fluvetro.MaterialStatus;
import com.sandrox.fluvetro.testing.TestWindow;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Runs on the minimum SDK too. Newer systems use a real software-rendered window. */
@RunWith(AndroidJUnit4.class)
public final class NativeFallbackTest {
    @Test public void unsupportedWindowKeepsNativeDrawingAndInputWithoutAllocatingRecordings() {
        ControlsActivity host = Build.VERSION.SDK_INT < 33
            ? TestWindow.launch(ControlsActivity.class) : TestWindow.launch(ControlsActivity.SoftwareWindow.class);
        try {
            main(() -> {
                if (Build.VERSION.SDK_INT >= 33) assertFalse(host.root.isHardwareAccelerated());
                assertEquals(MaterialStatus.UNSUPPORTED, host.surface.status());
                assertEquals(MaterialStatus.UNSUPPORTED, host.choices.status());
                assertEquals(0, WindowBindings.forView(host.root).session.budget().pixels());
                assertTrue(host.surface.performClick());
                assertEquals(1, Collections.frequency(host.events, "press:-1:UNSUPPORTED"));

                Button first = (Button) host.choices.getChildAt(0);
                Button second = (Button) host.choices.getChildAt(1);
                int selected = first.getCurrentTextColor(), normal = second.getCurrentTextColor();
                assertNotEquals(normal, selected);
                assertTrue(second.performClick());
                assertTrue(second.isSelected());
                assertFalse(first.isSelected());
                assertEquals(selected, second.getCurrentTextColor());
                assertEquals(normal, first.getCurrentTextColor());
                assertEquals(1, Collections.frequency(host.events, "change:1:UNSUPPORTED"));

                host.reference.setBackgroundColor(Color.GREEN);
                host.reference.setVisibility(View.VISIBLE);
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            main(() -> {
                assertEquals(MaterialStatus.UNSUPPORTED, host.reference.material().status());
                assertBackground(host.reference, Color.GREEN);
                assertBackground(host.surface, 0xFFDDDDDD);
                host.choices.setPresented(false);
                host.choices.getChildAt(2).performClick();
                assertTrue(host.choices.getChildAt(1).isSelected());
                host.surface.clear();
                assertFalse(host.surface.performClick());
                assertEquals(MaterialStatus.NOT_READY, host.surface.status());
                assertEquals(0, WindowBindings.forView(host.root).session.budget().pixels());
            });
        } finally { main(host::finish); }
    }

    private static void assertBackground(View view, int expected) {
        Bitmap image = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            view.draw(new Canvas(image));
            assertEquals(expected, image.getPixel(image.getWidth() / 4, image.getHeight() / 2));
        } finally { image.recycle(); }
    }

    private static void main(Runnable action) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(action);
    }
}

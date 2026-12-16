package com.sandrox.fluvetro.testing;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

/** Launches a test-only window from the foreground on devices that reject background starts. */
public final class TestWindow {
    private TestWindow() {}

    public static <T extends Activity> T launch(Class<T> type) {
        Instrumentation runner = InstrumentationRegistry.getInstrumentation();
        String component = new ComponentName(runner.getTargetContext(), type).flattenToString();
        // Both test manifests limit this entry point to callers with the shell's DUMP permission.
        String command = "am start -W -n " + component;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (InputStream stream = new ParcelFileDescriptor.AutoCloseInputStream(
                runner.getUiAutomation().executeShellCommand(command))) {
            byte[] buffer = new byte[1024];
            int count;
            while ((count = stream.read(buffer)) != -1) output.write(buffer, 0, count);
        } catch (IOException error) {
            throw new AssertionError("Could not launch " + component, error);
        }
        AtomicReference<T> current = new AtomicReference<>();
        long deadline = SystemClock.uptimeMillis() + 10000;
        do {
            runner.runOnMainSync(() -> {
                for (Activity activity : ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)) {
                    if (type.isInstance(activity) && !activity.isFinishing() && activity.hasWindowFocus()) {
                        current.set(type.cast(activity));
                    }
                }
            });
            if (current.get() != null) return current.get();
            SystemClock.sleep(25);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError("No focused test window for " + component + " after launch: "
                + new String(output.toByteArray(), StandardCharsets.UTF_8));
    }
}

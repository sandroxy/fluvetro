// Motion parameters derived from AndroidLiquidGlass, Copyright 2025 Kyant, Apache-2.0.
package com.sandrox.fluvetro;

/** Common analytic springs; interaction bindings choose targets, never their constants. */
class PressMotion {
    final Spring press = new Spring(0, 1, 1000, .001);
    final Spring scaleX = new Spring(1, .6, 250, .001);
    final Spring scaleY = new Spring(1, .7, 250, .001);
    final Spring speed = new Spring(0, .5, 300, .01);
    final Spring panel = new Spring(0, 1, 300, .5);
    final Spring glow = new Spring(0, .5, 300, .001);

    float progress() { return Math.max(0, Math.min(1, (float) press.value)); }

    void press(float heightDp) {
        press.target = 1;
        double scale = (heightDp + 14) / (heightDp - 8);
        scaleX.target = scale; scaleY.target = scale; speed.target = 0;
    }

    void setPressed(boolean pressed, float heightDp) {
        if (pressed) { press(heightDp); glow.target = 1; }
        else { releaseShape(); panel.target = 0; glow.target = 0; }
    }

    void releaseShape() { press.target = 0; scaleX.target = 1; scaleY.target = 1; speed.target = 0; }
    void stepInteraction(double seconds) { speed.step(seconds); panel.step(seconds); glow.step(seconds); }
    void stepShape(double seconds) { press.step(seconds); scaleX.step(seconds); scaleY.step(seconds); }
    void step(double seconds) { stepInteraction(seconds); stepShape(seconds); }
    boolean running() {
        return press.running() || scaleX.running() || scaleY.running() || speed.running() || panel.running() || glow.running();
    }
    void stop() { press.snap(0); scaleX.snap(1); scaleY.snap(1); speed.snap(0); panel.snap(0); glow.snap(0); }
}

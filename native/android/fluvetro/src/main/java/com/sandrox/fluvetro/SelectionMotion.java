// Motion parameters derived from AndroidLiquidGlass, Copyright 2025 Kyant, Apache-2.0.
package com.sandrox.fluvetro;

/** Preview and committed selection remain distinct. This class never executes a command. */
final class SelectionMotion extends PressMotion {
    final Spring position = new Spring(0, 1, 1000, .001);
    private final int count;
    private int committed;
    private boolean held, releasing;

    SelectionMotion(int count) {
        if (count < 2) throw new IllegalArgumentException("A selector requires at least two choices; use GlassSurface for an ordinary surface");
        this.count = count;
    }

    int count() { return count; }
    int selected() { return committed; }
    boolean held() { return held; }
    int destination() { return Math.max(0, Math.min(count - 1, (int) Math.round(position.target))); }
    void sync(int index, boolean animate, float heightDp) {
        requireIndex(index);
        committed = index;
        if (!animate || held) { stop(); return; }
        settle(index, heightDp);
    }
    void hold(float heightDp) { held = true; releasing = false; press(heightDp); glow.target = 1; }
    void drag(float fraction, float pixels) {
        if (!held) return;
        position.target = Math.max(0, Math.min(count - 1, position.target + fraction));
        panel.snap(panel.value + pixels);
    }
    void settle(int index, float heightDp) {
        requireIndex(index);
        held = false; position.target = index; panel.target = 0; glow.target = 0;
        press(heightDp); releasing = true;
    }
    void cancel(float heightDp) { settle(committed, heightDp); }
    @Override void step(double seconds) {
        position.step(seconds);
        if (held) speed.target = position.velocity / Math.max(1, count - 1);
        stepInteraction(seconds);
        if (releasing && Math.abs(position.value - position.target) < (count - 1) * .025) {
            releasing = false; releaseShape();
        }
        stepShape(seconds);
    }
    @Override boolean running() { return position.running() || super.running() || releasing; }
    @Override void stop() { held = false; releasing = false; position.snap(committed); super.stop(); }
    private void requireIndex(int index) {
        if (index < 0 || index >= count) throw new IllegalArgumentException("Selection is outside the choice range");
    }
}

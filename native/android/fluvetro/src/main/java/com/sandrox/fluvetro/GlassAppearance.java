package com.sandrox.fluvetro;

/** Effective appearance supplied by the owner; no global theme is read. Colors are ARGB. */
public final class GlassAppearance {
    public final boolean dark;
    public final int contentColor;
    public final int selectedContentColor;

    public GlassAppearance(boolean dark, int contentColor, int selectedContentColor) {
        this.dark = dark;
        this.contentColor = contentColor;
        this.selectedContentColor = selectedContentColor;
    }
}

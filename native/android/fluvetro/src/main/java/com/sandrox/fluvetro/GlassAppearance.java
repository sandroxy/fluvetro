package com.sandrox.fluvetro;

/** Effective appearance supplied by the owner; no global theme is read. Colors are ARGB. */
public final class GlassAppearance {
    public final boolean dark;
    public final int contentColor;
    public final int selectedContentColor;

    /** ARGB overlay composited after the refracted background, before content. */
    public final int bodyTint;

    public GlassAppearance(boolean dark, int contentColor, int selectedContentColor) {
        this(dark, contentColor, selectedContentColor, dark ? 0x66121212 : 0x66FAFAFA);
    }

    public GlassAppearance(boolean dark, int contentColor, int selectedContentColor, int bodyTint) {
        this.bodyTint = bodyTint;
        this.dark = dark;
        this.contentColor = contentColor;
        this.selectedContentColor = selectedContentColor;
    }
}

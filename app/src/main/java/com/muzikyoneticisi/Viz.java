package com.muzikyoneticisi;

/** Ses analizi için ortak sabitler (görselleştirici özelliği kaldırıldı; Bass titreşimi bunları kullanır). */
public final class Viz {
    private Viz() {}

    public static final int N = 40;
    public static final float[] raw = new float[N];
    public static volatile boolean live = false;
}

package com.wms.face;

public final class LiveFrame {
    public final float[] feature;
    public final double score;
    public final double quality;

    public LiveFrame(float[] feature, double score, double quality) {
        this.feature = feature;
        this.score = score;
        this.quality = quality;
    }
}

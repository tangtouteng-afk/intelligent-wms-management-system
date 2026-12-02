package com.wms.face;

/** A recoverable frame rejection; the caller may capture another frame. */
public class FaceCaptureException extends IllegalArgumentException {
    private final String reason;

    public FaceCaptureException(String reason, String message) {
        super(message);
        this.reason = reason;
    }

    public String getReason() {
        return reason;
    }
}

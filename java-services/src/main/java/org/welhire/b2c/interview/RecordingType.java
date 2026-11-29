package org.welhire.b2c.interview;

public enum RecordingType {

    AUDIO,
    VIDEO;

    public boolean supportsContentType(String contentType) {

        if (contentType == null) {
            return false;
        }

        return switch (this) {
            case AUDIO ->
                    "audio/webm".equals(contentType)
                            || "audio/mp4".equals(contentType)
                            || "audio/ogg".equals(contentType);
            case VIDEO ->
                    "video/webm".equals(contentType)
                            || "video/mp4".equals(contentType);
        };
    }

    public String objectName() {
        return switch (this) {
            case AUDIO -> "audio";
            case VIDEO -> "video";
        };
    }
}
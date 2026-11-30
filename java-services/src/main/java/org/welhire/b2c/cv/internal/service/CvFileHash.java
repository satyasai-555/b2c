package org.welhire.b2c.cv.internal.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

final class CvFileHash {

    private CvFileHash() {
    }

    static String sha256(byte[] fileBytes) {
        Objects.requireNonNull(fileBytes, "fileBytes is required");

        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(fileBytes)
            );
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}

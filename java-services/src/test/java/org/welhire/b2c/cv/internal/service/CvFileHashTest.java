package org.welhire.b2c.cv.internal.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class CvFileHashTest {

    @Test
    void matchesKnownSha256Vector() {
        assertEquals(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                CvFileHash.sha256("abc".getBytes(StandardCharsets.UTF_8))
        );
    }

    @Test
    void hashesBinaryBytesDeterministically() {
        byte[] bytes = {0, 1, -1, 42};
        byte[] copy = bytes.clone();
        String hash = CvFileHash.sha256(bytes);
        assertTrue(hash.matches("[0-9a-f]{64}"));
        assertEquals(hash, CvFileHash.sha256(copy));
        assertArrayEquals(copy, bytes);
        copy[3]++;
        assertNotEquals(hash, CvFileHash.sha256(copy));
    }

    @Test
    void handlesEmptyInputMathematicallyAndRejectsNull() {
        assertEquals(
                "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                CvFileHash.sha256(new byte[0])
        );
        assertThrows(NullPointerException.class, () -> CvFileHash.sha256(null));
        // The existing upload/storage validation rejects empty CVs before hashing.
    }
}

package org.welhire.b2c.cv;

/** Read-only CV existence check for other application modules. */
public interface ParsedCvLookup {
    boolean existsParsedCv(String cvId);
}

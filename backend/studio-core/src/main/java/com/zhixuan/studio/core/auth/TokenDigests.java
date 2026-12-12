package com.zhixuan.studio.core.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

final class TokenDigests {

    private TokenDigests() {
    }

    static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    static boolean matches(byte[] expected, String candidate) {
        return expected != null && candidate != null
                && MessageDigest.isEqual(expected, sha256(candidate));
    }
}

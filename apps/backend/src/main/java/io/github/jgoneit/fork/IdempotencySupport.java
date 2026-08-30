package io.github.jgoneit.fork;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Produces unambiguous, operation-scoped hashes for durable idempotency records
 * and PostgreSQL advisory locks.
 */
public final class IdempotencySupport {

    public static final int MAX_KEY_LENGTH = 128;

    private IdempotencySupport() {
    }

    public static String fingerprint(String operationScope, String... values) {
        return HexFormat.of().formatHex(digest(operationScope, values));
    }

    public static long lockKey(String operationScope, String... values) {
        return ByteBuffer.wrap(digest(operationScope, values)).getLong();
    }

    private static byte[] digest(String operationScope, String... values) {
        if (operationScope == null || operationScope.isBlank()) {
            throw new IllegalArgumentException("operationScope must not be blank");
        }
        Objects.requireNonNull(values, "values must not be null");
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            update(digest, operationScope);
            for (String value : values) {
                update(digest, value);
            }
            return digest.digest();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private static void update(MessageDigest digest, String value) {
        if (value == null) {
            digest.update(intBytes(-1));
            return;
        }
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(intBytes(bytes.length));
        digest.update(bytes);
    }

    private static byte[] intBytes(int value) {
        return ByteBuffer.allocate(Integer.BYTES).putInt(value).array();
    }
}

package com.xbank.opf.patterns.harness;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Out-of-prompt token vault that maps sensitive Open Finance PII values to
 * keyed HMAC-SHA256 irreversible tokens scoped per execution session.
 */
@Component
public class PiiTokenVault {

    public static final Pattern TOKEN_PATTERN = Pattern.compile("<<PII:([A-Z_]+):([0-9a-f]{12})>>");
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final byte[] secretKey;
    private final ConcurrentMap<String, ConcurrentMap<String, StoredValue>> scopedVault = new ConcurrentHashMap<>();

    public PiiTokenVault() {
        this(generateEphemeralKey());
    }

    public PiiTokenVault(byte[] secretKey) {
        if (secretKey == null || secretKey.length < 16) {
            throw new IllegalArgumentException("Vault HMAC secret key must be at least 16 bytes");
        }
        this.secretKey = secretKey.clone();
    }

    public String tokenize(String scopeId, PiiCategory category, String rawValue) {
        return tokenize(scopeId, category, rawValue, ValueKind.STRING);
    }

    public String tokenize(String scopeId, PiiCategory category, String rawValue, ValueKind kind) {
        requireScope(scopeId);
        Objects.requireNonNull(category, "category is required");
        Objects.requireNonNull(kind, "kind is required");
        if (rawValue == null || rawValue.isBlank()) {
            return rawValue;
        }
        String token = buildToken(scopeId, category, rawValue);
        scopedVault
                .computeIfAbsent(scopeId, ignored -> new ConcurrentHashMap<>())
                .putIfAbsent(token, new StoredValue(rawValue, category, kind));
        return token;
    }

    public Optional<String> resolve(String scopeId, String token) {
        requireScope(scopeId);
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        Map<String, StoredValue> entries = scopedVault.get(scopeId);
        if (entries == null) {
            return Optional.empty();
        }
        StoredValue stored = entries.get(token);
        return stored == null ? Optional.empty() : Optional.of(stored.rawValue());
    }

    public Optional<StoredValue> resolveEntry(String scopeId, String token) {
        requireScope(scopeId);
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        Map<String, StoredValue> entries = scopedVault.get(scopeId);
        if (entries == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(entries.get(token));
    }

    /**
     * Deterministically reconstructs tokens belonging strictly to {@code scopeId}
     * for approved downstream execution outside the LLM prompt context.
     */
    public String reconstruct(String scopeId, String tokenizedPayload) {
        requireScope(scopeId);
        if (tokenizedPayload == null || tokenizedPayload.isBlank()) {
            return tokenizedPayload;
        }
        Map<String, StoredValue> entries = scopedVault.get(scopeId);
        if (entries == null || entries.isEmpty()) {
            return tokenizedPayload;
        }
        Matcher matcher = TOKEN_PATTERN.matcher(tokenizedPayload);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String token = matcher.group(0);
            StoredValue stored = entries.get(token);
            String replacement = stored != null ? stored.rawValue() : token;
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    public void evictScope(String scopeId) {
        requireScope(scopeId);
        scopedVault.remove(scopeId);
    }

    public int tokenCount(String scopeId) {
        requireScope(scopeId);
        Map<String, StoredValue> entries = scopedVault.get(scopeId);
        return entries == null ? 0 : entries.size();
    }

    private String buildToken(String scopeId, PiiCategory category, String rawValue) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secretKey, HMAC_ALGORITHM));
            byte[] digest = mac.doFinal((scopeId + "|" + category.name() + "|" + rawValue)
                    .getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(12);
            for (int i = 0; i < 6; i++) {
                hex.append(String.format("%02x", digest[i]));
            }
            return "<<PII:" + category.name() + ":" + hex + ">>";
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 PII token", ex);
        }
    }

    private static void requireScope(String scopeId) {
        if (scopeId == null || scopeId.isBlank()) {
            throw new IllegalArgumentException("scopeId is required");
        }
    }

    private static byte[] generateEphemeralKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return key;
    }

    public enum PiiCategory {
        EMIRATES_ID,
        IBAN,
        ACCOUNT_NUMBER,
        AMOUNT,
        EMAIL,
        PHONE,
        CUSTOMER_NAME,
        ADDRESS,
        CARD_NUMBER,
        ACCESS_TOKEN
    }

    public enum ValueKind {
        STRING,
        NUMBER
    }

    public record StoredValue(String rawValue, PiiCategory category, ValueKind kind) {
    }
}

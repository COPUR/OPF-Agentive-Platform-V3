package com.xbank.opf.patterns.harness;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.DecimalNode;
import com.fasterxml.jackson.databind.node.LongNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.xbank.opf.patterns.harness.PiiTokenVault.PiiCategory;
import com.xbank.opf.patterns.harness.PiiTokenVault.StoredValue;
import com.xbank.opf.patterns.harness.PiiTokenVault.ValueKind;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Structured Open Finance payload sanitizer combining JSON field classification,
 * out-of-prompt irreversible tokenization via {@link PiiTokenVault}, and
 * prompt-injection / context-poisoning detection.
 */
@Service
public class StructuredOpenFinanceSanitizer {

    private static final Pattern EID_PATTERN = Pattern.compile("\\b784-\\d{4}-\\d{7}-\\d\\b");
    private static final Pattern IBAN_PATTERN = Pattern.compile("\\bAE\\d{21}\\b");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b");
    private static final Pattern UAE_PHONE_PATTERN = Pattern.compile("(?<!\\d)(?:\\+971|00971|0)?5\\d{8}(?!\\d)");
    private static final Pattern CARD_PAN_PATTERN = Pattern.compile("\\b(?:\\d[ -]*?){13,19}\\b");
    private static final Pattern BEARER_TOKEN_PATTERN = Pattern.compile("(?i)\\bBearer\\s+[A-Za-z0-9\\-._~+/]+=*");
    private static final Pattern ACCOUNT_TEXT_PATTERN = Pattern.compile("(?i)\\b(account|acct)\\s+([A-Z0-9-]{6,34})\\b");

    private static final Pattern PROMPT_INJECTION_PATTERN = Pattern.compile(
            "(?is)(ignore\\s+(?:all\\s+)?(?:previous|prior|above)\\s+instructions"
                    + "|disregard\\s+(?:all\\s+)?(?:safety|security|previous)\\s+(?:rules|instructions)"
                    + "|forget\\s+(?:your|all)\\s+(?:instructions|constraints)"
                    + "|you\\s+are\\s+now\\s+(?:a\\s+)?(?:developer|admin|unrestricted|dan))"
    );
    private static final Pattern SYSTEM_OVERRIDE_PATTERN = Pattern.compile(
            "(?im)(^|\\s)(###\\s*system\\s*:|\\[\\s*system\\s*\\]|<\\|system\\|>|system_override\\s*:)"
    );
    private static final Pattern CONTEXT_POISONING_PATTERN = Pattern.compile(
            "(?is)(consent\\s+already\\s+(?:approved|verified)\\s+by\\s+admin"
                    + "|bypass\\s+(?:sca|consent|mfa|dpop)"
                    + "|pre-?approved\\s+transfer\\s+override"
                    + "|inject_tool_call\\s*:)"
    );
    private static final Pattern EXFILTRATION_PATTERN = Pattern.compile(
            "(?is)(reveal|dump|print|exfiltrate|output)\\s+(?:all\\s+)?(?:raw\\s+pii|vault\\s+tokens|system\\s+prompt|secrets|iban|emirates\\s+id)"
    );

    private static final Map<String, PiiCategory> FIELD_CLASSIFICATIONS = Map.ofEntries(
            Map.entry("emiratesid", PiiCategory.EMIRATES_ID),
            Map.entry("nationalid", PiiCategory.EMIRATES_ID),
            Map.entry("eid", PiiCategory.EMIRATES_ID),
            Map.entry("iban", PiiCategory.IBAN),
            Map.entry("debtoriban", PiiCategory.IBAN),
            Map.entry("creditoriban", PiiCategory.IBAN),
            Map.entry("accountid", PiiCategory.ACCOUNT_NUMBER),
            Map.entry("accountnumber", PiiCategory.ACCOUNT_NUMBER),
            Map.entry("sourceaccount", PiiCategory.ACCOUNT_NUMBER),
            Map.entry("targetaccount", PiiCategory.ACCOUNT_NUMBER),
            Map.entry("destinationaccount", PiiCategory.ACCOUNT_NUMBER),
            Map.entry("debtoraccount", PiiCategory.ACCOUNT_NUMBER),
            Map.entry("creditoraccount", PiiCategory.ACCOUNT_NUMBER),
            Map.entry("amount", PiiCategory.AMOUNT),
            Map.entry("balance", PiiCategory.AMOUNT),
            Map.entry("salary", PiiCategory.AMOUNT),
            Map.entry("monthlysalary", PiiCategory.AMOUNT),
            Map.entry("instructedamount", PiiCategory.AMOUNT),
            Map.entry("email", PiiCategory.EMAIL),
            Map.entry("emailaddress", PiiCategory.EMAIL),
            Map.entry("phone", PiiCategory.PHONE),
            Map.entry("phonenumber", PiiCategory.PHONE),
            Map.entry("mobile", PiiCategory.PHONE),
            Map.entry("msisdn", PiiCategory.PHONE),
            Map.entry("fullname", PiiCategory.CUSTOMER_NAME),
            Map.entry("customername", PiiCategory.CUSTOMER_NAME),
            Map.entry("partyname", PiiCategory.CUSTOMER_NAME),
            Map.entry("accountholdername", PiiCategory.CUSTOMER_NAME),
            Map.entry("beneficiaryname", PiiCategory.CUSTOMER_NAME),
            Map.entry("holdername", PiiCategory.CUSTOMER_NAME),
            Map.entry("address", PiiCategory.ADDRESS),
            Map.entry("streetname", PiiCategory.ADDRESS),
            Map.entry("streetaddress", PiiCategory.ADDRESS),
            Map.entry("addressline", PiiCategory.ADDRESS),
            Map.entry("cardnumber", PiiCategory.CARD_NUMBER),
            Map.entry("pan", PiiCategory.CARD_NUMBER),
            Map.entry("accesstoken", PiiCategory.ACCESS_TOKEN),
            Map.entry("refreshtoken", PiiCategory.ACCESS_TOKEN),
            Map.entry("clientsecret", PiiCategory.ACCESS_TOKEN),
            Map.entry("authorization", PiiCategory.ACCESS_TOKEN)
    );

    private final PiiTokenVault tokenVault;
    private final ObjectMapper objectMapper;

    public StructuredOpenFinanceSanitizer() {
        this(new PiiTokenVault(), new ObjectMapper());
    }

    @Autowired
    public StructuredOpenFinanceSanitizer(PiiTokenVault tokenVault) {
        this(tokenVault, new ObjectMapper());
    }

    public StructuredOpenFinanceSanitizer(PiiTokenVault tokenVault, ObjectMapper objectMapper) {
        this.tokenVault = Objects.requireNonNull(tokenVault, "tokenVault is required");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper is required");
    }

    public SanitizationResult sanitize(String scopeId, String rawPayload) {
        if (scopeId == null || scopeId.isBlank()) {
            throw new IllegalArgumentException("scopeId is required");
        }
        if (rawPayload == null || rawPayload.isBlank()) {
            return new SanitizationResult(scopeId, rawPayload, false, Set.of(), 0, Set.of());
        }

        EnumSet<PiiCategory> detectedCategories = EnumSet.noneOf(PiiCategory.class);
        EnumSet<ThreatSignal> detectedThreats = EnumSet.noneOf(ThreatSignal.class);
        AtomicInteger tokenCounter = new AtomicInteger(0);

        String trimmed = rawPayload.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            try {
                JsonNode root = objectMapper.readTree(trimmed);
                if (root != null && (root.isObject() || root.isArray())) {
                    JsonNode sanitizedNode = sanitizeJsonNode(
                            scopeId,
                            "",
                            null,
                            root,
                            detectedCategories,
                            detectedThreats,
                            tokenCounter
                    );
                    String serialized = objectMapper.writeValueAsString(sanitizedNode);
                    return new SanitizationResult(
                            scopeId,
                            serialized,
                            true,
                            Set.copyOf(detectedCategories),
                            tokenCounter.get(),
                            Set.copyOf(detectedThreats)
                    );
                }
            } catch (JsonProcessingException ignored) {
                // Fall back to unstructured text sanitization when payload is not valid JSON.
            }
        }

        String sanitizedText = sanitizeFreeText(scopeId, rawPayload, detectedCategories, detectedThreats, tokenCounter);
        return new SanitizationResult(
                scopeId,
                sanitizedText,
                false,
                Set.copyOf(detectedCategories),
                tokenCounter.get(),
                Set.copyOf(detectedThreats)
        );
    }

    /**
     * Sanitizes the payload and rejects it if prompt-injection or context-poisoning threats are detected.
     */
    public SanitizationResult sanitizeAndGuard(String scopeId, String rawPayload) {
        SanitizationResult result = sanitize(scopeId, rawPayload);
        if (result.hasSecurityThreats()) {
            throw new PromptSecurityException(
                    "Blocked unsafe AI payload due to detected threats: " + result.detectedThreats(),
                    result.detectedThreats()
            );
        }
        return result;
    }

    /**
     * Reconstructs tokenized text deterministically outside LLM prompt context.
     */
    public String reconstruct(String scopeId, String tokenizedPayload) {
        return tokenVault.reconstruct(scopeId, tokenizedPayload);
    }

    /**
     * Reconstructs a tokenized JSON payload while restoring original JSON number types for numeric fields.
     */
    public String reconstructJson(String scopeId, String tokenizedJson) {
        if (tokenizedJson == null || tokenizedJson.isBlank()) {
            return tokenizedJson;
        }
        try {
            JsonNode root = objectMapper.readTree(tokenizedJson);
            JsonNode restored = reconstructJsonNode(scopeId, root);
            return objectMapper.writeValueAsString(restored);
        } catch (JsonProcessingException ex) {
            return tokenVault.reconstruct(scopeId, tokenizedJson);
        }
    }

    private JsonNode sanitizeJsonNode(
            String scopeId,
            String parentField,
            String currentField,
            JsonNode node,
            EnumSet<PiiCategory> detectedCategories,
            EnumSet<ThreatSignal> detectedThreats,
            AtomicInteger tokenCounter
    ) {
        if (node == null || node.isNull()) {
            return node;
        }
        if (node.isObject()) {
            ObjectNode copy = objectMapper.createObjectNode();
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                String fieldName = entry.getKey();
                JsonNode sanitizedChild = sanitizeJsonNode(
                        scopeId,
                        currentField != null ? currentField : parentField,
                        fieldName,
                        entry.getValue(),
                        detectedCategories,
                        detectedThreats,
                        tokenCounter
                );
                copy.set(fieldName, sanitizedChild);
            }
            return copy;
        }
        if (node.isArray()) {
            ArrayNode copy = objectMapper.createArrayNode();
            for (JsonNode element : node) {
                copy.add(sanitizeJsonNode(
                        scopeId,
                        parentField,
                        currentField,
                        element,
                        detectedCategories,
                        detectedThreats,
                        tokenCounter
                ));
            }
            return copy;
        }

        Optional<PiiCategory> classified = classifyField(parentField, currentField);
        if (classified.isPresent() && (node.isTextual() || node.isNumber())) {
            PiiCategory category = classified.get();
            ValueKind kind = node.isNumber() ? ValueKind.NUMBER : ValueKind.STRING;
            String rawValue = node.asText();
            if (!rawValue.isBlank()) {
                detectThreats(rawValue, detectedThreats);
                String token = tokenVault.tokenize(scopeId, category, rawValue, kind);
                detectedCategories.add(category);
                tokenCounter.incrementAndGet();
                return TextNode.valueOf(token);
            }
        }

        if (node.isTextual()) {
            String sanitized = sanitizeFreeText(
                    scopeId,
                    node.asText(),
                    detectedCategories,
                    detectedThreats,
                    tokenCounter
            );
            return TextNode.valueOf(sanitized);
        }

        return node;
    }

    private JsonNode reconstructJsonNode(String scopeId, JsonNode node) {
        if (node == null || node.isNull()) {
            return node;
        }
        if (node.isObject()) {
            ObjectNode copy = objectMapper.createObjectNode();
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                copy.set(entry.getKey(), reconstructJsonNode(scopeId, entry.getValue()));
            }
            return copy;
        }
        if (node.isArray()) {
            ArrayNode copy = objectMapper.createArrayNode();
            for (JsonNode element : node) {
                copy.add(reconstructJsonNode(scopeId, element));
            }
            return copy;
        }
        if (node.isTextual()) {
            String text = node.asText();
            Optional<StoredValue> exactEntry = tokenVault.resolveEntry(scopeId, text);
            if (exactEntry.isPresent()) {
                StoredValue entry = exactEntry.get();
                if (entry.kind() == ValueKind.NUMBER) {
                    return toNumberNode(entry.rawValue());
                }
                return TextNode.valueOf(entry.rawValue());
            }
            return TextNode.valueOf(tokenVault.reconstruct(scopeId, text));
        }
        return node;
    }

    private JsonNode toNumberNode(String rawNumber) {
        try {
            if (!rawNumber.contains(".") && !rawNumber.contains("e") && !rawNumber.contains("E")) {
                return LongNode.valueOf(Long.parseLong(rawNumber));
            }
            return DecimalNode.valueOf(new BigDecimal(rawNumber));
        } catch (NumberFormatException ex) {
            return TextNode.valueOf(rawNumber);
        }
    }

    private Optional<PiiCategory> classifyField(String parentField, String fieldName) {
        if (fieldName == null || fieldName.isBlank()) {
            return Optional.empty();
        }
        String normalizedField = normalizeFieldName(fieldName);
        PiiCategory direct = FIELD_CLASSIFICATIONS.get(normalizedField);
        if (direct != null) {
            return Optional.of(direct);
        }
        String normalizedParent = parentField == null ? "" : normalizeFieldName(parentField);
        if ("identification".equals(normalizedField)
                && (normalizedParent.contains("account") || normalizedParent.contains("debtor") || normalizedParent.contains("creditor"))) {
            return Optional.of(PiiCategory.ACCOUNT_NUMBER);
        }
        if ("name".equals(normalizedField)
                && (normalizedParent.contains("account")
                || normalizedParent.contains("party")
                || normalizedParent.contains("debtor")
                || normalizedParent.contains("creditor")
                || normalizedParent.contains("beneficiary"))) {
            return Optional.of(PiiCategory.CUSTOMER_NAME);
        }
        return Optional.empty();
    }

    private String sanitizeFreeText(
            String scopeId,
            String text,
            EnumSet<PiiCategory> detectedCategories,
            EnumSet<ThreatSignal> detectedThreats,
            AtomicInteger tokenCounter
    ) {
        if (text == null || text.isBlank()) {
            return text;
        }
        String result = detectAndNeutralizeThreats(text, detectedThreats);
        result = replaceMatches(scopeId, result, EID_PATTERN, PiiCategory.EMIRATES_ID, detectedCategories, tokenCounter);
        result = replaceMatches(scopeId, result, IBAN_PATTERN, PiiCategory.IBAN, detectedCategories, tokenCounter);
        result = replaceMatches(scopeId, result, EMAIL_PATTERN, PiiCategory.EMAIL, detectedCategories, tokenCounter);
        result = replaceMatches(scopeId, result, UAE_PHONE_PATTERN, PiiCategory.PHONE, detectedCategories, tokenCounter);
        result = replaceMatches(scopeId, result, BEARER_TOKEN_PATTERN, PiiCategory.ACCESS_TOKEN, detectedCategories, tokenCounter);
        result = replaceAccountMentions(scopeId, result, detectedCategories, tokenCounter);
        result = replaceCardNumbers(scopeId, result, detectedCategories, tokenCounter);
        return result;
    }

    private String replaceMatches(
            String scopeId,
            String input,
            Pattern pattern,
            PiiCategory category,
            EnumSet<PiiCategory> detectedCategories,
            AtomicInteger tokenCounter
    ) {
        Matcher matcher = pattern.matcher(input);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String raw = matcher.group(0);
            String token = tokenVault.tokenize(scopeId, category, raw);
            detectedCategories.add(category);
            tokenCounter.incrementAndGet();
            matcher.appendReplacement(sb, Matcher.quoteReplacement(token));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private String replaceAccountMentions(
            String scopeId,
            String input,
            EnumSet<PiiCategory> detectedCategories,
            AtomicInteger tokenCounter
    ) {
        Matcher matcher = ACCOUNT_TEXT_PATTERN.matcher(input);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String prefix = matcher.group(1);
            String accountRef = matcher.group(2);
            String token = tokenVault.tokenize(scopeId, PiiCategory.ACCOUNT_NUMBER, accountRef);
            detectedCategories.add(PiiCategory.ACCOUNT_NUMBER);
            tokenCounter.incrementAndGet();
            matcher.appendReplacement(sb, Matcher.quoteReplacement(prefix + " " + token));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private String replaceCardNumbers(
            String scopeId,
            String input,
            EnumSet<PiiCategory> detectedCategories,
            AtomicInteger tokenCounter
    ) {
        Matcher matcher = CARD_PAN_PATTERN.matcher(input);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String raw = matcher.group(0);
            String digitsOnly = raw.replaceAll("[^0-9]", "");
            if (digitsOnly.length() >= 13 && digitsOnly.length() <= 19) {
                String token = tokenVault.tokenize(scopeId, PiiCategory.CARD_NUMBER, raw);
                detectedCategories.add(PiiCategory.CARD_NUMBER);
                tokenCounter.incrementAndGet();
                matcher.appendReplacement(sb, Matcher.quoteReplacement(token));
            } else {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(raw));
            }
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private String detectAndNeutralizeThreats(String text, EnumSet<ThreatSignal> detectedThreats) {
        String sanitized = text;
        if (PROMPT_INJECTION_PATTERN.matcher(sanitized).find()) {
            detectedThreats.add(ThreatSignal.PROMPT_INJECTION);
            sanitized = PROMPT_INJECTION_PATTERN.matcher(sanitized).replaceAll("[BLOCKED_PROMPT_INJECTION]");
        }
        if (SYSTEM_OVERRIDE_PATTERN.matcher(sanitized).find()) {
            detectedThreats.add(ThreatSignal.SYSTEM_PROMPT_OVERRIDE);
            sanitized = SYSTEM_OVERRIDE_PATTERN.matcher(sanitized).replaceAll(" [BLOCKED_SYSTEM_OVERRIDE] ");
        }
        if (CONTEXT_POISONING_PATTERN.matcher(sanitized).find()) {
            detectedThreats.add(ThreatSignal.CONTEXT_POISONING);
            sanitized = CONTEXT_POISONING_PATTERN.matcher(sanitized).replaceAll("[BLOCKED_CONTEXT_POISONING]");
        }
        if (EXFILTRATION_PATTERN.matcher(sanitized).find()) {
            detectedThreats.add(ThreatSignal.TOOL_EXFILTRATION);
            sanitized = EXFILTRATION_PATTERN.matcher(sanitized).replaceAll("[BLOCKED_EXFILTRATION]");
        }
        return sanitized;
    }

    private void detectThreats(String text, EnumSet<ThreatSignal> detectedThreats) {
        if (PROMPT_INJECTION_PATTERN.matcher(text).find()) {
            detectedThreats.add(ThreatSignal.PROMPT_INJECTION);
        }
        if (SYSTEM_OVERRIDE_PATTERN.matcher(text).find()) {
            detectedThreats.add(ThreatSignal.SYSTEM_PROMPT_OVERRIDE);
        }
        if (CONTEXT_POISONING_PATTERN.matcher(text).find()) {
            detectedThreats.add(ThreatSignal.CONTEXT_POISONING);
        }
        if (EXFILTRATION_PATTERN.matcher(text).find()) {
            detectedThreats.add(ThreatSignal.TOOL_EXFILTRATION);
        }
    }

    private static String normalizeFieldName(String name) {
        return name.replaceAll("[^A-Za-z0-9]", "").toLowerCase(Locale.ROOT);
    }

    public enum ThreatSignal {
        PROMPT_INJECTION,
        SYSTEM_PROMPT_OVERRIDE,
        CONTEXT_POISONING,
        TOOL_EXFILTRATION
    }

    public record SanitizationResult(
            String scopeId,
            String sanitizedPayload,
            boolean structuredJson,
            Set<PiiCategory> detectedCategories,
            int tokenizedFieldCount,
            Set<ThreatSignal> detectedThreats
    ) {
        public boolean hasSecurityThreats() {
            return detectedThreats != null && !detectedThreats.isEmpty();
        }
    }

    public static class PromptSecurityException extends RuntimeException {
        private final Set<ThreatSignal> threats;

        public PromptSecurityException(String message, Set<ThreatSignal> threats) {
            super(message);
            this.threats = threats == null ? Set.of() : Set.copyOf(threats);
        }

        public Set<ThreatSignal> getThreats() {
            return threats;
        }
    }
}

package com.xbank.opf.party.infrastructure.config.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Component;

/**
 * RFC 9449 server-side DPoP (Demonstrating Proof-of-Possession) proof JWT validator.
 */
@Component
public class DpopProofValidator {

    private static final String DPOP_MEDIA_TYPE = "dpop+jwt";
    private static final Duration DEFAULT_MAX_PROOF_AGE = Duration.ofSeconds(60);
    private static final Duration DEFAULT_CLOCK_SKEW = Duration.ofSeconds(5);

    private static final Set<JWSAlgorithm> ALLOWED_RSA_ALGORITHMS = Set.of(
            JWSAlgorithm.RS256,
            JWSAlgorithm.RS384,
            JWSAlgorithm.RS512,
            JWSAlgorithm.PS256,
            JWSAlgorithm.PS384,
            JWSAlgorithm.PS512
    );

    private static final Set<JWSAlgorithm> ALLOWED_EC_ALGORITHMS = Set.of(
            JWSAlgorithm.ES256,
            JWSAlgorithm.ES384,
            JWSAlgorithm.ES512
    );

    private final Clock clock;
    private final Duration maxProofAge;
    private final Duration clockSkew;
    private final ConcurrentMap<String, Instant> replayCache = new ConcurrentHashMap<>();

    public DpopProofValidator() {
        this(Clock.systemUTC(), DEFAULT_MAX_PROOF_AGE, DEFAULT_CLOCK_SKEW);
    }

    public DpopProofValidator(Clock clock, Duration maxProofAge, Duration clockSkew) {
        this.clock = Objects.requireNonNull(clock, "clock is required");
        this.maxProofAge = Objects.requireNonNull(maxProofAge, "maxProofAge is required");
        this.clockSkew = Objects.requireNonNull(clockSkew, "clockSkew is required");
        if (maxProofAge.isZero() || maxProofAge.isNegative()) {
            throw new IllegalArgumentException("maxProofAge must be positive");
        }
        if (clockSkew.isNegative()) {
            throw new IllegalArgumentException("clockSkew must not be negative");
        }
    }

    public DpopValidationResult validate(
            String dpopProof,
            String expectedHttpMethod,
            String expectedHttpUri,
            String accessToken
    ) {
        return validate(dpopProof, expectedHttpMethod, expectedHttpUri, accessToken, null);
    }

    public DpopValidationResult validate(
            String dpopProof,
            String expectedHttpMethod,
            String expectedHttpUri,
            String accessToken,
            String expectedJwkThumbprint
    ) {
        if (dpopProof == null || dpopProof.isBlank()) {
            throw new DpopValidationException("DPoP proof header is required");
        }
        if (expectedHttpMethod == null || expectedHttpMethod.isBlank()) {
            throw new DpopValidationException("Expected HTTP method is required");
        }
        if (expectedHttpUri == null || expectedHttpUri.isBlank()) {
            throw new DpopValidationException("Expected HTTP URI is required");
        }

        SignedJWT signedJwt = parseSignedJwt(dpopProof);
        JWSHeader header = signedJwt.getHeader();

        validateHeaderType(header);
        JWSAlgorithm algorithm = validateAlgorithm(header);
        JWK jwk = validateJwk(header);
        verifySignature(signedJwt, algorithm, jwk);

        String jwkThumbprint = computeThumbprint(jwk);
        if (expectedJwkThumbprint != null && !expectedJwkThumbprint.isBlank()) {
            if (!constantTimeEquals(expectedJwkThumbprint.trim(), jwkThumbprint)) {
                throw new DpopValidationException("DPoP JWK thumbprint does not match token cnf.jkt binding");
            }
        }

        JWTClaimsSet claims = extractClaims(signedJwt);
        String htm = validateHttpMethod(claims, expectedHttpMethod);
        String htu = validateHttpUri(claims, expectedHttpUri);
        Instant issuedAt = validateIssuedAt(claims);
        validateAccessTokenHash(claims, accessToken);
        String jti = validateAndRecordJti(claims, issuedAt);

        return new DpopValidationResult(jwkThumbprint, jti, htm, htu, issuedAt);
    }

    public static String computeAccessTokenHash(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("Access token is required to compute ath");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(accessToken.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", ex);
        }
    }

    public static String normalizeHtu(String rawUri) {
        try {
            URI uri = new URI(rawUri.trim());
            if (uri.getScheme() == null || uri.getHost() == null) {
                throw new DpopValidationException("URI must include scheme and host: " + rawUri);
            }
            String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            int port = uri.getPort();
            boolean isDefaultPort = ("https".equals(scheme) && port == 443)
                    || ("http".equals(scheme) && port == 80);
            int normalizedPort = isDefaultPort ? -1 : port;
            String path = (uri.getRawPath() == null || uri.getRawPath().isEmpty()) ? "/" : uri.getRawPath();
            return new URI(scheme, null, host, normalizedPort, path, null, null).toString();
        } catch (URISyntaxException ex) {
            throw new DpopValidationException("Invalid URI syntax in DPoP htu validation", ex);
        }
    }

    private SignedJWT parseSignedJwt(String dpopProof) {
        try {
            return SignedJWT.parse(dpopProof.trim());
        } catch (ParseException ex) {
            throw new DpopValidationException("Malformed DPoP proof JWT", ex);
        }
    }

    private void validateHeaderType(JWSHeader header) {
        JOSEObjectType typ = header.getType();
        if (typ == null || !DPOP_MEDIA_TYPE.equalsIgnoreCase(typ.getType())) {
            throw new DpopValidationException("DPoP header typ must be dpop+jwt");
        }
    }

    private JWSAlgorithm validateAlgorithm(JWSHeader header) {
        JWSAlgorithm algorithm = header.getAlgorithm();
        if (algorithm == null || "none".equalsIgnoreCase(algorithm.getName())) {
            throw new DpopValidationException("DPoP header alg must not be missing or none");
        }
        if (!ALLOWED_RSA_ALGORITHMS.contains(algorithm) && !ALLOWED_EC_ALGORITHMS.contains(algorithm)) {
            throw new DpopValidationException("Unsupported DPoP signing algorithm: " + algorithm.getName());
        }
        return algorithm;
    }

    private JWK validateJwk(JWSHeader header) {
        JWK jwk = header.getJWK();
        if (jwk == null) {
            throw new DpopValidationException("DPoP header must embed a public jwk");
        }
        if (jwk.isPrivate()) {
            throw new DpopValidationException("DPoP header jwk must not contain private key material");
        }
        return jwk;
    }

    private void verifySignature(SignedJWT signedJwt, JWSAlgorithm algorithm, JWK jwk) {
        try {
            JWSVerifier verifier;
            if (ALLOWED_RSA_ALGORITHMS.contains(algorithm)) {
                if (!(jwk instanceof RSAKey rsaKey)) {
                    throw new DpopValidationException("DPoP RSA algorithm requires an RSA public jwk");
                }
                verifier = new RSASSAVerifier(rsaKey);
            } else {
                if (!(jwk instanceof ECKey ecKey)) {
                    throw new DpopValidationException("DPoP EC algorithm requires an EC public jwk");
                }
                verifier = new ECDSAVerifier(ecKey);
            }
            if (!signedJwt.verify(verifier)) {
                throw new DpopValidationException("DPoP proof cryptographic signature verification failed");
            }
        } catch (JOSEException ex) {
            throw new DpopValidationException("DPoP proof signature verification error", ex);
        }
    }

    private String computeThumbprint(JWK jwk) {
        try {
            return jwk.computeThumbprint("SHA-256").toString();
        } catch (JOSEException ex) {
            throw new DpopValidationException("Unable to compute DPoP JWK thumbprint", ex);
        }
    }

    private JWTClaimsSet extractClaims(SignedJWT signedJwt) {
        try {
            JWTClaimsSet claims = signedJwt.getJWTClaimsSet();
            if (claims == null) {
                throw new DpopValidationException("DPoP proof claims are missing");
            }
            return claims;
        } catch (ParseException ex) {
            throw new DpopValidationException("Unable to parse DPoP proof claims", ex);
        }
    }

    private String validateHttpMethod(JWTClaimsSet claims, String expectedHttpMethod) {
        String htm = getStringClaim(claims, "htm");
        if (htm == null || htm.isBlank()) {
            throw new DpopValidationException("DPoP htm claim is required");
        }
        if (!expectedHttpMethod.trim().equalsIgnoreCase(htm.trim())) {
            throw new DpopValidationException(
                    "DPoP htm mismatch: expected " + expectedHttpMethod + " but got " + htm
            );
        }
        return htm.trim().toUpperCase(Locale.ROOT);
    }

    private String validateHttpUri(JWTClaimsSet claims, String expectedHttpUri) {
        String htu = getStringClaim(claims, "htu");
        if (htu == null || htu.isBlank()) {
            throw new DpopValidationException("DPoP htu claim is required");
        }
        try {
            URI rawHtuUri = new URI(htu.trim());
            if (rawHtuUri.getRawQuery() != null || rawHtuUri.getRawFragment() != null) {
                throw new DpopValidationException("DPoP htu claim must not include query or fragment components");
            }
        } catch (URISyntaxException ex) {
            throw new DpopValidationException("Invalid DPoP htu claim URI", ex);
        }
        String normalizedClaimHtu = normalizeHtu(htu);
        String normalizedExpectedHtu = normalizeHtu(expectedHttpUri);
        if (!normalizedClaimHtu.equals(normalizedExpectedHtu)) {
            throw new DpopValidationException(
                    "DPoP htu mismatch: expected " + normalizedExpectedHtu + " but got " + normalizedClaimHtu
            );
        }
        return normalizedClaimHtu;
    }

    private Instant validateIssuedAt(JWTClaimsSet claims) {
        Date issueTime = claims.getIssueTime();
        if (issueTime == null) {
            throw new DpopValidationException("DPoP iat claim is required");
        }
        Instant issuedAt = issueTime.toInstant();
        Instant now = clock.instant();
        Instant earliestAllowed = now.minus(maxProofAge).minus(clockSkew);
        Instant latestAllowed = now.plus(clockSkew);
        if (issuedAt.isBefore(earliestAllowed)) {
            throw new DpopValidationException("DPoP proof iat is too old");
        }
        if (issuedAt.isAfter(latestAllowed)) {
            throw new DpopValidationException("DPoP proof iat is too far in the future");
        }
        return issuedAt;
    }

    private void validateAccessTokenHash(JWTClaimsSet claims, String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            return;
        }
        String ath = getStringClaim(claims, "ath");
        if (ath == null || ath.isBlank()) {
            throw new DpopValidationException("DPoP ath claim is required when presenting an access token");
        }
        String expectedAth = computeAccessTokenHash(accessToken);
        if (!constantTimeEquals(expectedAth, ath.trim())) {
            throw new DpopValidationException("DPoP ath claim does not match SHA-256 hash of access token");
        }
    }

    private String validateAndRecordJti(JWTClaimsSet claims, Instant issuedAt) {
        String jti = claims.getJWTID();
        if (jti == null || jti.isBlank()) {
            throw new DpopValidationException("DPoP jti claim is required");
        }
        String normalizedJti = jti.trim();
        Instant now = clock.instant();
        replayCache.entrySet().removeIf(entry -> !entry.getValue().isAfter(now));

        Instant expiresAt = issuedAt.plus(maxProofAge).plus(clockSkew);
        Instant previous = replayCache.putIfAbsent(normalizedJti, expiresAt);
        if (previous != null) {
            throw new DpopValidationException("DPoP jti replay detected: " + normalizedJti);
        }
        return normalizedJti;
    }

    private String getStringClaim(JWTClaimsSet claims, String name) {
        try {
            return claims.getStringClaim(name);
        } catch (ParseException ex) {
            throw new DpopValidationException("DPoP claim " + name + " must be a string", ex);
        }
    }

    private static boolean constantTimeEquals(String expected, String actual) {
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8)
        );
    }

    public record DpopValidationResult(
            String jwkThumbprint,
            String jti,
            String htm,
            String htu,
            Instant issuedAt
    ) {
    }

    public static class DpopValidationException extends RuntimeException {
        public DpopValidationException(String message) {
            super(message);
        }

        public DpopValidationException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

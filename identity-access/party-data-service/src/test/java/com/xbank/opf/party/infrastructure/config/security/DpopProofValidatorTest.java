package com.xbank.opf.party.infrastructure.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.xbank.opf.party.infrastructure.config.security.DpopProofValidator.DpopValidationException;
import com.xbank.opf.party.infrastructure.config.security.DpopProofValidator.DpopValidationResult;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class DpopProofValidatorTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-11-29T12:00:00Z");
    private static final String ACCESS_TOKEN = "eyJhbGciOiJSUzI1NiJ9.access-token-payload.signature";
    private static final String RESOURCE_URI = "https://api.xbank.ae/open-banking/v3.1/aisp/accounts";

    private static ECKey ecKey;
    private static RSAKey rsaKey;

    @BeforeAll
    static void generateKeys() throws Exception {
        ecKey = new ECKeyGenerator(Curve.P_256).keyID("ec-dpop-1").generate();
        rsaKey = new RSAKeyGenerator(2048).keyID("rsa-dpop-1").generate();
    }

    @Test
    void acceptsValidEs256DpopProofWithMatchingAthAndThumbprint() throws Exception {
        DpopProofValidator validator = fixedValidator(FIXED_NOW);
        String jti = "jti-" + UUID.randomUUID();
        String proof = signEcProof(
                new JWSHeader.Builder(JWSAlgorithm.ES256)
                        .type(new JOSEObjectType("dpop+jwt"))
                        .jwk(ecKey.toPublicJWK())
                        .build(),
                baseClaims(jti, "GET", RESOURCE_URI, FIXED_NOW, DpopProofValidator.computeAccessTokenHash(ACCESS_TOKEN))
        );

        String expectedThumbprint = ecKey.toPublicJWK().computeThumbprint("SHA-256").toString();
        DpopValidationResult result = validator.validate(
                proof,
                "GET",
                RESOURCE_URI + "?page=1#section",
                ACCESS_TOKEN,
                expectedThumbprint
        );

        assertThat(result.jti()).isEqualTo(jti);
        assertThat(result.htm()).isEqualTo("GET");
        assertThat(result.htu()).isEqualTo(RESOURCE_URI);
        assertThat(result.jwkThumbprint()).isEqualTo(expectedThumbprint);
        assertThat(result.issuedAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void acceptsValidPs256DpopProof() throws Exception {
        DpopProofValidator validator = fixedValidator(FIXED_NOW);
        String proof = signRsaProof(
                new JWSHeader.Builder(JWSAlgorithm.PS256)
                        .type(new JOSEObjectType("dpop+jwt"))
                        .jwk(rsaKey.toPublicJWK())
                        .build(),
                baseClaims("jti-rsa-1", "POST", RESOURCE_URI, FIXED_NOW, DpopProofValidator.computeAccessTokenHash(ACCESS_TOKEN))
        );

        DpopValidationResult result = validator.validate(proof, "POST", RESOURCE_URI, ACCESS_TOKEN);

        assertThat(result.jti()).isEqualTo("jti-rsa-1");
        assertThat(result.jwkThumbprint()).isEqualTo(rsaKey.toPublicJWK().computeThumbprint("SHA-256").toString());
    }

    @Test
    void rejectsWrongHeaderType() throws Exception {
        DpopProofValidator validator = fixedValidator(FIXED_NOW);
        String proof = signEcProof(
                new JWSHeader.Builder(JWSAlgorithm.ES256)
                        .type(JOSEObjectType.JWT)
                        .jwk(ecKey.toPublicJWK())
                        .build(),
                baseClaims("jti-typ", "GET", RESOURCE_URI, FIXED_NOW, DpopProofValidator.computeAccessTokenHash(ACCESS_TOKEN))
        );

        assertThatThrownBy(() -> validator.validate(proof, "GET", RESOURCE_URI, ACCESS_TOKEN))
                .isInstanceOf(DpopValidationException.class)
                .hasMessageContaining("dpop+jwt");
    }

    @Test
    void rejectsAlgNoneProof() {
        DpopProofValidator validator = fixedValidator(FIXED_NOW);
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"typ\":\"dpop+jwt\",\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"htm\":\"GET\",\"htu\":\"https://api.xbank.ae/open-banking/v3.1/aisp/accounts\",\"jti\":\"j1\",\"iat\":1795953600}".getBytes(StandardCharsets.UTF_8));
        String unsignedJwt = header + "." + payload + ".";

        assertThatThrownBy(() -> validator.validate(unsignedJwt, "GET", RESOURCE_URI, ACCESS_TOKEN))
                .isInstanceOf(DpopValidationException.class);
    }

    @Test
    void rejectsSymmetricHmacAlgorithm() throws Exception {
        DpopProofValidator validator = fixedValidator(FIXED_NOW);
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256)
                        .type(new JOSEObjectType("dpop+jwt"))
                        .jwk(ecKey.toPublicJWK())
                        .build(),
                baseClaims("jti-hs", "GET", RESOURCE_URI, FIXED_NOW, DpopProofValidator.computeAccessTokenHash(ACCESS_TOKEN))
        );
        jwt.sign(new MACSigner("0123456789abcdef0123456789abcdef"));

        assertThatThrownBy(() -> validator.validate(jwt.serialize(), "GET", RESOURCE_URI, ACCESS_TOKEN))
                .isInstanceOf(DpopValidationException.class)
                .hasMessageContaining("Unsupported DPoP signing algorithm");
    }

    @Test
    void rejectsMissingOrPrivateJwkInHeader() throws Exception {
        DpopProofValidator validator = fixedValidator(FIXED_NOW);
        String missingJwkProof = signEcProof(
                new JWSHeader.Builder(JWSAlgorithm.ES256)
                        .type(new JOSEObjectType("dpop+jwt"))
                        .build(),
                baseClaims("jti-no-jwk", "GET", RESOURCE_URI, FIXED_NOW, DpopProofValidator.computeAccessTokenHash(ACCESS_TOKEN))
        );

        assertThatThrownBy(() -> validator.validate(missingJwkProof, "GET", RESOURCE_URI, ACCESS_TOKEN))
                .isInstanceOf(DpopValidationException.class)
                .hasMessageContaining("public jwk");

        String rawPrivateHeaderJson = "{\"typ\":\"dpop+jwt\",\"alg\":\"ES256\",\"jwk\":" + ecKey.toJSONString() + "}";
        String rawPayloadJson = baseClaims(
                "jti-priv-jwk",
                "GET",
                RESOURCE_URI,
                FIXED_NOW,
                DpopProofValidator.computeAccessTokenHash(ACCESS_TOKEN)
        ).toString();
        String forgedPrivateJwkProof = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(rawPrivateHeaderJson.getBytes(StandardCharsets.UTF_8))
                + "."
                + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(rawPayloadJson.getBytes(StandardCharsets.UTF_8))
                + ".fakesignature";

        assertThatThrownBy(() -> validator.validate(forgedPrivateJwkProof, "GET", RESOURCE_URI, ACCESS_TOKEN))
                .isInstanceOf(DpopValidationException.class);
    }

    @Test
    void rejectsTamperedSignature() throws Exception {
        DpopProofValidator validator = fixedValidator(FIXED_NOW);
        String proof = signEcProof(
                new JWSHeader.Builder(JWSAlgorithm.ES256)
                        .type(new JOSEObjectType("dpop+jwt"))
                        .jwk(ecKey.toPublicJWK())
                        .build(),
                baseClaims("jti-tampered", "GET", RESOURCE_URI, FIXED_NOW, DpopProofValidator.computeAccessTokenHash(ACCESS_TOKEN))
        );
        String[] parts = proof.split("\\.");
        String tamperedSig = parts[2].substring(0, parts[2].length() - 2) + (parts[2].endsWith("AA") ? "BB" : "AA");
        String tamperedProof = parts[0] + "." + parts[1] + "." + tamperedSig;

        assertThatThrownBy(() -> validator.validate(tamperedProof, "GET", RESOURCE_URI, ACCESS_TOKEN))
                .isInstanceOf(DpopValidationException.class)
                .hasMessageContaining("signature");
    }

    @Test
    void rejectsMismatchedHtmAndHtuAndQueryInHtu() throws Exception {
        DpopProofValidator validator = fixedValidator(FIXED_NOW);
        String wrongMethod = signEcProof(
                ecHeader(),
                baseClaims("jti-htm", "POST", RESOURCE_URI, FIXED_NOW, DpopProofValidator.computeAccessTokenHash(ACCESS_TOKEN))
        );
        assertThatThrownBy(() -> validator.validate(wrongMethod, "GET", RESOURCE_URI, ACCESS_TOKEN))
                .isInstanceOf(DpopValidationException.class)
                .hasMessageContaining("htm");

        String wrongUri = signEcProof(
                ecHeader(),
                baseClaims("jti-htu", "GET", "https://api.xbank.ae/open-banking/v3.1/pisp/payments", FIXED_NOW, DpopProofValidator.computeAccessTokenHash(ACCESS_TOKEN))
        );
        assertThatThrownBy(() -> validator.validate(wrongUri, "GET", RESOURCE_URI, ACCESS_TOKEN))
                .isInstanceOf(DpopValidationException.class)
                .hasMessageContaining("htu");

        String htuWithQuery = signEcProof(
                ecHeader(),
                baseClaims("jti-htu-q", "GET", RESOURCE_URI + "?limit=10", FIXED_NOW, DpopProofValidator.computeAccessTokenHash(ACCESS_TOKEN))
        );
        assertThatThrownBy(() -> validator.validate(htuWithQuery, "GET", RESOURCE_URI, ACCESS_TOKEN))
                .isInstanceOf(DpopValidationException.class)
                .hasMessageContaining("query or fragment");
    }

    @Test
    void rejectsStaleOrFutureIssuedAtTimestamps() throws Exception {
        DpopProofValidator validator = fixedValidator(FIXED_NOW);
        String staleProof = signEcProof(
                ecHeader(),
                baseClaims("jti-old", "GET", RESOURCE_URI, FIXED_NOW.minusSeconds(66), DpopProofValidator.computeAccessTokenHash(ACCESS_TOKEN))
        );
        assertThatThrownBy(() -> validator.validate(staleProof, "GET", RESOURCE_URI, ACCESS_TOKEN))
                .isInstanceOf(DpopValidationException.class)
                .hasMessageContaining("too old");

        String futureProof = signEcProof(
                ecHeader(),
                baseClaims("jti-future", "GET", RESOURCE_URI, FIXED_NOW.plusSeconds(10), DpopProofValidator.computeAccessTokenHash(ACCESS_TOKEN))
        );
        assertThatThrownBy(() -> validator.validate(futureProof, "GET", RESOURCE_URI, ACCESS_TOKEN))
                .isInstanceOf(DpopValidationException.class)
                .hasMessageContaining("future");
    }

    @Test
    void rejectsReplayedJtiWithinReplayWindowAndEvictsAfterExpiry() throws Exception {
        AtomicReference<Instant> currentTime = new AtomicReference<>(FIXED_NOW);
        Clock mutableClock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return currentTime.get();
            }
        };

        DpopProofValidator validator = new DpopProofValidator(mutableClock, Duration.ofSeconds(60), Duration.ofSeconds(5));
        String proof = signEcProof(
                ecHeader(),
                baseClaims("jti-replay-1", "GET", RESOURCE_URI, FIXED_NOW, DpopProofValidator.computeAccessTokenHash(ACCESS_TOKEN))
        );

        validator.validate(proof, "GET", RESOURCE_URI, ACCESS_TOKEN);

        assertThatThrownBy(() -> validator.validate(proof, "GET", RESOURCE_URI, ACCESS_TOKEN))
                .isInstanceOf(DpopValidationException.class)
                .hasMessageContaining("replay");

        // Advance time past replay expiry and submit a freshly signed proof with same jti
        Instant later = FIXED_NOW.plusSeconds(70);
        currentTime.set(later);
        String freshProof = signEcProof(
                ecHeader(),
                baseClaims("jti-replay-1", "GET", RESOURCE_URI, later, DpopProofValidator.computeAccessTokenHash(ACCESS_TOKEN))
        );
        DpopValidationResult result = validator.validate(freshProof, "GET", RESOURCE_URI, ACCESS_TOKEN);
        assertThat(result.jti()).isEqualTo("jti-replay-1");
    }

    @Test
    void rejectsMissingOrMismatchedAthAndMismatchedThumbprint() throws Exception {
        DpopProofValidator validator = fixedValidator(FIXED_NOW);
        String missingAthProof = signEcProof(
                ecHeader(),
                baseClaims("jti-no-ath", "GET", RESOURCE_URI, FIXED_NOW, null)
        );
        assertThatThrownBy(() -> validator.validate(missingAthProof, "GET", RESOURCE_URI, ACCESS_TOKEN))
                .isInstanceOf(DpopValidationException.class)
                .hasMessageContaining("ath");

        String wrongAthProof = signEcProof(
                ecHeader(),
                baseClaims("jti-bad-ath", "GET", RESOURCE_URI, FIXED_NOW, DpopProofValidator.computeAccessTokenHash("other-token"))
        );
        assertThatThrownBy(() -> validator.validate(wrongAthProof, "GET", RESOURCE_URI, ACCESS_TOKEN))
                .isInstanceOf(DpopValidationException.class)
                .hasMessageContaining("SHA-256");

        String validProof = signEcProof(
                ecHeader(),
                baseClaims("jti-bad-jkt", "GET", RESOURCE_URI, FIXED_NOW, DpopProofValidator.computeAccessTokenHash(ACCESS_TOKEN))
        );
        assertThatThrownBy(() -> validator.validate(validProof, "GET", RESOURCE_URI, ACCESS_TOKEN, "wrong-thumbprint"))
                .isInstanceOf(DpopValidationException.class)
                .hasMessageContaining("cnf.jkt");
    }

    private static DpopProofValidator fixedValidator(Instant now) {
        return new DpopProofValidator(Clock.fixed(now, ZoneOffset.UTC), Duration.ofSeconds(60), Duration.ofSeconds(5));
    }

    private static JWSHeader ecHeader() {
        return new JWSHeader.Builder(JWSAlgorithm.ES256)
                .type(new JOSEObjectType("dpop+jwt"))
                .jwk(ecKey.toPublicJWK())
                .build();
    }

    private static JWTClaimsSet baseClaims(String jti, String htm, String htu, Instant iat, String ath) {
        JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
                .jwtID(jti)
                .issueTime(Date.from(iat))
                .claim("htm", htm)
                .claim("htu", htu);
        if (ath != null) {
            builder.claim("ath", ath);
        }
        return builder.build();
    }

    private static String signEcProof(JWSHeader header, JWTClaimsSet claims) throws Exception {
        SignedJWT jwt = new SignedJWT(header, claims);
        jwt.sign(new ECDSASigner(ecKey));
        return jwt.serialize();
    }

    private static String signRsaProof(JWSHeader header, JWTClaimsSet claims) throws Exception {
        SignedJWT jwt = new SignedJWT(header, claims);
        jwt.sign(new RSASSASigner(rsaKey));
        return jwt.serialize();
    }
}

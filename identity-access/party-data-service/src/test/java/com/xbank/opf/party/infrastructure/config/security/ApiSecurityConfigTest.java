package com.xbank.opf.party.infrastructure.config.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.xbank.opf.party.application.port.in.ManageConsentUseCase;
import com.xbank.opf.party.application.port.in.ProvisionTppUseCase;
import com.xbank.opf.party.application.port.in.TppProvisioningCommand;
import com.xbank.opf.party.application.port.in.TppProvisioningResult;
import com.xbank.opf.party.domain.model.Consent;
import com.xbank.opf.party.domain.model.ConsentScope;
import com.xbank.opf.party.domain.model.TppApplication;
import com.xbank.opf.party.domain.model.TppReviewerDecision;
import com.xbank.opf.party.domain.port.out.IdpClient;
import com.xbank.opf.party.infrastructure.adapter.in.web.ConsentController;
import com.xbank.opf.party.infrastructure.adapter.in.web.TppProvisioningController;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {ConsentController.class, TppProvisioningController.class})
@Import(ApiSecurityConfig.class)
class ApiSecurityConfigTest {
    private static final String ISSUER = "https://idp.example.xbank.test/realms/opf-v3";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ManageConsentUseCase manageConsentUseCase;

    @MockBean
    private ProvisionTppUseCase provisionTppUseCase;

    @MockBean
    private JwtDecoder jwtDecoder;

    @Test
    void rejectsInternalConsentCreationWithoutJwt() throws Exception {
        mockMvc.perform(post("/internal/sca/consent")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsTppIdentityOnInternalConsentApi() throws Exception {
        mockMvc.perform(post("/internal/sca/consent")
                        .with(jwt().jwt(token -> baseToken(token)
                                .audience(List.of("opf-developer-api"))
                                .claim("scope", "portal:tpp.apply")
                                .claim("opf_identity_type", "TPP")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void allowsInternalOperatorWithConsentScopeAndBoundClient() throws Exception {
        given(manageConsentUseCase.createConsent(isNull(), isNull()))
                .willReturn(Consent.create(
                        "c-11111111-1111-4111-8111-111111111111",
                        ConsentScope.parseRequired("accounts balances"),
                        Instant.parse("2026-07-02T08:00:00Z"),
                        Duration.ofMinutes(15)
                ));

        mockMvc.perform(post("/internal/sca/consent")
                        .with(jwt().jwt(token -> baseToken(token)
                                .audience(List.of("opf-internal-api"))
                                .claim("scope", "internal:consent.manage")
                                .claim("opf_identity_type", "INTERNAL_OPERATOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated());

        verify(manageConsentUseCase).createConsent(isNull(), isNull());
    }

    @Test
    void rejectsTppProvisioningWhenInternalScopeIsMissing() throws Exception {
        mockMvc.perform(post("/internal/keycloak/provision")
                        .with(jwt().jwt(token -> baseToken(token)
                                .audience(List.of("opf-internal-api"))
                                .claim("scope", "internal:consent.manage")
                                .claim("opf_identity_type", "INTERNAL_OPERATOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void allowsTppProvisioningWithProvisioningScopeAndLfiIdentity() throws Exception {
        TppApplication application = TppApplication.submit(
                "tpp-app-123",
                "Nebras Pay",
                ConsentScope.parseRequired("accounts balances"),
                24.0d,
                TppReviewerDecision.NOT_REQUIRED,
                null,
                List.of(),
                Instant.parse("2026-07-02T08:00:00Z")
        );
        IdpClient client = new IdpClient(
                "keycloak",
                "tpp-nebras-pay",
                "secret",
                Instant.parse("2026-07-02T08:00:01Z")
        );
        given(provisionTppUseCase.provisionTpp(any(TppProvisioningCommand.class)))
                .willReturn(new TppProvisioningResult(
                        application.provision(client, Instant.parse("2026-07-02T08:00:01Z")),
                        client
                ));

        mockMvc.perform(post("/internal/keycloak/provision")
                        .with(jwt().jwt(token -> baseToken(token)
                                .audience(List.of("opf-internal-api"))
                                .claim("scope", "internal:tpp.provision")
                                .claim("opf_identity_type", "LFI")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tppName\":\"Nebras Pay\",\"requestedScopes\":\"accounts balances\"}"))
                .andExpect(status().isCreated());

        verify(provisionTppUseCase).provisionTpp(any(TppProvisioningCommand.class));
    }

    @Test
    void enforcesDpopProofHeaderForJktBoundToken() throws Exception {
        ECKey dpopKey = new ECKeyGenerator(Curve.P_256).keyID("mvc-dpop-1").generate();
        String jkt = dpopKey.toPublicJWK().computeThumbprint("SHA-256").toString();

        // Missing DPoP header for jkt-bound token -> 403 Forbidden
        mockMvc.perform(post("/internal/sca/consent")
                        .with(jwt().jwt(token -> token
                                .tokenValue("bound-access-token")
                                .issuer(ISSUER)
                                .subject("operator-123")
                                .expiresAt(Instant.now().plus(Duration.ofMinutes(10)))
                                .audience(List.of("opf-internal-api"))
                                .claim("scope", "internal:consent.manage")
                                .claim("opf_identity_type", "INTERNAL_OPERATOR")
                                .claim("client_id", "identity-access-test-client")
                                .claim("cnf", Map.of("jkt", jkt))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        // Valid DPoP proof header matching cnf.jkt + htm + htu + ath -> 201 Created
        given(manageConsentUseCase.createConsent(isNull(), isNull()))
                .willReturn(Consent.create(
                        "c-22222222-2222-4222-8222-222222222222",
                        ConsentScope.parseRequired("accounts balances"),
                        Instant.parse("2026-11-29T12:00:00Z"),
                        Duration.ofMinutes(15)
                ));

        SignedJWT dpopJwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.ES256)
                        .type(new JOSEObjectType("dpop+jwt"))
                        .jwk(dpopKey.toPublicJWK())
                        .build(),
                new JWTClaimsSet.Builder()
                        .jwtID("jti-" + UUID.randomUUID())
                        .issueTime(Date.from(Instant.now()))
                        .claim("htm", "POST")
                        .claim("htu", "http://localhost/internal/sca/consent")
                        .claim("ath", DpopProofValidator.computeAccessTokenHash("bound-access-token"))
                        .build()
        );
        dpopJwt.sign(new ECDSASigner(dpopKey));

        mockMvc.perform(post("/internal/sca/consent")
                        .header("DPoP", dpopJwt.serialize())
                        .with(jwt().jwt(token -> token
                                .tokenValue("bound-access-token")
                                .issuer(ISSUER)
                                .subject("operator-123")
                                .expiresAt(Instant.now().plus(Duration.ofMinutes(10)))
                                .audience(List.of("opf-internal-api"))
                                .claim("scope", "internal:consent.manage")
                                .claim("opf_identity_type", "INTERNAL_OPERATOR")
                                .claim("client_id", "identity-access-test-client")
                                .claim("cnf", Map.of("jkt", jkt))))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated());
    }

    private org.springframework.security.oauth2.jwt.Jwt.Builder baseToken(
            org.springframework.security.oauth2.jwt.Jwt.Builder token
    ) {
        return token
                .issuer(ISSUER)
                .subject("operator-123")
                .expiresAt(Instant.now().plus(Duration.ofMinutes(10)))
                .claim("client_id", "identity-access-test-client")
                .claim("cnf", Map.of("x5t#S256", "certificate-thumbprint"));
    }
}

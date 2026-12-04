package com.xbank.opf.party.infrastructure.adapter.out.persistence;

import com.xbank.opf.party.domain.model.*;
import com.xbank.opf.party.infrastructure.config.security.OpenFinanceSecurityProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class OpenFinanceSecurityPropertiesAndDocumentsTest {

    @Test
    void exercisesSecurityPropertiesGettersAndSetters() {
        OpenFinanceSecurityProperties props = new OpenFinanceSecurityProperties();
        props.setIssuer("https://idp.test/realms/custom");
        props.setInternalAudience("internal-aud");
        props.setDeveloperAudience("dev-aud");
        props.setOpenFinanceAudience("of-aud");
        props.setRequireClientBinding(false);
        props.setIdentityTypeClaimNames(List.of("custom_claim"));
        props.setInternalIdentityTypes(Set.of("OP"));
        props.setTppIdentityTypes(Set.of("TPP_CUSTOM"));
        props.setCustomerIdentityTypes(Set.of("CUST"));

        assertThat(props.getIssuer()).isEqualTo("https://idp.test/realms/custom");
        assertThat(props.getInternalAudience()).isEqualTo("internal-aud");
        assertThat(props.getDeveloperAudience()).isEqualTo("dev-aud");
        assertThat(props.getOpenFinanceAudience()).isEqualTo("of-aud");
        assertThat(props.isRequireClientBinding()).isFalse();
        assertThat(props.getIdentityTypeClaimNames()).containsExactly("custom_claim");
        assertThat(props.getInternalIdentityTypes()).containsExactly("OP");
        assertThat(props.getTppIdentityTypes()).containsExactly("TPP_CUSTOM");
        assertThat(props.getCustomerIdentityTypes()).containsExactly("CUST");

        props.setIdentityTypeClaimNames(null);
        assertThat(props.getIdentityTypeClaimNames()).isEmpty();
    }

    @Test
    void mapsPartyProfileConsentAndTppApplicationDocuments() {
        Instant now = Instant.parse("2026-12-04T10:00:00Z");

        PartyProfile profile = new PartyProfile(
                "party-1", "784-1990-1234567-1", "Amina Al Mansoori",
                "amina@xbank.ae", "+971500000001", "VERIFIED", now, now.plusSeconds(30)
        );
        PartyProfileDocument profileDoc = PartyProfileDocument.fromDomain(profile);
        profileDoc.setPartyId("party-2");
        profileDoc.setNationalId("784-1990-9999999-1");
        profileDoc.setFullName("Zayd Al Nahyan");
        profileDoc.setEmail("zayd@xbank.ae");
        profileDoc.setPhoneNumber("+971500000002");
        profileDoc.setKycStatus("PENDING");
        profileDoc.setCreatedAt(now);
        profileDoc.setUpdatedAt(now.plusSeconds(60));
        PartyProfile roundTripProfile = profileDoc.toDomain();
        assertThat(profileDoc.getPartyId()).isEqualTo("party-2");
        assertThat(profileDoc.getNationalId()).isEqualTo("784-1990-9999999-1");
        assertThat(profileDoc.getFullName()).isEqualTo("Zayd Al Nahyan");
        assertThat(profileDoc.getEmail()).isEqualTo("zayd@xbank.ae");
        assertThat(profileDoc.getPhoneNumber()).isEqualTo("+971500000002");
        assertThat(profileDoc.getKycStatus()).isEqualTo("PENDING");
        assertThat(roundTripProfile.partyId()).isEqualTo("party-2");

        Consent consent = Consent.create("c-100", new ConsentScope(Set.of("accounts", "balances")), now, Duration.ofMinutes(10));
        ConsentDocument consentDoc = ConsentDocument.fromDomain(consent);
        consentDoc.setConsentId("c-200");
        consentDoc.setScopes(Set.of("payments"));
        consentDoc.setStatus(ConsentStatus.AUTHORISED);
        consentDoc.setCreatedAt(now);
        consentDoc.setExpiresAt(now.plusSeconds(600));
        consentDoc.setAuthorisedAt(now.plusSeconds(10));
        consentDoc.setRevokedAt(null);
        assertThat(consentDoc.getConsentId()).isEqualTo("c-200");
        assertThat(consentDoc.getScopes()).containsExactly("payments");
        assertThat(consentDoc.getStatus()).isEqualTo(ConsentStatus.AUTHORISED);
        assertThat(consentDoc.getCreatedAt()).isEqualTo(now);
        assertThat(consentDoc.getExpiresAt()).isEqualTo(now.plusSeconds(600));
        assertThat(consentDoc.getAuthorisedAt()).isEqualTo(now.plusSeconds(10));
        assertThat(consentDoc.getRevokedAt()).isNull();
        assertThat(consentDoc.toDomain().consentId()).isEqualTo("c-200");

        TppApplication app = new TppApplication(
                "tpp-1",
                "Nebras Fintech",
                new ConsentScope(Set.of("accounts")),
                15.0,
                TppRiskRating.LOW,
                TppAdmissionStatus.PROVISIONED,
                TppReviewerDecision.APPROVED,
                "reviewer@xbank.ae",
                List.of(new TppEvidence("LICENSE", "doc://1", now)),
                List.of(new TppAuditEvent("SUBMITTED", "system", "ok", now)),
                now,
                now.plusSeconds(5),
                now.plusSeconds(10),
                "keycloak",
                "client-1"
        );
        TppApplicationDocument appDoc = TppApplicationDocument.fromDomain(app);
        TppApplication roundTripApp = appDoc.toDomain();
        assertThat(roundTripApp.applicationId()).isEqualTo("tpp-1");
        assertThat(roundTripApp.evidence()).hasSize(1);
        assertThat(roundTripApp.auditTrail()).hasSize(1);

        TppApplicationDocument emptyNested = new TppApplicationDocument();
        emptyNested.setApplicationId("tpp-2");
        emptyNested.setTppName("Beta");
        emptyNested.setRequestedScopes(Set.of("balances"));
        emptyNested.setRiskScore(42.0);
        emptyNested.setRiskRating(TppRiskRating.MEDIUM);
        emptyNested.setStatus(TppAdmissionStatus.REQUIRES_REVIEW);
        emptyNested.setReviewerDecision(TppReviewerDecision.NOT_REQUIRED);
        emptyNested.setReviewer("ops");
        emptyNested.setSubmittedAt(now);
        emptyNested.setDecidedAt(now);
        emptyNested.setProvisionedAt(null);
        emptyNested.setIdpProvider("keycloak");
        emptyNested.setClientId("client-2");
        TppApplicationDocument.EvidenceDocument evDoc = new TppApplicationDocument.EvidenceDocument();
        evDoc.setEvidenceType("AML");
        evDoc.setReference("doc://2");
        evDoc.setCapturedAt(now);
        emptyNested.setEvidence(List.of(evDoc));
        TppApplicationDocument.AuditEventDocument auditDoc = new TppApplicationDocument.AuditEventDocument();
        auditDoc.setEventType("REVIEW");
        auditDoc.setActor("ops");
        auditDoc.setNote("pending");
        auditDoc.setOccurredAt(now);
        emptyNested.setAuditTrail(List.of(auditDoc));

        assertThat(emptyNested.getApplicationId()).isEqualTo("tpp-2");
        assertThat(emptyNested.getTppName()).isEqualTo("Beta");
        assertThat(emptyNested.getRequestedScopes()).containsExactly("balances");
        assertThat(emptyNested.getRiskScore()).isEqualTo(42.0);
        assertThat(emptyNested.getRiskRating()).isEqualTo(TppRiskRating.MEDIUM);
        assertThat(emptyNested.getStatus()).isEqualTo(TppAdmissionStatus.REQUIRES_REVIEW);
        assertThat(emptyNested.getReviewerDecision()).isEqualTo(TppReviewerDecision.NOT_REQUIRED);
        assertThat(emptyNested.getReviewer()).isEqualTo("ops");
        assertThat(emptyNested.getEvidence()).hasSize(1);
        assertThat(emptyNested.getAuditTrail()).hasSize(1);
        assertThat(emptyNested.getSubmittedAt()).isEqualTo(now);
        assertThat(emptyNested.getDecidedAt()).isEqualTo(now);
        assertThat(emptyNested.getProvisionedAt()).isNull();
        assertThat(emptyNested.getIdpProvider()).isEqualTo("keycloak");
        assertThat(emptyNested.getClientId()).isEqualTo("client-2");
        assertThat(emptyNested.toDomain().clientId()).isEqualTo("client-2");
    }
}

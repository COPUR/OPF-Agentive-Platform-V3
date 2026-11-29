package com.xbank.opf.party.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.xbank.opf.party.domain.model.Consent;
import com.xbank.opf.party.domain.model.ConsentScope;
import com.xbank.opf.party.domain.model.PartyProfile;
import com.xbank.opf.party.domain.model.TppApplication;
import com.xbank.opf.party.domain.model.TppEvidence;
import com.xbank.opf.party.domain.model.TppReviewerDecision;
import com.xbank.opf.party.domain.port.out.IdpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

class MongoPersistenceAdaptersTest {

    private static final Instant NOW = Instant.parse("2026-11-29T12:00:00Z");

    @Test
    void consentMongoAdapterRoundTripsDomainConsentAndDeclaresIndexes() {
        ConsentMongoRepository mongoRepo = mock(ConsentMongoRepository.class);
        when(mongoRepo.save(any(ConsentDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        MongoConsentRepositoryAdapter adapter = new MongoConsentRepositoryAdapter(mongoRepo);
        Consent consent = Consent.create("consent-mongo-1", ConsentScope.parseRequired("accounts balances"), NOW, Duration.ofMinutes(30))
                .authorize(NOW.plusSeconds(10));

        Consent saved = adapter.save(consent);
        assertThat(saved).isEqualTo(consent);
        verify(mongoRepo).save(any(ConsentDocument.class));

        when(mongoRepo.findById("consent-mongo-1")).thenReturn(Optional.of(ConsentDocument.fromDomain(consent)));
        assertThat(adapter.findById("consent-mongo-1")).contains(consent);

        Document docAnnotation = ConsentDocument.class.getAnnotation(Document.class);
        CompoundIndex compoundIndex = ConsentDocument.class.getAnnotation(CompoundIndex.class);
        assertThat(docAnnotation).isNotNull();
        assertThat(docAnnotation.collection()).isEqualTo("consents");
        assertThat(compoundIndex).isNotNull();
        assertThat(compoundIndex.name()).isEqualTo("idx_consent_status_expires");
    }

    @Test
    void tppApplicationMongoAdapterRoundTripsFullAggregateIncludingAuditAndEvidence() {
        TppApplicationMongoRepository mongoRepo = mock(TppApplicationMongoRepository.class);
        when(mongoRepo.save(any(TppApplicationDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        MongoTppApplicationRepositoryAdapter adapter = new MongoTppApplicationRepositoryAdapter(mongoRepo);
        TppApplication submitted = TppApplication.submit(
                "tpp-app-001",
                "Gulf Fintech LLC",
                ConsentScope.parseRequired("accounts payments"),
                78.5d,
                TppReviewerDecision.APPROVED,
                "compliance-officer-1",
                List.of(new TppEvidence("CBUAE_LICENSE", "LIC-2026-991", NOW)),
                NOW
        );
        IdpClient client = new IdpClient("keycloak", "tpp-gulf-fintech-001", "secret-val", NOW.plusSeconds(5));
        TppApplication provisioned = submitted.provision(client, NOW.plusSeconds(5));

        TppApplication saved = adapter.save(provisioned);
        assertThat(saved).isEqualTo(provisioned);
        assertThat(saved.evidence()).hasSize(1);
        assertThat(saved.auditTrail()).isNotEmpty();

        when(mongoRepo.findById("tpp-app-001")).thenReturn(Optional.of(TppApplicationDocument.fromDomain(provisioned)));
        assertThat(adapter.findById("tpp-app-001")).contains(provisioned);

        Document docAnnotation = TppApplicationDocument.class.getAnnotation(Document.class);
        CompoundIndex compoundIndex = TppApplicationDocument.class.getAnnotation(CompoundIndex.class);
        assertThat(docAnnotation).isNotNull();
        assertThat(docAnnotation.collection()).isEqualTo("tppApplications");
        assertThat(compoundIndex).isNotNull();
        assertThat(compoundIndex.name()).isEqualTo("idx_tpp_status_risk");
    }

    @Test
    void partyDataRepositoryAdapterUsesTypedPartyProfileDocumentAndUniqueNationalIdIndex() throws Exception {
        PartyDataMongoRepository mongoRepo = mock(PartyDataMongoRepository.class);
        when(mongoRepo.save(any(PartyProfileDocument.class))).thenAnswer(inv -> inv.getArgument(0));

        PartyDataRepositoryAdapter adapter = new PartyDataRepositoryAdapter(mongoRepo);
        PartyProfile profile = new PartyProfile(
                "party-100",
                "784-1990-1234567-1",
                "Aisha Al Mansoori",
                "aisha@example.ae",
                "+971501234567",
                "VERIFIED",
                NOW,
                NOW
        );

        PartyProfile saved = adapter.save(profile);
        assertThat(saved).isEqualTo(profile);

        PartyProfileDocument doc = PartyProfileDocument.fromDomain(profile);
        when(mongoRepo.findById("party-100")).thenReturn(Optional.of(doc));
        when(mongoRepo.findByNationalId("784-1990-1234567-1")).thenReturn(Optional.of(doc));

        assertThat(adapter.findById("party-100")).contains(profile);
        assertThat(adapter.findByNationalId("784-1990-1234567-1")).contains(profile);

        Document docAnnotation = PartyProfileDocument.class.getAnnotation(Document.class);
        Indexed nationalIdIndex = PartyProfileDocument.class.getDeclaredField("nationalId").getAnnotation(Indexed.class);
        assertThat(docAnnotation).isNotNull();
        assertThat(docAnnotation.collection()).isEqualTo("partyProfiles");
        assertThat(nationalIdIndex).isNotNull();
        assertThat(nationalIdIndex.unique()).isTrue();
    }

    @Test
    void persistenceAdaptersRespectConditionalPersistenceModeProperty() {
        ConditionalOnProperty mongoConsent = MongoConsentRepositoryAdapter.class.getAnnotation(ConditionalOnProperty.class);
        ConditionalOnProperty mongoTpp = MongoTppApplicationRepositoryAdapter.class.getAnnotation(ConditionalOnProperty.class);
        ConditionalOnProperty inMemConsent = InMemoryConsentRepository.class.getAnnotation(ConditionalOnProperty.class);
        ConditionalOnProperty inMemTpp = InMemoryTppApplicationRepository.class.getAnnotation(ConditionalOnProperty.class);

        assertThat(mongoConsent.name()).containsExactly("opf.persistence.mode");
        assertThat(mongoConsent.havingValue()).isEqualTo("mongodb");
        assertThat(mongoTpp.name()).containsExactly("opf.persistence.mode");
        assertThat(mongoTpp.havingValue()).isEqualTo("mongodb");

        assertThat(inMemConsent.name()).containsExactly("opf.persistence.mode");
        assertThat(inMemConsent.havingValue()).isEqualTo("in-memory");
        assertThat(inMemConsent.matchIfMissing()).isTrue();
        assertThat(inMemTpp.name()).containsExactly("opf.persistence.mode");
        assertThat(inMemTpp.havingValue()).isEqualTo("in-memory");
        assertThat(inMemTpp.matchIfMissing()).isTrue();
    }
}

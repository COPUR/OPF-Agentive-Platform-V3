package com.xbank.opf.party.infrastructure.adapter.out.persistence;

import com.xbank.opf.party.domain.model.Consent;
import com.xbank.opf.party.domain.model.ConsentScope;
import com.xbank.opf.party.domain.model.ConsentStatus;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "consents")
@CompoundIndex(name = "idx_consent_status_expires", def = "{'status': 1, 'expiresAt': 1}")
public class ConsentDocument {

    @Id
    private String consentId;

    private Set<String> scopes;

    @Indexed
    private ConsentStatus status;

    private Instant createdAt;

    @Indexed
    private Instant expiresAt;

    private Instant authorisedAt;
    private Instant revokedAt;

    public ConsentDocument() {
    }

    public ConsentDocument(
            String consentId,
            Set<String> scopes,
            ConsentStatus status,
            Instant createdAt,
            Instant expiresAt,
            Instant authorisedAt,
            Instant revokedAt
    ) {
        this.consentId = consentId;
        this.scopes = scopes == null ? Set.of() : new LinkedHashSet<>(scopes);
        this.status = status;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.authorisedAt = authorisedAt;
        this.revokedAt = revokedAt;
    }

    public static ConsentDocument fromDomain(Consent consent) {
        return new ConsentDocument(
                consent.consentId(),
                consent.scope().values(),
                consent.status(),
                consent.createdAt(),
                consent.expiresAt(),
                consent.authorisedAt(),
                consent.revokedAt()
        );
    }

    public Consent toDomain() {
        return new Consent(
                consentId,
                new ConsentScope(scopes),
                status,
                createdAt,
                expiresAt,
                authorisedAt,
                revokedAt
        );
    }

    public String getConsentId() {
        return consentId;
    }

    public void setConsentId(String consentId) {
        this.consentId = consentId;
    }

    public Set<String> getScopes() {
        return scopes;
    }

    public void setScopes(Set<String> scopes) {
        this.scopes = scopes == null ? Set.of() : new LinkedHashSet<>(scopes);
    }

    public ConsentStatus getStatus() {
        return status;
    }

    public void setStatus(ConsentStatus status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Instant getAuthorisedAt() {
        return authorisedAt;
    }

    public void setAuthorisedAt(Instant authorisedAt) {
        this.authorisedAt = authorisedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(Instant revokedAt) {
        this.revokedAt = revokedAt;
    }
}

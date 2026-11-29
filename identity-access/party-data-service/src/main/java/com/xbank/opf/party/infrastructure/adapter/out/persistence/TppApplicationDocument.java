package com.xbank.opf.party.infrastructure.adapter.out.persistence;

import com.xbank.opf.party.domain.model.ConsentScope;
import com.xbank.opf.party.domain.model.TppAdmissionStatus;
import com.xbank.opf.party.domain.model.TppApplication;
import com.xbank.opf.party.domain.model.TppAuditEvent;
import com.xbank.opf.party.domain.model.TppEvidence;
import com.xbank.opf.party.domain.model.TppReviewerDecision;
import com.xbank.opf.party.domain.model.TppRiskRating;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "tppApplications")
@CompoundIndex(name = "idx_tpp_status_risk", def = "{'status': 1, 'riskRating': 1}")
public class TppApplicationDocument {

    @Id
    private String applicationId;

    @Indexed
    private String tppName;

    private Set<String> requestedScopes;
    private double riskScore;

    @Indexed
    private TppRiskRating riskRating;

    @Indexed
    private TppAdmissionStatus status;

    private TppReviewerDecision reviewerDecision;
    private String reviewer;
    private List<EvidenceDocument> evidence;
    private List<AuditEventDocument> auditTrail;
    private Instant submittedAt;
    private Instant decidedAt;
    private Instant provisionedAt;
    private String idpProvider;

    @Indexed(sparse = true)
    private String clientId;

    public TppApplicationDocument() {
    }

    public static TppApplicationDocument fromDomain(TppApplication application) {
        TppApplicationDocument doc = new TppApplicationDocument();
        doc.applicationId = application.applicationId();
        doc.tppName = application.tppName();
        doc.requestedScopes = new LinkedHashSet<>(application.requestedScope().values());
        doc.riskScore = application.riskScore();
        doc.riskRating = application.riskRating();
        doc.status = application.status();
        doc.reviewerDecision = application.reviewerDecision();
        doc.reviewer = application.reviewer();
        doc.evidence = application.evidence().stream()
                .map(e -> new EvidenceDocument(e.evidenceType(), e.reference(), e.capturedAt()))
                .toList();
        doc.auditTrail = application.auditTrail().stream()
                .map(a -> new AuditEventDocument(a.eventType(), a.actor(), a.note(), a.occurredAt()))
                .toList();
        doc.submittedAt = application.submittedAt();
        doc.decidedAt = application.decidedAt();
        doc.provisionedAt = application.provisionedAt();
        doc.idpProvider = application.idpProvider();
        doc.clientId = application.clientId();
        return doc;
    }

    public TppApplication toDomain() {
        List<TppEvidence> domainEvidence = evidence == null
                ? List.of()
                : evidence.stream()
                .map(e -> new TppEvidence(e.getEvidenceType(), e.getReference(), e.getCapturedAt()))
                .toList();
        List<TppAuditEvent> domainAudit = auditTrail == null
                ? List.of()
                : auditTrail.stream()
                .map(a -> new TppAuditEvent(a.getEventType(), a.getActor(), a.getNote(), a.getOccurredAt()))
                .toList();
        return new TppApplication(
                applicationId,
                tppName,
                new ConsentScope(requestedScopes),
                riskScore,
                riskRating,
                status,
                reviewerDecision,
                reviewer,
                domainEvidence,
                domainAudit,
                submittedAt,
                decidedAt,
                provisionedAt,
                idpProvider,
                clientId
        );
    }

    public String getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(String applicationId) {
        this.applicationId = applicationId;
    }

    public String getTppName() {
        return tppName;
    }

    public void setTppName(String tppName) {
        this.tppName = tppName;
    }

    public Set<String> getRequestedScopes() {
        return requestedScopes;
    }

    public void setRequestedScopes(Set<String> requestedScopes) {
        this.requestedScopes = requestedScopes;
    }

    public double getRiskScore() {
        return riskScore;
    }

    public void setRiskScore(double riskScore) {
        this.riskScore = riskScore;
    }

    public TppRiskRating getRiskRating() {
        return riskRating;
    }

    public void setRiskRating(TppRiskRating riskRating) {
        this.riskRating = riskRating;
    }

    public TppAdmissionStatus getStatus() {
        return status;
    }

    public void setStatus(TppAdmissionStatus status) {
        this.status = status;
    }

    public TppReviewerDecision getReviewerDecision() {
        return reviewerDecision;
    }

    public void setReviewerDecision(TppReviewerDecision reviewerDecision) {
        this.reviewerDecision = reviewerDecision;
    }

    public String getReviewer() {
        return reviewer;
    }

    public void setReviewer(String reviewer) {
        this.reviewer = reviewer;
    }

    public List<EvidenceDocument> getEvidence() {
        return evidence;
    }

    public void setEvidence(List<EvidenceDocument> evidence) {
        this.evidence = evidence;
    }

    public List<AuditEventDocument> getAuditTrail() {
        return auditTrail;
    }

    public void setAuditTrail(List<AuditEventDocument> auditTrail) {
        this.auditTrail = auditTrail;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(Instant submittedAt) {
        this.submittedAt = submittedAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public void setDecidedAt(Instant decidedAt) {
        this.decidedAt = decidedAt;
    }

    public Instant getProvisionedAt() {
        return provisionedAt;
    }

    public void setProvisionedAt(Instant provisionedAt) {
        this.provisionedAt = provisionedAt;
    }

    public String getIdpProvider() {
        return idpProvider;
    }

    public void setIdpProvider(String idpProvider) {
        this.idpProvider = idpProvider;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public static class EvidenceDocument {
        private String evidenceType;
        private String reference;
        private Instant capturedAt;

        public EvidenceDocument() {
        }

        public EvidenceDocument(String evidenceType, String reference, Instant capturedAt) {
            this.evidenceType = evidenceType;
            this.reference = reference;
            this.capturedAt = capturedAt;
        }

        public String getEvidenceType() {
            return evidenceType;
        }

        public void setEvidenceType(String evidenceType) {
            this.evidenceType = evidenceType;
        }

        public String getReference() {
            return reference;
        }

        public void setReference(String reference) {
            this.reference = reference;
        }

        public Instant getCapturedAt() {
            return capturedAt;
        }

        public void setCapturedAt(Instant capturedAt) {
            this.capturedAt = capturedAt;
        }
    }

    public static class AuditEventDocument {
        private String eventType;
        private String actor;
        private String note;
        private Instant occurredAt;

        public AuditEventDocument() {
        }

        public AuditEventDocument(String eventType, String actor, String note, Instant occurredAt) {
            this.eventType = eventType;
            this.actor = actor;
            this.note = note;
            this.occurredAt = occurredAt;
        }

        public String getEventType() {
            return eventType;
        }

        public void setEventType(String eventType) {
            this.eventType = eventType;
        }

        public String getActor() {
            return actor;
        }

        public void setActor(String actor) {
            this.actor = actor;
        }

        public String getNote() {
            return note;
        }

        public void setNote(String note) {
            this.note = note;
        }

        public Instant getOccurredAt() {
            return occurredAt;
        }

        public void setOccurredAt(Instant occurredAt) {
            this.occurredAt = occurredAt;
        }
    }
}

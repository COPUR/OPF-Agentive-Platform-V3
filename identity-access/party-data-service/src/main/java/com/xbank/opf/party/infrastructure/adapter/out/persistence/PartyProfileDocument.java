package com.xbank.opf.party.infrastructure.adapter.out.persistence;

import com.xbank.opf.party.domain.model.PartyProfile;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "partyProfiles")
public class PartyProfileDocument {

    @Id
    private String partyId;

    @Indexed(unique = true)
    private String nationalId;

    private String fullName;
    private String email;
    private String phoneNumber;

    @Indexed
    private String kycStatus;

    private Instant createdAt;
    private Instant updatedAt;

    public PartyProfileDocument() {
    }

    public PartyProfileDocument(
            String partyId,
            String nationalId,
            String fullName,
            String email,
            String phoneNumber,
            String kycStatus,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.partyId = partyId;
        this.nationalId = nationalId;
        this.fullName = fullName;
        this.email = email;
        this.phoneNumber = phoneNumber;
        this.kycStatus = kycStatus;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static PartyProfileDocument fromDomain(PartyProfile profile) {
        return new PartyProfileDocument(
                profile.partyId(),
                profile.nationalId(),
                profile.fullName(),
                profile.email(),
                profile.phoneNumber(),
                profile.kycStatus(),
                profile.createdAt(),
                profile.updatedAt()
        );
    }

    public PartyProfile toDomain() {
        return new PartyProfile(
                partyId,
                nationalId,
                fullName,
                email,
                phoneNumber,
                kycStatus,
                createdAt,
                updatedAt
        );
    }

    public String getPartyId() {
        return partyId;
    }

    public void setPartyId(String partyId) {
        this.partyId = partyId;
    }

    public String getNationalId() {
        return nationalId;
    }

    public void setNationalId(String nationalId) {
        this.nationalId = nationalId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    public String getKycStatus() {
        return kycStatus;
    }

    public void setKycStatus(String kycStatus) {
        this.kycStatus = kycStatus;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}

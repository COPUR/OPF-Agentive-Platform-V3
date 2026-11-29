package com.xbank.opf.party.domain.model;

import java.time.Instant;
import java.util.Objects;

public record PartyProfile(
        String partyId,
        String nationalId,
        String fullName,
        String email,
        String phoneNumber,
        String kycStatus,
        Instant createdAt,
        Instant updatedAt
) {
    public PartyProfile {
        if (partyId == null || partyId.isBlank()) {
            throw new IllegalArgumentException("Party id is required");
        }
        if (nationalId == null || nationalId.isBlank()) {
            throw new IllegalArgumentException("National id is required");
        }
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("Full name is required");
        }
        if (kycStatus == null || kycStatus.isBlank()) {
            throw new IllegalArgumentException("KYC status is required");
        }
        Objects.requireNonNull(createdAt, "Party creation time is required");
        Objects.requireNonNull(updatedAt, "Party update time is required");
        partyId = partyId.trim();
        nationalId = nationalId.trim();
        fullName = fullName.trim();
        email = email == null ? "" : email.trim();
        phoneNumber = phoneNumber == null ? "" : phoneNumber.trim();
        kycStatus = kycStatus.trim();
    }
}

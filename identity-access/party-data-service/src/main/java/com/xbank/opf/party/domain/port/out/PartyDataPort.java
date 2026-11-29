package com.xbank.opf.party.domain.port.out;

import com.xbank.opf.party.domain.model.PartyProfile;
import java.util.Optional;

public interface PartyDataPort {
    PartyProfile save(PartyProfile profile);

    Optional<PartyProfile> findById(String id);

    Optional<PartyProfile> findByNationalId(String nationalId);
}

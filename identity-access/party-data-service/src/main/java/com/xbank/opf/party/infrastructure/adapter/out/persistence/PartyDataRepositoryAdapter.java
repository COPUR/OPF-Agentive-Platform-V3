package com.xbank.opf.party.infrastructure.adapter.out.persistence;

import com.xbank.opf.party.domain.model.PartyProfile;
import com.xbank.opf.party.domain.port.out.PartyDataPort;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(name = "opf.persistence.mode", havingValue = "mongodb")
public class PartyDataRepositoryAdapter implements PartyDataPort {

    private final PartyDataMongoRepository mongoRepository;

    public PartyDataRepositoryAdapter(PartyDataMongoRepository mongoRepository) {
        this.mongoRepository = mongoRepository;
    }

    @Override
    public PartyProfile save(PartyProfile profile) {
        PartyProfileDocument saved = mongoRepository.save(PartyProfileDocument.fromDomain(profile));
        return saved.toDomain();
    }

    @Override
    public Optional<PartyProfile> findById(String id) {
        return mongoRepository.findById(id).map(PartyProfileDocument::toDomain);
    }

    @Override
    public Optional<PartyProfile> findByNationalId(String nationalId) {
        return mongoRepository.findByNationalId(nationalId).map(PartyProfileDocument::toDomain);
    }
}

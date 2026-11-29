package com.xbank.opf.party.infrastructure.adapter.out.persistence;

import com.xbank.opf.party.domain.model.Consent;
import com.xbank.opf.party.domain.port.out.ConsentRepositoryPort;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(name = "opf.persistence.mode", havingValue = "mongodb")
public class MongoConsentRepositoryAdapter implements ConsentRepositoryPort {

    private final ConsentMongoRepository consentMongoRepository;

    public MongoConsentRepositoryAdapter(ConsentMongoRepository consentMongoRepository) {
        this.consentMongoRepository = consentMongoRepository;
    }

    @Override
    public Consent save(Consent consent) {
        ConsentDocument saved = consentMongoRepository.save(ConsentDocument.fromDomain(consent));
        return saved.toDomain();
    }

    @Override
    public Optional<Consent> findById(String consentId) {
        return consentMongoRepository.findById(consentId).map(ConsentDocument::toDomain);
    }
}

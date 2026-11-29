package com.xbank.opf.party.infrastructure.adapter.out.persistence;

import com.xbank.opf.party.domain.model.ConsentStatus;
import java.time.Instant;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ConsentMongoRepository extends MongoRepository<ConsentDocument, String> {

    List<ConsentDocument> findByStatus(ConsentStatus status);

    List<ConsentDocument> findByExpiresAtBefore(Instant cutoff);
}

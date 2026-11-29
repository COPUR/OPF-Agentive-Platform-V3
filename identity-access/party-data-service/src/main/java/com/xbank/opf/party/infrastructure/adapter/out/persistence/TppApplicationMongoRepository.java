package com.xbank.opf.party.infrastructure.adapter.out.persistence;

import com.xbank.opf.party.domain.model.TppAdmissionStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TppApplicationMongoRepository extends MongoRepository<TppApplicationDocument, String> {

    Optional<TppApplicationDocument> findByClientId(String clientId);

    List<TppApplicationDocument> findByStatus(TppAdmissionStatus status);
}

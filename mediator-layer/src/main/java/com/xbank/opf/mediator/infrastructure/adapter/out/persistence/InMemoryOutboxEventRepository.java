package com.xbank.opf.mediator.infrastructure.adapter.out.persistence;

import com.xbank.opf.mediator.domain.model.OutboxEvent;
import com.xbank.opf.mediator.domain.port.out.OutboxEventRepositoryPort;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Repository;

@Repository
public class InMemoryOutboxEventRepository implements OutboxEventRepositoryPort {

    private final ConcurrentMap<String, OutboxEvent> byId = new ConcurrentHashMap<>();

    @Override
    public OutboxEvent save(OutboxEvent event) {
        byId.put(event.eventId(), event);
        return event;
    }

    @Override
    public Optional<OutboxEvent> findById(String eventId) {
        return Optional.ofNullable(byId.get(eventId));
    }

    @Override
    public Optional<OutboxEvent> findByAggregateId(String aggregateId) {
        return byId.values().stream()
                .filter(e -> e.aggregateId().equals(aggregateId))
                .findFirst();
    }

    @Override
    public List<OutboxEvent> findPendingDue(Instant now, int limit) {
        return byId.values().stream()
                .filter(event -> event.isDue(now))
                .sorted(Comparator.comparing(OutboxEvent::createdAt))
                .limit(limit)
                .toList();
    }
}

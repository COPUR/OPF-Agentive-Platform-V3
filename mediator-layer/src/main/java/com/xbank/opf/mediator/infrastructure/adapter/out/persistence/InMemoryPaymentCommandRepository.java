package com.xbank.opf.mediator.infrastructure.adapter.out.persistence;

import com.xbank.opf.mediator.domain.model.PaymentCommand;
import com.xbank.opf.mediator.domain.port.out.PaymentCommandRepositoryPort;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Repository;

@Repository
public class InMemoryPaymentCommandRepository implements PaymentCommandRepositoryPort {

    private final ConcurrentMap<String, PaymentCommand> byId = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, String> idByIdempotencyKey = new ConcurrentHashMap<>();

    @Override
    public PaymentCommand save(PaymentCommand command) {
        byId.put(command.commandId(), command);
        idByIdempotencyKey.putIfAbsent(command.idempotencyKey(), command.commandId());
        return command;
    }

    @Override
    public Optional<PaymentCommand> findById(String commandId) {
        return Optional.ofNullable(byId.get(commandId));
    }

    @Override
    public Optional<PaymentCommand> findByIdempotencyKey(String idempotencyKey) {
        String commandId = idByIdempotencyKey.get(idempotencyKey);
        return commandId == null ? Optional.empty() : findById(commandId);
    }
}

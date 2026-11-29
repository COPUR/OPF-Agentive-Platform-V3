package com.xbank.opf.mediator.infrastructure.adapter.out.kafka;

import com.xbank.opf.mediator.domain.model.OutboxEvent;
import com.xbank.opf.mediator.domain.port.out.OutboxPublisherPort;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class KafkaOutboxPublisherAdapter implements OutboxPublisherPort {

    public static final String DLQ_SUFFIX = ".dlq";

    private final KafkaTemplate<String, String> kafkaTemplate;

    public KafkaOutboxPublisherAdapter(KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = Objects.requireNonNull(kafkaTemplate, "kafkaTemplate is required");
    }

    @Override
    public void publish(OutboxEvent event) {
        ProducerRecord<String, String> record = new ProducerRecord<>(
                event.topic(),
                event.partitionKey(),
                event.payload()
        );
        record.headers().add("X-Outbox-Event-Id", event.eventId().getBytes(StandardCharsets.UTF_8));
        record.headers().add("X-Aggregate-Id", event.aggregateId().getBytes(StandardCharsets.UTF_8));
        record.headers().add("X-Event-Type", event.eventType().getBytes(StandardCharsets.UTF_8));
        kafkaTemplate.send(record);
    }

    @Override
    public void publishToDlq(OutboxEvent event, String reason) {
        String dlqTopic = event.topic() + DLQ_SUFFIX;
        ProducerRecord<String, String> record = new ProducerRecord<>(
                dlqTopic,
                event.partitionKey(),
                event.payload()
        );
        record.headers().add("X-Outbox-Event-Id", event.eventId().getBytes(StandardCharsets.UTF_8));
        record.headers().add("X-Original-Topic", event.topic().getBytes(StandardCharsets.UTF_8));
        record.headers().add("X-Dlq-Reason", (reason == null ? "unknown" : reason).getBytes(StandardCharsets.UTF_8));
        record.headers().add("X-Attempt-Count", String.valueOf(event.attemptCount()).getBytes(StandardCharsets.UTF_8));
        kafkaTemplate.send(record);
    }
}

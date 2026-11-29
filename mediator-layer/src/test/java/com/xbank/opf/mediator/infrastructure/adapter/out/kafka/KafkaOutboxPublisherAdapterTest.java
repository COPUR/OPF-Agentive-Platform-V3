package com.xbank.opf.mediator.infrastructure.adapter.out.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.xbank.opf.mediator.domain.model.OutboxEvent;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;

class KafkaOutboxPublisherAdapterTest {

    @Test
    @SuppressWarnings("unchecked")
    void publishesPrimaryAndDeadLetterRecordsWithCorrelationHeaders() {
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        KafkaOutboxPublisherAdapter adapter = new KafkaOutboxPublisherAdapter(kafkaTemplate);
        OutboxEvent event = OutboxEvent.pending(
                "evt-100",
                "cmd-100",
                "PaymentCommand",
                "PaymentCommandAccepted",
                "opf.pisp.payment-commands",
                "consent-100",
                "{\"commandId\":\"cmd-100\"}",
                3,
                Instant.parse("2026-11-29T12:00:00Z")
        );

        adapter.publish(event);
        ArgumentCaptor<ProducerRecord<String, String>> primaryCaptor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(primaryCaptor.capture());

        ProducerRecord<String, String> primary = primaryCaptor.getValue();
        assertThat(primary.topic()).isEqualTo("opf.pisp.payment-commands");
        assertThat(primary.key()).isEqualTo("consent-100");
        assertThat(new String(primary.headers().lastHeader("X-Outbox-Event-Id").value(), StandardCharsets.UTF_8))
                .isEqualTo("evt-100");

        adapter.publishToDlq(event, "Deserialization poison pill");
        ArgumentCaptor<ProducerRecord<String, String>> dlqCaptor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate, org.mockito.Mockito.times(2)).send(dlqCaptor.capture());

        ProducerRecord<String, String> dlq = dlqCaptor.getAllValues().get(1);
        assertThat(dlq.topic()).isEqualTo("opf.pisp.payment-commands.dlq");
        assertThat(new String(dlq.headers().lastHeader("X-Dlq-Reason").value(), StandardCharsets.UTF_8))
                .isEqualTo("Deserialization poison pill");
    }
}

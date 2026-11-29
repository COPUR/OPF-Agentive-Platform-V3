package com.xbank.opf.acl.infrastructure.adapter.out;

import com.xbank.opf.acl.domain.model.CoreBankingErrorCategory;
import com.xbank.opf.acl.domain.model.CoreBankingRequest;
import com.xbank.opf.acl.domain.model.CoreBankingResponse;
import com.xbank.opf.acl.domain.port.out.CoreBankingPort;
import java.net.SocketTimeoutException;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Typed Anti-Corruption Layer adapter translating Open Finance core-banking
 * requests into legacy Finacle FIXML exchanges and isolating transport/protocol errors.
 */
@Component
public class FinacleAdapter implements CoreBankingPort {

    private static final Logger log = LoggerFactory.getLogger(FinacleAdapter.class);

    private final FinacleXmlMapper xmlMapper;
    private final FinacleTransportClient transportClient;
    private final Clock clock;

    @Autowired
    public FinacleAdapter(FinacleXmlMapper xmlMapper, FinacleTransportClient transportClient) {
        this(xmlMapper, transportClient, Clock.systemUTC());
    }

    public FinacleAdapter(FinacleXmlMapper xmlMapper, FinacleTransportClient transportClient, Clock clock) {
        this.xmlMapper = Objects.requireNonNull(xmlMapper, "xmlMapper is required");
        this.transportClient = Objects.requireNonNull(transportClient, "transportClient is required");
        this.clock = Objects.requireNonNull(clock, "clock is required");
    }

    @Override
    public CoreBankingResponse execute(CoreBankingRequest request) {
        Objects.requireNonNull(request, "request is required");
        Instant now = clock.instant();
        String requestXml = xmlMapper.toFinacleRequestXml(request);
        log.debug("Dispatching Finacle FIXML operation={} correlationId={}",
                request.operation(), request.correlationId());

        try {
            String responseXml = transportClient.sendXml(request.correlationId(), requestXml);
            return xmlMapper.fromFinacleResponseXml(request.correlationId(), responseXml, now);
        } catch (RuntimeException ex) {
            if (isTimeoutCause(ex)) {
                return CoreBankingResponse.technicalError(
                        request.correlationId(),
                        "FIN-SYS-504",
                        "Finacle transport timeout: " + safeMessage(ex),
                        CoreBankingErrorCategory.TECHNICAL_TIMEOUT,
                        now
                );
            }
            return CoreBankingResponse.technicalError(
                    request.correlationId(),
                    "FIN-SYS-503",
                    "Finacle transport connectivity failure: " + safeMessage(ex),
                    CoreBankingErrorCategory.TECHNICAL_CONNECTIVITY,
                    now
            );
        }
    }

    private static boolean isTimeoutCause(Throwable throwable) {
        Throwable cursor = throwable;
        while (cursor != null) {
            if (cursor instanceof SocketTimeoutException) {
                return true;
            }
            String message = cursor.getMessage();
            if (message != null && message.toLowerCase().contains("timed out")) {
                return true;
            }
            cursor = cursor.getCause();
        }
        return false;
    }

    private static String safeMessage(Throwable ex) {
        return (ex.getMessage() == null || ex.getMessage().isBlank())
                ? ex.getClass().getSimpleName()
                : ex.getMessage();
    }
}

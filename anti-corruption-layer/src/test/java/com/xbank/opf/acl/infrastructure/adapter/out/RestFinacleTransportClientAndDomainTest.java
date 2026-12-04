package com.xbank.opf.acl.infrastructure.adapter.out;

import com.xbank.opf.acl.domain.model.CoreBankingErrorCategory;
import com.xbank.opf.acl.domain.model.CoreBankingOperation;
import com.xbank.opf.acl.domain.model.CoreBankingRequest;
import com.xbank.opf.acl.domain.model.CoreBankingResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class RestFinacleTransportClientAndDomainTest {

    @Test
    void restFinacleTransportClientPostsFixmlWithCorrelationHeader() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo("https://finacle.internal.xbank.ae/FISERVLET/fihttp"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Correlation-Id", "corr-123"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
                .andExpect(content().string("<FIXML>ping</FIXML>"))
                .andRespond(withSuccess("<FIXML>pong</FIXML>", MediaType.APPLICATION_XML));

        RestFinacleTransportClient client = new RestFinacleTransportClient(
                builder,
                "https://finacle.internal.xbank.ae",
                "/FISERVLET/fihttp"
        );

        String response = client.sendXml("corr-123", "<FIXML>ping</FIXML>");
        assertEquals("<FIXML>pong</FIXML>", response);
        server.verify();
    }

    @Test
    void coreBankingRequestAndResponseValidateInputsAndFactories() {
        Instant now = Instant.parse("2026-12-04T10:00:00Z");

        assertThrows(IllegalArgumentException.class, () -> CoreBankingRequest.accountInquiry(" ", "cons-1", "acc-1"));
        assertThrows(IllegalArgumentException.class, () -> CoreBankingRequest.accountInquiry("corr-1", " ", "acc-1"));
        assertThrows(IllegalArgumentException.class, () -> CoreBankingRequest.accountInquiry("corr-1", "cons-1", " "));
        assertThrows(IllegalArgumentException.class, () -> CoreBankingRequest.domesticPayment(
                "corr-1", "cons-1", "acc-1", " ", BigDecimal.TEN, "AED"));
        assertThrows(IllegalArgumentException.class, () -> CoreBankingRequest.domesticPayment(
                "corr-1", "cons-1", "acc-1", "acc-2", BigDecimal.ZERO, "AED"));
        assertThrows(IllegalArgumentException.class, () -> CoreBankingRequest.domesticPayment(
                "corr-1", "cons-1", "acc-1", "acc-2", BigDecimal.TEN, "AE"));

        CoreBankingRequest balanceReq = CoreBankingRequest.balanceInquiry(" corr-2 ", " cons-2 ", " acc-2 ");
        assertEquals(CoreBankingOperation.BALANCE_INQUIRY, balanceReq.operation());
        assertEquals("corr-2", balanceReq.correlationId());

        assertThrows(IllegalArgumentException.class, () -> CoreBankingResponse.success(
                " ", "ref-1", BigDecimal.TEN, "AED", now));
        assertThrows(IllegalArgumentException.class, () -> new CoreBankingResponse(
                "corr-1", true, "ref-1", " ", "OK", CoreBankingErrorCategory.NONE, false, BigDecimal.TEN, "AED", now));
        assertThrows(IllegalArgumentException.class, () -> CoreBankingResponse.businessError(
                "corr-1", "FIN-500", "Timeout", CoreBankingErrorCategory.TECHNICAL_TIMEOUT, now));
        assertThrows(IllegalArgumentException.class, () -> CoreBankingResponse.technicalError(
                "corr-1", "FIN-400", "Bad acct", CoreBankingErrorCategory.BUSINESS_VALIDATION, now));

        CoreBankingResponse bizErr = CoreBankingResponse.businessError(
                "corr-1", "FIN-104", "Insufficient funds", CoreBankingErrorCategory.INSUFFICIENT_FUNDS, now);
        assertFalse(bizErr.retryable());

        CoreBankingResponse techErr = CoreBankingResponse.technicalError(
                "corr-1", "FIN-504", "Gateway timeout", CoreBankingErrorCategory.TECHNICAL_TIMEOUT, now);
        assertTrue(techErr.retryable());
    }
}

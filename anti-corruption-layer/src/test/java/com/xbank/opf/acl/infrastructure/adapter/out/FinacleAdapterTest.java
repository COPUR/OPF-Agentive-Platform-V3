package com.xbank.opf.acl.infrastructure.adapter.out;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.xbank.opf.acl.domain.model.CoreBankingErrorCategory;
import com.xbank.opf.acl.domain.model.CoreBankingRequest;
import com.xbank.opf.acl.domain.model.CoreBankingResponse;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.client.ResourceAccessException;

class FinacleAdapterTest {

    private static final Instant NOW = Instant.parse("2026-11-29T12:00:00Z");

    private FinacleTransportClient transportClient;
    private FinacleAdapter adapter;

    @BeforeEach
    void setUp() {
        transportClient = mock(FinacleTransportClient.class);
        adapter = new FinacleAdapter(
                new FinacleXmlMapper(),
                transportClient,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void executesTypedBalanceInquiryWithoutLiveFinacle() {
        String responseXml = """
                <FIXML>
                  <Header><ResponseHeader><Status>SUCCESS</Status></ResponseHeader></Header>
                  <Body>
                    <HostTransactionRef>FIN-BAL-42</HostTransactionRef>
                    <AvailableBalance>99210.00</AvailableBalance>
                    <Currency>AED</Currency>
                  </Body>
                </FIXML>
                """;
        when(transportClient.sendXml(eq("corr-bal-1"), anyString())).thenReturn(responseXml);

        CoreBankingResponse response = adapter.execute(
                CoreBankingRequest.balanceInquiry("corr-bal-1", "consent-1", "ACC-001122")
        );

        ArgumentCaptor<String> xmlCaptor = ArgumentCaptor.forClass(String.class);
        verify(transportClient).sendXml(eq("corr-bal-1"), xmlCaptor.capture());
        assertThat(xmlCaptor.getValue()).contains("<BalInqRequest><AcctId>ACC-001122</AcctId></BalInqRequest>");

        assertThat(response.success()).isTrue();
        assertThat(response.coreReferenceId()).isEqualTo("FIN-BAL-42");
        assertThat(response.availableBalance()).isEqualByComparingTo("99210.00");
        assertThat(response.currency()).isEqualTo("AED");
    }

    @Test
    void translatesTransportTimeoutAndConnectivityFailuresIntoRetryableTechnicalErrors() {
        CoreBankingRequest payment = CoreBankingRequest.domesticPayment(
                "corr-pay-1",
                "consent-pisp-9",
                "AE070331234567890123456",
                "AE550260001015345678901",
                new BigDecimal("500.00"),
                "AED"
        );

        when(transportClient.sendXml(eq("corr-pay-1"), anyString()))
                .thenThrow(new ResourceAccessException("I/O error", new SocketTimeoutException("Read timed out")));

        CoreBankingResponse timeoutResponse = adapter.execute(payment);
        assertThat(timeoutResponse.success()).isFalse();
        assertThat(timeoutResponse.errorCategory()).isEqualTo(CoreBankingErrorCategory.TECHNICAL_TIMEOUT);
        assertThat(timeoutResponse.retryable()).isTrue();
        assertThat(timeoutResponse.statusCode()).isEqualTo("FIN-SYS-504");

        when(transportClient.sendXml(eq("corr-pay-1"), anyString()))
                .thenThrow(new ResourceAccessException("Connection refused"));

        CoreBankingResponse connResponse = adapter.execute(payment);
        assertThat(connResponse.success()).isFalse();
        assertThat(connResponse.errorCategory()).isEqualTo(CoreBankingErrorCategory.TECHNICAL_CONNECTIVITY);
        assertThat(connResponse.retryable()).isTrue();
        assertThat(connResponse.statusCode()).isEqualTo("FIN-SYS-503");
    }

    @Test
    void validatesPaymentRequestDomainInvariants() {
        assertThatThrownBy(() -> CoreBankingRequest.domesticPayment(
                "corr-bad", "consent-1", "ACC-1", "ACC-2", new BigDecimal("-10"), "AED"
        )).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("positive");
    }
}

package com.xbank.opf.acl.infrastructure.adapter.out;

import static org.assertj.core.api.Assertions.assertThat;

import com.xbank.opf.acl.domain.model.CoreBankingErrorCategory;
import com.xbank.opf.acl.domain.model.CoreBankingRequest;
import com.xbank.opf.acl.domain.model.CoreBankingResponse;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class FinacleXmlMapperTest {

    private static final Instant NOW = Instant.parse("2026-11-29T12:00:00Z");

    private final FinacleXmlMapper mapper = new FinacleXmlMapper();

    @Test
    void buildsEscapedFixmlForAccountInquiryAndDomesticPayment() {
        CoreBankingRequest inquiry = CoreBankingRequest.accountInquiry(
                "corr-101", "consent-abc", "ACC<123>&456"
        );
        String inquiryXml = mapper.toFinacleRequestXml(inquiry);

        assertThat(inquiryXml)
                .contains("<ServiceRequestId>AcctInq</ServiceRequestId>")
                .contains("<RequestUUID>corr-101</RequestUUID>")
                .contains("<ConsentRef>consent-abc</ConsentRef>")
                .contains("<AcctId>ACC&lt;123&gt;&amp;456</AcctId>");

        CoreBankingRequest payment = CoreBankingRequest.domesticPayment(
                "corr-102",
                "consent-pisp-1",
                "AE070331234567890123456",
                "AE550260001015345678901",
                new BigDecimal("4250.75"),
                "aed"
        );
        String paymentXml = mapper.toFinacleRequestXml(payment);

        assertThat(paymentXml)
                .contains("<ServiceRequestId>XferTrnAdd</ServiceRequestId>")
                .contains("<DebtorAcctId>AE070331234567890123456</DebtorAcctId>")
                .contains("<CreditorAcctId>AE550260001015345678901</CreditorAcctId>")
                .contains("<TrnAmt>4250.75</TrnAmt>")
                .contains("<CurrencyCode>AED</CurrencyCode>");
    }

    @Test
    void parsesSuccessFixmlIntoTypedCoreBankingResponse() {
        String xml = """
                <FIXML>
                  <Header><ResponseHeader><Status>SUCCESS</Status></ResponseHeader></Header>
                  <Body>
                    <HostTransactionRef>FIN-TX-998877</HostTransactionRef>
                    <AvailableBalance>14520.25</AvailableBalance>
                    <Currency>AED</Currency>
                  </Body>
                </FIXML>
                """;

        CoreBankingResponse response = mapper.fromFinacleResponseXml("corr-200", xml, NOW);

        assertThat(response.success()).isTrue();
        assertThat(response.errorCategory()).isEqualTo(CoreBankingErrorCategory.NONE);
        assertThat(response.retryable()).isFalse();
        assertThat(response.coreReferenceId()).isEqualTo("FIN-TX-998877");
        assertThat(response.availableBalance()).isEqualByComparingTo("14520.25");
        assertThat(response.currency()).isEqualTo("AED");
        assertThat(response.processedAt()).isEqualTo(NOW);
    }

    @Test
    void classifiesBusinessErrorResponsesAsNonRetryable() {
        String insufficientFundsXml = """
                <FIXML>
                  <Header><ResponseHeader><Status>FAILURE</Status></ResponseHeader></Header>
                  <Body>
                    <ErrorCode>FIN-BUS-402</ErrorCode>
                    <ErrorDesc>Insufficient available balance</ErrorDesc>
                  </Body>
                </FIXML>
                """;

        CoreBankingResponse fundsResp = mapper.fromFinacleResponseXml("corr-402", insufficientFundsXml, NOW);
        assertThat(fundsResp.success()).isFalse();
        assertThat(fundsResp.errorCategory()).isEqualTo(CoreBankingErrorCategory.INSUFFICIENT_FUNDS);
        assertThat(fundsResp.errorCategory().isBusiness()).isTrue();
        assertThat(fundsResp.retryable()).isFalse();

        String notFoundXml = """
                <FIXML>
                  <Header><ResponseHeader><Status>FAILURE</Status></ResponseHeader></Header>
                  <Body>
                    <ErrorCode>ACCT_NOT_FOUND</ErrorCode>
                    <ErrorDesc>Account does not exist</ErrorDesc>
                  </Body>
                </FIXML>
                """;

        CoreBankingResponse notFoundResp = mapper.fromFinacleResponseXml("corr-404", notFoundXml, NOW);
        assertThat(notFoundResp.errorCategory()).isEqualTo(CoreBankingErrorCategory.ACCOUNT_NOT_FOUND);
        assertThat(notFoundResp.retryable()).isFalse();

        String consentRejectedXml = """
                <FIXML>
                  <Header><ResponseHeader><Status>FAILURE</Status></ResponseHeader></Header>
                  <Body>
                    <ErrorCode>FIN-SEC-403</ErrorCode>
                    <ErrorDesc>Consent revoked</ErrorDesc>
                  </Body>
                </FIXML>
                """;

        CoreBankingResponse consentResp = mapper.fromFinacleResponseXml("corr-403", consentRejectedXml, NOW);
        assertThat(consentResp.errorCategory()).isEqualTo(CoreBankingErrorCategory.CONSENT_OR_AUTH_REJECTED);
        assertThat(consentResp.retryable()).isFalse();
    }

    @Test
    void classifiesTechnicalErrorsMalformedXmlAndBlocksXxeAsRetryableTechnicalErrors() {
        String timeoutXml = """
                <FIXML>
                  <Header><ResponseHeader><Status>FAILURE</Status></ResponseHeader></Header>
                  <Body>
                    <ErrorCode>FIN-SYS-504</ErrorCode>
                    <ErrorDesc>Core host timed out</ErrorDesc>
                  </Body>
                </FIXML>
                """;

        CoreBankingResponse timeoutResp = mapper.fromFinacleResponseXml("corr-504", timeoutXml, NOW);
        assertThat(timeoutResp.success()).isFalse();
        assertThat(timeoutResp.errorCategory()).isEqualTo(CoreBankingErrorCategory.TECHNICAL_TIMEOUT);
        assertThat(timeoutResp.errorCategory().isTechnical()).isTrue();
        assertThat(timeoutResp.retryable()).isTrue();

        String xxePayload = """
                <?xml version="1.0"?>
                <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
                <FIXML><Status>&xxe;</Status></FIXML>
                """;

        CoreBankingResponse xxeResp = mapper.fromFinacleResponseXml("corr-xxe", xxePayload, NOW);
        assertThat(xxeResp.success()).isFalse();
        assertThat(xxeResp.errorCategory()).isEqualTo(CoreBankingErrorCategory.TECHNICAL_PROTOCOL);
        assertThat(xxeResp.retryable()).isTrue();
        assertThat(xxeResp.statusCode()).isEqualTo("FIN-PROTO-PARSE");
    }
}

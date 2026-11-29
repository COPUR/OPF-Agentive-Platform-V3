package com.xbank.opf.acl.infrastructure.adapter.out;

import com.xbank.opf.acl.domain.model.CoreBankingErrorCategory;
import com.xbank.opf.acl.domain.model.CoreBankingOperation;
import com.xbank.opf.acl.domain.model.CoreBankingRequest;
import com.xbank.opf.acl.domain.model.CoreBankingResponse;
import java.io.StringReader;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * Bidirectional FIXML mapper translating typed Open Finance requests/responses
 * across the legacy Finacle anti-corruption boundary with XXE protection.
 */
@Component
public class FinacleXmlMapper {

    public String toFinacleRequestXml(CoreBankingRequest request) {
        Objects.requireNonNull(request, "request is required");

        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>");
        xml.append("<FIXML>");
        xml.append("<Header><RequestHeader>");
        xml.append("<RequestUUID>").append(escapeXml(request.correlationId())).append("</RequestUUID>");
        xml.append("<ServiceRequestId>").append(escapeXml(request.operation().finacleServiceId())).append("</ServiceRequestId>");
        xml.append("<ConsentRef>").append(escapeXml(request.consentId())).append("</ConsentRef>");
        xml.append("</RequestHeader></Header>");
        xml.append("<Body>");
        if (request.operation() == CoreBankingOperation.DOMESTIC_PAYMENT) {
            xml.append("<XferTrnAddRequest>");
            xml.append("<DebtorAcctId>").append(escapeXml(request.accountId())).append("</DebtorAcctId>");
            xml.append("<CreditorAcctId>").append(escapeXml(request.counterpartyAccountId())).append("</CreditorAcctId>");
            xml.append("<TrnAmt>").append(escapeXml(request.amount().toPlainString())).append("</TrnAmt>");
            xml.append("<CurrencyCode>").append(escapeXml(request.currency())).append("</CurrencyCode>");
            xml.append("</XferTrnAddRequest>");
        } else {
            String tag = request.operation() == CoreBankingOperation.BALANCE_INQUIRY ? "BalInqRequest" : "AcctInqRequest";
            xml.append("<").append(tag).append(">");
            xml.append("<AcctId>").append(escapeXml(request.accountId())).append("</AcctId>");
            xml.append("</").append(tag).append(">");
        }
        xml.append("</Body>");
        xml.append("</FIXML>");
        return xml.toString();
    }

    public CoreBankingResponse fromFinacleResponseXml(String correlationId, String xmlPayload, Instant processedAt) {
        Objects.requireNonNull(processedAt, "processedAt is required");
        if (xmlPayload == null || xmlPayload.isBlank()) {
            return CoreBankingResponse.technicalError(
                    correlationId,
                    "FIN-PROTO-EMPTY",
                    "Empty FIXML response from Finacle",
                    CoreBankingErrorCategory.TECHNICAL_PROTOCOL,
                    processedAt
            );
        }

        try {
            DocumentBuilder builder = secureDocumentBuilder();
            Document doc = builder.parse(new InputSource(new StringReader(xmlPayload)));
            doc.getDocumentElement().normalize();

            String status = textOf(doc, "Status");
            if (status == null || status.isBlank()) {
                return CoreBankingResponse.technicalError(
                        correlationId,
                        "FIN-PROTO-NO-STATUS",
                        "Missing Status element in Finacle FIXML response",
                        CoreBankingErrorCategory.TECHNICAL_PROTOCOL,
                        processedAt
                );
            }

            if ("SUCCESS".equalsIgnoreCase(status.trim())) {
                String hostRef = textOf(doc, "HostTransactionRef");
                String balanceText = textOf(doc, "AvailableBalance");
                String currency = textOf(doc, "Currency");
                BigDecimal availableBalance = (balanceText == null || balanceText.isBlank())
                        ? null
                        : new BigDecimal(balanceText.trim());
                return CoreBankingResponse.success(
                        correlationId,
                        hostRef,
                        availableBalance,
                        currency,
                        processedAt
                );
            }

            String errorCode = textOf(doc, "ErrorCode");
            String errorDesc = textOf(doc, "ErrorDesc");
            String normalizedCode = (errorCode == null || errorCode.isBlank()) ? "FIN-UNKNOWN" : errorCode.trim();
            String safeDesc = (errorDesc == null || errorDesc.isBlank()) ? "Finacle execution rejected" : errorDesc.trim();
            CoreBankingErrorCategory category = classifyFinacleErrorCode(normalizedCode);

            if (category.isTechnical()) {
                return CoreBankingResponse.technicalError(correlationId, normalizedCode, safeDesc, category, processedAt);
            }
            return CoreBankingResponse.businessError(correlationId, normalizedCode, safeDesc, category, processedAt);
        } catch (Exception ex) {
            return CoreBankingResponse.technicalError(
                    correlationId,
                    "FIN-PROTO-PARSE",
                    "Unable to parse Finacle FIXML response: " + ex.getClass().getSimpleName(),
                    CoreBankingErrorCategory.TECHNICAL_PROTOCOL,
                    processedAt
            );
        }
    }

    static CoreBankingErrorCategory classifyFinacleErrorCode(String errorCode) {
        String upper = errorCode.toUpperCase(Locale.ROOT);
        if (upper.contains("NOT_FOUND") || upper.equals("FIN-BUS-404")) {
            return CoreBankingErrorCategory.ACCOUNT_NOT_FOUND;
        }
        if (upper.contains("INSUFFICIENT") || upper.equals("FIN-BUS-402")) {
            return CoreBankingErrorCategory.INSUFFICIENT_FUNDS;
        }
        if (upper.contains("CONSENT") || upper.contains("AUTH") || upper.equals("FIN-SEC-403")) {
            return CoreBankingErrorCategory.CONSENT_OR_AUTH_REJECTED;
        }
        if (upper.contains("TIMEOUT") || upper.equals("FIN-SYS-504")) {
            return CoreBankingErrorCategory.TECHNICAL_TIMEOUT;
        }
        if (upper.contains("CONN") || upper.contains("UNAVAILABLE") || upper.equals("FIN-SYS-503")) {
            return CoreBankingErrorCategory.TECHNICAL_CONNECTIVITY;
        }
        if (upper.startsWith("FIN-SYS-")) {
            return CoreBankingErrorCategory.TECHNICAL_PROTOCOL;
        }
        return CoreBankingErrorCategory.BUSINESS_VALIDATION;
    }

    private static DocumentBuilder secureDocumentBuilder() throws ParserConfigurationException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        return factory.newDocumentBuilder();
    }

    private static String textOf(Document doc, String tagName) {
        NodeList nodes = doc.getElementsByTagName(tagName);
        if (nodes == null || nodes.getLength() == 0 || nodes.item(0) == null) {
            return null;
        }
        return nodes.item(0).getTextContent();
    }

    private static String escapeXml(String input) {
        if (input == null) {
            return "";
        }
        return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}

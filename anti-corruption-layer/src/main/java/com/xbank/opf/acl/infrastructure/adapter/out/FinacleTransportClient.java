package com.xbank.opf.acl.infrastructure.adapter.out;

/**
 * Outbound transport abstraction for delivering FIXML envelopes to Finacle.
 */
public interface FinacleTransportClient {

    String sendXml(String correlationId, String fixmlPayload);
}

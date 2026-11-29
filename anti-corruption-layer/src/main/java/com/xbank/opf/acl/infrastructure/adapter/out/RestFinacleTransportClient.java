package com.xbank.opf.acl.infrastructure.adapter.out;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class RestFinacleTransportClient implements FinacleTransportClient {

    private final RestClient restClient;
    private final String endpointPath;

    public RestFinacleTransportClient(
            RestClient.Builder restClientBuilder,
            @Value("${opf.finacle.base-url:https://finacle.internal.xbank.ae}") String baseUrl,
            @Value("${opf.finacle.fixml-path:/FISERVLET/fihttp}") String endpointPath
    ) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.endpointPath = endpointPath;
    }

    @Override
    public String sendXml(String correlationId, String fixmlPayload) {
        return restClient.post()
                .uri(endpointPath)
                .contentType(MediaType.APPLICATION_XML)
                .header("X-Correlation-Id", correlationId)
                .body(fixmlPayload)
                .retrieve()
                .body(String.class);
    }
}

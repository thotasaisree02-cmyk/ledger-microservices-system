package dev.saisree.ledger.ingestion;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A trace is generated at ingestion-service for each request and must be propagated to
 * ledger-core-service over HTTP headers. Needs {@code @AutoConfigureObservability} because
 * Spring Boot Test disables tracing/metrics auto-configuration by default in test slices for
 * speed - without it there's nothing for the outbound call to propagate.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureObservability
class TracePropagationTest {

    private static MockWebServer ledgerCoreStub;

    @DynamicPropertySource
    static void ledgerClientUrl(DynamicPropertyRegistry registry) throws Exception {
        ledgerCoreStub = new MockWebServer();
        ledgerCoreStub.start();
        registry.add("ledger-client.base-url", () -> ledgerCoreStub.url("/").toString());
    }

    @AfterAll
    static void shutdownStub() throws Exception {
        ledgerCoreStub.shutdown();
    }

    @Autowired
    private TestRestTemplate restTemplate;

    @LocalServerPort
    private int port;

    @Test
    void ingestionServicePropagatesATraceIdToLedgerCoreServiceOverHttpHeaders() throws Exception {
        ledgerCoreStub.enqueue(new MockResponse()
                .setResponseCode(201)
                .setHeader("Content-Type", "application/json")
                .setBody("""
                        {"externalEventId":"x","ledgerId":"x","movementType":"CREDIT",
                         "amount":10.00,"currencyCode":"USD","balance":10.00,"alreadyPosted":false}
                        """));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String json = """
                {"eventId":"evt-%s","accountId":"acct-trace","type":"CREDIT","amount":10.00,"currency":"USD","eventTimestamp":"2026-05-15T10:00:00Z"}
                """.formatted(UUID.randomUUID());

        restTemplate.postForEntity("http://localhost:" + port + "/events", new HttpEntity<>(json, headers), String.class);

        RecordedRequest forwarded = ledgerCoreStub.takeRequest(2, TimeUnit.SECONDS);
        assertThat(forwarded).isNotNull();

        boolean hasSingleHeaderTrace = forwarded.getHeader("b3") != null;
        boolean hasMultiHeaderTrace = forwarded.getHeader("X-B3-TraceId") != null;
        boolean hasW3cTrace = forwarded.getHeader("traceparent") != null;
        assertThat(hasSingleHeaderTrace || hasMultiHeaderTrace || hasW3cTrace)
                .as("expected a trace header (b3, X-B3-TraceId, or traceparent) on the forwarded request; actual headers were: %s",
                        forwarded.getHeaders())
                .isTrue();
    }
}

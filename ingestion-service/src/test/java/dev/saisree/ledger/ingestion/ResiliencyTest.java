package dev.saisree.ledger.ingestion;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ingestion-service isolates its outbound call behind a Resilience4j ThreadPoolBulkhead +
 * TimeLimiter rather than a circuit breaker. Uses a short timeout for this test class only so
 * the "slow downstream" scenario doesn't need to actually wait out the production timeout.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = "resilience4j.timelimiter.instances.ledgerGateway.timeoutDuration=800ms")
class ResiliencyTest {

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

    private String baseUrl() {
        return "http://localhost:" + port;
    }

    private ResponseEntity<String> postEvent(String eventId, String accountId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String json = """
                {"eventId":"%s","accountId":"%s","type":"CREDIT","amount":10.00,"currency":"USD","eventTimestamp":"2026-05-15T10:00:00Z"}
                """.formatted(eventId, accountId);
        return restTemplate.postForEntity(baseUrl() + "/events", new HttpEntity<>(json, headers), String.class);
    }

    @Test
    void postEventsReturns503WhenLedgerCoreRefusesTheConnection() {
        // no response queued and the stub is about to be shut down mid-test would be flaky;
        // instead return a 500 to simulate the downstream actively failing
        ledgerCoreStub.enqueue(new MockResponse().setResponseCode(500));

        ResponseEntity<String> response = postEvent("evt-" + UUID.randomUUID(), "acct-down");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void postEventsReturns503WhenLedgerCoreIsTooSlow() throws Exception {
        ledgerCoreStub.enqueue(new MockResponse()
                .setResponseCode(201)
                .setBodyDelay(5, TimeUnit.SECONDS)
                .setBody("{}"));

        long start = System.currentTimeMillis();
        ResponseEntity<String> response = postEvent("evt-" + UUID.randomUUID(), "acct-slow");
        long elapsedMs = System.currentTimeMillis() - start;

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(elapsedMs).isLessThan(4000);
    }

    @Test
    void localReadsStillWorkWhenLedgerCoreIsDown() {
        ledgerCoreStub.enqueue(new MockResponse().setResponseCode(500));

        String eventId = "evt-" + UUID.randomUUID();
        postEvent(eventId, "acct-down-2");

        ResponseEntity<String> byId = restTemplate.getForEntity(baseUrl() + "/events/" + eventId, String.class);
        assertThat(byId.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(byId.getBody()).contains("\"status\":\"UNRESOLVED\"");

        ResponseEntity<String> byAccount = restTemplate.getForEntity(baseUrl() + "/events?account=acct-down-2", String.class);
        assertThat(byAccount.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(byAccount.getBody()).contains(eventId);
    }

    @Test
    void balanceQueryReturns503WhenLedgerCoreIsDown() {
        ledgerCoreStub.enqueue(new MockResponse().setResponseCode(500));

        ResponseEntity<String> response = restTemplate.getForEntity(baseUrl() + "/accounts/acct-down-3/balance", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }
}

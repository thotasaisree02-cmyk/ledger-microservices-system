package dev.saisree.ledger.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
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

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class IntakeControllerMockWebServerTest {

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

    private final ObjectMapper mapper = new ObjectMapper();

    private void enqueuePostingSuccess() {
        ledgerCoreStub.enqueue(new MockResponse()
                .setResponseCode(201)
                .setHeader("Content-Type", "application/json")
                .setBody("""
                        {"externalEventId":"x","ledgerId":"x","movementType":"CREDIT",
                         "amount":10.00,"currencyCode":"USD","balance":10.00,"alreadyPosted":false}
                        """));
    }

    private String baseUrl() {
        return "http://localhost:" + port;
    }

    private ResponseEntity<String> postEvent(String json) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return restTemplate.postForEntity(baseUrl() + "/events", new HttpEntity<>(json, headers), String.class);
    }

    private String eventJson(String eventId, String accountId, String type, String amount, String timestamp) {
        return """
                {"eventId":"%s","accountId":"%s","type":"%s","amount":%s,"currency":"USD","eventTimestamp":"%s"}
                """.formatted(eventId, accountId, type, amount, timestamp);
    }

    @Test
    void submitsNewEventAndForwardsItExactlyOnce() throws Exception {
        enqueuePostingSuccess();
        String eventId = "evt-" + UUID.randomUUID();
        ResponseEntity<String> response = postEvent(eventJson(eventId, "acct-1", "CREDIT", "10.00", "2026-05-15T10:00:00Z"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        RecordedRequest forwarded = ledgerCoreStub.takeRequest(2, TimeUnit.SECONDS);
        assertThat(forwarded).isNotNull();
        assertThat(forwarded.getPath()).isEqualTo("/accounts/acct-1/transactions");
    }

    @Test
    void duplicateSubmissionDoesNotForwardAgain() throws Exception {
        enqueuePostingSuccess();
        String eventId = "evt-" + UUID.randomUUID();
        String body = eventJson(eventId, "acct-2", "CREDIT", "10.00", "2026-05-15T10:00:00Z");

        ResponseEntity<String> first = postEvent(body);
        ResponseEntity<String> second = postEvent(body);

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ledgerCoreStub.takeRequest(2, TimeUnit.SECONDS)).isNotNull();
        // the duplicate must not trigger a second forwarded call
        assertThat(ledgerCoreStub.takeRequest(500, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void rejectsNonPositiveAmount() {
        ResponseEntity<String> response = postEvent(eventJson("evt-bad", "acct-3", "CREDIT", "-5.00", "2026-05-15T10:00:00Z"));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsUnknownEventType() {
        ResponseEntity<String> response = postEvent(eventJson("evt-bad-type", "acct-3", "REFUND", "5.00", "2026-05-15T10:00:00Z"));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsMissingAccountId() {
        String json = """
                {"eventId":"evt-missing","type":"CREDIT","amount":5.00,"currency":"USD","eventTimestamp":"2026-05-15T10:00:00Z"}
                """;
        ResponseEntity<String> response = postEvent(json);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void getUnknownEventReturns404() {
        ResponseEntity<String> response = restTemplate.getForEntity(baseUrl() + "/events/does-not-exist", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void listsEventsInChronologicalOrderRegardlessOfSubmissionOrder() throws Exception {
        enqueuePostingSuccess();
        enqueuePostingSuccess();
        String accountId = "acct-" + UUID.randomUUID();
        postEvent(eventJson("evt-late", accountId, "CREDIT", "10.00", "2026-05-15T18:00:00Z"));
        postEvent(eventJson("evt-early", accountId, "CREDIT", "5.00", "2026-05-15T06:00:00Z"));
        // drain both forwarded calls so they don't linger in the shared stub's request queue
        // and get mistaken for a different test's request later
        ledgerCoreStub.takeRequest(2, TimeUnit.SECONDS);
        ledgerCoreStub.takeRequest(2, TimeUnit.SECONDS);

        ResponseEntity<String> response = restTemplate.getForEntity(baseUrl() + "/events?account=" + accountId, String.class);

        JsonNode events = mapper.readTree(response.getBody());
        assertThat(events.get(0).get("eventId").asText()).isEqualTo("evt-early");
        assertThat(events.get(1).get("eventId").asText()).isEqualTo("evt-late");
    }

    @Test
    void balanceProxyReturnsLedgerCoreResponse() throws Exception {
        ledgerCoreStub.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""
                        {"ledgerId":"acct-9","balance":42.50,"currencyCode":"USD","asOf":"2026-05-15T10:00:00Z"}
                        """));

        ResponseEntity<String> response = restTemplate.getForEntity(baseUrl() + "/accounts/acct-9/balance", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = mapper.readTree(response.getBody());
        assertThat(body.get("balance").decimalValue()).isEqualByComparingTo(new BigDecimal("42.50"));
    }
}

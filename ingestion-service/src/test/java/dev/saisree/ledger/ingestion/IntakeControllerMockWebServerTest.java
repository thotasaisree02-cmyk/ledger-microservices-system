package dev.saisree.ledger.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
        // drain the forwarded GET so it doesn't linger in the shared stub's request queue and get
        // mistaken for a different test's request later
        assertThat(ledgerCoreStub.takeRequest(2, TimeUnit.SECONDS)).isNotNull();
    }

    @Test
    void resubmittingKnownEventIdWithDifferentPayloadReturns409() throws Exception {
        enqueuePostingSuccess();
        String eventId = "evt-" + UUID.randomUUID();
        String accountId = "acct-conflict";

        ResponseEntity<String> first = postEvent(eventJson(eventId, accountId, "CREDIT", "10.00", "2026-05-15T10:00:00Z"));
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(ledgerCoreStub.takeRequest(2, TimeUnit.SECONDS)).isNotNull();

        // different amount for the same eventId must not be silently treated as the same duplicate,
        // and must not even reach ledger-core-service a second time
        ResponseEntity<String> changed = postEvent(eventJson(eventId, accountId, "CREDIT", "25.00", "2026-05-15T10:00:00Z"));
        assertThat(changed.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(ledgerCoreStub.takeRequest(500, TimeUnit.MILLISECONDS)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"US", "Ud", "SD", "U$D", "usd"})
    void rejectsInvalidCurrencyFormat(String invalidCurrency) {
        String json = """
                {"eventId":"%s","accountId":"acct-bad-currency","type":"CREDIT","amount":10.00,"currency":"%s","eventTimestamp":"2026-05-15T10:00:00Z"}
                """.formatted("evt-" + UUID.randomUUID(), invalidCurrency);
        ResponseEntity<String> response = postEvent(json);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsAmountWithMoreThanTwoDecimalPlaces() {
        ResponseEntity<String> response = postEvent(
                eventJson("evt-" + UUID.randomUUID(), "acct-precision", "CREDIT", "0.001", "2026-05-15T10:00:00Z"));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsAmountThatExceedsSupportedMaximum() {
        String hugeAmount = "9".repeat(20) + ".99";
        ResponseEntity<String> response = postEvent(
                eventJson("evt-" + UUID.randomUUID(), "acct-oversized", "CREDIT", hugeAmount, "2026-05-15T10:00:00Z"));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsMalformedTimestampWithMeaningfulMessage() throws Exception {
        String json = """
                {"eventId":"evt-bad-ts","accountId":"acct-bad-ts","type":"CREDIT","amount":10.00,"currency":"USD","eventTimestamp":"not-a-date"}
                """;
        ResponseEntity<String> response = postEvent(json);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        JsonNode body = mapper.readTree(response.getBody());
        assertThat(body.get("message").asText()).contains("eventTimestamp");
    }

    @Test
    void conflictFromLedgerCoreServicePropagatesAs409() throws Exception {
        ledgerCoreStub.enqueue(new MockResponse()
                .setResponseCode(409)
                .setHeader("Content-Type", "application/json")
                .setBody("""
                        {"timestamp":"2026-05-15T10:00:00Z","status":409,"error":"Conflict","message":"currency mismatch","path":"/accounts/acct-1/transactions"}
                        """));

        ResponseEntity<String> response = postEvent(
                eventJson("evt-" + UUID.randomUUID(), "acct-currency-conflict", "CREDIT", "10.00", "2026-05-15T10:00:00Z"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(ledgerCoreStub.takeRequest(2, TimeUnit.SECONDS)).isNotNull();
    }

    @Test
    void validationErrorFromLedgerCoreServicePropagatesAs400() throws Exception {
        ledgerCoreStub.enqueue(new MockResponse()
                .setResponseCode(400)
                .setHeader("Content-Type", "application/json")
                .setBody("""
                        {"timestamp":"2026-05-15T10:00:00Z","status":400,"error":"Bad Request","message":"amount invalid","path":"/accounts/acct-1/transactions"}
                        """));

        ResponseEntity<String> response = postEvent(
                eventJson("evt-" + UUID.randomUUID(), "acct-validation-conflict", "CREDIT", "10.00", "2026-05-15T10:00:00Z"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(ledgerCoreStub.takeRequest(2, TimeUnit.SECONDS)).isNotNull();
    }
}

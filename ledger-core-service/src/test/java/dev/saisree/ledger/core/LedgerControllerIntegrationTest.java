package dev.saisree.ledger.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LedgerControllerIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @LocalServerPort
    private int port;

    private final ObjectMapper mapper = new ObjectMapper();

    private String baseUrl() {
        return "http://localhost:" + port;
    }

    private ResponseEntity<String> postEntry(String accountId, String json) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return restTemplate.postForEntity(baseUrl() + "/accounts/" + accountId + "/transactions",
                new HttpEntity<>(json, headers), String.class);
    }

    private String entryJson(String externalEventId, String movementType, String amount, String occurredAt) {
        return """
                {"externalEventId":"%s","movementType":"%s","amount":%s,"currencyCode":"USD","occurredAt":"%s"}
                """.formatted(externalEventId, movementType, amount, occurredAt);
    }

    @Test
    void postsNewEntryAndUpdatesBalance() throws Exception {
        String accountId = "acct-" + UUID.randomUUID();

        ResponseEntity<String> response = postEntry(accountId,
                entryJson("evt-1", "CREDIT", "100.00", "2026-05-15T10:00:00Z"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode body = mapper.readTree(response.getBody());
        assertThat(body.get("alreadyPosted").asBoolean()).isFalse();
        assertThat(body.get("balance").decimalValue()).isEqualByComparingTo("100.00");
    }

    @Test
    void duplicateEventIdDoesNotChangeBalance() throws Exception {
        String accountId = "acct-" + UUID.randomUUID();
        postEntry(accountId, entryJson("evt-dup", "CREDIT", "50.00", "2026-05-15T10:00:00Z"));

        ResponseEntity<String> second = postEntry(accountId, entryJson("evt-dup", "CREDIT", "50.00", "2026-05-15T10:00:00Z"));

        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = mapper.readTree(second.getBody());
        assertThat(body.get("alreadyPosted").asBoolean()).isTrue();
        assertThat(body.get("balance").decimalValue()).isEqualByComparingTo("50.00");
    }

    @Test
    void balanceIsCorrectRegardlessOfArrivalOrder() throws Exception {
        String accountId = "acct-" + UUID.randomUUID();

        postEntry(accountId, entryJson("evt-later", "CREDIT", "200.00", "2026-05-15T14:00:00Z"));
        postEntry(accountId, entryJson("evt-earlier", "DEBIT", "30.00", "2026-05-15T09:00:00Z"));

        ResponseEntity<String> balance = restTemplate.getForEntity(baseUrl() + "/accounts/" + accountId + "/balance", String.class);
        JsonNode body = mapper.readTree(balance.getBody());
        assertThat(body.get("balance").decimalValue()).isEqualByComparingTo("170.00");

        ResponseEntity<String> ledger = restTemplate.getForEntity(baseUrl() + "/accounts/" + accountId, String.class);
        JsonNode entries = mapper.readTree(ledger.getBody()).get("recentEntries");
        assertThat(entries.get(0).get("externalEventId").asText()).isEqualTo("evt-later");
        assertThat(entries.get(1).get("externalEventId").asText()).isEqualTo("evt-earlier");
    }

    @Test
    void rejectsNonPositiveAmount() {
        ResponseEntity<String> response = postEntry("acct-x", entryJson("evt-bad-amount", "CREDIT", "0", "2026-05-15T10:00:00Z"));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsUnknownMovementType() {
        ResponseEntity<String> response = postEntry("acct-x", entryJson("evt-bad-type", "TRANSFER", "10.00", "2026-05-15T10:00:00Z"));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsMissingRequiredField() {
        String json = """
                {"movementType":"CREDIT","amount":10.00,"currencyCode":"USD","occurredAt":"2026-05-15T10:00:00Z"}
                """;
        ResponseEntity<String> response = postEntry("acct-x", json);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void balanceForUnknownAccountReturns404() {
        ResponseEntity<String> response = restTemplate.getForEntity(baseUrl() + "/accounts/does-not-exist/balance", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void duplicateEventIdWithDifferentPayloadReturns409() throws Exception {
        String accountId = "acct-" + UUID.randomUUID();
        String eventId = "evt-" + UUID.randomUUID();

        ResponseEntity<String> first = postEntry(accountId, entryJson(eventId, "CREDIT", "100.00", "2026-05-15T10:00:00Z"));
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<String> changedAmount = postEntry(accountId, entryJson(eventId, "CREDIT", "150.00", "2026-05-15T10:00:00Z"));
        assertThat(changedAmount.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        ResponseEntity<String> changedType = postEntry(accountId, entryJson(eventId, "DEBIT", "100.00", "2026-05-15T10:00:00Z"));
        assertThat(changedType.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // an exact resubmission of the original payload must still be treated as a true duplicate
        ResponseEntity<String> exactDuplicate = postEntry(accountId, entryJson(eventId, "CREDIT", "100.00", "2026-05-15T10:00:00Z"));
        assertThat(exactDuplicate.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void rejectsDifferentCurrencyForExistingAccount() throws Exception {
        String accountId = "acct-" + UUID.randomUUID();
        postEntry(accountId, entryJson("evt-" + UUID.randomUUID(), "CREDIT", "100.00", "2026-05-15T10:00:00Z"));

        String eurJson = """
                {"externalEventId":"%s","movementType":"CREDIT","amount":50.00,"currencyCode":"EUR","occurredAt":"2026-05-15T11:00:00Z"}
                """.formatted("evt-" + UUID.randomUUID());
        ResponseEntity<String> response = postEntry(accountId, eurJson);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"US", "Ud", "SD", "U$D", "usd", "XXXX"})
    void rejectsInvalidCurrencyFormat(String invalidCurrency) {
        String json = """
                {"externalEventId":"%s","movementType":"CREDIT","amount":10.00,"currencyCode":"%s","occurredAt":"2026-05-15T10:00:00Z"}
                """.formatted("evt-" + UUID.randomUUID(), invalidCurrency);
        ResponseEntity<String> response = postEntry("acct-invalid-currency", json);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsAmountWithMoreThanTwoDecimalPlaces() {
        ResponseEntity<String> response = postEntry("acct-precision",
                entryJson("evt-" + UUID.randomUUID(), "CREDIT", "0.001", "2026-05-15T10:00:00Z"));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsAmountThatExceedsSupportedMaximum() {
        String hugeAmount = "9".repeat(20) + ".99";
        ResponseEntity<String> response = postEntry("acct-oversized",
                entryJson("evt-" + UUID.randomUUID(), "CREDIT", hugeAmount, "2026-05-15T10:00:00Z"));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsMalformedTimestampWithMeaningfulMessage() throws Exception {
        String json = """
                {"externalEventId":"evt-bad-ts","movementType":"CREDIT","amount":10.00,"currencyCode":"USD","occurredAt":"not-a-date"}
                """;
        ResponseEntity<String> response = postEntry("acct-bad-ts", json);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        JsonNode body = mapper.readTree(response.getBody());
        assertThat(body.get("message").asText()).contains("occurredAt");
    }

    @Test
    void concurrentPostsAgainstSameAccountDoNotLoseUpdatesOrFail() throws Exception {
        String accountId = "acct-" + UUID.randomUUID();
        int concurrentPosts = 25;
        BigDecimal amountEach = new BigDecimal("10.00");

        ExecutorService pool = Executors.newFixedThreadPool(concurrentPosts);
        try {
            List<Callable<ResponseEntity<String>>> tasks = new java.util.ArrayList<>();
            for (int i = 0; i < concurrentPosts; i++) {
                String eventId = "evt-concurrent-" + i + "-" + UUID.randomUUID();
                tasks.add(() -> postEntry(accountId, entryJson(eventId, "CREDIT", amountEach.toPlainString(), "2026-05-15T10:00:00Z")));
            }

            List<Future<ResponseEntity<String>>> futures = pool.invokeAll(tasks);
            for (Future<ResponseEntity<String>> future : futures) {
                ResponseEntity<String> response = future.get(10, TimeUnit.SECONDS);
                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            }
        } finally {
            pool.shutdown();
        }

        ResponseEntity<String> balance = restTemplate.getForEntity(baseUrl() + "/accounts/" + accountId + "/balance", String.class);
        JsonNode body = mapper.readTree(balance.getBody());
        BigDecimal expected = amountEach.multiply(new BigDecimal(concurrentPosts));
        assertThat(body.get("balance").decimalValue()).isEqualByComparingTo(expected);
    }
}

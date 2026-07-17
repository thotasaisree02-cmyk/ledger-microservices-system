package dev.saisree.ledger.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.util.UUID;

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
}

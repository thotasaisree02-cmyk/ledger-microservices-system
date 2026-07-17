package dev.saisree.ledger.ingestion.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ledger-client")
public record LedgerClientProperties(String baseUrl, int connectTimeoutMs, int readTimeoutMs) {
}

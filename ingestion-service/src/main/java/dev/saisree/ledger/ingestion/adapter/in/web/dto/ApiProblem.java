package dev.saisree.ledger.ingestion.adapter.in.web.dto;

import java.time.Instant;

public record ApiProblem(Instant timestamp, int status, String error, String message, String path) {
}

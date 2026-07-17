package dev.saisree.ledger.core.adapter.in.web.dto;

import java.time.Instant;

public record ApiError(Instant timestamp, int status, String error, String message, String path) {
}

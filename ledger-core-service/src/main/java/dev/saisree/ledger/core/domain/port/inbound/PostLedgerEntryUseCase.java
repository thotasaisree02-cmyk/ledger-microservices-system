package dev.saisree.ledger.core.domain.port.inbound;

public interface PostLedgerEntryUseCase {

    PostingOutcome post(PostEntryCommand command);
}

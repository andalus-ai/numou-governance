package tech.kayys.numou.governance.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Formal instrument adopting an approved binding governance decision. */
public record GovernanceResolution(UUID id, UUID decisionId, String resolutionNumber,
                                  String title, String operativeText, Instant issuedAt,
                                  Instant effectiveAt) {
    public GovernanceResolution {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(decisionId, "decisionId");
        Objects.requireNonNull(resolutionNumber, "resolutionNumber");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(operativeText, "operativeText");
        Objects.requireNonNull(issuedAt, "issuedAt");
        Objects.requireNonNull(effectiveAt, "effectiveAt");
        if (resolutionNumber.isBlank() || title.isBlank() || operativeText.isBlank())
            throw new IllegalArgumentException("resolution number, title and operative text are required");
        if (effectiveAt.isBefore(issuedAt)) throw new IllegalArgumentException("resolution cannot take effect before issuance");
    }

    public static GovernanceResolution issue(UUID id, GovernanceDecision decision, String number,
                                             String title, String operativeText, Instant issuedAt,
                                             Instant effectiveAt) {
        Objects.requireNonNull(decision, "decision");
        if (decision.nature() != GovernanceDecision.Nature.BINDING_RESOLUTION
                || decision.result() != DecisionEvaluation.Result.APPROVED)
            throw new IllegalArgumentException("only an approved binding-resolution decision can be formalized");
        return new GovernanceResolution(id, decision.id(), number, title, operativeText, issuedAt, effectiveAt);
    }
}
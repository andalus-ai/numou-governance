package tech.kayys.numou.governance.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Evaluates conflict and recusal barriers before deliberation or voting. */
public final class ParticipationEvaluator {
    public ParticipationDecision evaluate(ActorRef actor, String governanceCaseId,
                                          SubjectRef governedSubject, String decisionType,
                                          List<ConflictOfInterest> conflicts, List<Recusal> recusals,
                                          Instant at) {
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(governanceCaseId, "governanceCaseId");
        Objects.requireNonNull(decisionType, "decisionType");
        Objects.requireNonNull(conflicts, "conflicts");
        Objects.requireNonNull(recusals, "recusals");
        Objects.requireNonNull(at, "at");

        for (var recusal : recusals) {
            if (recusal.actor().equals(actor) && recusal.activeAt(at)
                    && (recusal.governanceCaseId() == null || recusal.governanceCaseId().equals(governanceCaseId))
                    && (recusal.decisionType() == null || recusal.decisionType().equals(decisionType))
                    && (recusal.governedSubject() == null || recusal.governedSubject().equals(governedSubject)))
                return new ParticipationDecision(false, ParticipationDecision.Reason.ACTIVE_RECUSAL, null, recusal.id());
        }
        for (var conflict : conflicts) {
            if (conflict.actor().equals(actor) && conflict.activeAt(at)
                    && (conflict.governanceCaseId() == null || conflict.governanceCaseId().equals(governanceCaseId))
                    && (conflict.decisionType() == null || conflict.decisionType().equals(decisionType))
                    && (conflict.relatedSubject() == null || conflict.relatedSubject().equals(governedSubject)))
                return new ParticipationDecision(false, ParticipationDecision.Reason.ACTIVE_CONFLICT, conflict.id(), null);
        }
        return new ParticipationDecision(true, ParticipationDecision.Reason.ELIGIBLE, null, null);
    }
}

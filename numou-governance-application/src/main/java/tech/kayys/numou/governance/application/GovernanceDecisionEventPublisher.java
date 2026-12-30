package tech.kayys.numou.governance.application;

/** Infrastructure-neutral destination port; implementations may use Kafka, AMQP, gRPC or HTTP. */
@FunctionalInterface
public interface GovernanceDecisionEventPublisher {
    void publish(GovernanceOutboxMessage message) throws Exception;
}

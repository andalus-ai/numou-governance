package tech.kayys.numou.governance.application;

import org.junit.jupiter.api.Test;
import tech.kayys.numou.governance.domain.ActorRef;
import static org.junit.jupiter.api.Assertions.*;

class GovernanceExecutionContextTest {
    @Test void requiresTrustedTenantAndActorContext() {
        assertThrows(NullPointerException.class, () -> new GovernanceExecutionContext(null,
                new ActorRef("person:1"), "correlation"));
        assertThrows(IllegalArgumentException.class, () -> new GovernanceExecutionContext(" ",
                new ActorRef("person:1"), "correlation"));
    }
}

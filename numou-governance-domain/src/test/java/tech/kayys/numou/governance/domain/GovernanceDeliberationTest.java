package tech.kayys.numou.governance.domain;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class GovernanceDeliberationTest {
    @Test void closingSessionCreatesNextRevisionWithoutMutatingOriginal() {
        var start = Instant.parse("2026-12-29T00:00:00Z");
        var open = new GovernanceDeliberation(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "BOARD-2026-12", start, null, new ActorRef("person:chair"),
                GovernanceDeliberation.Status.OPEN, 1);
        var closed = open.close(start.plusSeconds(3600));
        assertEquals(GovernanceDeliberation.Status.OPEN, open.status());
        assertEquals(2, closed.revision());
        assertEquals(GovernanceDeliberation.Status.CLOSED, closed.status());
        assertThrows(IllegalStateException.class, () -> closed.close(start.plusSeconds(7200)));
    }
}
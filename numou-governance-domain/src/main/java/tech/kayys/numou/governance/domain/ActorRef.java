package tech.kayys.numou.governance.domain;

import java.util.Objects;

/** Reference to an authenticated canonical subject; authentication is external. */
public record ActorRef(String value) {
    public ActorRef {
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) throw new IllegalArgumentException("value must not be blank");
    }
}

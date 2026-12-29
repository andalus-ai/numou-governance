package tech.kayys.numou.governance.domain;

import java.util.Objects;

/** Typed reference to an independently owned governed subject. */
public record SubjectRef(String type, String value) {
    public SubjectRef {
        type = require(type, "type");
        value = require(value, "value");
    }
    private static String require(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank()) throw new IllegalArgumentException(name + " must not be blank");
        return value;
    }
}

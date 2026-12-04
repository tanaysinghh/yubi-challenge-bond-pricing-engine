package com.yubi.bondengine.api;

import java.util.List;

public final class UnknownConventionException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String field;
    private final String value;
    private final transient List<String> supported;

    public UnknownConventionException(String field, String value, List<String> supported) {
        super("Unknown " + field + " '" + value + "'. Supported: " + String.join(", ", supported));
        this.field = field;
        this.value = value;
        this.supported = List.copyOf(supported);
    }

    public String field() {
        return field;
    }

    public String value() {
        return value;
    }

    public List<String> supported() {
        return supported;
    }
}

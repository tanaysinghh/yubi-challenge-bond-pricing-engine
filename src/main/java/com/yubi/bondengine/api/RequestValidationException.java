package com.yubi.bondengine.api;

import com.yubi.bondengine.api.dto.FieldErrorDto;

import java.util.List;
import java.util.stream.Collectors;

public final class RequestValidationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient List<FieldErrorDto> errors;

    public RequestValidationException(List<FieldErrorDto> errors) {
        super(errors.stream().map(error -> error.field() + ": " + error.message())
                .collect(Collectors.joining("; ")));
        this.errors = List.copyOf(errors);
    }

    public RequestValidationException(String field, String message) {
        this(List.of(new FieldErrorDto(field, message)));
    }

    public List<FieldErrorDto> errors() {
        return errors;
    }
}

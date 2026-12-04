package com.yubi.bondengine.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.net.URI;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ErrorDto(
        URI type,
        String title,
        int status,
        String detail,
        List<FieldErrorDto> errors,
        String field,
        String value,
        List<String> supported) {
}

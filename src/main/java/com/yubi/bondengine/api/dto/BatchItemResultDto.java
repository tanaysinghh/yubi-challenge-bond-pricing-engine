package com.yubi.bondengine.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record BatchItemResultDto(int index, String id, Status status, PricingResponseDto result, ErrorDto error) {

    public enum Status {
        OK,
        ERROR
    }
}

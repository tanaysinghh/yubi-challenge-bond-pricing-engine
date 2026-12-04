package com.yubi.bondengine.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record BatchRequestDto(@NotNull @Size(min = 1, max = MAX_ITEMS) List<BatchItemDto> items) {

    public static final int MAX_ITEMS = 10_000;
}

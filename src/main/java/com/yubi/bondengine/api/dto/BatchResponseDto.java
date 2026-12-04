package com.yubi.bondengine.api.dto;

import java.util.List;

public record BatchResponseDto(int count, long succeeded, long failed, long elapsedMillis,
                               List<BatchItemResultDto> results) {
}

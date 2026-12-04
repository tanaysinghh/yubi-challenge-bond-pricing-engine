package com.yubi.bondengine.cli;

import com.yubi.bondengine.api.dto.BatchItemDto;

import java.util.function.Supplier;

public record InputItem(long position, String id, Supplier<BatchItemDto> item) {

    public BatchItemDto resolve() {
        return item.get();
    }
}

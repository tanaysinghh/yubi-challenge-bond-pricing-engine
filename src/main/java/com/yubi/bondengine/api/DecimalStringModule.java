package com.yubi.bondengine.api;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;

import java.io.IOException;
import java.math.BigDecimal;

public final class DecimalStringModule extends SimpleModule {

    private static final long serialVersionUID = 1L;

    public DecimalStringModule() {
        super("DecimalStringModule");
        addSerializer(BigDecimal.class, new JsonSerializer<>() {
            @Override
            public void serialize(BigDecimal value, JsonGenerator generator, SerializerProvider serializers)
                    throws IOException {
                generator.writeString(value.toPlainString());
            }
        });
    }
}

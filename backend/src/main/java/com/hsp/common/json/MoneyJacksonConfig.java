package com.hsp.common.json;

import java.math.BigDecimal;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

/**
 * Money is a JSON string, never a number (ADR-005): {@code BigDecimal 123456.50 -> "123456.50"}.
 * JavaScript numbers are floats, so a JSON number could lose paise. Spring Boot registers every
 * {@link tools.jackson.databind.JacksonModule} bean on the primary JSON mapper (Jackson 3).
 */
@Configuration
public class MoneyJacksonConfig {

    @Bean
    public SimpleModule moneyModule() {
        SimpleModule module = new SimpleModule("hsp-money");
        module.addSerializer(BigDecimal.class, new PlainStringBigDecimalSerializer());
        return module;
    }

    static final class PlainStringBigDecimalSerializer extends ValueSerializer<BigDecimal> {
        @Override
        public void serialize(BigDecimal value, JsonGenerator gen, SerializationContext ctxt) {
            gen.writeString(value.toPlainString());
        }
    }
}

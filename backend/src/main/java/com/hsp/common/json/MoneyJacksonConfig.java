package com.hsp.common.json;

import java.math.BigDecimal;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.deser.jdk.NumberDeserializers;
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
        module.addDeserializer(BigDecimal.class, new PlainBigDecimalDeserializer());
        return module;
    }

    /**
     * A decimal comes in as a plain number: scientific notation ("1e2", "1E2", 1e2) is refused for every BigDecimal in every request body (BR-7, ADR-005;
     * F-005 BUG-2). Everything else is read by Jackson's own reader, so the other errors and the empty-string rule stay as they were.
     */
    static final class PlainBigDecimalDeserializer extends ValueDeserializer<BigDecimal> {
        @Override
        public BigDecimal deserialize(JsonParser p, DeserializationContext ctxt) {
            JsonToken t = p.currentToken();
            if (t == JsonToken.VALUE_STRING || t == JsonToken.VALUE_NUMBER_FLOAT || t == JsonToken.VALUE_NUMBER_INT) {
                String text = p.getString();
                if (text != null && (text.indexOf('e') >= 0 || text.indexOf('E') >= 0)) {
                    return (BigDecimal) ctxt.handleWeirdStringValue(BigDecimal.class, text, "not a plain decimal number");
                }
            }
            return NumberDeserializers.BigDecimalDeserializer.instance.deserialize(p, ctxt);
        }

        @Override
        public Object getNullValue(DeserializationContext ctxt) {
            return null;
        }
    }

    static final class PlainStringBigDecimalSerializer extends ValueSerializer<BigDecimal> {
        @Override
        public void serialize(BigDecimal value, JsonGenerator gen, SerializationContext ctxt) {
            gen.writeString(value.toPlainString());
        }
    }
}

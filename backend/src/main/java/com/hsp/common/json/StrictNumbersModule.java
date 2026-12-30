package com.hsp.common.json;

import java.math.BigInteger;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.deser.jdk.NumberDeserializers;
import tools.jackson.databind.module.SimpleModule;

/**
 * A whole number comes in as a whole number (B-046): a JSON integer, or a string of the digits 0 to 9 only, with a minus or not. Without this
 * rule Jackson reads {@code 3.5} and {@code 1e1} as an integer and skips control characters around a number in a string. Everything else is
 * a 400 with the field ({@code GlobalExceptionHandler}). It holds for every whole number of every request body; decimals: {@link MoneyJacksonConfig}.
 * Spring Boot registers every module bean on the primary JSON mapper.
 */
@Component
public class StrictNumbersModule extends SimpleModule {

    /** The types this rule holds for, as the exception of a refused value names them. */
    public static final Set<Class<?>> TYPES = Set.of(int.class, Integer.class, long.class, Long.class, short.class, Short.class, BigInteger.class);

    /** More digits than any whole number of HSP; a long run of digits is not worth converting. */
    private static final Pattern WHOLE = Pattern.compile("-?[0-9]{1,40}");

    public StrictNumbersModule() {
        super("hsp-strict-numbers");
        add(int.class, Integer.MIN_VALUE, Integer.MAX_VALUE);
        add(Integer.class, Integer.MIN_VALUE, Integer.MAX_VALUE);
        add(long.class, Long.MIN_VALUE, Long.MAX_VALUE);
        add(Long.class, Long.MIN_VALUE, Long.MAX_VALUE);
        add(short.class, Short.MIN_VALUE, Short.MAX_VALUE);
        add(Short.class, Short.MIN_VALUE, Short.MAX_VALUE);
        addDeserializer(BigInteger.class, new WholeNumber<>(BigInteger.class, null, null));
    }

    private <T> void add(Class<T> type, long min, long max) {
        addDeserializer(type, new WholeNumber<>(type, BigInteger.valueOf(min), BigInteger.valueOf(max)));
    }

    /** Checks the text, then lets the reader of Jackson for the same type do the work, also for {@code null} and a missing value. */
    private static final class WholeNumber<T> extends ValueDeserializer<T> {

        private final Class<T> type;
        private final BigInteger min;
        private final BigInteger max;
        private final ValueDeserializer<T> reader;

        @SuppressWarnings("unchecked")
        WholeNumber(Class<T> type, BigInteger min, BigInteger max) {
            this.type = type;
            this.min = min;
            this.max = max;
            this.reader = (ValueDeserializer<T>) (type == BigInteger.class ? NumberDeserializers.BigIntegerDeserializer.instance : NumberDeserializers.find(type));
        }

        @Override
        @SuppressWarnings("unchecked")
        public T deserialize(JsonParser p, DeserializationContext ctxt) {
            JsonToken t = p.currentToken();
            if (t == JsonToken.VALUE_STRING || t == JsonToken.VALUE_NUMBER_FLOAT || t == JsonToken.VALUE_NUMBER_INT) {
                String text = p.getString();
                if (!WHOLE.matcher(text).matches() || outside(new BigInteger(text))) {
                    return (T) ctxt.handleWeirdStringValue(type, text, "not a whole number of this type");
                }
            }
            return reader.deserialize(p, ctxt);
        }

        private boolean outside(BigInteger value) {
            return min != null && (value.compareTo(min) < 0 || value.compareTo(max) > 0);
        }

        @Override
        public Object getNullValue(DeserializationContext ctxt) {
            return reader.getNullValue(ctxt);
        }

        @Override
        public Object getAbsentValue(DeserializationContext ctxt) {
            return reader.getAbsentValue(ctxt);
        }
    }
}

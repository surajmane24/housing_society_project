package com.hsp.common.web;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ValidationFailedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.DateTimeException;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.FormatterRegistry;
import org.springframework.format.Parser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.datetime.standard.Jsr310DateTimeFormatAnnotationFormatterFactory;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * B-087 (AC-B087.3): two kinds of values in an address that the database cannot take are refused here, once for every address, as 400 with
 * the field. Before, the database refused them, and the answer was "conflict".
 *
 * <ul>
 *   <li>a zero byte in any value (a search, for example): no text of PostgreSQL can hold one;
 *   <li>a day or a month with a year that has not one to four digits. A list may have narrower limits of its own ({@code DayRange}).
 * </ul>
 */
@Configuration
public class QueryValueGuard implements WebMvcConfigurer {

    /** The names that our addresses use. Another name is read by nobody, so it is not looked at and never repeated in an answer. */
    private static final Pattern NAME = Pattern.compile("[A-Za-z][A-Za-z0-9]{0,39}");

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                List<FieldViolation> problems = request.getParameterMap().entrySet().stream()
                        .filter(p -> NAME.matcher(p.getKey()).matches() && Arrays.stream(p.getValue()).anyMatch(v -> v.indexOf('\0') >= 0))
                        .map(p -> new FieldViolation(p.getKey(), "validation.text")).toList();
                if (!problems.isEmpty()) {
                    throw new ValidationFailedException("a value of the address has a zero byte", problems);
                }
                return true;
            }
        });
    }

    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addFormatterForFieldAnnotation(new Jsr310DateTimeFormatAnnotationFormatterFactory() {
            @Override
            public Parser<?> getParser(DateTimeFormat annotation, Class<?> fieldType) {
                Parser<?> parser = super.getParser(annotation, fieldType);
                return (text, locale) -> {
                    Object value = parser.parse(text, locale);
                    if (value instanceof TemporalAccessor t && t.isSupported(ChronoField.YEAR) && (t.get(ChronoField.YEAR) < 1 || t.get(ChronoField.YEAR) > 9999)) {
                        throw new DateTimeException("a year has one to four digits");
                    }
                    return value;
                };
            }
        });
    }
}

package com.hsp.common.web;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.GlobalExceptionHandler;
import com.hsp.common.error.ValidationFailedException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Size;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

/**
 * Checks the size of every list of a request body <b>before</b> Bean Validation looks at the elements (B-051, F-006/SEC-1, F-008 design 5.1).
 * Hibernate Validator compares every new error with all earlier ones, so a list of 40,000 empty elements kept a processor busy for more than a
 * minute, and {@code @Size} on the list does not stop it from checking the elements. Spring calls this class after the JSON is read and before
 * the validation.
 *
 * <ul>
 *   <li>More elements than {@code @Size(max)}: 400 with one error at the list, nothing else is looked at. A list without {@code @Size} may
 *       have {@value #MAX_WITHOUT_SIZE}; {@code RequestListRulesTest} does not let one through.
 *   <li>A list that may be longer than {@value #MAX_WITHOUT_SIZE} must not have {@code @Valid} on its elements. They are checked here, one by
 *       one, and the check stops at {@value #MAX_BAD_ELEMENTS} bad ones. Paths and keys are the same as with {@code @Valid}.
 *   <li>Shorter lists: Bean Validation as always.
 * </ul>
 */
@ControllerAdvice
public class RequestListGuard extends RequestBodyAdviceAdapter {

    public static final int MAX_WITHOUT_SIZE = 200;
    public static final int MAX_BAD_ELEMENTS = 20;

    /** A field of a request that is a list (or set, or map), or that may hold one. */
    private record Part(Field field, boolean list, int min, int max, String messageKey) {}

    private static final ClassValue<List<Part>> PARTS = new ClassValue<>() {
        @Override
        protected List<Part> computeValue(Class<?> type) {
            return partsOf(type);
        }
    };

    private final Validator validator;

    public RequestListGuard(Validator validator) {
        this.validator = validator;
    }

    @Override
    public boolean supports(MethodParameter parameter, Type targetType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object afterBodyRead(Object body, HttpInputMessage input, MethodParameter parameter, Type targetType, Class<? extends HttpMessageConverter<?>> converterType) {
        check(body);
        return body;
    }

    /** @throws ValidationFailedException the same answer as for any other invalid field */
    void check(Object body) {
        sizes("", body);
        List<FieldViolation> problems = new ArrayList<>();
        elements("", body, problems);
        if (!problems.isEmpty()) {
            throw new ValidationFailedException("Bad elements in a list of the request", problems);
        }
    }

    /** All sizes first: nothing is spent on the elements of one list when another one is too long. */
    private static void sizes(String path, Object value) {
        for (Part p : partsOf(value)) {
            Object content = read(p, value);
            String at = path + p.field().getName();
            if (!p.list()) {
                sizes(at + ".", content);
                continue;
            }
            Collection<?> list = elementsOf(content);
            if (list.size() > p.max()) {
                throw new ValidationFailedException("A list of the request is too long",
                        List.of(new FieldViolation(at, p.messageKey(), Map.of("min", p.min(), "max", p.max()))));
            }
            int i = 0;
            for (Object element : list) {
                sizes(at + "[" + i++ + "].", element);
            }
        }
    }

    private void elements(String path, Object value, List<FieldViolation> problems) {
        for (Part p : partsOf(value)) {
            Object content = read(p, value);
            String at = path + p.field().getName();
            if (!p.list()) {
                elements(at + ".", content, problems);
                continue;
            }
            int bad = 0;
            int i = 0;
            for (Object element : elementsOf(content)) {
                String elementPath = at + "[" + i++ + "].";
                if (p.max() > MAX_WITHOUT_SIZE && isRequestClass(element) && report(elementPath, element, problems) && ++bad == MAX_BAD_ELEMENTS) {
                    return;
                }
                elements(elementPath, element, problems);
            }
        }
    }

    /** An empty element is not looked at here: {@code @NoNullElements} reports it at the list. */
    private boolean report(String path, Object element, List<FieldViolation> problems) {
        List<FieldViolation> found = validator.validate(element).stream().sorted(Comparator.comparing(v -> v.getPropertyPath().toString()))
                .map(v -> new FieldViolation(path + v.getPropertyPath(), GlobalExceptionHandler.keyOf(v.getMessageTemplate()), params(v))).toList();
        problems.addAll(found);
        return !found.isEmpty();
    }

    /** The numbers of the constraint for the braces of the text: {@code {min}}, {@code {max}}, {@code {value}}. */
    private static Map<String, Object> params(ConstraintViolation<?> violation) {
        Map<String, Object> params = new HashMap<>(violation.getConstraintDescriptor().getAttributes());
        params.values().removeIf(v -> !(v instanceof Number || v instanceof String));
        return params;
    }

    // ---- what a request is made of

    private static boolean isRequestClass(Object value) {
        return value != null && isRequestClass(value.getClass());
    }

    private static boolean isRequestClass(Class<?> type) {
        return type.getName().startsWith("com.hsp.") && !type.isEnum() && !type.isInterface();
    }

    private static List<Part> partsOf(Object value) {
        return isRequestClass(value) ? PARTS.get(value.getClass()) : List.of();
    }

    private static List<Part> partsOf(Class<?> type) {
        List<Part> parts = new ArrayList<>();
        for (Class<?> c = type; c != null && isRequestClass(c); c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                boolean list = Collection.class.isAssignableFrom(f.getType()) || Map.class.isAssignableFrom(f.getType());
                if (Modifier.isStatic(f.getModifiers()) || !list && !isRequestClass(f.getType())) {
                    continue;
                }
                f.setAccessible(true);
                Size size = f.getAnnotation(Size.class);
                parts.add(size == null ? new Part(f, list, 0, MAX_WITHOUT_SIZE, "validation.size")
                        : new Part(f, list, size.min(), size.max(), GlobalExceptionHandler.keyOf(size.message())));
            }
        }
        return List.copyOf(parts);
    }

    private static Object read(Part part, Object owner) {
        try {
            return part.field().get(owner);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Collection<?> elementsOf(Object content) {
        return content instanceof Map<?, ?> map ? map.values() : content instanceof Collection<?> list ? list : List.of();
    }
}

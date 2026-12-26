package com.hsp.common.testsupport;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMapping;

/** Finds, by reflection, what controllers answer with. */
public final class AnswerTypes {

    private AnswerTypes() {}

    public static List<Method> endpoints(Class<?> controller) {
        return Arrays.stream(controller.getDeclaredMethods()).filter(m -> AnnotatedElementUtils.hasAnnotation(m, RequestMapping.class)).toList();
    }

    /** The answer types of the endpoints, without the wrappers (page, list, response entity). */
    public static Set<Class<?>> answersOf(Class<?> controller) {
        Set<Class<?>> out = new LinkedHashSet<>();
        endpoints(controller).forEach(m -> inner(m.getGenericReturnType()).forEach(out::add));
        return out;
    }

    /** These records and every record they hold, however deep. */
    public static Set<Class<?>> recordsBehind(Set<Class<?>> types) {
        Set<Class<?>> out = new LinkedHashSet<>();
        types.forEach(t -> walk(t, out));
        return out;
    }

    private static void walk(Class<?> type, Set<Class<?>> out) {
        if (type.isRecord() && out.add(type)) {
            for (RecordComponent c : type.getRecordComponents()) {
                inner(c.getGenericType()).forEach(t -> walk(t, out));
            }
        }
    }

    private static Stream<Class<?>> inner(Type type) {
        if (type instanceof ParameterizedType p) {
            return Arrays.stream(p.getActualTypeArguments()).flatMap(AnswerTypes::inner);
        }
        return type instanceof Class<?> c && c != void.class ? Stream.of(c) : Stream.empty();
    }
}

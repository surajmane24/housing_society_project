package com.hsp.common.paging;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ValidationFailedException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.core.MethodParameter;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/** Reads {@code page}, {@code size}, {@code sort} and rejects bad values with 400 (never clamps silently). */
public class PageQueryArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return PageQuery.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
            NativeWebRequest request, WebDataBinderFactory binderFactory) {
        List<FieldViolation> errors = new ArrayList<>();
        boolean orderOnly = parameter.hasMethodAnnotation(SortParameter.class); // the file of a list: every match, whatever page the address names
        int page = orderOnly ? 0 : intParam(request, "page", 0, errors);
        int size = orderOnly ? PageQuery.DEFAULT_SIZE : intParam(request, "size", PageQuery.DEFAULT_SIZE, errors);
        if (page < 0) {
            errors.add(new FieldViolation("page", "validation.page.min"));
        }
        if (size < 1 || size > PageQuery.MAX_SIZE) {
            errors.add(new FieldViolation("size", "validation.size.range"));
        }
        if ((long) page * size > Integer.MAX_VALUE) {
            // B-054: the database is asked for the rows after page x size, an int
            errors.add(new FieldViolation("page", "validation.page.max"));
        }
        SortableFields allowedAnnotation = parameter.getParameterAnnotation(SortableFields.class);
        Set<String> allowed = allowedAnnotation == null ? Set.of() : Set.of(allowedAnnotation.value());
        List<Sort.Order> orders = new ArrayList<>();
        String[] sorts = request.getParameterValues("sort");
        if (sorts != null) {
            for (String raw : sorts) {
                String[] parts = raw.split(",", -1);
                String field = parts[0].trim();
                String direction = parts.length > 1 ? parts[1].trim().toLowerCase() : "asc";
                if (parts.length > 2 || !allowed.contains(field) || !(direction.equals("asc") || direction.equals("desc"))) {
                    errors.add(new FieldViolation("sort", "validation.sort.unknown"));
                } else {
                    orders.add(new Sort.Order(direction.equals("desc") ? Sort.Direction.DESC : Sort.Direction.ASC, field));
                }
            }
        }
        if (!errors.isEmpty()) {
            throw new ValidationFailedException("invalid paging parameters", errors);
        }
        return new PageQuery(page, size, Sort.by(orders));
    }

    private static int intParam(NativeWebRequest request, String name, int defaultValue, List<FieldViolation> errors) {
        String raw = request.getParameter(name);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            errors.add(new FieldViolation(name, "validation.invalid"));
            return defaultValue;
        }
    }
}

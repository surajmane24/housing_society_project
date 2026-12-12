package com.hsp.common.paging;

import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Validated paging request (AC-5.4): {@code page} >= 0 (default 0), {@code size} 1..100 (default 20),
 * {@code sort=field,asc|desc} (repeatable, only {@link SortableFields}). Declare it as a controller parameter
 * together with {@code @SortableFields}; {@link PageQueryArgumentResolver} fills and validates it.
 */
public record PageQuery(int page, int size, Sort sort) {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    public Pageable toPageable() {
        return PageRequest.of(page, size, sort);
    }

    /**
     * The page request for a query: the API sort names are replaced by the entity paths in {@code paths} (a name that is
     * not in the map stays as it is), and {@code defaultSort} is used when the client sent no sort. {@code tieBreaker}
     * is added last so that paging over equal values is stable.
     */
    public Pageable toPageable(Map<String, String> paths, Sort defaultSort, String tieBreaker) {
        Sort base = sort.isUnsorted() ? defaultSort : sort;
        Sort mapped = Sort.by(base.stream()
                .map(o -> o.withProperty(paths.getOrDefault(o.getProperty(), o.getProperty())))
                .toList());
        return PageRequest.of(page, size, mapped.and(Sort.by(tieBreaker)));
    }
}

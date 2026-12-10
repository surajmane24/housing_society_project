package com.hsp.common.paging;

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
}

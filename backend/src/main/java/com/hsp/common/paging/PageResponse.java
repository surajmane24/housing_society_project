package com.hsp.common.paging;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/** Every list endpoint answers with this shape (AC-5.4). {@code page} is 0-based. */
public record PageResponse<T>(List<T> items, int page, int size, long totalItems) {

    public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(page.getContent().stream().map(mapper).toList(), page.getNumber(), page.getSize(),
                page.getTotalElements());
    }

    public static <T> PageResponse<T> of(Page<T> page) {
        return of(page, Function.identity());
    }
}

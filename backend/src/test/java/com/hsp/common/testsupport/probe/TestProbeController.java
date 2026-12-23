package com.hsp.common.testsupport.probe;

import com.hsp.common.error.ConflictException;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.ForbiddenException;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.SortableFields;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import org.springframework.data.domain.Sort;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Test classpath only (AC-5.6): probe endpoints used by integration tests. Never packaged in the jar. */
@RestController
@RequestMapping("/api/v1/_test")
public class TestProbeController {

    private static final Logger log = LoggerFactory.getLogger(TestProbeController.class);

    public record ProbeBody(
            @NotBlank(message = "{validation.required}") String name,
            @Size(min = 3, max = 5, message = "{validation.size}") String code,
            @Min(value = 1, message = "{validation.min}") @Max(value = 10, message = "{validation.max}") Integer qty) {}

    @GetMapping("/log")
    public String logTwoLines() {
        log.info("probe line one");
        log.warn("probe line two");
        return "ok";
    }

    @GetMapping("/errors/{kind}")
    public String error(@PathVariable String kind) {
        switch (kind) {
            case "not-found" -> throw new NotFoundException("record 42 not found");
            case "forbidden" -> throw new ForbiddenException("not allowed");
            case "conflict" -> throw new ConflictException("duplicate");
            case "society-missing" -> throw new HspException(ErrorCode.SOCIETY_CONTEXT_MISSING, "no society");
            case "data-integrity" -> throw new DataIntegrityViolationException(
                    "ERROR: duplicate key value violates unique constraint \"ux_secret_table\"");
            case "boom" -> throw new IllegalStateException("secret: select * from users where password = 'x'");
            default -> throw new IllegalArgumentException(kind);
        }
    }

    @PostMapping("/validate")
    public String validate(@Valid @RequestBody ProbeBody body) {
        return "ok";
    }

    /** Behind the body limit of {@code TestBodyLimitConfig}. */
    @PostMapping("/limited")
    public String limited(@RequestBody ProbeBody body) {
        return "ok";
    }

    @GetMapping("/params")
    public String params(@RequestParam @Min(value = 1, message = "{validation.min}") int limit) {
        return "ok";
    }

    /** 137 in-memory rows, to exercise PageQuery / PageResponse without a database. */
    @GetMapping("/paging")
    public PageResponse<Row> paging(@SortableFields({"name", "number"}) PageQuery query) {
        List<Row> all = IntStream.rangeClosed(1, 137).mapToObj(i -> new Row(i, "item-" + String.format("%03d", i))).toList();
        Comparator<Row> cmp = null;
        for (Sort.Order o : query.sort()) {
            Comparator<Row> c = o.getProperty().equals("name") ? Comparator.comparing(Row::name) : Comparator.comparingInt(Row::number);
            c = o.isDescending() ? c.reversed() : c;
            cmp = cmp == null ? c : cmp.thenComparing(c);
        }
        List<Row> sorted = cmp == null ? all : all.stream().sorted(cmp).toList();
        int from = Math.min(query.page() * query.size(), sorted.size());
        int to = Math.min(from + query.size(), sorted.size());
        return new PageResponse<>(sorted.subList(from, to), query.page(), query.size(), sorted.size());
    }

    public record Row(int number, String name) {}

    @GetMapping("/typed")
    public String typed(@RequestParam int number) {
        return "ok";
    }
}

package com.hsp.testrecord.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.SortableFields;
import com.hsp.testrecord.dto.TestRecordDto;
import com.hsp.testrecord.dto.TestRecordRequest;
import com.hsp.testrecord.service.TestRecordService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Test classpath only (AC-5.6): the reference CRUD endpoint every later feature copies in shape. */
@RestController
@RequestMapping("/api/v1/_test/records")
public class TestRecordController {

    private final TestRecordService service;

    public TestRecordController(TestRecordService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<TestRecordDto> list(@RequestParam(required = false) String name,
            @SortableFields({"name", "amount", "createdAt"}) PageQuery query) {
        return service.list(name, query);
    }

    @GetMapping("/{id}")
    public TestRecordDto get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TestRecordDto create(@Valid @RequestBody TestRecordRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public TestRecordDto update(@PathVariable UUID id, @Valid @RequestBody TestRecordRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}

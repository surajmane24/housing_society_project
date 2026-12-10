package com.hsp.testrecord.service;

import com.hsp.common.error.NotFoundException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.testrecord.dto.TestRecordDto;
import com.hsp.testrecord.dto.TestRecordRequest;
import com.hsp.testrecord.entity.TestRecord;
import com.hsp.testrecord.mapper.TestRecordMapper;
import com.hsp.testrecord.repository.TestRecordRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Pattern for every later service: read-only by default at class level, write methods override. */
@Service
@Transactional(readOnly = true)
public class TestRecordService {

    private final TestRecordRepository repository;
    private final TestRecordMapper mapper;

    public TestRecordService(TestRecordRepository repository, TestRecordMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public PageResponse<TestRecordDto> list(String name, PageQuery query) {
        return PageResponse.of(repository.findByNameContainingIgnoreCase(name == null ? "" : name, query.toPageable()),
                mapper::toDto);
    }

    public TestRecordDto get(UUID id) {
        return mapper.toDto(find(id));
    }

    @Transactional
    public TestRecordDto create(TestRecordRequest request) {
        return mapper.toDto(repository.saveAndFlush(mapper.toEntity(request)));
    }

    @Transactional
    public TestRecordDto update(UUID id, TestRecordRequest request) {
        TestRecord entity = find(id);
        entity.requireVersion(request.version());
        mapper.update(request, entity);
        return mapper.toDto(repository.saveAndFlush(entity));
    }

    @Transactional
    public void delete(UUID id) {
        repository.delete(find(id));
    }

    private TestRecord find(UUID id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("test record " + id));
    }
}

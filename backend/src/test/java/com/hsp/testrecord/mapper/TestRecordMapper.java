package com.hsp.testrecord.mapper;

import com.hsp.testrecord.dto.TestRecordDto;
import com.hsp.testrecord.dto.TestRecordRequest;
import com.hsp.testrecord.entity.TestRecord;
import org.mapstruct.Mapper;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface TestRecordMapper {

    TestRecordDto toDto(TestRecord entity);

    TestRecord toEntity(TestRecordRequest request);

    void update(TestRecordRequest request, @MappingTarget TestRecord entity);
}

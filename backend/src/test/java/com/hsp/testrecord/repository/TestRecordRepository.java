package com.hsp.testrecord.repository;

import org.springframework.transaction.annotation.Transactional;
import com.hsp.common.entity.HspRepository;
import com.hsp.testrecord.entity.TestRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@Transactional(readOnly = true)
public interface TestRecordRepository extends HspRepository<TestRecord, UUID> {

    List<TestRecord> findByName(String name);

    Page<TestRecord> findByNameContainingIgnoreCase(String name, Pageable pageable);

    @Query("select r from TestRecord r where r.name = :name")
    List<TestRecord> jpqlByName(@Param("name") String name);
}

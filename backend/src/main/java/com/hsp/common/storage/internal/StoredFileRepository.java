package com.hsp.common.storage.internal;

import com.hsp.common.entity.HspRepository;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** The rows of {@code stored_file}, always of the current society. */
@Transactional(readOnly = true)
public interface StoredFileRepository extends HspRepository<StoredFile, UUID> {
}

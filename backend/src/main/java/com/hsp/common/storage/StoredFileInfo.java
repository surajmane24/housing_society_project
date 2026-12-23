package com.hsp.common.storage;

import java.util.UUID;

/**
 * What a feature and its screens may know about a stored file. There is no name: the owning feature makes one for the download (AC-2.5).
 *
 * @param sizeBytes the size of the stored file, which is not the size of the sent one
 * @param width     null for a PDF
 * @param height    null for a PDF
 * @param position  the place in the record, from 1; null while the file belongs to no record
 */
public record StoredFileInfo(UUID id, FileKind kind, int sizeBytes, Integer width, Integer height, Integer position) {}

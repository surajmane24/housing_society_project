/**
 * The one file store of HSP (ADR-017, F-007 design 2.2 and 5.1): check, clean, keep, attach, hand out and really delete files. It never
 * decides who may read a file: the owning feature does, before it calls {@code FileStorageService.read}. Everything outside this package
 * uses only the types here, never {@code internal}.
 */
package com.hsp.common.storage;

package com.hsp.common.storage.internal;

import com.hsp.common.storage.FileScanner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The virus check that {@code hsp.storage.scan.mode} names. */
@Configuration
class FileScannerConfig {

    @Bean
    FileScanner fileScanner(StorageProperties properties) {
        StorageProperties.Scan scan = properties.scan();
        return scan.mode() == StorageProperties.ScanMode.STUB ? new EicarStubScanner() : new ClamAvScanner(scan.host(), scan.port());
    }
}

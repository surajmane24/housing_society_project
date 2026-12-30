package com.hsp.common.testsupport;

/**
 * The container images the tests start, written once (B-008, SEC-9): one exact version, never a moving tag such as
 * {@code 16-alpine}. Raise it together with {@code compose.yaml} and
 * {@code .github/scripts/ci-images.sh}, which fetches the images in CI by their digest.
 */
public final class TestImages {

    /** PostgreSQL 16.16 on Alpine. Must equal the image of {@code compose.yaml}. */
    public static final String POSTGRES = "postgres:16.16-alpine";

    /** SeaweedFS, the S3 server (F-007, ADR-017 rule 11). Must equal the default image of {@code compose.yaml}. */
    public static final String S3 = "chrislusf/seaweedfs:4.57";

    /** Caddy, the proxy of {@code infra/server} (B-004, ADR-019). Must equal the image of {@code infra/server/compose.yaml}. */
    public static final String PROXY = "caddy:2.11.9-alpine";

    /** ClamAV, the virus check of PDFs (B-065). Must equal the version of {@code infra/server/compose.yaml}, which names the digest too. */
    public static final String SCAN = "clamav/clamav:1.4.7";

    private TestImages() {
    }
}

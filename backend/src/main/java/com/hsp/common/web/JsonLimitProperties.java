package com.hsp.common.web;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code hsp.web.*}: the largest request bodies without a file (B-004). A feature may set a smaller limit for its paths ({@link RequestBodyLimit}). The proxy of a
 * server uses the same list of paths.
 *
 * @param jsonMaxBytes      for every path
 * @param jsonLargeMaxBytes for {@code jsonLargePaths}
 * @param jsonLargePaths    the addresses that may carry one row for every flat, as Spring MVC path patterns
 * @param jsonMaxString     the most characters of one text in a body; the JSON reader applies it
 */
@ConfigurationProperties("hsp.web")
public record JsonLimitProperties(long jsonMaxBytes, long jsonLargeMaxBytes, List<String> jsonLargePaths, int jsonMaxString) {

    public JsonLimitProperties {
        jsonLargePaths = jsonLargePaths == null ? List.of() : List.copyOf(jsonLargePaths);
        if (jsonMaxBytes < 1 || jsonLargeMaxBytes < jsonMaxBytes || jsonMaxString < 1) {
            throw new IllegalArgumentException("hsp.web.json-max-bytes, json-large-max-bytes and json-max-string must be set, and the large limit not be the smaller one");
        }
    }
}

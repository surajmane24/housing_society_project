package com.hsp.common.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.hsp.common.testsupport.AbstractIntegrationTest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * AC-6.2: exports the live OpenAPI spec to {@code packages/shared/api/openapi.json} (run by {@code pnpm api:sync}).
 * Keys are sorted and indentation is fixed so the file only changes when the contract changes (CI drift check, AC-6.3).
 * Also checks the contract rules: health is documented, test endpoints are not (AC-5.6).
 */
class OpenApiSpecExportIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;

    @Value("${hsp.openapi.output:../packages/shared/api/openapi.json}")
    String output;

    @Test
    void exportsTheSpecAndKeepsTestEndpointsOut() throws Exception {
        String body = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonMapper sorted = JsonMapper.builder()
                .enable(SerializationFeature.INDENT_OUTPUT)
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonNode spec = sorted.readTree(body);

        assertThat(spec.path("openapi").asString()).startsWith("3.");
        assertThat(spec.path("paths").has("/actuator/health")).as("health is in the spec").isTrue();
        spec.path("paths").propertyNames().forEach(p -> assertThat(p).doesNotContain("_test"));
        assertThat(spec.path("components").path("schemas").has("Problem")).isTrue();
        assertThat(spec.path("components").path("schemas").path("Problem").path("properties").has("requestId")).isTrue();

        Object sortedTree = sorted.treeToValue(spec, Object.class);
        String pretty = sorted.writeValueAsString(sortedTree).replace("\r\n", "\n") + "\n";
        Path file = Path.of(output).toAbsolutePath().normalize();
        Files.createDirectories(file.getParent());
        Files.writeString(file, pretty, StandardCharsets.UTF_8);
    }
}

package com.hsp.common.json;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import java.math.BigDecimal;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The OpenAPI contract is the single source of truth for the front-ends (AC-6.1, AC-6.2):
 * <ul>
 *   <li>{@link BigDecimal} (money) is documented as a string with format {@code decimal}, matching
 *       {@link MoneyJacksonConfig} (ADR-005).</li>
 *   <li>The {@code Problem} schema describes every error body (RFC 7807 plus {@code code, requestId, fieldErrors}).</li>
 * </ul>
 */
@Configuration
public class OpenApiConfig {

    static {
        SpringDocUtils.getConfig().replaceWithSchema(BigDecimal.class, moneySchema());
    }

    static Schema<?> moneySchema() {
        return new StringSchema().format("decimal").example("1234.50")
                .description("Money as a decimal string (never a JSON number). Currency INR.");
    }

    @Bean
    public OpenAPI hspOpenApi() {
        return new OpenAPI().info(new Info().title("HSP API (drift)").version("v1")
                .description("Housing Society Platform API. Errors are application/problem+json (schema Problem)."));
    }

    @Bean
    public OpenApiCustomizer problemSchemaCustomizer() {
        return openApi -> {
            if (openApi.getComponents() == null) {
                openApi.setComponents(new io.swagger.v3.oas.models.Components());
            }
            Schema<?> fieldError = new ObjectSchema()
                    .addProperty("field", new StringSchema())
                    .addProperty("messageKey", new StringSchema())
                    .addProperty("message", new StringSchema());
            fieldError.setRequired(java.util.List.of("field", "messageKey", "message"));
            Schema<?> problem = new ObjectSchema()
                    .addProperty("type", new StringSchema().example("urn:hsp:problem:validation-failed"))
                    .addProperty("title", new StringSchema())
                    .addProperty("status", new IntegerSchema().format("int32"))
                    .addProperty("detail", new StringSchema())
                    .addProperty("instance", new StringSchema())
                    .addProperty("code", new StringSchema().example("VALIDATION_FAILED"))
                    .addProperty("requestId", new StringSchema())
                    .addProperty("fieldErrors", new ArraySchema().items(new Schema<>().$ref("#/components/schemas/FieldError")));
            problem.setRequired(java.util.List.of("type", "title", "status", "code"));
            Schema<?> health = new ObjectSchema()
                    .addProperty("status", new StringSchema().example("UP"))
                    .addProperty("components", new ObjectSchema().additionalProperties(new ObjectSchema())
                            .description("Component names with their status. Shown in local/dev/test only."));
            health.setRequired(java.util.List.of("status"));
            openApi.getComponents().addSchemas("Health", health);
            io.swagger.v3.oas.models.PathItem healthPath = openApi.getPaths() == null ? null : openApi.getPaths().get("/actuator/health");
            if (healthPath != null && healthPath.getGet() != null && healthPath.getGet().getResponses() != null) {
                io.swagger.v3.oas.models.responses.ApiResponse ok = healthPath.getGet().getResponses().get("200");
                if (ok != null && ok.getContent() != null) {
                    ok.getContent().values().forEach(m -> m.setSchema(new Schema<>().$ref("#/components/schemas/Health")));
                }
            }
            openApi.getComponents().addSchemas("FieldError", fieldError);
            openApi.getComponents().addSchemas("Problem", problem);
        };
    }
}

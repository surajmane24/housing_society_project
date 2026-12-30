package com.hsp.common.json;

import com.hsp.common.web.JsonLimitProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.http.converter.autoconfigure.ServerHttpMessageConvertersCustomizer;
import org.springframework.boot.jackson.autoconfigure.JsonFactoryBuilderCustomizer;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.core.json.JsonFactoryBuilder;
import tools.jackson.databind.json.JsonMapper;

/**
 * B-004 (AC-B004.6): the longest text of a request body, {@code hsp.web.json-max-string}. The mapper of the requests is a second one with the same settings and modules
 * as the usual one, because what HSP reads from its own tables (the values of a notification) has no such limit.
 */
@Configuration
class RequestJsonConfig {

    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE) // after the converter of Spring Boot, so this one is used
    ServerHttpMessageConvertersCustomizer jsonOfRequests(ObjectProvider<JsonFactoryBuilderCustomizer> factorySettings, ObjectProvider<JsonMapperBuilderCustomizer> mapperSettings,
            JsonLimitProperties limits) {
        JsonFactoryBuilder factory = JsonFactory.builder();
        factorySettings.orderedStream().forEach(c -> c.customize(factory));
        factory.streamReadConstraints(StreamReadConstraints.builder().maxStringLength(limits.jsonMaxString()).build());
        JsonMapper.Builder mapper = JsonMapper.builder(factory.build());
        mapperSettings.orderedStream().forEach(c -> c.customize(mapper));
        JacksonJsonHttpMessageConverter converter = new JacksonJsonHttpMessageConverter(mapper.build());
        return builder -> builder.withJsonConverter(converter);
    }
}

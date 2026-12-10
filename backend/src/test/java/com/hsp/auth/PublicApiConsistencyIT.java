package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.PublicApi;
import com.hsp.common.security.PublicEndpoint;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** BR-14: the list of public paths in {@code PublicApi} and the methods marked {@code @PublicEndpoint} are the same set. */
class PublicApiConsistencyIT extends AbstractIntegrationTest {

    @Autowired @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mapping;

    @Test
    void publicEndpointMethodsAreExactlyThePublicApiPaths() {
        Set<String> marked = new HashSet<>();
        for (var entry : mapping.getHandlerMethods().entrySet()) {
            HandlerMethod method = entry.getValue();
            if (AnnotatedElementUtils.hasAnnotation(method.getMethod(), PublicEndpoint.class)
                    || AnnotatedElementUtils.hasAnnotation(method.getBeanType(), PublicEndpoint.class)) {
                RequestMappingInfo info = entry.getKey();
                assertThat(info.getMethodsCondition().getMethods()).containsExactly(RequestMethod.POST);
                marked.addAll(info.getPathPatternsCondition().getPatternValues());
            }
        }
        assertThat(marked).containsExactlyInAnyOrderElementsOf(PublicApi.POST_PATHS);
    }
}

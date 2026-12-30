package com.hsp.common.limit;

import com.hsp.common.security.CurrentUser;
import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.Advisor;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.security.authorization.method.AuthorizationInterceptorsOrder;

/**
 * Calls {@link RequestLimits} for every method with {@link RequestLimit}, right after {@code @PreAuthorize}. Not a {@code HandlerInterceptor}: that one runs before
 * the permission check, so a person without the permission would use places (design 7).
 */
@Configuration
class RequestLimitConfig {

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static Advisor requestLimitAdvisor(ObjectProvider<RequestLimits> limits) {
        MethodInterceptor count = call -> {
            limits.getObject().take(CurrentUser.require(), call.getMethod().getAnnotation(RequestLimit.class).value());
            return call.proceed();
        };
        DefaultPointcutAdvisor advisor = new DefaultPointcutAdvisor(AnnotationMatchingPointcut.forMethodAnnotation(RequestLimit.class), count);
        advisor.setOrder(AuthorizationInterceptorsOrder.PRE_AUTHORIZE.getOrder() + 1);
        return advisor;
    }
}

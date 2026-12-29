package com.fleet.common.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

@Configuration
@ConditionalOnExpression("'${fleet.security.origin-secret:}' != ''")
class OriginVerifyConfig {

    @Bean
    FilterRegistrationBean<OriginVerifyFilter> originVerifyFilter(@Value("${fleet.security.origin-secret}") String secret) {
        var registration = new FilterRegistrationBean<>(new OriginVerifyFilter(secret));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}

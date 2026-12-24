package com.doghood.platform.ratelimit;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class RateLimitWebConfig implements WebMvcConfigurer {

    private final PublicReadRateLimitInterceptor publicReadInterceptor;

    public RateLimitWebConfig(PublicReadRateLimitInterceptor publicReadInterceptor) {
        this.publicReadInterceptor = publicReadInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(publicReadInterceptor).addPathPatterns("/api/v1/**");
    }
}

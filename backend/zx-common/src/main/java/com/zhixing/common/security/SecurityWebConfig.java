package com.zhixing.common.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class SecurityWebConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;
    private final String[] excludePaths;

    public SecurityWebConfig(AuthInterceptor authInterceptor,
                             @Value("${zx.web.exclude-paths:/auth/login,/actuator/**,/error}") String[] excludePaths) {
        this.authInterceptor = authInterceptor;
        this.excludePaths = excludePaths;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(excludePaths);
    }
}
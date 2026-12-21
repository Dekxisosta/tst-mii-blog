package com.mii.blog.security;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * The sign-in as the API document names it. A controller or method that needs one says so with
 * {@code @SecurityRequirement(name = ApiDocsConfig.BEARER)}; this only describes, {@link
 * SecurityConfig} enforces.
 */
@Configuration(proxyBeanMethods = false)
@SecurityScheme(
    name = ApiDocsConfig.BEARER,
    type = SecuritySchemeType.HTTP,
    scheme = "bearer",
    bearerFormat = "JWT")
public class ApiDocsConfig {

  public static final String BEARER = "bearer";
}

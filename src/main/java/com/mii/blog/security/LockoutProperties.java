package com.mii.blog.security;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("mii.security.lockout")
record LockoutProperties(@Min(2) int maxFailures, @NotNull Duration duration) {}

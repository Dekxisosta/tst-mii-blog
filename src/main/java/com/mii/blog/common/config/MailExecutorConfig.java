package com.mii.blog.common.config;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * A small pool for work that sends email, so that no response waits for the mail server or shows by
 * its timing whether a mail was due.
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
public class MailExecutorConfig {

  public static final String MAIL_EXECUTOR = "mailExecutor";

  private static final Logger log = LoggerFactory.getLogger(MailExecutorConfig.class);

  // Not a default candidate, so that Spring Boot still provides its own general executor.
  @Bean(name = MAIL_EXECUTOR, defaultCandidate = false)
  ThreadPoolTaskExecutor mailExecutor() {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setThreadNamePrefix("mail-");
    executor.setCorePoolSize(2);
    executor.setMaxPoolSize(2);
    // Bounded, so that a flood cannot use up the memory. What does not fit is dropped.
    executor.setQueueCapacity(500);
    executor.setRejectedExecutionHandler(
        (task, pool) -> log.warn("Too much mail is waiting; one message was dropped"));
    executor.setTaskDecorator(MailExecutorConfig::keepLogContext);
    executor.setWaitForTasksToCompleteOnShutdown(true);
    executor.setAwaitTerminationSeconds(10);
    return executor;
  }

  /** Carries the correlation ID of the request over to the background thread. */
  private static Runnable keepLogContext(Runnable task) {
    Map<String, String> context = MDC.getCopyOfContextMap();
    return () -> {
      if (context != null) {
        MDC.setContextMap(context);
      }
      try {
        task.run();
      } finally {
        MDC.clear();
      }
    };
  }
}

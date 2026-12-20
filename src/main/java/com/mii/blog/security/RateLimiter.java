package com.mii.blog.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.Map;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Request limits, held in memory per instance. A controller calls {@link #check} before doing the
 * work and lets {@link TooManyRequestsException} through, or catches it to show it on a form.
 */
@Component
@EnableConfigurationProperties(RateLimitProperties.class)
public class RateLimiter {

  private final RateLimitProperties properties;
  private final Map<RateLimit, Cache<String, Bucket>> buckets = new EnumMap<>(RateLimit.class);

  RateLimiter(RateLimitProperties properties) {
    this.properties = properties;
    for (RateLimit limit : RateLimit.values()) {
      // A bucket left alone for a whole period is full again, so forgetting it changes nothing.
      // The size is bounded so that many addresses cannot use up the memory.
      buckets.put(
          limit,
          Caffeine.newBuilder()
              .maximumSize(properties.maxEntries())
              .expireAfterAccess(properties.rule(limit).period())
              .build());
    }
  }

  /** Counts one request of this client, identified by its address. */
  public void check(RateLimit limit, HttpServletRequest request) {
    // The remote address only: forwarded headers count only where Tomcat trusts the proxy.
    consume(limit, clientKey(request.getRemoteAddr()));
  }

  /**
   * Counts one mail request for an address, registered or not. Only a hash of it is kept. Pass the
   * address normalized.
   */
  public void checkEmail(String email) {
    consume(RateLimit.FORGOT_PASSWORD_EMAIL, OpaqueTokens.hash(email));
  }

  private void consume(RateLimit limit, String key) {
    RateLimitProperties.Rule rule = properties.rule(limit);
    Bucket bucket =
        buckets
            .get(limit)
            .get(
                key,
                k ->
                    Bucket.builder()
                        .addLimit(b ->
                            b.capacity(rule.capacity())
                                .refillGreedy(rule.capacity(), rule.period()))
                        .build());
    ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
    if (!probe.isConsumed()) {
      throw TooManyRequestsException.rateLimited(Duration.ofNanos(probe.getNanosToWaitForRefill()));
    }
  }

  /** One IPv6 customer usually has a whole /64, so that is what counts as one client. */
  static String clientKey(String address) {
    if (address.indexOf(':') < 0) {
      return address;
    }
    try {
      // A literal address, so nothing is looked up.
      byte[] bytes = InetAddress.getByName(address).getAddress();
      return bytes.length == 16 ? HexFormat.of().formatHex(bytes, 0, 8) : address;
    } catch (UnknownHostException e) {
      return address;
    }
  }
}

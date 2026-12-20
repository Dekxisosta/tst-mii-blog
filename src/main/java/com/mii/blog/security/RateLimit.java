package com.mii.blog.security;

/** What is limited. The numbers are under {@code mii.security.rate-limit}. */
public enum RateLimit {
  LOGIN,
  REGISTER,
  FORGOT_PASSWORD,
  RESET_PASSWORD,
  /** Per account email rather than per client, so that nobody's inbox can be flooded. */
  FORGOT_PASSWORD_EMAIL
}

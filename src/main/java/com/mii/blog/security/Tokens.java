package com.mii.blog.security;

public record Tokens(String accessToken, String tokenType, long expiresIn, String refreshToken) {

  @Override
  public String toString() {
    return "Tokens[]";
  }
}

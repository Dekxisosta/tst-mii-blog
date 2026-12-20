package com.mii.blog.security;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/** The RSA key pair that signs access tokens. */
final class SigningKeys {

  private static final Logger log = LoggerFactory.getLogger(SigningKeys.class);
  private static final int MIN_BITS = 2048;

  private SigningKeys() {}

  /** A temporary key is allowed only on a developer machine or in tests, never in production. */
  static KeyPair load(String pem, Environment environment) {
    if (pem != null && !pem.isBlank()) {
      return parse(pem);
    }
    if (environment.acceptsProfiles(Profiles.of("prod"))
        || !environment.acceptsProfiles(Profiles.of("local | test"))) {
      throw new IllegalStateException("MII_JWT_PRIVATE_KEY is not set");
    }
    log.warn("No JWT key configured; using a temporary one. Tokens end with this process.");
    return generate();
  }

  private static KeyPair generate() {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(MIN_BITS);
      return generator.generateKeyPair();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("RSA is not available", e);
    }
  }

  private static KeyPair parse(String pem) {
    String base64 = pem.replaceAll("-----[A-Z ]+-----|\\\\n|\\s", "");
    try {
      KeyFactory factory = KeyFactory.getInstance("RSA");
      byte[] der = Base64.getDecoder().decode(base64);
      RSAPrivateCrtKey privateKey =
          (RSAPrivateCrtKey) factory.generatePrivate(new PKCS8EncodedKeySpec(der));
      Arrays.fill(der, (byte) 0);
      if (privateKey.getModulus().bitLength() < MIN_BITS) {
        throw new IllegalStateException("MII_JWT_PRIVATE_KEY must have at least 2048 bits");
      }
      RSAPublicKey publicKey =
          (RSAPublicKey)
              factory.generatePublic(
                  new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
      return new KeyPair(publicKey, privateKey);
    } catch (GeneralSecurityException | IllegalArgumentException | ClassCastException e) {
      // The cause is left out so that no part of the key can reach the log.
      throw new IllegalStateException("MII_JWT_PRIVATE_KEY is not an RSA PKCS#8 private key");
    }
  }
}

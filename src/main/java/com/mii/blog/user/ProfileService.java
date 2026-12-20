package com.mii.blog.user;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads and changes profiles. Callers validate the request first. */
@Service
@Transactional(readOnly = true)
public class ProfileService {

  private final UserRepository users;
  private final UserMapper mapper;

  ProfileService(UserRepository users, UserMapper mapper) {
    this.users = users;
    this.mapper = mapper;
  }

  /** The account of the signed-in user. */
  public Profile find(UUID id) {
    return users.findById(id).map(mapper::toProfile).orElseThrow(UserNotFoundException::new);
  }

  /** Unverified and deactivated accounts are answered like unknown ones. */
  public PublicProfile findPublic(String username) {
    // PostgreSQL cannot take a NUL character, and no account has one.
    if (username.indexOf('\0') >= 0) {
      throw new UserNotFoundException();
    }
    return users
        .findByUsername(User.normalize(username))
        .filter(user -> user.isEnabled() && user.isEmailVerified())
        .map(mapper::toPublicProfile)
        .orElseThrow(UserNotFoundException::new);
  }

  @Transactional
  public Profile update(UUID id, UpdateProfileRequest request) {
    // Locked, because the update writes every column, role and status included.
    User user = users.lockById(id).orElseThrow(UserNotFoundException::new);
    user.setDisplayName(request.displayName());
    user.setBio(request.bio());
    return mapper.toProfile(user);
  }
}

package com.mii.blog.user;

/** Roles from least to most powerful. Each one includes the permissions of those before it. */
public enum Role {
  USER,
  AUTHOR,
  EDITOR,
  ADMIN
}

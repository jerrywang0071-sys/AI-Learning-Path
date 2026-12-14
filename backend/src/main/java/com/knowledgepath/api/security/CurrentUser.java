package com.knowledgepath.api.security;

import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.user.User;
import org.springframework.security.core.Authentication;

public final class CurrentUser {
  private CurrentUser() {
  }

  public static User from(Authentication authentication) {
    if (authentication == null || !(authentication.getPrincipal() instanceof User user)) {
      throw new BadRequestException("Login required");
    }
    return user;
  }
}

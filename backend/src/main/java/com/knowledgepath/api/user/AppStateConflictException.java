package com.knowledgepath.api.user;

public class AppStateConflictException extends RuntimeException {
  public AppStateConflictException(String message) {
    super(message);
  }
}

package com.mii.blog.common.error;

import org.springframework.http.HttpStatus;

/**
 * A field that only a service can judge. It is answered like any other validation failure, so the
 * message is shown to the client.
 */
public class InvalidFieldException extends DomainException {

  private final String field;
  private final String problem;

  public InvalidFieldException(String field, String problem) {
    super(HttpStatus.BAD_REQUEST, "validation", "Some fields are not valid.");
    this.field = field;
    this.problem = problem;
  }

  public FieldProblem getFieldProblem() {
    return new FieldProblem(field, problem);
  }
}

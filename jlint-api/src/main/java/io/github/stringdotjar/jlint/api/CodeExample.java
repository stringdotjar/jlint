/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import org.jspecify.annotations.Nullable;

/**
 * A short code snippet that shows what a rule accepts or reports.
 *
 * <p>Examples appear in generated documentation and may also be used by tests to check that a rule behaves as its
 * documentation claims: a compliant example must produce no finding from the rule and a non-compliant one must
 * produce at least one.
 *
 * @param compliant {@code true} if the rule accepts the code, {@code false} if it reports it
 * @param code the Java source of the example; it does not need to be a complete compilation unit
 * @param explanation an optional sentence explaining why the code is good or bad, or {@code null}
 */
public record CodeExample(boolean compliant, String code, @Nullable String explanation) {

  /**
   * Creates and validates an example.
   *
   * @param compliant whether the rule accepts the code
   * @param code the Java source of the example
   * @param explanation an optional explanation, or {@code null}
   * @throws IllegalArgumentException if {@code code} is blank or {@code explanation} is blank but not {@code null}
   */
  public CodeExample {
    if (code.isBlank()) {
      throw new IllegalArgumentException("Example code must not be blank.");
    }
    if (explanation != null && explanation.isBlank()) {
      throw new IllegalArgumentException("Use null instead of a blank explanation.");
    }
  }

  /**
   * Creates an example of code the rule accepts.
   *
   * @param code the Java source of the example
   * @return the new example
   */
  public static CodeExample good(String code) {
    return new CodeExample(true, code, null);
  }

  /**
   * Creates an explained example of code the rule accepts.
   *
   * @param code the Java source of the example
   * @param explanation why the code is accepted
   * @return the new example
   */
  public static CodeExample good(String code, String explanation) {
    return new CodeExample(true, code, explanation);
  }

  /**
   * Creates an example of code the rule reports.
   *
   * @param code the Java source of the example
   * @return the new example
   */
  public static CodeExample bad(String code) {
    return new CodeExample(false, code, null);
  }

  /**
   * Creates an explained example of code the rule reports.
   *
   * @param code the Java source of the example
   * @param explanation why the code is reported
   * @return the new example
   */
  public static CodeExample bad(String code, String explanation) {
    return new CodeExample(false, code, explanation);
  }
}

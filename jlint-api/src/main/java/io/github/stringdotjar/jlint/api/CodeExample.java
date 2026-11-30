/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.Map;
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
 * @param options option values the rule needs to accept or report the code, keyed by option name and written as in
 *     {@code jlint.yml}; empty when the defaults are enough
 */
public record CodeExample(boolean compliant, String code, @Nullable String explanation,
    Map<String, Object> options) {

  /**
   * Creates and validates an example that works with the rule's default options.
   *
   * @param compliant whether the rule accepts the code
   * @param code the Java source of the example
   * @param explanation an optional explanation, or {@code null}
   * @throws IllegalArgumentException if {@code code} is blank or {@code explanation} is blank but not {@code null}
   */
  public CodeExample(boolean compliant, String code, @Nullable String explanation) {
    this(compliant, code, explanation, Map.of());
  }

  /**
   * Creates and validates an example.
   *
   * @param compliant whether the rule accepts the code
   * @param code the Java source of the example
   * @param explanation an optional explanation, or {@code null}
   * @param options the option values the example needs, possibly empty
   * @throws IllegalArgumentException if {@code code} is blank or {@code explanation} is blank but not {@code null}
   */
  public CodeExample {
    if (code.isBlank()) {
      throw new IllegalArgumentException("Example code must not be blank.");
    }
    if (explanation != null && explanation.isBlank()) {
      throw new IllegalArgumentException("Use null instead of a blank explanation.");
    }
    options = Map.copyOf(options);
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

  /**
   * Returns a copy of this example that needs the given option values.
   *
   * <p>Many rules do nothing until they are configured, and some options change what counts as good code. Attach the
   * options an example depends on, so documentation and tests show and check the example under that
   * configuration. Example:
   *
   * <pre>{@code
   * CodeExample.bad("int x = a ? b : c;", "Ternaries are banned.")
   *     .with(Map.of("constructs", List.of("ternary")));
   * }</pre>
   *
   * @param values option values keyed by option name, as they would be written in {@code jlint.yml}
   * @return a copy of this example with exactly these options
   */
  public CodeExample with(Map<String, Object> values) {
    return new CodeExample(compliant, code, explanation, values);
  }
}

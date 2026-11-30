/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One problem with the option values of a rule, found by {@link Rule#validate(RuleOptions)}.
 *
 * <p>The configuration loader shows the problem at the position of the named option in the YAML file, so a typo is
 * reported where it was written instead of when the rule runs.
 *
 * @param option the name of the offending option, or {@code null} if the problem involves the rule's options as a
 *     whole
 * @param message a sentence that says what is wrong and how to fix it
 */
public record OptionProblem(@Nullable String option, String message) {

  /**
   * Creates and validates a problem.
   *
   * @param option the name of the offending option, or {@code null}
   * @param message the description
   * @throws IllegalArgumentException if the message is blank
   */
  public OptionProblem {
    if (message.isBlank()) {
      throw new IllegalArgumentException("The message of an option problem must not be blank.");
    }
  }

  /**
   * Runs a check that throws {@link IllegalArgumentException} for unacceptable values and collects the result.
   *
   * <p>This keeps a rule from writing its validation twice: the code that turns option values into working data
   * already throws, and the rule's {@code validate} method wraps that code with this method.
   *
   * @param check the code that reads the options and throws for bad values
   * @return an empty list if the check passed, otherwise one problem; the problem names the option when the
   *     exception is an {@link OptionException}
   */
  public static List<OptionProblem> collect(Runnable check) {
    try {
      check.run();
      return List.of();
    } catch (OptionException e) {
      return List.of(new OptionProblem(e.option(), e.getMessage()));
    } catch (IllegalArgumentException e) {
      return List.of(new OptionProblem(null, String.valueOf(e.getMessage())));
    }
  }

  /**
   * Checks that every entry of a list option is a valid {@link Glob} pattern.
   *
   * @param option the name of the option the patterns come from
   * @param patterns the patterns to check
   * @return one problem per invalid pattern; empty if all are valid
   */
  public static List<OptionProblem> invalidGlobs(String option, List<String> patterns) {
    List<OptionProblem> problems = new ArrayList<>();
    for (String pattern : patterns) {
      try {
        Glob.compile(pattern);
      } catch (IllegalArgumentException e) {
        problems.add(new OptionProblem(option, "Option '" + option + "': " + e.getMessage()));
      }
    }
    return problems;
  }
}

/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import java.io.Serial;
import java.util.List;

/**
 * Thrown when a configuration cannot be loaded because it is unreadable or invalid.
 *
 * <p>Loading does not stop at the first mistake: every problem that could be found is collected, so the user can fix
 * them all in one go. The exception message lists all problems, one per line.
 */
public final class ConfigException extends Exception {

  @Serial
  private static final long serialVersionUID = 1L;

  private final transient List<ConfigProblem> problems;

  /**
   * Creates the exception.
   *
   * @param problems the problems that were found; must not be empty
   * @throws IllegalArgumentException if {@code problems} is empty
   */
  public ConfigException(List<ConfigProblem> problems) {
    super(format(problems));
    this.problems = List.copyOf(problems);
  }

  private static String format(List<ConfigProblem> problems) {
    if (problems.isEmpty()) {
      throw new IllegalArgumentException("A configuration exception needs at least one problem.");
    }
    StringBuilder out = new StringBuilder("Invalid jlint configuration:");
    for (ConfigProblem problem : problems) {
      out.append("\n  ").append(problem);
    }
    return out.toString();
  }

  /**
   * Returns every problem that was found, in the order they were found.
   *
   * @return an unmodifiable list with at least one problem
   */
  public List<ConfigProblem> problems() {
    return problems;
  }

}

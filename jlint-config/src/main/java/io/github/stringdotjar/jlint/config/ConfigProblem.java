/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

/**
 * One problem found while loading a configuration.
 *
 * <p>Problems point at the place in the YAML text that caused them, so that tools can print them the way compilers
 * print errors. Problems that are not tied to a position, such as a missing file, use line and column {@code 0}.
 *
 * @param source the name of the configuration source, usually the file path or a preset name such as
 *     {@code jlint:strict}
 * @param line the one-based line, or {@code 0} if unknown
 * @param column the one-based column, or {@code 0} if unknown
 * @param message a sentence describing the problem, possibly followed by a suggestion
 */
public record ConfigProblem(String source, int line, int column, String message) {

  /**
   * Formats the problem as {@code source:line:column: message}, leaving out the position when it is unknown.
   *
   * @return the formatted problem
   */
  @Override
  public String toString() {
    return line > 0 ? source + ":" + line + ":" + column + ": " + message : source + ": " + message;
  }
}

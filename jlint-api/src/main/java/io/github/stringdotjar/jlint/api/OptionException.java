/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

/**
 * Signals that the value of a rule option is well-formed but not acceptable, such as an unknown key in a list.
 *
 * <p>Rules throw it while they turn option values into working data. {@link OptionProblem#collect(Runnable)} turns it
 * into an {@link OptionProblem} so that {@link Rule#validate(RuleOptions)} can report it when the configuration is
 * loaded, instead of the engine hitting it later while it starts the rule.
 */
public final class OptionException extends IllegalArgumentException {

  private static final long serialVersionUID = 1L;

  private final String option;

  /**
   * Creates the exception.
   *
   * @param option the name of the offending option
   * @param message a sentence that says what is wrong and how to fix it
   */
  public OptionException(String option, String message) {
    super(message);
    this.option = option;
  }

  /**
   * Returns the name of the offending option.
   *
   * @return the option name
   */
  public String option() {
    return option;
  }
}

/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One problem a rule found in a source file.
 *
 * <p>Rules do not usually build findings themselves; they call one of the {@code report} methods of
 * {@link RuleContext}, which fills in the rule identifier, level, file and positions. Findings are what reporters,
 * baselines and fixers work with.
 *
 * @param ruleId the identifier of the rule that produced the finding
 * @param level the configured level of the rule for this file; never {@link Level#OFF}
 * @param message a sentence describing the problem, meant for the person reading the report
 * @param file the path of the source file, as given to the engine
 * @param range where the problem is in the file
 * @param fix an automatic correction, or {@code null} if none is offered
 */
public record Finding(String ruleId, Level level, String message, Path file, SourceRange range, @Nullable Fix fix) {

  /**
   * Orders findings by file, then by start offset, then by rule identifier, then by message.
   *
   * <p>Reporters use this order so that output is stable from run to run.
   */
  public static final Comparator<Finding> ORDER = Comparator.comparing((Finding f) -> f.file().toString())
      .thenComparingInt(f -> f.range().start())
      .thenComparing(Finding::ruleId)
      .thenComparing(Finding::message);

  /**
   * Creates a finding without a fix.
   *
   * @param ruleId the rule identifier
   * @param level the level
   * @param message the message
   * @param file the source file
   * @param range the location
   */
  public Finding(String ruleId, Level level, String message, Path file, SourceRange range) {
    this(ruleId, level, message, file, range, null);
  }

  /**
   * Creates and validates a finding.
   *
   * @param ruleId the rule identifier
   * @param level the level
   * @param message the message
   * @param file the source file
   * @param range the location
   * @param fix the optional fix
   * @throws IllegalArgumentException if the level is {@link Level#OFF} or the message is blank
   */
  public Finding {
    Objects.requireNonNull(ruleId, "ruleId");
    Objects.requireNonNull(file, "file");
    Objects.requireNonNull(range, "range");
    if (level == Level.OFF) {
      throw new IllegalArgumentException("A finding cannot have level off.");
    }
    if (message.isBlank()) {
      throw new IllegalArgumentException("A finding needs a message.");
    }
  }

  /**
   * Returns a copy of this finding with another level.
   *
   * @param newLevel the level of the copy
   * @return the copy
   */
  public Finding withLevel(Level newLevel) {
    return new Finding(ruleId, newLevel, message, file, range, fix);
  }
}

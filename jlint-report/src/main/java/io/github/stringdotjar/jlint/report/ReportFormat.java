/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.report;

import java.util.Locale;

/**
 * The output formats jlint can write.
 *
 * <p>Tools let users pick a format by its {@link #id()}, for example {@code --format sarif}.
 */
public enum ReportFormat {

  /** Human-readable text grouped by file; see {@link ConsoleReporter}. */
  CONSOLE("console"),

  /** A jlint-specific JSON document; see {@link JsonReporter}. */
  JSON("json"),

  /** A SARIF 2.1.0 log for code scanning services; see {@link SarifReporter}. */
  SARIF("sarif"),

  /** GitHub Actions workflow commands that show up as annotations; see {@link GitHubReporter}. */
  GITHUB("github");

  private final String id;

  ReportFormat(String id) {
    this.id = id;
  }

  /**
   * Parses a format from its identifier.
   *
   * @param text the identifier, such as {@code "sarif"}; case is ignored
   * @return the matching format
   * @throws IllegalArgumentException if no format has that identifier
   */
  public static ReportFormat parse(String text) {
    String key = text.strip().toLowerCase(Locale.ROOT);
    for (ReportFormat format : values()) {
      if (format.id.equals(key)) {
        return format;
      }
    }
    throw new IllegalArgumentException(
        "Unknown report format '" + text + "'; expected one of console, json, sarif, github.");
  }

  /**
   * Creates a reporter for this format.
   *
   * @param context information about the run
   * @return a new reporter
   */
  public Reporter create(ReportContext context) {
    return switch (this) {
      case CONSOLE -> new ConsoleReporter(context);
      case JSON -> new JsonReporter(context);
      case SARIF -> new SarifReporter(context);
      case GITHUB -> new GitHubReporter(context);
    };
  }

  /**
   * Returns the identifier users type to pick this format.
   *
   * @return the identifier, such as {@code "sarif"}
   */
  public String id() {
    return id;
  }
}

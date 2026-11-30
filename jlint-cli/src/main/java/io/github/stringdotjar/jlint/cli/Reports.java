/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.report.ReportContext;
import io.github.stringdotjar.jlint.report.ReportFormat;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Works out where each report goes and writes it.
 *
 * <p>The pairing rule: {@code --output <file>} belongs to the {@code --format} just before it, and
 * {@code --report <format>=<file>} is a shorthand for that pair. A format without a file goes to standard output;
 * at most one format may do so, and when none does, the console report is printed.
 */
final class Reports {

  private Reports() {}

  /**
   * One report to write.
   *
   * @param format the format
   * @param file the file, or {@code null} for standard output
   */
  record Target(ReportFormat format, @Nullable Path file) {}

  /**
   * Reads the report options.
   *
   * @param env the environment
   * @return the targets, with exactly one standard output target
   * @throws UsageException if a format is unknown, an option is misplaced or two reports want standard output
   */
  static List<Target> parse(Env env) throws UsageException {
    List<Target> targets = new ArrayList<>();
    @Nullable ReportFormat pending = null;
    for (Args.Opt opt : env.args().ordered()) {
      String value = opt.value() == null ? "" : opt.value();
      switch (opt.name()) {
        case "format" -> {
          if (pending != null) {
            targets.add(new Target(pending, null));
          }
          pending = format(value);
        }
        case "output" -> {
          if (pending == null) {
            throw new UsageException("--output needs a --format just before it; use --report <format>=<file>.");
          }
          targets.add(new Target(pending, env.resolve(value)));
          pending = null;
        }
        case "report" -> {
          if (pending != null) {
            targets.add(new Target(pending, null));
            pending = null;
          }
          int eq = value.indexOf('=');
          if (eq <= 0 || eq == value.length() - 1) {
            throw new UsageException("--report expects <format>=<file>, but got '" + value + "'.");
          }
          targets.add(new Target(format(value.substring(0, eq)), env.resolve(value.substring(eq + 1))));
        }
        default -> {}
      }
    }
    if (pending != null) {
      targets.add(new Target(pending, null));
    }
    int stdout = 0;
    for (Target target : targets) {
      if (target.file() == null) {
        stdout++;
      }
    }
    if (stdout > 1) {
      throw new UsageException("Only one report can go to the terminal; give the others an --output file.");
    }
    if (stdout == 0) {
      targets.add(0, new Target(ReportFormat.CONSOLE, null));
    }
    return targets;
  }

  /**
   * Writes every report.
   *
   * @param env the environment
   * @param targets where the reports go
   * @param findings the findings to report
   * @param context information about the run
   * @throws IOException if a file cannot be written
   */
  static void write(Env env, List<Target> targets, List<Finding> findings, ReportContext context)
      throws IOException {
    for (Target target : targets) {
      StringBuilder text = new StringBuilder();
      target.format().create(context).write(findings, text);
      @Nullable Path file = target.file();
      if (file == null) {
        env.out().print(text);
        env.out().flush();
      } else {
        if (file.getParent() != null) {
          Files.createDirectories(file.getParent());
        }
        Files.writeString(file, text, StandardCharsets.UTF_8);
      }
    }
  }

  private static ReportFormat format(String text) throws UsageException {
    try {
      return ReportFormat.parse(text);
    } catch (IllegalArgumentException e) {
      throw new UsageException(e.getMessage());
    }
  }
}

/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Plurals;
import io.github.stringdotjar.jlint.config.ConfigException;
import io.github.stringdotjar.jlint.engine.LintResult;
import io.github.stringdotjar.jlint.engine.Linter;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** The {@code jlint check} command. */
final class CheckCommand extends LintCommand {

  CheckCommand() {
    super("check", "Lint Java files and report the findings.", """
        Usage: jlint check [options] [paths...]

        Lints Java files and reports the findings. Paths are files or directories; the default is '.'. Files
        matching the config's exclude patterns are skipped.

        Options:
          --changed             Lint only the files git reports as modified, added or untracked (needs git).
          --format <format>     console (default), json, sarif or github.
          --output <file>       Writes the report of the --format just before it to a file instead of stdout.
          --report <fmt>=<file> Shorthand for '--format <fmt> --output <file>'. Repeatable.
          --max-warnings <n>    Fail (exit 1) when there are more than n warnings.
        """ + LINT_OPTIONS + BASELINE_OPTIONS + """

        Reports: every --format without a following --output goes to stdout (at most one; the default is
        console), every --format with --output or --report goes to its file in addition. Relative files resolve
        against the base directory and their directories are created.

        Exit status: 1 when any finding has level error, or warnings exceed --max-warnings.
        """, true, Set.of("changed"), Set.of("format", "output", "report", "max-warnings"));
  }

  @Override
  int run(Env env, Rules rules) throws UsageException, ConfigException, IOException {
    List<Reports.Target> targets = Reports.parse(env);
    @Nullable String limitText = env.args().value("max-warnings");
    int limit = -1;
    if (limitText != null) {
      try {
        limit = Integer.parseInt(limitText.strip());
      } catch (NumberFormatException e) {
        throw new UsageException("--max-warnings expects a number, but got '" + limitText + "'.");
      }
      if (limit < 0) {
        throw new UsageException("--max-warnings must not be negative, but was " + limit + ".");
      }
    }
    Setup.Prepared prepared = prepare(env, rules);
    LintResult result = prepared.linter().lint(prepared.request());
    for (String note : result.notes()) {
      env.status(note);
    }
    if (prepared.selected().isEmpty() || prepared.selected().contains("languagetool")) {
      @Nullable String missing = Linter.languageToolNote(prepared.config(), rules.registry());
      if (missing != null) {
        env.status(missing);
      }
    }
    List<Finding> findings = prepared.select(result.findings());
    Reports.write(env, targets, findings, prepared.context());
    int errors = 0;
    int warnings = 0;
    for (Finding finding : findings) {
      if (finding.level() == Level.ERROR) {
        errors++;
      } else if (finding.level() == Level.WARN) {
        warnings++;
      }
    }
    if (errors > 0) {
      return Main.EXIT_FINDINGS;
    }
    if (limit >= 0 && warnings > limit) {
      env.err().println("jlint: " + Plurals.count(warnings, "warning") + (warnings == 1 ? " exceeds" : " exceed")
          + " the limit of " + limit + " (--max-warnings).");
      return Main.EXIT_FINDINGS;
    }
    return Main.EXIT_OK;
  }
}

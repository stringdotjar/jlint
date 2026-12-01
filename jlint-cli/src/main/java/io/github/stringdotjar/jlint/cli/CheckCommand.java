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
final class CheckCommand {

  static final Set<String> FLAGS =
      Setup.union(Setup.FLAGS, Setup.union(Setup.BASELINE_FLAGS, Set.of("changed")));
  static final Set<String> VALUED =
      Setup.union(Setup.VALUED, Setup.union(Setup.BASELINE_VALUED,
          Set.of("format", "output", "report", "max-warnings")));

  private CheckCommand() {}

  static int run(Env env, Rules rules) throws UsageException, ConfigException, IOException {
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
    Setup.Prepared prepared = Setup.prepare(env, rules, true);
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

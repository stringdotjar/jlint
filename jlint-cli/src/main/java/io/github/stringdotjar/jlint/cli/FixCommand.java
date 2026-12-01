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
import io.github.stringdotjar.jlint.engine.FixResult;
import io.github.stringdotjar.jlint.report.ReportFormat;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** The {@code jlint fix} command. */
final class FixCommand extends LintCommand {

  private static final int DEFAULT_PASSES = 10;

  FixCommand() {
    super("fix", "Apply the safe automatic fixes.", """
        Usage: jlint fix [options] [paths...]

        Applies the safe automatic fixes in place, repeating until no fix is left or --passes is reached.

        Options:
          --dry-run             Print a unified diff and change nothing; exit 1 if there would be changes.
          --passes <n>          The maximum number of passes (default 10).
          --changed             Fix only the files git reports as modified, added or untracked.
        """ + LINT_OPTIONS + BASELINE_OPTIONS + """

        Exit status: 1 when a dry run would change files or errors remain after fixing.
        """, true, Set.of("dry-run", "changed"), Set.of("passes"));
  }

  @Override
  int run(Env env, Rules rules) throws UsageException, ConfigException, IOException {
    int passes = DEFAULT_PASSES;
    @Nullable String passesText = env.args().value("passes");
    if (passesText != null) {
      try {
        passes = Integer.parseInt(passesText.strip());
      } catch (NumberFormatException e) {
        throw new UsageException("--passes expects a number, but got '" + passesText + "'.");
      }
      if (passes < 1) {
        throw new UsageException("--passes must be at least 1, but was " + passes + ".");
      }
    }
    boolean dryRun = env.args().has("dry-run");
    Setup.Prepared prepared = prepare(env, rules);
    FixResult fixed = prepared.linter().fix(prepared.request(), passes, dryRun);
    String diff = fixed.diff();
    if (dryRun && diff != null && !diff.isEmpty()) {
      env.out().print(diff);
      if (!diff.endsWith("\n")) {
        env.out().println();
      }
    }
    String counts = (dryRun ? "Would apply " : "Applied ") + Plurals.count(fixed.applied(), "fix") + " ("
        + fixed.skipped() + " skipped) in " + Plurals.count(fixed.changedFiles().size(), "file") + " after "
        + Plurals.count(fixed.passes(), "pass") + ".";
    if (dryRun) {
      env.status(counts);
      return fixed.changedFiles().isEmpty() && (diff == null || diff.isEmpty()) ? Main.EXIT_OK : Main.EXIT_FINDINGS;
    }
    env.status(counts);
    List<Finding> remaining = prepared.select(fixed.remaining().findings());
    if (!remaining.isEmpty()) {
      Reports.write(env, List.of(new Reports.Target(ReportFormat.CONSOLE, null)), remaining, prepared.context());
    }
    for (Finding finding : remaining) {
      if (finding.level() == Level.ERROR) {
        return Main.EXIT_FINDINGS;
      }
    }
    return Main.EXIT_OK;
  }
}

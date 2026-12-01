/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import io.github.stringdotjar.jlint.api.Plurals;
import io.github.stringdotjar.jlint.config.ConfigException;
import io.github.stringdotjar.jlint.engine.Baseline;
import io.github.stringdotjar.jlint.engine.Linter;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** The {@code jlint baseline} command. */
final class BaselineCommand extends LintCommand {

  BaselineCommand() {
    super("baseline", "Record the current findings so that only new ones fail.", """
        Usage: jlint baseline [options] [paths...]

        Records every current finding so that later runs only report new ones.

        Options:
          --output <file>       Where to write the baseline. Default: the config's baseline, else
                                jlint-baseline.yml next to the config file.
        """ + LINT_OPTIONS, false, Set.of(), Set.of("output"));
  }

  @Override
  int run(Env env, Rules rules) throws UsageException, ConfigException, IOException {
    Setup.Prepared prepared = prepare(env, rules);
    @Nullable String given = env.args().value("output");
    Path file = given != null ? env.resolve(given)
        : prepared.config().baseline().orElse(prepared.config().baseDirectory().resolve(Baseline.FILE_NAME));
    Linter linter = prepared.linter();
    Baseline written = linter.writeBaseline(prepared.request(), file);
    env.status("Wrote " + Plurals.count(written.entries().size(), "baseline entry", "baseline entries") + " to " + file + ".");
    return Main.EXIT_OK;
  }
}

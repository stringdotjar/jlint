/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import io.github.stringdotjar.jlint.config.ConfigException;
import java.io.IOException;
import java.util.Set;

/**
 * A command that lints files: {@code check}, {@code fix} and {@code baseline}.
 *
 * <p>Every such command accepts the shared linting options ({@code --typed}, {@code --classpath}, {@code --release},
 * {@code --rule} and {@code --clear-cache}), and optionally the baseline options. {@link #prepare(Env, Rules)} turns
 * them into a ready {@link Setup.Prepared} run.
 */
abstract class LintCommand extends RuleCommand {

  /** The help lines of the options that every linting command accepts. */
  static final String LINT_OPTIONS = """
        --typed               Also run the typed rules (they need the compiled classes of the code).
        --classpath <path>    The compile class path for typed rules, separated by the path separator. Giving it
                              implies --typed. Repeatable.
        --release <n>         The Java release to compile against (at least 8). Default: the config's java.
        --rule <id>           Run only this rule (repeatable); configured options still apply.
        --clear-cache         Delete the incremental cache before running.
      """;

  /** The help lines of the baseline options. */
  static final String BASELINE_OPTIONS = """
        --baseline <file>     Ignore the findings listed in this baseline. Default: the config's baseline, else
                              jlint-baseline.yml next to the config file when it exists.
        --no-baseline         Do not use any baseline.
      """;

  private static final Set<String> LINT_FLAGS = Set.of("typed", "clear-cache");
  private static final Set<String> LINT_VALUED = Set.of("classpath", "release", "rule");
  private static final Set<String> BASELINE_FLAGS = Set.of("no-baseline");
  private static final Set<String> BASELINE_VALUED = Set.of("baseline");

  /**
   * Creates a linting command.
   *
   * @param name the command word
   * @param summary the one-line description; the synopsis is {@code <name> [paths...]}
   * @param help the help text, without the global options
   * @param baseline whether the command reads a baseline and so accepts {@code --baseline} and
   *     {@code --no-baseline}
   * @param flags the names of its own options without a value
   * @param valued the names of its own options with a value
   */
  LintCommand(String name, String summary, String help, boolean baseline, Set<String> flags, Set<String> valued) {
    super(name, name + " [paths...]", summary, help,
        union(LINT_FLAGS, baseline ? BASELINE_FLAGS : Set.of(), flags),
        union(LINT_VALUED, baseline ? BASELINE_VALUED : Set.of(), valued));
  }

  /**
   * Builds the linter and the request from the options.
   *
   * <p>{@code --changed} is honored only when the command declared it.
   *
   * @param env the environment
   * @param rules the available rules
   * @return the prepared run
   * @throws UsageException if an option or a path is invalid
   * @throws ConfigException if the configuration is invalid
   * @throws IOException if the cache cannot be cleared
   */
  Setup.Prepared prepare(Env env, Rules rules) throws UsageException, ConfigException, IOException {
    return Setup.prepare(env, rules, flags().contains("changed"));
  }
}

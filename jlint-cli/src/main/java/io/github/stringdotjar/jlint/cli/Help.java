/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import java.util.Map;

/** The help texts of the command and its subcommands. */
final class Help {

  static final String GLOBAL_OPTIONS = """
      Global options (accepted by every command, before or after the command word):
        --config <file>       The jlint.yml to use. Default: the closest jlint.yml or jlint.yaml, searching from
                              the base directory upward; without one, the jlint:recommended preset.
        --base-dir <dir>      The directory that paths, reports and the config search start from. Default: the
                              current directory.
        --cache-dir <dir>     Where the incremental cache lives. Default: <base-dir>/build/jlint-cache when a
                              build directory exists, else <system temp>/jlint-cache/<hash of the base dir>.
        --no-cache            Do not read or write the incremental cache.
        --rules-path <path>   Extra rule jars: a jar, a directory of jars, or a list separated by the path
                              separator. Repeatable.
        --quiet, -q           Print only findings and errors; hide notes and status lines.
        --help, -h            Show help for the command.
        --version             Print the version and exit.
      """;

  static final String USAGE = """
      Usage: jlint <command> [options] [arguments]

      Commands:
        check [paths...]       Lint Java files and report the findings.
        fix [paths...]         Apply the safe automatic fixes.
        baseline [paths...]    Record the current findings so that only new ones fail.
        explain <rule-id>      Describe one rule: options, defaults and examples.
        rules                  List every available rule.
        schema                 Print the JSON Schema of jlint.yml.
        init                   Write a starter jlint.yml.

      Exit status: 0 when clean, 1 when lint errors were found, 2 for bad usage, configuration or I/O problems.

      Run 'jlint <command> --help' for the options of a command.

      """ + GLOBAL_OPTIONS;

  private static final String LINT_OPTIONS = """
        --typed               Also run the typed rules (they need the compiled classes of the code).
        --classpath <path>    The compile class path for typed rules, separated by the path separator. Giving it
                              implies --typed. Repeatable.
        --release <n>         The Java release to compile against (at least 8). Default: the config's java.
        --rule <id>           Run only this rule (repeatable); configured options still apply.
        --clear-cache         Delete the incremental cache before running.
      """;

  private static final String BASELINE_OPTIONS = """
        --baseline <file>     Ignore the findings listed in this baseline. Default: the config's baseline, else
                              jlint-baseline.yml next to the config file when it exists.
        --no-baseline         Do not use any baseline.
      """;

  private static final Map<String, String> COMMANDS = Map.of(
      "check", """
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
          """,
      "fix", """
          Usage: jlint fix [options] [paths...]

          Applies the safe automatic fixes in place, repeating until no fix is left or --passes is reached.

          Options:
            --dry-run             Print a unified diff and change nothing; exit 1 if there would be changes.
            --passes <n>          The maximum number of passes (default 10).
            --changed             Fix only the files git reports as modified, added or untracked.
          """ + LINT_OPTIONS + BASELINE_OPTIONS + """

          Exit status: 1 when a dry run would change files or errors remain after fixing.
          """,
      "baseline", """
          Usage: jlint baseline [options] [paths...]

          Records every current finding so that later runs only report new ones.

          Options:
            --output <file>       Where to write the baseline. Default: the config's baseline, else
                                  jlint-baseline.yml next to the config file.
          """ + LINT_OPTIONS,
      "explain", """
          Usage: jlint explain <rule-id>

          Prints the summary, description, category, tier, default level, options and examples of a rule.
          """,
      "rules", """
          Usage: jlint rules [--format text|json]

          Lists every rule with its category, tier, default level and summary.
          """,
      "schema", """
          Usage: jlint schema [--output <file>]

          Prints the JSON Schema of jlint.yml for editor completion; it includes the options of every rule that
          is available, including those from --rules-path.
          """,
      "init", """
          Usage: jlint init [--force]

          Writes a commented starter jlint.yml into the base directory. It refuses to replace an existing
          jlint.yml or jlint.yaml unless --force is given.
          """);

  private Help() {}

  static String command(String name) {
    return COMMANDS.get(name) + "\n" + GLOBAL_OPTIONS;
  }
}

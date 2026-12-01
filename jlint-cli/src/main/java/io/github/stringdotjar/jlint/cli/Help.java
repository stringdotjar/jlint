/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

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

  private Help() {}

  /**
   * Builds the general usage text: the command list of a registry followed by the global options.
   *
   * @param registry the commands to list
   * @return the text printed by {@code jlint --help}
   */
  static String usage(CommandRegistry registry) {
    StringBuilder text = new StringBuilder("Usage: jlint <command> [options] [arguments]\n\nCommands:\n");
    for (Command command : registry.commands()) {
      text.append("  %-23s%s\n".formatted(command.synopsis(), command.summary()));
    }
    return text.append("""

        Exit status: 0 when clean, 1 when lint errors were found, 2 for bad usage, configuration or I/O problems.

        Run 'jlint <command> --help' for the options of a command.

        """).append(GLOBAL_OPTIONS).toString();
  }

  /**
   * Builds the help text of one command: its own text followed by the global options.
   *
   * @param command the command
   * @return the text printed by {@code jlint <command> --help}
   */
  static String command(Command command) {
    return command.help() + "\n" + GLOBAL_OPTIONS;
  }
}

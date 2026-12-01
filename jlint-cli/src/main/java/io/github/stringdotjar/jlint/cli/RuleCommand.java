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
 * A command that needs the available rules.
 *
 * <p>It loads the built-in rules and the {@code --rules-path} jars before {@link #run(Env, Rules)} and closes the
 * class loader of the jars afterwards, so a subclass never opens or closes {@link Rules} itself.
 */
abstract class RuleCommand extends Command {

  /**
   * Creates a command that takes no options of its own.
   *
   * @param name the command word
   * @param synopsis the command word with its arguments
   * @param summary the one-line description
   * @param help the help text, without the global options
   */
  RuleCommand(String name, String synopsis, String summary, String help) {
    super(name, synopsis, summary, help);
  }

  /**
   * Creates a command.
   *
   * @param name the command word
   * @param synopsis the command word with its arguments
   * @param summary the one-line description
   * @param help the help text, without the global options
   * @param flags the names of the options without a value, besides the global ones
   * @param valued the names of the options with a value, besides the global ones
   */
  RuleCommand(String name, String synopsis, String summary, String help, Set<String> flags, Set<String> valued) {
    super(name, synopsis, summary, help, flags, valued);
  }

  @Override
  final int execute(Env env) throws UsageException, ConfigException, IOException {
    try (Rules rules = Rules.open(env)) {
      return run(env, rules);
    }
  }

  /**
   * Runs the command with the loaded rules.
   *
   * @param env the output streams, the working directory and the parsed arguments
   * @param rules the available rules; they are closed when this method returns
   * @return the exit status, one of the {@code EXIT_} constants of {@link Main}
   * @throws UsageException if an argument is invalid
   * @throws ConfigException if the configuration is invalid
   * @throws IOException if a file cannot be read or written
   */
  abstract int run(Env env, Rules rules) throws UsageException, ConfigException, IOException;
}

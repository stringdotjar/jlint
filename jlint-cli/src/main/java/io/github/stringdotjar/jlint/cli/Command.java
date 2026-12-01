/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import io.github.stringdotjar.jlint.config.ConfigException;
import java.io.IOException;
import java.util.Set;
import java.util.TreeSet;

/**
 * One subcommand of {@code jlint}, such as {@code check} or {@code init}.
 *
 * <p>A command describes itself (its name, its line in the command list, its help text and the options it accepts)
 * and runs through {@link #execute(Env)}. {@link Main} parses the arguments against the options, handles
 * {@code --help} and {@code --version}, and only then calls {@link #execute(Env)}, so a command never sees an option
 * it did not declare. Think of a command as a card in a recipe box: the front lists what it needs, the back says
 * what to do, and {@link CommandRegistry} is the box.
 *
 * <p>Most commands need the rules, so they extend {@link RuleCommand} instead; commands that lint files extend
 * {@link LintCommand}. A new command is a subclass plus one entry in {@link CommandRegistry#STANDARD}:
 *
 * <pre>{@code
 * final class HelloCommand extends Command {
 *
 *   HelloCommand() {
 *     super("hello", "hello", "Say hello.", "Usage: jlint hello\n\nPrints a greeting.\n");
 *   }
 *
 *   @Override
 *   int execute(Env env) {
 *     env.out().println("Hello!");
 *     return Main.EXIT_OK;
 *   }
 * }
 * }</pre>
 */
abstract class Command {

  private final String name;
  private final String synopsis;
  private final String summary;
  private final String help;
  private final Set<String> flags;
  private final Set<String> valued;

  /**
   * Creates a command that takes no options of its own.
   *
   * @param name the command word, for example {@code check}
   * @param synopsis the command word with its arguments, as shown in the command list
   * @param summary the one-line description shown in the command list
   * @param help the text printed by {@code jlint <name> --help}, without the global options
   */
  Command(String name, String synopsis, String summary, String help) {
    this(name, synopsis, summary, help, Set.of(), Set.of());
  }

  /**
   * Creates a command.
   *
   * @param name the command word, for example {@code check}
   * @param synopsis the command word with its arguments, as shown in the command list
   * @param summary the one-line description shown in the command list
   * @param help the text printed by {@code jlint <name> --help}, without the global options
   * @param flags the names of the options without a value, besides the global ones
   * @param valued the names of the options with a value, besides the global ones
   */
  Command(String name, String synopsis, String summary, String help, Set<String> flags, Set<String> valued) {
    this.name = name;
    this.synopsis = synopsis;
    this.summary = summary;
    this.help = help;
    this.flags = Set.copyOf(flags);
    this.valued = Set.copyOf(valued);
  }

  /**
   * Merges option name sets.
   *
   * @param sets the sets to merge
   * @return an immutable set with the names of every set
   */
  @SafeVarargs
  static Set<String> union(Set<String>... sets) {
    Set<String> all = new TreeSet<>();
    for (Set<String> set : sets) {
      all.addAll(set);
    }
    return Set.copyOf(all);
  }

  /**
   * Runs the command.
   *
   * @param env the output streams, the working directory and the parsed arguments
   * @return the exit status, one of the {@code EXIT_} constants of {@link Main}
   * @throws UsageException if an argument is invalid
   * @throws ConfigException if the configuration is invalid
   * @throws IOException if a file cannot be read or written
   */
  abstract int execute(Env env) throws UsageException, ConfigException, IOException;

  /**
   * Returns the command word.
   *
   * @return the name, for example {@code check}
   */
  String name() {
    return name;
  }

  /**
   * Returns the command word with its arguments, as shown in the command list.
   *
   * @return the synopsis, for example {@code check [paths...]}
   */
  String synopsis() {
    return synopsis;
  }

  /**
   * Returns the one-line description shown in the command list.
   *
   * @return the summary
   */
  String summary() {
    return summary;
  }

  /**
   * Returns the help text of the command, without the global options.
   *
   * @return the help text
   */
  String help() {
    return help;
  }

  /**
   * Returns the options without a value that this command accepts besides the global ones.
   *
   * @return the option names without dashes
   */
  Set<String> flags() {
    return flags;
  }

  /**
   * Returns the options with a value that this command accepts besides the global ones.
   *
   * @return the option names without dashes
   */
  Set<String> valued() {
    return valued;
  }
}

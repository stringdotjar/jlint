/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The commands that {@code jlint} knows, by name.
 *
 * <p>The registry keeps the order the commands were given in, which is the order of the command list in
 * {@code jlint --help}. {@link #STANDARD} holds every built-in command; adding a command to it is all it takes to
 * make the command runnable, listed in the help and suggested for typos.
 */
final class CommandRegistry {

  /** Every built-in command, in the order of the help text. */
  static final CommandRegistry STANDARD = of(List.of(
      new CheckCommand(),
      new FixCommand(),
      new BaselineCommand(),
      new ExplainCommand(),
      new RulesCommand(),
      new SchemaCommand(),
      new InitCommand()));

  private final Map<String, Command> commands;

  private CommandRegistry(Map<String, Command> commands) {
    this.commands = commands;
  }

  /**
   * Creates a registry.
   *
   * @param commands the commands, in the order they should be listed
   * @return the registry
   * @throws IllegalArgumentException if two commands share a name
   */
  static CommandRegistry of(List<? extends Command> commands) {
    Map<String, Command> byName = new LinkedHashMap<>();
    for (Command command : commands) {
      if (byName.putIfAbsent(command.name(), command) != null) {
        throw new IllegalArgumentException("Two commands are named '" + command.name() + "'.");
      }
    }
    return new CommandRegistry(Collections.unmodifiableMap(byName));
  }

  /**
   * Looks up a command.
   *
   * @param name the command word
   * @return the command, or empty if no command has that name
   */
  Optional<Command> find(String name) {
    return Optional.ofNullable(commands.get(name));
  }

  /**
   * Returns the command words.
   *
   * @return the names, in registration order
   */
  Collection<String> names() {
    return commands.keySet();
  }

  /**
   * Returns the commands.
   *
   * @return the commands, in registration order
   */
  Collection<Command> commands() {
    return commands.values();
  }
}

/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import io.github.stringdotjar.jlint.config.Suggestions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/**
 * The parsed arguments of one command: the options in the order they were given, and the positional words.
 *
 * <p>Options are written as {@code --name value} or {@code --name=value}; {@code --} ends option parsing. The order
 * is kept because {@code --output} pairs with the {@code --format} before it.
 */
final class Args {

  private static final Map<String, String> SHORT = Map.of("h", "help", "q", "quiet");

  private final List<Opt> ordered = new ArrayList<>();
  private final List<String> positionals = new ArrayList<>();

  private Args() {}

  /**
   * Parses raw arguments against the options a command knows.
   *
   * @param raw the arguments after the command word
   * @param flags the names of options without a value
   * @param valued the names of options that take a value
   * @return the parsed arguments
   * @throws UsageException if an option is unknown or misses its value
   */
  static Args parse(List<String> raw, Set<String> flags, Set<String> valued) throws UsageException {
    Args args = new Args();
    boolean options = true;
    for (int i = 0; i < raw.size(); i++) {
      String token = raw.get(i);
      if (!options || !token.startsWith("-") || token.equals("-")) {
        args.positionals.add(token);
        continue;
      }
      if (token.equals("--")) {
        options = false;
        continue;
      }
      String name;
      @Nullable String inline = null;
      if (token.startsWith("--")) {
        int eq = token.indexOf('=');
        name = eq < 0 ? token.substring(2) : token.substring(2, eq);
        inline = eq < 0 ? null : token.substring(eq + 1);
      } else {
        name = SHORT.getOrDefault(token.substring(1), "");
        if (name.isEmpty()) {
          throw new UsageException("Unknown option '" + token + "'.");
        }
      }
      if (flags.contains(name)) {
        if (inline != null) {
          throw new UsageException("Option --" + name + " does not take a value.");
        }
        args.ordered.add(new Opt(name, null));
      } else if (valued.contains(name)) {
        String value = inline;
        if (value == null) {
          if (i + 1 >= raw.size()) {
            throw new UsageException("Option --" + name + " needs a value.");
          }
          value = raw.get(++i);
        }
        args.ordered.add(new Opt(name, value));
      } else {
        Set<String> known = new TreeSet<>(flags);
        known.addAll(valued);
        String hint = Suggestions.closest(name, known).map(match -> " Did you mean '--" + match + "'?").orElse("");
        throw new UsageException("Unknown option '--" + name + "'." + hint);
      }
    }
    return args;
  }

  /**
   * Tells whether a flag or valued option was given.
   *
   * @param name the option name without dashes
   * @return {@code true} if it appears at least once
   */
  boolean has(String name) {
    for (Opt opt : ordered) {
      if (opt.name.equals(name)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Returns the last value of an option.
   *
   * @param name the option name without dashes
   * @return the value, or {@code null} if the option was not given
   */
  @Nullable String value(String name) {
    @Nullable String found = null;
    for (Opt opt : ordered) {
      if (opt.name.equals(name)) {
        found = opt.value;
      }
    }
    return found;
  }

  /**
   * Returns every value of a repeatable option, in order.
   *
   * @param name the option name without dashes
   * @return the values
   */
  List<String> values(String name) {
    List<String> found = new ArrayList<>();
    for (Opt opt : ordered) {
      if (opt.name.equals(name) && opt.value != null) {
        found.add(opt.value);
      }
    }
    return found;
  }

  /**
   * Returns every option in the order it was given.
   *
   * @return the options
   */
  List<Opt> ordered() {
    return ordered;
  }

  /**
   * Returns the positional words.
   *
   * @return the words that are not options
   */
  List<String> positionals() {
    return positionals;
  }

  /**
   * One option occurrence.
   *
   * @param name the name without dashes
   * @param value the value, or {@code null} for a flag
   */
  record Opt(String name, @Nullable String value) {}
}

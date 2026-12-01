/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import io.github.stringdotjar.jlint.config.ConfigLoader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/** The {@code jlint init} command. */
final class InitCommand extends Command {

  static final String TEMPLATE = """
      # The jlint configuration. Run 'jlint schema --output jlint.schema.json' and point your editor at the file
      # (for example with a '# yaml-language-server: $schema=jlint.schema.json' comment) for completion.
      # Run 'jlint rules' to list the rules and 'jlint explain <rule-id>' to read about one.

      # Presets set the starting levels: jlint:recommended or jlint:strict. Later entries win.
      extends:
        - jlint:recommended

      # The Java release of the sources.
      # java: 25

      # Rule levels are off, info, warn or error. A rule can also take options next to its level.
      # rules:
      #   naming: error
      #   banned-types:
      #     level: error

      # Different settings for some paths.
      # overrides:
      #   - paths: ["src/test/**"]
      #     rules:
      #       naming: warn

      # Files that are never linted.
      # exclude:
      #   - "build/**"
      #   - "generated/**"

      # Findings recorded with 'jlint baseline' are ignored.
      # baseline: jlint-baseline.yml
      """;

  InitCommand() {
    super("init", "init", "Write a starter jlint.yml.", """
        Usage: jlint init [--force]

        Writes a commented starter jlint.yml into the base directory. It refuses to replace an existing
        jlint.yml or jlint.yaml unless --force is given.
        """, Set.of("force"), Set.of());
  }

  @Override
  int execute(Env env) throws UsageException, IOException {
    Path dir = env.baseDir();
    if (!env.args().positionals().isEmpty()) {
      throw new UsageException("init takes no arguments, but got '" + env.args().positionals().get(0) + "'.");
    }
    for (String name : ConfigLoader.FILE_NAMES) {
      if (Files.exists(dir.resolve(name)) && !env.args().has("force")) {
        throw new UsageException(dir.resolve(name) + " already exists. Use --force to replace it.");
      }
    }
    Path file = dir.resolve(ConfigLoader.FILE_NAMES.get(0));
    Files.writeString(file, TEMPLATE, StandardCharsets.UTF_8);
    env.status("Wrote " + file + ".");
    return Main.EXIT_OK;
  }
}

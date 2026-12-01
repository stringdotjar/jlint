/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import io.github.stringdotjar.jlint.config.JsonSchemaGenerator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** The {@code jlint schema} command. */
final class SchemaCommand extends RuleCommand {

  SchemaCommand() {
    super("schema", "schema", "Print the JSON Schema of jlint.yml.", """
        Usage: jlint schema [--output <file>]

        Prints the JSON Schema of jlint.yml for editor completion; it includes the options of every rule that
        is available, including those from --rules-path.
        """, Set.of(), Set.of("output"));
  }

  @Override
  int run(Env env, Rules rules) throws UsageException, IOException {
    String schema = JsonSchemaGenerator.generate(rules.registry().metas()) + "\n";
    @Nullable String output = env.args().value("output");
    if (output == null) {
      env.out().print(schema);
    } else {
      Path file = env.resolve(output);
      if (file.getParent() != null) {
        Files.createDirectories(file.getParent());
      }
      Files.writeString(file, schema, StandardCharsets.UTF_8);
      env.status("Wrote the schema to " + file + ".");
    }
    return Main.EXIT_OK;
  }
}

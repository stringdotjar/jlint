/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.config.ConfigException;
import io.github.stringdotjar.jlint.config.ConfigLoader;
import io.github.stringdotjar.jlint.config.ConfigProblem;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class OptionValidationTest {

  private final ConfigLoader loader = new ConfigLoader(RuleRegistry.load(getClass().getClassLoader()));

  private List<ConfigProblem> problems(String yaml) {
    return assertThrows(ConfigException.class, () -> loader.parse(yaml, Path.of("."), "jlint.yml")).problems();
  }

  @Test
  void fieldLayoutProblemsPointAtTheOption() {
    List<ConfigProblem> found = problems("""
        extends: []
        rules:
          field-layout:
            level: warn
            static-sort-by: [tier, bogus]
        """);
    assertEquals(1, found.size());
    assertEquals(5, found.getFirst().line());
    assertEquals(21, found.getFirst().column());
    assertTrue(found.getFirst().message().contains("lists 'bogus'"), found.getFirst().message());
  }

  @Test
  void fieldLayoutProblemsInOverridesAreFound() {
    List<ConfigProblem> found = problems("""
        extends: []
        overrides:
          - paths: ["src/test/**"]
            rules:
              field-layout:
                sort-by: [static, static]
        """);
    assertEquals(1, found.size());
    assertEquals(6, found.getFirst().line());
    assertTrue(found.getFirst().message().contains("twice"), found.getFirst().message());
  }

  @Test
  void bannedApisReportsMalformedEntriesAndGlobs() {
    List<ConfigProblem> found = problems("""
        extends: []
        rules:
          banned-apis:
            apis: ["java.util.List#", "java.lang.String#repeat(int"]
            allow-in: ["src/[test"]
        """);
    assertEquals(3, found.size(), found.toString());
    assertEquals(4, found.get(0).line());
    assertTrue(found.get(0).message().contains("no member name"), found.get(0).message());
    assertTrue(found.get(1).message().contains("not closed"), found.get(1).message());
    assertEquals(5, found.get(2).line());
  }

  @Test
  void namingReportsInvalidRegularExpressions() {
    List<ConfigProblem> found = problems("""
        extends: []
        rules:
          naming:
            patterns: {method: "["}
        """);
    assertEquals(1, found.size());
    assertEquals(4, found.getFirst().line());
    assertTrue(found.getFirst().message().contains("invalid regular expression"), found.getFirst().message());
  }

  @Test
  void validOptionsLoad() throws ConfigException {
    loader.parse("""
        extends: []
        rules:
          field-layout: {level: warn, static-sort-by: [access, tier], instance-sort-by: [tier, access]}
          banned-apis: {apis: ["java.util.List#getFirst"], allow-in: ["src/test/**"]}
        """, Path.of("."), "jlint.yml");
  }
}

/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.config.ConfigException;
import io.github.stringdotjar.jlint.config.ConfigLoader;
import io.github.stringdotjar.jlint.config.JlintConfig;
import io.github.stringdotjar.jlint.rules.docs.DocRuleProvider;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class PresetsTest {

  private static JlintConfig load(String preset) throws ConfigException {
    RuleRegistry registry = RuleRegistry.of(List.of(new CodeRuleProvider(), new DocRuleProvider()));
    String yaml = "extends: [\"jlint:" + preset + "\"]\n";
    return new ConfigLoader(registry).parse(yaml, Path.of("."), "test.yml");
  }

  @Test
  void recommendedSetsStyleRulesAndLeavesBansOff() throws ConfigException {
    var levels = load("recommended").forFile(Path.of("A.java")).levels();
    assertEquals(Level.WARN, levels.get("modifier-order"));
    assertEquals(Level.WARN, levels.get("naming"));
    assertEquals(Level.ERROR, levels.get("upper-ell"));
    assertEquals(Level.OFF, levels.get("banned-syntax"));
    assertEquals(Level.OFF, levels.get("banned-types"));
  }

  @Test
  void strictRaisesEverythingToError() throws ConfigException {
    var levels = load("strict").forFile(Path.of("A.java")).levels();
    for (String id : List.of("modifier-order", "redundant-modifier", "need-braces", "upper-ell",
        "one-var-per-declaration", "naming")) {
      assertEquals(Level.ERROR, levels.get(id), id);
    }
    assertEquals(Level.OFF, levels.get("banned-syntax"));
  }
}

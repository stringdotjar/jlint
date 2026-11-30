/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ConfigValidationTest {

  private final ConfigLoader loader = new ConfigLoader(TestRules.REGISTRY);

  private List<ConfigProblem> problems(String yaml) {
    return assertThrows(ConfigException.class, () -> loader.parse(yaml, Path.of("."), "jlint.yml")).problems();
  }

  private ConfigProblem only(String yaml) {
    List<ConfigProblem> problems = problems(yaml);
    assertEquals(1, problems.size(), problems.toString());
    return problems.getFirst();
  }

  @Test
  void unknownTopLevelKeyHasPositionAndSuggestion() {
    ConfigProblem problem = only("java: 21\nrulse:\n  no-tabs: off\n");
    assertEquals("jlint.yml", problem.source());
    assertEquals(2, problem.line());
    assertEquals(1, problem.column());
    assertEquals("Unknown top-level key 'rulse'. Did you mean 'rules'?", problem.message());
    assertEquals("jlint.yml:2:1: Unknown top-level key 'rulse'. Did you mean 'rules'?", problem.toString());
  }

  @Test
  void unknownRuleHasSuggestion() {
    ConfigProblem problem = only("rules:\n  line-lenght: warn\n");
    assertEquals("Unknown rule 'line-lenght'. Did you mean 'line-length'?", problem.message());
    assertEquals(3, problem.column());
  }

  @Test
  void unknownOptionHasSuggestion() {
    assertEquals("Rule 'line-length' has no option 'mx'. Did you mean 'max'?",
        only("rules:\n  line-length: {mx: 3}\n").message());
    assertEquals("Rule 'no-tabs' has no option 'max'. It has no options.",
        only("rules:\n  no-tabs: {max: 3}\n").message());
  }

  @Test
  void unknownLevelHasSuggestion() {
    ConfigProblem problem = only("rules:\n  no-tabs: warning\n");
    assertTrue(problem.message().endsWith("Did you mean 'warn'?"), problem.message());
    assertEquals(12, problem.column());
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
      "rules: {line-length: {max: '100'}}|Rule 'line-length': Option 'max' expects an int, but got the string \"100\".",
      "rules: {line-length: {max: 1.5}}|Rule 'line-length': Option 'max' expects an int, but got the number 1.5.",
      "rules: {naming: {style: pascal}}|Rule 'naming': Option 'style' must be one of camel, snake, but got the string \"pascal\".",
      "rules: {no-tabs: [warn]}|Rule 'no-tabs' must be set to a level or to a mapping of level and options.",
      "rules: {no-tabs: true}|The level of rule 'no-tabs' must be one of off, info, warn, error, but got the boolean true.",
      "rules: {no-tabs: {level: 3}}|The level of rule 'no-tabs' must be one of off, info, warn, error, but got the number 3.",
      "rules: {no-tabs: }|The level of rule 'no-tabs' must be one of off, info, warn, error, but got nothing.",
      "rules: [a]|rules must be a mapping, but got a list.",
      "java: '21'|java must be a whole number such as 25, but got the string \"21\".",
      "java: 7|java must be at least 8, but got 7.",
      "docs: markdown|docs must be a mapping, but got the string \"markdown\".",
      "docs: {style: markdwn}|Unknown documentation style 'markdwn'; expected one of markdown, classic, either. Did you mean 'markdown'?",
      "docs: {language: ' '}|docs.language must not be blank.",
      "docs: {lang: en}|Unknown docs key 'lang'. Did you mean 'language'?",
      "docs: {style: 1}|docs.style must be a string, but got the number 1.",
      "extends: jlint:strict|extends must be a list, but got the string \"jlint:strict\".",
      "extends: ['']|An extends entry must not be blank.",
      "extends: [{a: b}]|Each extends entry must be a string, but got a mapping.",
      "exclude: ['[abc']|Unclosed '[' in path pattern '[abc'.",
      "exclude: [1]|Each exclude entry must be a string, but got the number 1.",
      "baseline: [a]|baseline must be a string, but got a list.",
      "grammar: {words: [1]}|Each grammar word must be a string, but got the number 1.",
      "grammar: {languagetool: {enabled: yes}}|grammar.languagetool.enabled must be true or false, but got the string \"yes\".",
      "grammar: {languagetool: true}|grammar.languagetool must be a mapping, but got the boolean true.",
      "grammar: {spelling: []}|Unknown grammar key 'spelling'.",
      "overrides: {paths: []}|overrides must be a list, but got a mapping.",
      "overrides: [a]|Each override must be a mapping, but got the string \"a\".",
      "overrides: [{rules: {}}]|An override needs a 'paths' list.",
      "overrides: [{paths: []}]|An override needs at least one path pattern.",
      "overrides: [{paths: ['a'], rule: {}}]|Unknown override key 'rule'. Did you mean 'rules'?",
      "[1, 2]|The configuration must be a mapping, but got a list.",
      "{[a]: b}|Invalid YAML: Non scalar key is detected but it is not configured to be allowed.",
      "~: b|Keys must be plain strings.",
      "!custom x: 1|Unknown top-level key 'x'.",
  })
  void reportsTypeAndValueErrors(String yaml, String message) {
    assertEquals(message, only(yaml).message());
  }

  @Test
  void reportsDuplicateKeys() {
    ConfigProblem problem = only("java: 21\njava: 17\n");
    assertEquals("Duplicate key 'java'.", problem.message());
    assertEquals(2, problem.line());
  }

  @Test
  void reportsInvalidYaml() {
    ConfigProblem problem = only("rules:\n  no-tabs: [warn\n");
    assertTrue(problem.message().startsWith("Invalid YAML:"), problem.message());
    assertTrue(problem.line() > 0);
  }

  @Test
  void collectsEveryProblem() {
    List<ConfigProblem> problems = problems("java: x\ndocs: {style: y}\nrules: {nope: warn, no-tabs: maybe}\n");
    assertEquals(4, problems.size());
  }

  @Test
  void exceptionNeedsProblems() {
    assertThrows(IllegalArgumentException.class, () -> new ConfigException(List.of()));
    assertEquals("a: b", new ConfigProblem("a", 0, 0, "b").toString());
  }
}

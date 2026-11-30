/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.DocStyle;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.LintSettings;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigLoaderTest {

  @TempDir
  Path dir;

  private final ConfigLoader loader = new ConfigLoader(TestRules.REGISTRY);

  private JlintConfig parse(String yaml) throws ConfigException {
    return loader.parse(yaml, dir, "jlint.yml");
  }

  private List<ConfigProblem> problems(String yaml) {
    return assertThrows(ConfigException.class, () -> parse(yaml)).problems();
  }

  @Test
  void defaultsUseRecommendedPreset() throws ConfigException {
    JlintConfig config = loader.defaults(dir);
    RuleSettings rules = config.forFile(Path.of("A.java"));
    assertEquals(Level.WARN, rules.level("line-length"));
    assertEquals(Level.ERROR, rules.level("no-tabs"));
    assertEquals(Level.OFF, rules.level("naming"));
    assertEquals(List.of("line-length", "no-tabs"), rules.enabledRules());
    assertEquals(LintSettings.DEFAULTS, config.settings());
    assertTrue(config.baseline().isEmpty());
    assertEquals(List.of("jlint:recommended", "jlint:recommended", "<defaults>"), config.sources());
    assertEquals(dir.toAbsolutePath().normalize(), config.baseDirectory());
    assertEquals(3, loader.metas().size());
  }

  @Test
  void emptyExtendsStartsFromNothing() throws ConfigException {
    RuleSettings rules = parse("extends: []\nrules:\n  naming: info\n").forFile(Path.of("A.java"));
    assertEquals(List.of("naming"), rules.enabledRules());
    assertFalse(rules.enabled("no-tabs"));
  }

  @Test
  void readsEverySection() throws ConfigException {
    JlintConfig config = parse("""
        java: 21
        docs:
          style: markdown
          language: en-GB
        rules:
          line-length:
            level: error
            max: 100
            ignore-patterns: ["http"]
          naming:
            style: snake
            aliases: {id: ID}
            strict: true
            prefix: m
        exclude: ["build/**"]
        baseline: config/baseline.json
        grammar:
          words: [jlint, javac]
          languagetool:
            enabled: true
        """);
    LintSettings settings = config.settings();
    assertEquals(21, settings.javaRelease());
    assertEquals(DocStyle.MARKDOWN, settings.docStyle());
    assertEquals("en-GB", settings.language());
    assertEquals(List.of("jlint", "javac"), settings.words());
    assertTrue(settings.languageTool());
    assertEquals(dir.resolve("config/baseline.json").toAbsolutePath().normalize(), config.baseline().orElseThrow());
    assertEquals(List.of("build/**"), config.exclude());
    RuleSettings rules = config.forFile(Path.of("src/A.java"));
    assertEquals(Level.ERROR, rules.level("line-length"));
    assertEquals(100, rules.options("line-length").integer("max"));
    assertEquals(List.of("http"), rules.options("line-length").stringList("ignore-patterns"));
    assertEquals(Level.OFF, rules.level("naming"));
    assertEquals("snake", rules.options("naming").choice("style"));
    assertEquals(Map.of("id", "ID"), rules.options("naming").stringMap("aliases"));
    assertTrue(rules.options("naming").bool("strict"));
    assertEquals("m", rules.options("naming").string("prefix"));
  }

  @Test
  void levelOnlyEntryKeepsOptionsAndOptionOnlyEntryKeepsLevel(@TempDir Path other) throws Exception {
    Files.writeString(other.resolve("base.yml"), "rules:\n  line-length: {level: error, max: 80}\n");
    Path main = other.resolve("jlint.yml");
    Files.writeString(main, "extends: [base.yml]\nrules:\n  line-length: info\n");
    RuleSettings rules = loader.load(main).forFile(Path.of("A.java"));
    assertEquals(Level.INFO, rules.level("line-length"));
    assertEquals(80, rules.options("line-length").integer("max"));
    Files.writeString(main, "extends: [base.yml]\nrules:\n  line-length: {max: 90}\n");
    rules = loader.load(main).forFile(Path.of("A.java"));
    assertEquals(Level.ERROR, rules.level("line-length"));
    assertEquals(90, rules.options("line-length").integer("max"));
  }

  @Test
  void extendedFilesResolveRelativeToThemselvesAndDoNotGetImplicitPreset() throws Exception {
    Path shared = Files.createDirectories(dir.resolve("shared"));
    Files.writeString(shared.resolve("team.yml"), "extends: [nested/inner.yml]\nrules:\n  naming: warn\n");
    Files.createDirectories(shared.resolve("nested"));
    Files.writeString(shared.resolve("nested/inner.yml"), "java: 17\nexclude: ['gen/**']\n");
    JlintConfig config = parse("extends: [shared/team.yml]\nexclude: ['out/**', 'gen/**']\n");
    RuleSettings rules = config.forFile(Path.of("A.java"));
    assertEquals(List.of("naming"), rules.enabledRules());
    assertEquals(17, config.settings().javaRelease());
    assertEquals(List.of("gen/**", "out/**"), config.exclude());
  }

  @Test
  void strictPresetExtendsRecommended() throws ConfigException {
    JlintConfig config = parse("extends: [jlint:strict]\n");
    assertEquals(List.of("line-length", "no-tabs"), config.forFile(Path.of("A.java")).enabledRules());
    assertTrue(config.sources().contains("jlint:strict"));
  }

  @Test
  void presetFragmentsFromSeveralResourcesAreMerged() throws Exception {
    ClassLoader parent = getClass().getClassLoader();
    URL extra = parent.getResource("extra/");
    JlintConfig config;
    try (URLClassLoader classLoader = new URLClassLoader(new URL[] {extra}, parent)) {
      config = new ConfigLoader(TestRules.REGISTRY, classLoader).parse("extends: [jlint:team]\n", dir, "jlint.yml");
    }
    RuleSettings rules = config.forFile(Path.of("A.java"));
    assertEquals(Level.ERROR, rules.level("naming"));
    assertEquals(Level.WARN, rules.level("no-tabs"));
    assertEquals(60, rules.options("line-length").integer("max"));
  }

  @Test
  void singleFragmentPresetHasNoImplicitRecommended() throws ConfigException {
    RuleSettings rules = parse("extends: [jlint:team]\n").forFile(Path.of("A.java"));
    assertEquals(List.of("naming", "no-tabs"), rules.enabledRules());
    assertEquals(120, rules.options("line-length").integer("max"));
  }

  @Test
  void reportsUnknownPresetsWithSuggestion() {
    List<ConfigProblem> problems = problems("extends:\n  - jlint:recomended\n  - jlint:../evil\n");
    assertEquals(2, problems.size());
    assertEquals("Unknown preset 'jlint:recomended'. Did you mean 'recommended'?", problems.get(0).message());
    assertEquals(2, problems.get(0).line());
    assertEquals(5, problems.get(0).column());
  }

  @Test
  void detectsCycles() throws IOException {
    Files.writeString(dir.resolve("a.yml"), "extends: [b.yml]\n");
    Files.writeString(dir.resolve("b.yml"), "extends: [a.yml]\n");
    List<ConfigProblem> problems = problems("extends: [a.yml]\n");
    assertEquals(1, problems.size());
    assertTrue(problems.getFirst().message().contains("cycle"), problems.toString());
    assertEquals("b.yml", problems.getFirst().source());
  }

  @Test
  void reportsMissingExtendedFile() {
    List<ConfigProblem> problems = problems("extends: [missing.yml]\n");
    assertTrue(problems.getFirst().message().contains("does not exist"));
    assertEquals(1, problems.getFirst().line());
  }

  @Test
  void loadReportsMissingFile() {
    ConfigException e = assertThrows(ConfigException.class, () -> loader.load(dir.resolve("nope.yml")));
    assertEquals(0, e.problems().getFirst().line());
    assertTrue(e.getMessage().startsWith("Invalid jlint configuration:"));
  }

  @Test
  void loadReportsUnreadableFile() throws IOException {
    Path directory = Files.createDirectories(dir.resolve("folder.yml"));
    ConfigException e = assertThrows(ConfigException.class, () -> loader.load(directory));
    assertTrue(e.problems().getFirst().message().startsWith("Cannot read"));
  }

  @Test
  void findSearchesParents() throws IOException {
    Path nested = Files.createDirectories(dir.resolve("a/b"));
    Files.writeString(dir.resolve("jlint.yaml"), "");
    assertEquals(dir.resolve("jlint.yaml").toAbsolutePath(), ConfigLoader.find(nested).orElseThrow());
    Files.writeString(dir.resolve("a/jlint.yml"), "");
    assertEquals(dir.resolve("a/jlint.yml").toAbsolutePath(), ConfigLoader.find(nested).orElseThrow());
  }

  @Test
  void overridesApplyInOrderAndLastMatchWins() throws ConfigException {
    JlintConfig config = parse("""
        rules:
          line-length: {level: warn, max: 100}
        overrides:
          - paths: ["src/test/**"]
            rules:
              line-length: {level: info, max: 200}
              naming: error
          - paths: ["**/Generated*.java", "legacy/**"]
            rules:
              line-length: off
        """);
    RuleSettings main = config.forFile(Path.of("src/main/A.java"));
    assertEquals(Level.WARN, main.level("line-length"));
    assertEquals(100, main.options("line-length").integer("max"));
    RuleSettings test = config.forFile(dir.resolve("src/test/ATest.java"));
    assertEquals(Level.INFO, test.level("line-length"));
    assertEquals(200, test.options("line-length").integer("max"));
    assertEquals(Level.ERROR, test.level("naming"));
    RuleSettings both = config.forFile(Path.of("src/test/GeneratedTest.java"));
    assertEquals(Level.OFF, both.level("line-length"));
    assertEquals(200, both.options("line-length").integer("max"));
    assertEquals(Level.WARN, config.forFile(dir.getParent().resolve("Outside.java")).level("line-length"));
    assertTrue(config.forFile(Path.of("src/main/B.java")) == config.forFile(Path.of("src/main/C.java")));
  }

  @Test
  void excludeMatchesRelativeAndAbsolutePaths() throws ConfigException {
    JlintConfig config = parse("exclude: ['**/generated/**']\n");
    assertTrue(config.excluded(Path.of("build/generated/A.java")));
    assertTrue(config.excluded(dir.resolve("generated/A.java")));
    assertFalse(config.excluded(Path.of("src/A.java")));
    assertFalse(config.excluded(dir.getParent().resolve("generated/A.java")));
  }

  @Test
  void ruleSettingsRejectUnknownRules() throws ConfigException {
    RuleSettings rules = loader.defaults(dir).forFile(Path.of("A.java"));
    assertThrows(IllegalArgumentException.class, () -> rules.level("missing"));
    assertThrows(IllegalArgumentException.class, () -> rules.options("missing"));
    assertEquals(3, rules.levels().size());
  }

  @Test
  void emptyAndNullDocumentsAreDefaults() throws ConfigException {
    assertEquals(LintSettings.DEFAULTS, parse("").settings());
    assertEquals(LintSettings.DEFAULTS, parse("~\n").settings());
    assertEquals(LintSettings.DEFAULTS, parse("# only a comment\n").settings());
  }
}

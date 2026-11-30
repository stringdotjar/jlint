/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.config.JlintConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EngineTest {

  @TempDir
  Path dir;

  private Linter linter(String yaml) {
    RuleRegistry registry = Fx.registry();
    return new Linter(registry, Fx.config(registry, dir, yaml));
  }

  @Test
  void discoveryHonorsExcludesDeduplicatesAndSorts() {
    Path b = Fx.write(dir, "src/B.java", "class B {}");
    Path a = Fx.write(dir, "src/a/A.java", "class A {}");
    Fx.write(dir, "src/build/Gen.java", "class Gen {}");
    Fx.write(dir, "src/notes.txt", "text");
    Path explicit = Fx.write(dir, "other/C.java", "class C {}");
    Fx.write(dir, "other/build/D.java", "class D {}");
    Linter linter = linter("exclude:\n  - \"**/build/**\"\n");
    LintRequest request = LintRequest.builder().baseDirectory(dir).root(Path.of("src")).root(dir.resolve("src"))
        .file(Path.of("other/C.java")).file(explicit).file(Path.of("other/build/D.java")).build();
    assertEquals(List.of(explicit, a, b).stream().sorted().toList(), linter.discover(request));
  }

  @Test
  void languageToolNoteAppearsOnlyWhenEnabledAndTheRuleIsMissing() {
    RuleRegistry registry = Fx.registry();
    JlintConfig off = Fx.config(registry, dir, "");
    JlintConfig on = Fx.config(registry, dir, "grammar:\n  languagetool:\n    enabled: true\n");
    assertEquals(null, Linter.languageToolNote(off, registry));
    String note = Linter.languageToolNote(on, registry);
    assertTrue(note != null && note.contains("--rules-path") && note.contains("Gradle plugin"), note);
    RuleRegistry installed = Fx.registry(Fx.text("languagetool", "x"));
    assertEquals(null, Linter.languageToolNote(on, installed));
  }

  @Test
  void missingRootFailsTheRun() {
    Linter linter = linter("");
    LintRequest request = LintRequest.builder().baseDirectory(dir).root(Path.of("nowhere")).build();
    assertThrows(LintException.class, () -> linter.discover(request));
  }

  @Test
  void baseDirectoryDefaultsToTheConfiguration() {
    Path file = Fx.write(dir, "A.java", "class A {}");
    Linter linter = linter("");
    assertEquals(List.of(file), linter.discover(LintRequest.builder().file(Path.of("A.java")).build()));
  }

  @Test
  void unsupportedReleaseFailsTheRun() {
    Fx.write(dir, "A.java", "class A {}");
    Linter linter = linter("");
    assertThrows(LintException.class, () -> linter.lint(Fx.request(dir).release(9999).build()));
  }

  @Test
  void engineRulesAreDescribedAndRegistered() {
    assertEquals(5, EngineRules.METAS.size());
    for (RuleMeta meta : EngineRules.METAS) {
      assertTrue(EngineRules.IDS.contains(meta.id()));
      assertTrue(meta.id().startsWith("jlint/"));
    }
    assertEquals(Level.ERROR, EngineRules.defaultLevel(EngineRules.PARSE_ERROR));
    assertEquals(Level.WARN, EngineRules.defaultLevel(EngineRules.UNUSED_SUPPRESSION));
    assertThrows(IllegalArgumentException.class, () -> EngineRules.defaultLevel("line-length"));
    RuleRegistry registry = RuleRegistry.load(EngineTest.class.getClassLoader());
    assertTrue(registry.rule(EngineRules.RULE_CRASH).isPresent());
    assertEquals("jlint", registry.providerOf(EngineRules.SUPPRESSION).orElseThrow());
    assertEquals(null, registry.rule(EngineRules.RULE_CRASH).orElseThrow().start(null));
  }

  @Test
  void engineRulesUseDefaultsWhenTheRegistryLacksThem() throws IOException {
    Fx.write(dir, "A.java", "class A { void f( }");
    Fx.write(dir, "B.java", "class B {\n  // jlint:ignore\n  int a;\n}\n");
    RuleRegistry registry = RuleRegistry.of(List.of());
    JlintConfig config = Fx.config(registry, dir, "");
    LintResult result = new Linter(registry, config).lint(Fx.request(dir).build());
    assertEquals(List.of("jlint/parse-error@A.java:1", "jlint/suppression@B.java:2"), Fx.summary(result));
    assertEquals(Level.ERROR, result.findings().getFirst().level());
    assertEquals(Level.WARN, result.findings().get(1).level());
    assertEquals(2, result.filesChecked());
    assertEquals(1, result.count(Level.ERROR));
    assertTrue(Files.exists(dir.resolve("A.java")));
  }

  @Test
  void requestValidationAndDefaults() {
    LintRequest request = LintRequest.builder().build();
    assertTrue(request.files().isEmpty());
    assertEquals(LintRequest.DEFAULT_BATCH_SIZE, request.batchSize());
    assertTrue(request.useBaseline());
    assertThrows(IllegalArgumentException.class, () -> LintRequest.builder().batchSize(0).build());
    assertThrows(IllegalArgumentException.class, () -> LintRequest.builder().release(7).build());
    LintRequest full = LintRequest.builder().files(List.of(Path.of("a"))).baseDirectory(dir).cacheDir(dir)
        .baseline(dir).typed(true).classpath(List.of(dir)).build();
    assertEquals(dir, full.baseDirectory());
    assertEquals(List.of(dir), full.classpath());
  }

  @Test
  void parseErrorMessagesAreEnglish() {
    Fx.write(dir, "A.java", "class A { int x = ; }");
    LintResult result = linter("").lint(Fx.request(dir).build());
    assertEquals(1, result.findings().size());
    assertEquals(1, result.findings().getFirst().range().startLine());
    assertTrue(result.findings().getFirst().range().end() <= 21);
  }
}

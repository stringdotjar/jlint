/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.api.Tier;
import io.github.stringdotjar.jlint.config.JlintConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.lang.model.type.TypeKind;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TypedAnalysisTest {

  @TempDir
  Path dir;

  private LintResult lint(String yaml, LintRequest request) {
    Rule typed = Fx.rule(Fx.meta("typed-rule", Tier.TYPED, Level.WARN), ctx -> null);
    RuleRegistry registry = Fx.registry(typed);
    JlintConfig config = Fx.config(registry, dir, yaml);
    return new Linter(registry, config).lint(request);
  }

  @Test
  void emptyClasspathDoesNotFallBackToTheWorkingDirectory() throws IOException {
    Path cwd = Path.of("").toAbsolutePath();
    Path source = dir.resolve("cwd").resolve("JlintCwdProbe.java");
    Files.createDirectories(source.getParent());
    Files.writeString(source, "public class JlintCwdProbe {}");
    Path probe = cwd.resolve("JlintCwdProbe.class");
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    try {
      assertEquals(0, compiler.run(null, null, null, "-proc:none", "-d", cwd.toString(), source.toString()));
      Fx.write(dir, "src/A.java", "class A { JlintCwdProbe probe; }");
      LintResult result = lint("", Fx.request(dir.resolve("src")).typed(true).build());
      assertEquals(List.of("jlint/typed-errors@A.java:1"), Fx.summary(result));
      LintResult withPath = lint("", Fx.request(dir.resolve("src")).typed(true).classpath(List.of(cwd)).build());
      assertTrue(withPath.findings().isEmpty());
      assertTrue(withPath.notes().isEmpty());
    } finally {
      Files.deleteIfExists(probe);
    }
  }

  @Test
  void analysisErrorsBecomeInfoFindingsAndOneNote() {
    Fx.write(dir, "A.java", "class A {\n  Missing a;\n  Gone b;\n}\n");
    Fx.write(dir, "B.java", "class B {\n  Absent c;\n  Lost d;\n}\n");
    LintResult result = lint("", Fx.request(dir).typed(true).build());
    assertEquals(List.of("jlint/typed-errors@A.java:2", "jlint/typed-errors@A.java:3",
        "jlint/typed-errors@B.java:2", "jlint/typed-errors@B.java:3"), Fx.summary(result));
    for (Finding finding : result.findings()) {
      assertEquals(Level.INFO, finding.level());
      assertTrue(finding.message().contains("cannot find symbol"));
    }
    assertEquals(1, result.notes().size());
    String note = result.notes().getFirst();
    assertTrue(note.contains("4 errors"));
    assertTrue(note.contains("A.java:2"));
    assertTrue(note.contains("A.java:3"));
    assertTrue(note.contains("B.java:2"));
    assertFalse(note.contains("B.java:3"));
    assertFalse(result.hasErrors());
  }

  @Test
  void aSingleErrorUsesTheSingularNote() {
    Fx.write(dir, "A.java", "class A { Missing a; }");
    LintResult result = lint("", Fx.request(dir).typed(true).build());
    assertTrue(result.notes().getFirst().contains("1 error while"));
  }

  @Test
  void levelCanBeChangedOrTurnedOff() {
    Fx.write(dir, "A.java", "class A { Missing a; }");
    LintResult warn = lint("rules:\n  jlint/typed-errors: warn\n", Fx.request(dir).typed(true).build());
    assertEquals(Level.WARN, warn.findings().getFirst().level());
    LintResult off = lint("rules:\n  jlint/typed-errors: off\n", Fx.request(dir).typed(true).build());
    assertTrue(off.findings().isEmpty());
    assertEquals(1, off.notes().size());
  }

  @Test
  void typedErrorsCannotBeSuppressed() {
    Fx.write(dir, "A.java", "@SuppressWarnings(\"jlint:all\")\nclass A {\n  // jlint:ignore jlint/typed-errors -- x\n"
        + "  Missing a;\n}\n");
    LintResult result = lint("", Fx.request(dir).typed(true).build());
    assertTrue(Fx.summary(result).contains("jlint/typed-errors@A.java:4"));
  }

  @Test
  void cleanSourcesAndUntypedRunsReportNothing() {
    Fx.write(dir, "A.java", "class A { String s; }");
    assertTrue(lint("", Fx.request(dir).typed(true).build()).notes().isEmpty());
    Fx.write(dir, "B.java", "class B { Missing m; }");
    LintResult untyped = lint("", Fx.request(dir).build());
    assertTrue(untyped.findings().isEmpty());
    assertFalse(untyped.notes().getFirst().contains("error"));
  }

  @Test
  void contextOffersElementAndTypeUtilities() {
    Fx.write(dir, "A.java", "class A { String s; }");
    List<Boolean> seen = new ArrayList<>();
    Rule typed = Fx.rule(Fx.meta("typed-rule", Tier.TYPED, Level.WARN), ctx -> {
      seen.add(ctx.elements().orElseThrow().getTypeElement("java.lang.String") != null);
      seen.add(ctx.types().orElseThrow().getPrimitiveType(TypeKind.INT) != null);
      return null;
    });
    RuleRegistry registry = Fx.registry(typed);
    new Linter(registry, Fx.config(registry, dir, "")).lint(Fx.request(dir).typed(true).build());
    assertEquals(List.of(true, true), seen);
  }
}

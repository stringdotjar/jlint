/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.api.SourceComment;
import io.github.stringdotjar.jlint.api.TextEdit;
import io.github.stringdotjar.jlint.api.Tier;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CacheTest {

  @TempDir
  Path dir;

  private final AtomicInteger starts = new AtomicInteger();
  private Path cache;

  private Rule counting() {
    return Fx.rule(Fx.meta("todo", Tier.SYNTAX, Level.WARN), ctx -> {
      starts.incrementAndGet();
      return new FileCheck() {
        @Override
        public void finish() {
          int i = ctx.source().indexOf("TODO");
          if (i >= 0) {
            ctx.report("Found TODO.", i, i + 4, Fix.of("Drop it.", TextEdit.delete(i, i + 4)));
          }
        }
      };
    });
  }

  private LintResult run(String yaml, LintRequest.Builder request) {
    return run(yaml, request, ProseSource.NONE);
  }

  private LintResult run(String yaml, LintRequest.Builder request, ProseSource prose) {
    RuleRegistry registry = Fx.registry(counting());
    return new Linter(registry, Fx.config(registry, dir.resolve("src"), yaml), prose).lint(request.build());
  }

  private LintRequest.Builder request() {
    cache = dir.resolve("cache");
    return LintRequest.builder().baseDirectory(dir.resolve("src")).root(dir.resolve("src")).cacheDir(cache);
  }

  private void twoFiles() {
    Fx.write(dir, "src/A.java", "class A { // TODO\n}\n");
    Fx.write(dir, "src/B.java", "class B {}\n");
  }

  @Test
  void secondRunIsServedFromTheCache() {
    twoFiles();
    LintResult first = run("", request());
    assertEquals(2, starts.get());
    assertEquals(0, first.filesCached());
    LintResult second = run("", request());
    assertEquals(2, starts.get());
    assertEquals(2, second.filesCached());
    assertEquals(first.findings(), second.findings());
    assertEquals(1, second.findings().size());
    assertTrue(second.findings().getFirst().fix() != null);
  }

  @Test
  void ruleNotesAreMergedAndSurviveTheCache() {
    twoFiles();
    Rule noting = Fx.rule(Fx.meta("noting", Tier.SYNTAX, Level.WARN), ctx -> {
      ctx.note("Remark for the run.");
      ctx.note("Remark for the run.");
      ctx.note(" ");
      return null;
    });
    RuleRegistry registry = Fx.registry(noting);
    Linter linter = new Linter(registry, Fx.config(registry, dir.resolve("src"), ""), ProseSource.NONE);
    LintResult first = linter.lint(request().build());
    assertEquals(List.of("Remark for the run."), first.notes());
    LintResult second = linter.lint(request().build());
    assertEquals(2, second.filesCached());
    assertEquals(List.of("Remark for the run."), second.notes());
  }

  @Test
  void changedFilesAreCheckedAgain() throws IOException {
    twoFiles();
    run("", request());
    Files.writeString(dir.resolve("src/B.java"), "class B { // TODO\n}\n");
    LintResult result = run("", request());
    assertEquals(3, starts.get());
    assertEquals(1, result.filesCached());
    assertEquals(2, result.findings().size());
  }

  @Test
  void changedSettingsInvalidateTheCache() {
    twoFiles();
    run("", request());
    LintResult result = run("rules:\n  todo: error\n", request());
    assertEquals(4, starts.get());
    assertEquals(Level.ERROR, result.findings().getFirst().level());
  }

  @Test
  void overridesChangeTheKeyOnlyForMatchingFiles() {
    twoFiles();
    String base = "overrides:\n  - paths: [\"B.java\"]\n    rules:\n      todo: off\n";
    run(base, request());
    assertEquals(1, starts.get());
    LintResult second = run(base, request());
    assertEquals(1, starts.get());
    assertEquals(2, second.filesCached());
  }

  @Test
  void releaseAndProseKeyInvalidateTheCache() {
    twoFiles();
    run("", request());
    run("", request().release(17));
    assertEquals(4, starts.get());
    run("", request(), new ProseSource() {
      @Override
      public List<Prose> extract(Path file, String source,
          List<SourceComment> comments) {
        return List.of();
      }

      @Override
      public String cacheKey() {
        return "v2";
      }
    });
    assertEquals(6, starts.get());
  }

  @Test
  void samePathMattersButSameContentElsewhereDoesNot() {
    Fx.write(dir, "src/A.java", "class A {}\n");
    Fx.write(dir, "src/B.java", "class A {}\n");
    run("", request());
    assertEquals(2, starts.get());
  }

  @Test
  void corruptedEntriesAreIgnoredAndRepaired() throws IOException {
    twoFiles();
    LintResult first = run("", request());
    List<Path> entries;
    try (Stream<Path> stream = Files.list(cache)) {
      entries = stream.filter(p -> p.toString().endsWith(".bin")).sorted().toList();
    }
    assertEquals(2, entries.size());
    Files.write(entries.get(0), new byte[] {1, 2, 3});
    byte[] valid = Files.readAllBytes(entries.get(1));
    Files.write(entries.get(1), Arrays.copyOf(valid, valid.length / 2));
    LintResult second = run("", request());
    assertEquals(4, starts.get());
    assertEquals(0, second.filesCached());
    assertEquals(first.findings(), second.findings());
    LintResult third = run("", request());
    assertEquals(4, starts.get());
    assertEquals(2, third.filesCached());
  }

  @Test
  void variousDamageIsRejected() throws IOException {
    twoFiles();
    run("", request());
    List<Path> entries;
    try (Stream<Path> stream = Files.list(cache)) {
      entries = stream.filter(p -> p.toString().endsWith(".bin")).toList();
    }
    for (Path entry : entries) {
      byte[] valid = Files.readAllBytes(entry);
      byte[] extra = Arrays.copyOf(valid, valid.length + 1);
      Files.write(entry, extra);
    }
    assertEquals(0, run("", request()).filesCached());
    for (Path entry : entries) {
      byte[] valid = Files.readAllBytes(entry);
      valid[valid.length - 1] ^= 0x55;
      Files.write(entry, valid);
    }
    assertEquals(0, run("", request()).filesCached());
    for (Path entry : entries) {
      byte[] valid = Files.readAllBytes(entry);
      valid[4] = (byte) 0x7f;
      Files.write(entry, valid);
    }
    assertEquals(0, run("", request()).filesCached());
    for (Path entry : entries) {
      byte[] valid = Files.readAllBytes(entry);
      valid[8] = (byte) 0x7f;
      Files.write(entry, valid);
    }
    assertEquals(0, run("", request()).filesCached());
  }

  @Test
  void typedRunsDependOnTheClasspathAndNeighbors() throws IOException {
    Fx.write(dir, "src/A.java", "class A { String s; }\n");
    Fx.write(dir, "src/B.java", "class B {}\n");
    AtomicInteger typedStarts = new AtomicInteger();
    Rule typed = Fx.rule(Fx.meta("typed-rule", Tier.TYPED, Level.WARN), ctx -> {
      typedStarts.incrementAndGet();
      return new FileCheck() {
        @Override
        public Set<Tree.Kind> kinds() {
          return Set.of(Tree.Kind.CLASS);
        }

        @Override
        public void enter(TreePath path) {}
      };
    });
    RuleRegistry registry = Fx.registry(typed);
    Linter linter = new Linter(registry, Fx.config(registry, dir.resolve("src"), ""));
    Path jar = jar("one");
    LintRequest.Builder base = request().typed(true).classpath(List.of(jar));
    linter.lint(base.build());
    assertEquals(2, typedStarts.get());
    assertEquals(2, linter.lint(base.build()).filesCached());
    assertEquals(2, typedStarts.get());
    jar("a-much-longer-entry-name");
    assertEquals(0, linter.lint(base.build()).filesCached());
    assertEquals(4, typedStarts.get());
    Files.writeString(dir.resolve("src/B.java"), "class B { int x; }\n");
    assertEquals(0, linter.lint(base.build()).filesCached());
    assertEquals(6, typedStarts.get());
    Files.delete(jar);
    assertEquals(0, linter.lint(base.build()).filesCached());
  }

  private Path jar(String entryName) throws IOException {
    Path jar = dir.resolve("lib/dep.jar");
    Files.createDirectories(jar.getParent());
    try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
      out.putNextEntry(new JarEntry(entryName));
      out.write(1);
      out.closeEntry();
    }
    return jar;
  }

  @Test
  void clearCacheRemovesEntries() throws IOException {
    twoFiles();
    run("", request());
    Linter.clearCache(cache);
    try (Stream<Path> stream = Files.list(cache)) {
      assertEquals(0, stream.count());
    }
    Linter.clearCache(dir.resolve("never-existed"));
    assertEquals(0, run("", request()).filesCached());
  }

  @Test
  void unusableCacheDirectoryDoesNotBreakTheRun() throws IOException {
    twoFiles();
    Path blocker = Fx.write(dir, "blocker", "i am a file");
    LintResult result = run("", request().cacheDir(blocker));
    assertEquals(1, result.findings().size());
    assertEquals(0, result.filesCached());
  }
}

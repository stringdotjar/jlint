/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Rule;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RulesPathTest {

  @TempDir
  Path dir;

  Project project;

  @BeforeEach
  void setUp() throws IOException {
    project = new Project(dir);
    project.write("src/A.java", "class A { int x = 0; // XXX\n}\n");
    project.write("jlint.yml", "extends: []\nrules:\n  ext/no-xxx: error\n");
  }

  private Path jar(String name, String providerId) throws IOException, URISyntaxException {
    String source = """
        package ext;

        import io.github.stringdotjar.jlint.api.Category;
        import io.github.stringdotjar.jlint.api.FileCheck;
        import io.github.stringdotjar.jlint.api.Level;
        import io.github.stringdotjar.jlint.api.Rule;
        import io.github.stringdotjar.jlint.api.RuleContext;
        import io.github.stringdotjar.jlint.api.RuleMeta;
        import io.github.stringdotjar.jlint.api.RuleProvider;
        import java.util.List;

        public final class ExtProvider implements RuleProvider {
          public String id() {
            return "%s";
          }

          public List<Rule> rules() {
            RuleMeta meta = RuleMeta.builder("ext/no-xxx").category(Category.STYLE).level(Level.ERROR)
                .summary("Finds XXX markers.").build();
            return List.of(new Rule() {
              public RuleMeta meta() {
                return meta;
              }

              public FileCheck start(RuleContext ctx) {
                return new FileCheck() {
                  public void finish() {
                    int at = ctx.source().indexOf("XXX");
                    if (at >= 0) {
                      ctx.report("Found XXX.", at, at + 3);
                    }
                  }
                };
              }
            });
          }
        }
        """.formatted(providerId);
    Path build = Files.createDirectories(dir.resolve("build-" + name));
    Path java = build.resolve("ExtProvider.java");
    Files.writeString(java, source);
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    assertNotNull(compiler);
    String api = Path.of(Rule.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
    Path classes = Files.createDirectories(build.resolve("classes"));
    int code = compiler.run(null, null, null, "-cp", api, "-d", classes.toString(), java.toString());
    assertEquals(0, code);
    Path jar = dir.resolve(name + ".jar");
    try (OutputStream out = Files.newOutputStream(jar); JarOutputStream jos = new JarOutputStream(out)) {
      try (Stream<Path> files = Files.list(classes.resolve("ext"))) {
        for (Path file : files.toList()) {
          jos.putNextEntry(new JarEntry("ext/" + file.getFileName()));
          jos.write(Files.readAllBytes(file));
          jos.closeEntry();
        }
      }
      jos.putNextEntry(new JarEntry("META-INF/services/io.github.stringdotjar.jlint.api.RuleProvider"));
      jos.write("ext.ExtProvider\n".getBytes(StandardCharsets.UTF_8));
      jos.closeEntry();
    }
    return jar;
  }

  @Test
  void aThirdPartyJarProvidesRules() throws Exception {
    Path jar = jar("ext", "ext-rules");
    Project.Result without = project.check("src");
    assertEquals(2, without.status());
    Project.Result result = project.check("--rules-path", jar.toString(), "src");
    assertEquals(1, result.status());
    assertTrue(result.out().contains("[ext/no-xxx] Found XXX."));
    Project.Result listing = project.run("rules", "--rules-path", "ext.jar");
    assertTrue(listing.out().contains("ext/no-xxx"));
    Project.Result explain = project.run("explain", "ext/no-xxx", "--rules-path", jar.toString());
    assertTrue(explain.out().contains("Provided by:   ext-rules"));
  }

  @Test
  void directoriesAndPathListsAreAccepted() throws Exception {
    Path jar = jar("ext", "ext-rules");
    Path folder = Files.createDirectories(dir.resolve("rules"));
    Files.copy(jar, folder.resolve("ext.jar"));
    Files.writeString(folder.resolve("notes.txt"), "not a jar");
    assertEquals(1, project.check("--rules-path", "rules", "src").status());
    String list = "missing-ignored" + File.pathSeparator;
    assertEquals(1, project.check("--rules-path", list.replace("missing-ignored", "rules"), "src").status());
    assertEquals(1, project.check("--rules-path", "", "--rules-path", jar.toString(), "src").status());
  }

  @Test
  void conflictingProvidersAreAUsageError() throws Exception {
    Path jar = jar("ext", "cli-test");
    Project.Result result = project.check("--rules-path", jar.toString(), "src");
    assertEquals(2, result.status());
    assertTrue(result.err().contains("Cannot load the rules"));
  }

  @Test
  void emptyDirectoriesAreFine() throws IOException {
    Path folder = Files.createDirectories(dir.resolve("empty"));
    try (Stream<Path> none = Files.list(folder)) {
      assertEquals(List.of(), none.toList());
    }
    assertEquals(2, project.check("--rules-path", "empty", "src").status());
  }
}

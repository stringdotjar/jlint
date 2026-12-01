/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Rule;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FatJarTest {

  @TempDir
  Path dir;

  private static final String SERVICE = "META-INF/services/io.github.stringdotjar.jlint.api.RuleProvider";

  private static Path jar() {
    return Path.of(System.getProperty("jlint.fatJar"));
  }

  private int java(StringBuilder output, String... args) throws IOException, InterruptedException {
    String[] command = new String[args.length + 3];
    command[0] = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    command[1] = "-jar";
    command[2] = jar().toString();
    System.arraycopy(args, 0, command, 3, args.length);
    Process process = new ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true).start();
    output.append(new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
    assertTrue(process.waitFor(120, TimeUnit.SECONDS));
    return process.exitValue();
  }

  @Test
  void theServiceFilesOfEveryProviderAreMerged() throws IOException {
    try (ZipFile zip = new ZipFile(jar().toFile())) {
      ZipEntry entry = zip.getEntry(SERVICE);
      try (InputStream in = zip.getInputStream(entry)) {
        String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(text.contains("io.github.stringdotjar.jlint.engine.EngineRuleProvider"));
        assertTrue(text.contains("io.github.stringdotjar.jlint.rules.code.CodeRuleProvider"));
        assertTrue(text.contains("io.github.stringdotjar.jlint.grammar.GrammarProvider"));
      }
      assertTrue(zip.getEntry("jlint-cli.properties") != null);
    }
  }

  @Test
  void theJarRunsAndFindsAllRules() throws Exception {
    StringBuilder out = new StringBuilder();
    assertEquals(0, java(out, "rules"));
    assertTrue(out.toString().contains("jlint/parse-error"));
    assertTrue(out.toString().contains("naming"));
    assertTrue(out.toString().contains("spelling"));
  }

  @Test
  void presetFragmentsOfAllModulesAreMerged() throws Exception {
    Files.writeString(dir.resolve("A.java"), "class A {\n  int  X;\n}\n");
    Files.writeString(dir.resolve("strict.yml"), "extends:\n  - jlint:strict\n");
    StringBuilder out = new StringBuilder();
    assertEquals(1, java(out, "check", "--no-cache", "--config", "strict.yml", "A.java"));
    assertTrue(out.toString().contains("error [naming]"), out.toString());
  }

  private Path extension() throws Exception {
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
            return "ext-rules";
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
        """;
    Path build = Files.createDirectories(dir.resolve("build"));
    Path java = build.resolve("ExtProvider.java");
    Files.writeString(java, source);
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    String api = Path.of(Rule.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
    Path classes = Files.createDirectories(build.resolve("classes"));
    assertEquals(0, compiler.run(null, null, null, "-cp", api, "-d", classes.toString(), java.toString()));
    Path ext = dir.resolve("ext.jar");
    try (OutputStream out = Files.newOutputStream(ext); JarOutputStream jos = new JarOutputStream(out)) {
      add(jos, "ext/ExtProvider.class", Files.readAllBytes(classes.resolve("ext/ExtProvider.class")));
      add(jos, "ext/ExtProvider$1.class", Files.readAllBytes(classes.resolve("ext/ExtProvider$1.class")));
      add(jos, "ext/ExtProvider$1$1.class", Files.readAllBytes(classes.resolve("ext/ExtProvider$1$1.class")));
      add(jos, "META-INF/services/io.github.stringdotjar.jlint.api.RuleProvider", "ext.ExtProvider\n".getBytes());
      add(jos, "jlint/presets/recommended.yml", "rules:\n  ext/no-xxx: warn\n".getBytes());
      add(jos, "jlint/presets/strict.yml", "rules:\n  ext/no-xxx: error\n".getBytes());
    }
    return ext;
  }

  private static void add(JarOutputStream jos, String name, byte[] bytes) throws IOException {
    jos.putNextEntry(new JarEntry(name));
    jos.write(bytes);
    jos.closeEntry();
  }

  @Test
  void anExternalJarBringsItsProviderAndItsPresetFragments() throws Exception {
    Path ext = extension();
    Files.writeString(dir.resolve("A.java"), "class A {\n  int x; // XXX\n}\n");
    Files.writeString(dir.resolve("recommended.yml"), "extends:\n  - jlint:recommended\n");
    Files.writeString(dir.resolve("strict.yml"), "extends:\n  - jlint:strict\n");
    StringBuilder recommended = new StringBuilder();
    assertEquals(0, java(recommended, "check", "--no-cache", "--config", "recommended.yml", "--rules-path",
        ext.toString(), "A.java"));
    assertTrue(recommended.toString().contains("warn [ext/no-xxx]"), recommended.toString());
    StringBuilder strict = new StringBuilder();
    assertEquals(1, java(strict, "check", "--no-cache", "--config", "strict.yml", "--rules-path", ext.toString(),
        "A.java"));
    assertTrue(strict.toString().contains("error [ext/no-xxx]"), strict.toString());
    StringBuilder without = new StringBuilder();
    assertEquals(0, java(without, "check", "--no-cache", "--config", "recommended.yml", "A.java"));
    assertTrue(!without.toString().contains("ext/no-xxx"), without.toString());
  }

  @Test
  void theJarLintsFilesAndKnowsItsVersion() throws Exception {
    Files.writeString(dir.resolve("A.java"), "class A {\n  int  X;\n}\n");
    StringBuilder out = new StringBuilder();
    assertEquals(0, java(out, "check", "--no-cache", "A.java"));
    assertTrue(out.toString().contains("[naming]"), out.toString());
    StringBuilder version = new StringBuilder();
    assertEquals(0, java(version, "--version"));
    assertTrue(version.toString().startsWith("jlint "));
    assertTrue(!version.toString().contains("$"));
  }
}

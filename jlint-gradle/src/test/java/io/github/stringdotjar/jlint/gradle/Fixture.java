/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import io.github.stringdotjar.jlint.api.RuleProvider;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;

/** A throwaway Gradle project for TestKit tests, with fixture rules and a lib jar built on the fly. */
final class Fixture {

  static final String RULES = """
      package fixture;

      import com.sun.source.tree.Tree;
      import com.sun.source.util.TreePath;
      import io.github.stringdotjar.jlint.api.*;
      import java.util.List;
      import java.util.Set;
      import javax.lang.model.element.Element;

      public final class FixtureProvider implements RuleProvider {
        public String id() { return "fixture"; }

        public List<Rule> rules() {
          return List.of(todo(), jdk(), typed());
        }

        static RuleMeta meta(String id, Tier tier, String summary) {
          return RuleMeta.builder(id).category(Category.STYLE).tier(tier).level(Level.ERROR).summary(summary).build();
        }

        static Rule todo() {
          RuleMeta meta = meta("fixture/no-todo", Tier.SYNTAX, "Finds TODO markers.");
          return new Rule() {
            public RuleMeta meta() { return meta; }
            public FileCheck start(RuleContext ctx) {
              return new FileCheck() {
                public void finish() {
                  String source = ctx.source();
                  for (int i = source.indexOf("TODO"); i >= 0; i = source.indexOf("TODO", i + 1)) {
                    ctx.report("Found TODO.", i, i + 4,
                        Fix.of("Replace TODO.", TextEdit.replace(i, i + 4, "DONE")));
                  }
                }
              };
            }
          };
        }

        static Rule jdk() {
          RuleMeta meta = meta("fixture/jdk", Tier.SYNTAX, "Reports the JDK of the worker.");
          return new Rule() {
            public RuleMeta meta() { return meta; }
            public FileCheck start(RuleContext ctx) {
              return new FileCheck() {
                public void finish() {
                  ctx.report("worker-jdk=" + Runtime.version().feature(), 0, 1);
                }
              };
            }
          };
        }

        static Rule typed() {
          RuleMeta meta = meta("fixture/typed", Tier.TYPED, "Checks that a library type resolves.");
          return new Rule() {
            public RuleMeta meta() { return meta; }
            public FileCheck start(RuleContext ctx) {
              if (!ctx.typed() || ctx.trees().isEmpty()) {
                return null;
              }
              return new FileCheck() {
                public Set<Tree.Kind> kinds() { return Set.of(Tree.Kind.IDENTIFIER); }
                public void enter(TreePath path) {
                  Element element = ctx.trees().get().getElement(path);
                  if (path.getLeaf().toString().equals("Lib")) {
                    ctx.report("typed:" + (element == null ? "unresolved" : "resolved") + " Lib", path.getLeaf());
                  }
                }
              };
            }
          };
        }
      }
      """;

  static final String LIB = """
      package fixture;

      public class Lib {}
      """;

  private static Path rulesJar;
  private static Path libJar;

  private final Path dir;

  Fixture(Path dir) {
    this.dir = dir;
  }

  static synchronized Path rulesJar() {
    if (rulesJar == null) {
      Path work = tempDir("jlint-fixture-rules");
      rulesJar = buildJar(work, "FixtureProvider", RULES, "META-INF/services/" + RuleProvider.class.getName(),
          "fixture.FixtureProvider", List.of(codeSource(RuleProvider.class)));
    }
    return rulesJar;
  }

  static synchronized Path libJar() {
    if (libJar == null) {
      libJar = buildJar(tempDir("jlint-fixture-lib"), "Lib", LIB, null, null, List.of());
    }
    return libJar;
  }

  static Path codeSource(Class<?> type) {
    try {
      return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
    } catch (URISyntaxException e) {
      throw new IllegalStateException(e);
    }
  }

  static Path testRepo() {
    return Path.of(System.getProperty("jlint.testRepo"));
  }

  static Path jdk17() {
    List<Path> roots = new ArrayList<>();
    roots.add(Path.of(System.getProperty("user.home"), ".gradle", "jdks"));
    roots.add(Path.of("/usr/lib/jvm"));
    roots.add(Path.of(System.getProperty("user.home"), ".sdkman", "candidates", "java"));
    for (Path root : roots) {
      if (!Files.isDirectory(root)) {
        continue;
      }
      try (Stream<Path> walk = Files.walk(root, 3)) {
        for (Path java : (Iterable<Path>) walk.filter(p -> p.getFileName().toString().equals("java")
            && p.getParent().getFileName().toString().equals("bin"))::iterator) {
          Path home = java.getParent().getParent();
          Path release = home.resolve("release");
          if (Files.isRegularFile(release) && Files.readString(release).contains("JAVA_VERSION=\"17.")) {
            return home;
          }
        }
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
    return null;
  }

  private static Path tempDir(String prefix) {
    try {
      Path dir = Files.createTempDirectory(prefix);
      dir.toFile().deleteOnExit();
      return dir;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static Path buildJar(Path work, String className, String source, String serviceFile, String service,
      List<Path> classpath) {
    try {
      Path src = work.resolve("fixture/" + className + ".java");
      Files.createDirectories(src.getParent());
      Files.writeString(src, source);
      Path classes = Files.createDirectories(work.resolve("classes"));
      JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
      List<String> args = new ArrayList<>(List.of("-d", classes.toString(), "-proc:none", "-nowarn"));
      if (!classpath.isEmpty()) {
        StringBuilder cp = new StringBuilder();
        for (Path path : classpath) {
          cp.append(path).append(java.io.File.pathSeparator);
        }
        args.addAll(List.of("-classpath", cp.toString()));
      }
      args.add(src.toString());
      if (compiler.run(null, null, null, args.toArray(String[]::new)) != 0) {
        throw new IllegalStateException("Fixture compilation failed.");
      }
      Path jar = work.resolve(className + ".jar");
      try (OutputStream out = Files.newOutputStream(jar); JarOutputStream jos = new JarOutputStream(out);
          Stream<Path> walk = Files.walk(classes)) {
        for (Path file : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
          jos.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
          jos.write(Files.readAllBytes(file));
          jos.closeEntry();
        }
        if (serviceFile != null) {
          jos.putNextEntry(new JarEntry(serviceFile));
          jos.write((service + "\n").getBytes(StandardCharsets.UTF_8));
          jos.closeEntry();
        }
      }
      return jar;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  Path dir() {
    return dir;
  }

  Fixture write(String relative, String content) {
    try {
      Path file = dir.resolve(relative);
      Files.createDirectories(file.getParent());
      Files.writeString(file, content);
      return this;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  String read(String relative) {
    try {
      return Files.readString(dir.resolve(relative));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  boolean exists(String relative) {
    return Files.exists(dir.resolve(relative));
  }

  Fixture project(String extraBuild) {
    return project(extraBuild, "25", null);
  }

  Fixture project(String extraBuild, String toolchain, Path daemonJdk) {
    String jdkLine = daemonJdk == null ? "" : "org.gradle.java.home=" + daemonJdk + "\n";
    String toolchainBlock = toolchain == null ? "" : "java { toolchain { languageVersion = JavaLanguageVersion.of("
        + toolchain + ") } }\n";
    write("settings.gradle", "rootProject.name = 'fixture'\nbuildCache { local { directory = file('.cache') } }\n");
    write("gradle.properties", jdkLine + "org.gradle.java.installations.auto-download=false\n"
        + "org.gradle.java.installations.paths=" + System.getProperty("java.home") + "\n"
        + "org.gradle.jvmargs=-Xmx256m\n");
    write("libs/placeholder.txt", "x");
    write("build.gradle", "plugins {\n  id 'java'\n  id 'io.github.stringdotjar.jlint'\n}\n"
        + "repositories {\n  maven { url = uri('" + testRepo().toUri() + "') }\n  mavenCentral()\n}\n"
        + toolchainBlock
        + "configurations.named('jlint') { resolutionStrategy.cacheChangingModulesFor(0, 'seconds') }\n"
        + "dependencies {\n  jlint files('" + rulesJar().toString().replace('\\', '/') + "')\n}\n"
        + extraBuild + "\n");
    return this;
  }

  GradleRunner runner(String... args) {
    List<String> all = new ArrayList<>(List.of(args));
    all.add("--stacktrace");
    return GradleRunner.create().withProjectDir(dir.toFile()).withPluginClasspath().withArguments(all);
  }

  BuildResult run(String... args) {
    return runner(args).build();
  }

  BuildResult fail(String... args) {
    return runner(args).buildAndFail();
  }
}

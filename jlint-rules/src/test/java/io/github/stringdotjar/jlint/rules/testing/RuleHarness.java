/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Json;
import io.github.stringdotjar.jlint.api.OptionProblem;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleProvider;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.api.Tier;
import io.github.stringdotjar.jlint.config.ConfigException;
import io.github.stringdotjar.jlint.config.ConfigLoader;
import io.github.stringdotjar.jlint.config.JlintConfig;
import io.github.stringdotjar.jlint.doc.ProseExtractor;
import io.github.stringdotjar.jlint.engine.EngineRuleProvider;
import io.github.stringdotjar.jlint.engine.EngineRules;
import io.github.stringdotjar.jlint.engine.LintRequest;
import io.github.stringdotjar.jlint.engine.Linter;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Lints Java source text with one rule and checks the findings, so rule tests stay short and readable.
 *
 * <p>Think of it as a test bench: you clamp one rule into it, feed in a piece of source code, and read off what the
 * rule reported. The harness runs the real engine (javac parsing, comments, prose and fixes), so a test behaves like
 * a user's run.
 *
 * <p>Expectations are written next to the code they describe, as marker comments:
 *
 * <pre>{@code
 * RuleHarness.of(rule).assertFindings("""
 *     class A {
 *       long x = 1l; // expect: upper-ell
 *       long y = 2l; // expect: upper-ell "uppercase"
 *       long z = 3L;
 *     }
 *     """);
 * }</pre>
 *
 * <p>A marker {@code // expect: <rule-id>} means that exactly one finding of that rule starts on the same line. An
 * optional quoted text after the id must be contained in the finding's message. Several markers on one line are
 * written one after another. Every finding without a marker, and every marker without a finding, fails the test.
 *
 * <p>A rule whose tier is {@link Tier#TYPED} runs with typed analysis turned on and an empty class path, so its
 * sources may only use JDK types or each other. Pass several files with {@link #lint(Map)} or
 * {@link #assertFindings(Map)} when the rule must see types declared in other files. Compile errors in typed fixtures
 * show up as {@code jlint/typed-errors} findings, which makes a broken fixture fail the test instead of silently
 * hiding results.
 *
 * <p>Instances are immutable; the configuring methods return a changed copy.
 */
public final class RuleHarness {

  private static final Pattern MARKER =
      Pattern.compile("//\\s*expect:\\s*([a-z0-9/-]+)(?:\\s+\"((?:[^\"\\\\]|\\\\.)*)\")?");

  private final Rule rule;
  private final Map<String, Object> options;
  private final String path;
  private final int release;
  private final boolean typed;

  private RuleHarness(Rule rule, Map<String, Object> options, String path, int release, boolean typed) {
    this.rule = rule;
    this.options = options;
    this.path = path;
    this.release = release;
    this.typed = typed;
  }

  /**
   * Creates a harness for a rule with default options, the file name {@code Test.java} and Java 25.
   *
   * @param rule the rule under test
   * @return a new harness
   */
  public static RuleHarness of(Rule rule) {
    return new RuleHarness(rule, Map.of(), "Test.java", 25, rule.meta().tier() == Tier.TYPED);
  }

  /**
   * Runs every code example of a rule with default options, plus the options each example carries.
   *
   * <p>Each bad example must produce at least one finding of the rule, and each good example none. Any finding of
   * another rule, such as a parse error, also fails, because an example must be valid Java. A rule whose metadata is
   * {@link RuleMeta#fixable()} must offer a fix for at least one bad example, and any other rule must offer none.
   *
   * @param rule the rule whose code examples are checked
   */
  public static void verifyExamples(Rule rule) {
    verifyExamples(rule, Map.of());
  }

  /**
   * Runs every code example of a rule with the given options.
   *
   * <p>Use this for rules whose defaults do nothing, because their purpose is configured by the user. Options that
   * an example carries itself (see {@link CodeExample#options()}) win over the ones given here.
   *
   * @param rule the rule whose examples are checked
   * @param options the options to configure, keyed by option name
   * @see #verifyExamples(Rule)
   */
  public static void verifyExamples(Rule rule, Map<String, Object> options) {
    String id = rule.meta().id();
    if (rule.meta().examples().isEmpty()) {
      fail("Rule '" + id + "' has no code examples.");
    }
    List<CodeExample> examples = rule.meta().examples();
    int fixed = 0;
    for (int i = 0; i < examples.size(); i++) {
      CodeExample example = examples.get(i);
      Map<String, Object> merged = new LinkedHashMap<>(options);
      merged.putAll(example.options());
      List<Finding> findings = of(rule).options(merged).lint(example.code());
      int own = 0;
      for (Finding finding : findings) {
        if (finding.ruleId().equals(id)) {
          own++;
          fixed += finding.fix() == null ? 0 : 1;
        } else {
          fail("Example " + i + " of '" + id + "' produced a finding of '" + finding.ruleId() + "': "
              + finding.message() + "\n" + example.code());
        }
      }
      if (example.compliant() && own > 0) {
        fail("Good example " + i + " of '" + id + "' produced " + own + " finding(s): " + describe(findings)
            + "\n" + example.code());
      }
      if (!example.compliant() && own == 0) {
        fail("Bad example " + i + " of '" + id + "' produced no finding.\n" + example.code());
      }
    }
    if (rule.meta().fixable() && fixed == 0) {
      fail("Rule '" + id + "' is marked fixable, but none of its bad examples got a fix.");
    }
    if (!rule.meta().fixable() && fixed > 0) {
      fail("Rule '" + id + "' offers fixes for its examples, so its metadata should be marked fixable.");
    }
  }

  /**
   * Asks a rule to validate option values, the way the configuration loader does.
   *
   * @param rule the rule under test
   * @param options option values keyed by option name
   * @return the problems the rule reports; empty if the values are acceptable
   */
  public static List<OptionProblem> problems(Rule rule, Map<String, Object> options) {
    return rule.validate(RuleOptions.of(rule.meta(), options));
  }

  /**
   * Reads a fixture file from {@code src/test/resources/fixtures/}.
   *
   * @param name the file name below the {@code fixtures} directory
   * @return the file content
   * @throws UncheckedIOException if the fixture is missing or unreadable
   */
  public static String fixture(String name) {
    try (InputStream in = RuleHarness.class.getResourceAsStream("/fixtures/" + name)) {
      if (in == null) {
        throw new IOException("Missing test fixture fixtures/" + name);
      }
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Returns the source text a finding covers.
   *
   * @param source the linted source
   * @param finding a finding reported for that source
   * @return the text from the finding's start offset to its end offset
   */
  public static String covered(String source, Finding finding) {
    return source.substring(finding.range().start(), finding.range().end());
  }

  /**
   * Returns a harness that configures the rule's options.
   *
   * @param values option values keyed by option name, as they would appear in {@code jlint.yml}
   * @return a changed copy of this harness
   */
  public RuleHarness options(Map<String, Object> values) {
    return new RuleHarness(rule, new LinkedHashMap<>(values), path, release, typed);
  }

  /**
   * Returns a harness that lints the source as a file with the given path, relative to the project root.
   *
   * @param relativePath for example {@code src/test/java/FooTest.java}; the file name should end in {@code .java}
   * @return a changed copy of this harness
   */
  public RuleHarness file(String relativePath) {
    return new RuleHarness(rule, options, relativePath, release, typed);
  }

  /**
   * Returns a harness that parses the source for a Java release.
   *
   * @param javaRelease the release, at least 8
   * @return a changed copy of this harness
   */
  public RuleHarness release(int javaRelease) {
    return new RuleHarness(rule, options, path, javaRelease, typed);
  }

  /**
   * Returns a harness that turns typed analysis on or off, whatever the tier of the rule.
   *
   * <p>Use {@code typed(true)} to run a syntax rule on attributed trees, where javac inserts the members it
   * generates, such as default constructors.
   *
   * @param on {@code true} to attribute the sources before the rule runs
   * @return a changed copy of this harness
   */
  public RuleHarness typed(boolean on) {
    return new RuleHarness(rule, options, path, release, on);
  }

  /**
   * Lints a source and returns every finding, including engine findings such as parse errors.
   *
   * @param source the complete source of one compilation unit
   * @return the findings in report order
   */
  public List<Finding> lint(String source) {
    List<Finding> out = new ArrayList<>();
    for (Located located : lintAll(Map.of(path, source))) {
      out.add(located.finding());
    }
    return out;
  }

  /**
   * Lints several files together and returns every finding, including engine findings such as parse errors.
   *
   * <p>All files are checked in one run, so a typed rule sees the types of the other files.
   *
   * @param sources the complete source of each file, keyed by its path relative to the project root, such as
   *     {@code pkg/A.java}
   * @return the findings in report order; use {@link Finding#file()} to tell the files apart
   */
  public List<Finding> lint(Map<String, String> sources) {
    List<Finding> out = new ArrayList<>();
    for (Located located : lintAll(sources)) {
      out.add(located.finding());
    }
    return out;
  }

  /**
   * Lints a source and checks the findings against the {@code // expect:} markers in it.
   *
   * @param source the complete source of one compilation unit, with markers
   */
  public void assertFindings(String source) {
    assertFindings(Map.of(path, source));
  }

  /**
   * Lints several files together and checks the findings against the {@code // expect:} markers in each of them.
   *
   * @param sources the complete source of each file with markers, keyed by its path relative to the project root
   * @see #assertFindings(String)
   */
  public void assertFindings(Map<String, String> sources) {
    List<Located> actual = new ArrayList<>(lintAll(sources));
    List<Expectation> expected = new ArrayList<>();
    for (Map.Entry<String, String> entry : sources.entrySet()) {
      expected.addAll(expectations(entry.getKey(), entry.getValue()));
    }
    String source = String.join("\n", sources.values());
    List<String> problems = new ArrayList<>();
    for (Expectation want : expected) {
      Located hit = null;
      for (Located located : actual) {
        Finding finding = located.finding();
        if (located.path().equals(want.path()) && finding.range().startLine() == want.line()
            && finding.ruleId().equals(want.id())
            && (want.text() == null || finding.message().contains(want.text()))) {
          hit = located;
          break;
        }
      }
      if (hit == null) {
        problems.add("Missing finding in " + want.path() + " on line " + want.line() + ": " + want.id()
            + (want.text() == null ? "" : " containing \"" + want.text() + "\""));
      } else {
        actual.remove(hit);
      }
    }
    for (Located located : actual) {
      Finding finding = located.finding();
      problems.add("Unexpected finding in " + located.path() + " on line " + finding.range().startLine() + ": "
          + finding.ruleId() + " - " + finding.message());
    }
    if (!problems.isEmpty()) {
      fail(String.join("\n", problems) + "\nin source:\n" + source);
    }
  }

  /**
   * Checks that a source produces no findings at all.
   *
   * @param source the complete source of one compilation unit
   */
  public void assertClean(String source) {
    assertClean(Map.of(path, source));
  }

  /**
   * Checks that several files linted together produce no findings at all.
   *
   * @param sources the complete source of each file, keyed by its path relative to the project root
   */
  public void assertClean(Map<String, String> sources) {
    List<Finding> findings = lint(sources);
    if (!findings.isEmpty()) {
      fail("Expected no findings but got " + describe(findings) + "\nin sources:\n"
          + String.join("\n", sources.values()));
    }
  }

  /**
   * Applies the rule's fixes until nothing changes and compares the result.
   *
   * <p>This goes through the engine's real fix loop, including its conflict handling and repeated passes.
   *
   * @param before the source with problems
   * @param after the expected source once all fixes are applied
   */
  public void assertFix(String before, String after) {
    assertEquals(after, fix(before));
  }

  /**
   * Applies the rule's fixes until nothing changes and returns the result.
   *
   * @param source the source to fix
   * @return the fixed source, equal to the input when nothing is fixable
   */
  public String fix(String source) {
    Path dir = tempDir();
    try {
      Path file = write(dir, path, source);
      linter(dir).fix(request(dir, List.of(file)), 10, false);
      return Files.readString(file, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } finally {
      delete(dir);
    }
  }

  /**
   * Lints several files together and returns the notes the run produced.
   *
   * <p>Notes are remarks about the whole run, such as {@code RuleContext.note(...)}.
   *
   * @param sources the complete source of each file, keyed by its path relative to the project root
   * @return the notes in report order, each distinct message once
   */
  public List<String> notes(Map<String, String> sources) {
    Path dir = tempDir();
    try {
      List<Path> files = new ArrayList<>();
      for (Map.Entry<String, String> entry : sources.entrySet()) {
        files.add(write(dir, entry.getKey(), entry.getValue()));
      }
      return linter(dir).lint(request(dir, files)).notes();
    } finally {
      delete(dir);
    }
  }

  private List<Located> lintAll(Map<String, String> sources) {
    Path dir = tempDir();
    try {
      List<Path> files = new ArrayList<>();
      for (Map.Entry<String, String> entry : sources.entrySet()) {
        files.add(write(dir, entry.getKey(), entry.getValue()));
      }
      List<Located> out = new ArrayList<>();
      for (Finding finding : linter(dir).lint(request(dir, files)).findings()) {
        out.add(new Located(dir.relativize(finding.file()).toString().replace('\\', '/'), finding));
      }
      return out;
    } finally {
      delete(dir);
    }
  }

  private Linter linter(Path dir) {
    RuleRegistry registry = RuleRegistry.of(List.of(new EngineRuleProvider(), new RuleProvider() {
      @Override
      public String id() {
        return "harness";
      }

      @Override
      public List<Rule> rules() {
        return typed && rule.meta().tier() != Tier.TYPED ? List.of(rule, new TypedProbe()) : List.of(rule);
      }
    }));
    Map<String, Object> entry = new LinkedHashMap<>();
    entry.put("level", "warn");
    entry.putAll(options);
    Map<String, Object> rules = new LinkedHashMap<>();
    for (String id : EngineRules.IDS) {
      rules.put(id, EngineRules.defaultLevel(id).id());
    }
    rules.put(rule.meta().id(), entry);
    if (typed && rule.meta().tier() != Tier.TYPED) {
      rules.put(TypedProbe.ID, "warn");
    }
    Map<String, Object> yaml = Map.of("extends", List.of(), "java", release, "rules", rules);
    JlintConfig config;
    try {
      config = new ConfigLoader(registry).parse(Json.write(yaml), dir, "harness.yml");
    } catch (ConfigException e) {
      throw new IllegalStateException(e.getMessage(), e);
    }
    return new Linter(registry, config, ProseExtractor::extract);
  }

  private LintRequest request(Path dir, List<Path> files) {
    return LintRequest.builder().baseDirectory(dir).files(files).typed(typed).build();
  }

  private static Path write(Path dir, String relativePath, String source) {
    try {
      Path file = dir.resolve(relativePath);
      Files.createDirectories(file.getParent());
      Files.writeString(file, source, StandardCharsets.UTF_8);
      return file;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static Path tempDir() {
    try {
      return Files.createTempDirectory("jlint-rule-test").toRealPath();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void delete(Path dir) {
    try (Stream<Path> walk = Files.walk(dir)) {
      walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static List<Expectation> expectations(String path, String source) {
    List<Expectation> out = new ArrayList<>();
    String[] lines = source.split("\n", -1);
    for (int i = 0; i < lines.length; i++) {
      Matcher m = MARKER.matcher(lines[i]);
      while (m.find()) {
        String text = m.group(2) == null ? null : m.group(2).replace("\\\"", "\"");
        out.add(new Expectation(path, i + 1, m.group(1), text));
      }
    }
    return out;
  }

  private static String describe(List<Finding> findings) {
    List<String> parts = new ArrayList<>();
    for (Finding finding : findings) {
      parts.add(finding.ruleId() + "@" + finding.range().startLine() + ":" + finding.range().startColumn() + " "
          + finding.message());
    }
    return parts.toString();
  }

  private static final class TypedProbe implements Rule {

    static final String ID = "harness/typed-probe";

    private static final RuleMeta META = RuleMeta.builder(ID)
        .category(Category.STYLE)
        .tier(Tier.TYPED)
        .level(Level.WARN)
        .summary("Does nothing; it only makes the engine attribute the sources.")
        .description("A typed rule that never reports, so a syntax rule can be tested on attributed trees.")
        .build();

    @Override
    public RuleMeta meta() {
      return META;
    }

    @Override
    public @Nullable FileCheck start(RuleContext ctx) {
      return null;
    }
  }

  private record Expectation(String path, int line, String id, @Nullable String text) {}

  private record Located(String path, Finding finding) {}
}

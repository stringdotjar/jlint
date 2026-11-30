/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.typed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NullabilityAnnotationsRuleTest {

  private static final String ANNOTATIONS = """
      @interface Nullable {}

      @java.lang.annotation.Target(java.lang.annotation.ElementType.TYPE_USE)
      @interface NonNull {}

      @interface NullMarked {}

      """;

  private final RuleHarness harness = RuleHarness.of(new NullabilityAnnotationsRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new NullabilityAnnotationsRule());
  }

  @Test
  void parametersAndReturnsOfPublicApiNeedAnAnnotation() {
    harness.assertFindings(ANNOTATIONS + """
        public class Test {

          public Test(String name, @Nullable String other) {} // expect: nullability-annotations "'name'"

          public String plain(String a, @Nullable String b, @NonNull String c) { // expect: nullability-annotations "return" // expect: nullability-annotations "'a'"
            return a;
          }

          public @Nullable String maybe() {
            return null;
          }

          public @NonNull String sure() {
            return "";
          }

          public int count(long n, boolean b) {
            return 0;
          }

          public void nothing() {}

          public <T> T generic(@Nullable T value) { // expect: nullability-annotations "return"
            return value;
          }
        }
        """);
  }

  @Test
  void typeUseAnnotationsOnArraysAndQualifiedTypesCount() {
    harness.assertClean(ANNOTATIONS + """
        public class Test {

          public @NonNull String[] names(@NonNull String[] in) {
            return in;
          }

          public java.util.@NonNull List<String> list(java.util.@NonNull List<String> in) {
            return in;
          }
        }
        """);
  }

  private static final String MEMBERS = """
      public class Test {
        public String pub() { return ""; }
        protected String prot() { return ""; }
        String pack() { return ""; }
        private String priv() { return ""; }

        static class Hidden {
          public String inner() { return ""; }
        }

        public static class Visible {
          public String inner() { return ""; }
        }

        public interface Api {
          String get();
        }

        void local() {
          Object o = new Object() {
            public String toString() { return ""; }
          };
        }
      }

      class Internal {
        public String hidden() { return ""; }
      }
      """;

  private static List<Integer> lines(List<Finding> findings) {
    return findings.stream().map(f -> f.range().startLine()).sorted().toList();
  }

  @Test
  void publicScopeCoversPublicAndProtectedMembersOfPublicTypes() {
    assertEquals(List.of(2, 3, 12, 16), lines(harness.lint(MEMBERS)));
  }

  @Test
  void packageScopeAlsoCoversPackagePrivateMembers() {
    assertEquals(List.of(2, 3, 4, 8, 12, 16, 27), lines(harness.options(Map.of("scope", "package")).lint(MEMBERS)));
  }

  @Test
  void allScopeCoversPrivateMembersButNeverLocalClasses() {
    assertEquals(List.of(2, 3, 4, 5, 8, 12, 16, 27), lines(harness.options(Map.of("scope", "all")).lint(MEMBERS)));
  }

  @Test
  void requireOnPicksParametersReturnsOrBoth() {
    String source = "public class Test {\n  public String f(String a) { return a; }\n}\n";
    assertEquals(2, harness.lint(source).size());
    List<Finding> params = harness.options(Map.of("require-on", List.of("parameters"))).lint(source);
    assertEquals(1, params.size());
    assertTrue(params.getFirst().message().contains("parameter 'a'"));
    List<Finding> returns = harness.options(Map.of("require-on", List.of("returns"))).lint(source);
    assertEquals(1, returns.size());
    assertTrue(returns.getFirst().message().contains("return value"));
    assertEquals(0, harness.options(Map.of("require-on", List.of())).lint(source).size());
  }

  @Test
  void overridesAreSkippedUnlessTheOptionSaysOtherwise() {
    String source = """
        public class Test {
          @Override
          public String toString() { return ""; }

          @Override
          public boolean equals(Object o) { return true; }
        }
        """;
    harness.assertClean(source);
    assertEquals(2, harness.options(Map.of("skip-overrides", false)).lint(source).size());
  }

  @Test
  void annotationNamesCanBeQualifiedOrCustom() {
    harness.options(Map.of("annotations", List.of("Maybe"))).assertFindings("""
        @interface Maybe {}
        @interface Nullable {}
        public class Test {
          public @Maybe String a() { return null; }
          public @Nullable String b() { return null; } // expect: nullability-annotations
        }
        """);
    harness.options(Map.of("annotations", List.of("Test.Marked"))).assertClean(
        "public class Test {\n  @interface Marked {}\n  public @Marked String a(@Marked String s) { return s; }\n}\n");
  }

  @Test
  void markerAnnotationsOnTypesSatisfyTheRule() {
    harness.assertFindings(ANNOTATIONS + """
        @NullMarked
        public class Test {

          public String a(String s) { return s; }

          public static class Nested {
            public String b(String s) { return s; }
          }
        }
        """);
    harness.assertFindings(ANNOTATIONS + """
        public class Test {

          @NullMarked
          public static class Marked {
            public String a(String s) { return s; }
          }

          public String b(String s) { return s; } // expect: nullability-annotations // expect: nullability-annotations
        }
        """);
  }

  @Test
  void markerAnnotationsOnThePackageSatisfyTheRule() {
    harness.assertClean(Map.of(
        "p/package-info.java", "@NullMarked\npackage p;\n",
        "p/NullMarked.java", "package p;\npublic @interface NullMarked {}\n",
        "p/A.java", "package p;\npublic class A {\n  public String a(String s) { return s; }\n}\n"));
    harness.assertFindings(Map.of(
        "q/NullMarked.java", "package q;\npublic @interface NullMarked {}\n",
        "q/B.java", "package q;\npublic class B {\n  public String a() { return \"\"; } // expect: nullability-annotations\n}\n"));
  }

  @Test
  void markerAnnotationNamesAreConfigurable() {
    String source = "@interface Marked {}\n@Marked\npublic class Test {\n  public String a() { return \"\"; }\n}\n";
    assertEquals(1, harness.lint(source).size());
    assertEquals(0, harness.options(Map.of("marker-annotations", List.of("Marked"))).lint(source).size());
    assertEquals(1, harness.options(Map.of("marker-annotations", List.of())).lint(
        source.replace("@Marked\n", "")).size());
  }

  @Test
  void generatedMembersAreSkipped() {
    harness.assertClean("public record Test(String name) {}\n");
    harness.assertClean("public enum Test { ONE, TWO }\n");
    harness.assertClean("public class Test {}\n");
  }
}

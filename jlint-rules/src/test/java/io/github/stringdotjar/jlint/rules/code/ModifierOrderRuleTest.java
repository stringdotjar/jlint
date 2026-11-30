/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModifierOrderRuleTest {

  private final RuleHarness harness = RuleHarness.of(new ModifierOrderRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new ModifierOrderRule());
  }

  @Test
  void acceptsTheJlsOrder() {
    harness.assertClean("""
        public abstract class A {
          public static final int X = 1;
          protected transient volatile int y;
          private static synchronized native void f();
          public abstract void g();
          abstract static class B {}
          sealed interface S permits R {}
          non-sealed class N {}
          record R() implements S {}
          interface I {
            public default void h() {}
            private static void k() {}
          }
        }
        """);
  }

  @Test
  void reportsAndFixesOutOfOrderModifiers() {
    String before = """
        class A {
          final static int X = 1; // expect: modifier-order "'static' should come before 'final'"
          static public void f() {} // expect: modifier-order "'public' should come before 'static'"
        }
        """;
    harness.assertFindings(before);
    harness.assertFix(before, """
        class A {
          static final int X = 1; // expect: modifier-order "'static' should come before 'final'"
          public static void f() {} // expect: modifier-order "'public' should come before 'static'"
        }
        """);
  }

  @Test
  void reportsTheFirstOffendingTokenOnce() {
    String source = "class A {\n  final static private int X = 1;\n}\n";
    List<Finding> findings = harness.lint(source);
    assertEquals(1, findings.size());
    assertEquals("static", RuleHarness.covered(source, findings.getFirst()));
    assertEquals("class A {\n  private static final int X = 1;\n}\n", harness.fix(source));
  }

  @Test
  void checksEveryKindOfDeclaration() {
    harness.assertFindings("""
        final public class A { // expect: modifier-order
          void f() {
            final @Deprecated long x = 1L;
          }
          void g(final @Deprecated int p, @Deprecated final int q) {}
          final static class C {} // expect: modifier-order
        }
        static public class B {} // expect: modifier-order
        """);
  }

  @Test
  void nonSealedAndInterfaces() {
    harness.assertFindings("""
        sealed interface S permits N {}
        non-sealed abstract class N implements S {} // expect: modifier-order "'abstract' should come before"
        """);
    harness.assertFindings("""
        interface I {
          static public void f() {} // expect: modifier-order
          default public void g() {} // expect: modifier-order
          public default void h() {}
        }
        """);
  }

  @Test
  void annotationsMustComeFirst() {
    String before = """
        class A {
          public @Deprecated static void f() {} // expect: modifier-order "Annotation '@Deprecated'"
          static @SuppressWarnings("unchecked") final int X = 1; // expect: modifier-order
        }
        """;
    harness.assertFindings(before);
    harness.assertFix(before, """
        class A {
          @Deprecated public static void f() {} // expect: modifier-order "Annotation '@Deprecated'"
          @SuppressWarnings("unchecked") static final int X = 1; // expect: modifier-order
        }
        """);
  }

  @Test
  void trailingAnnotationsAreAllowedByDefault() {
    String source = """
        class A {
          public @Deprecated String f() { return ""; }
          private static final @Deprecated Object X = null;
        }
        """;
    harness.assertClean(source);
    RuleHarness strict = harness.options(Map.of("allow-trailing-annotations", false));
    strict.assertFindings("""
        class A {
          public @Deprecated String f() { return ""; } // expect: modifier-order
          private static final @Deprecated Object X = null; // expect: modifier-order
        }
        """);
    assertEquals("""
        class A {
          @Deprecated public String f() { return ""; }
          @Deprecated private static final Object X = null;
        }
        """, strict.fix(source));
  }

  @Test
  void annotationsKeepTheirLayoutWhenFixed() {
    String before = "class A {\n  @Deprecated\n  final\n  static\n  int x;\n}\n";
    assertEquals("class A {\n  @Deprecated\n  static\n  final\n  int x;\n}\n", harness.fix(before));
  }

  @Test
  void annotationArgumentsDoNotConfuseTheScanner() {
    harness.assertFindings("""
        class A {
          @SuppressWarnings({"a)", "b("}) // a comment ) (
          public static void f() {}

          @SuppressWarnings(/* ) */ "x") final static int Y = 1; // expect: modifier-order
          @java.lang.Deprecated(since = "\\"1\\"", forRemoval = false) public void g() {}
        }
        """);
  }

  @Test
  void customOrderAndUnlistedModifiers() {
    RuleHarness custom = harness.options(Map.of("order", List.of("static", "public")));
    custom.assertFindings("""
        class A {
          public static final int X = 1; // expect: modifier-order
          static public final int Y = 1;
          final public int z = 1;
        }
        """);
    RuleHarness annotated = harness.options(Map.of("annotations-first", false,
        "order", List.of("public", "annotations", "static")));
    annotated.assertFindings("""
        class A {
          public @Deprecated static int a;
          @Deprecated public static int b; // expect: modifier-order
          static public @Deprecated int c; // expect: modifier-order
          static @Deprecated int d; // expect: modifier-order
        }
        """);
    RuleHarness ignoring = harness.options(Map.of("annotations-first", false, "order", List.of("public", "static")));
    ignoring.assertClean("class A { static @Deprecated int a; @Deprecated public static int b; }");
  }

  @Test
  void invalidOrderOptionsFail() {
    RuleHarness bad = harness.options(Map.of("order", List.of("public", "bogus")));
    assertEquals(1, bad.lint("class A { public int x; }").stream()
        .filter(f -> f.ruleId().equals("jlint/rule-crash")).count());
    RuleHarness twice = harness.options(Map.of("order", List.of("public", "public")));
    assertEquals(1, twice.lint("class A { public int x; }").stream()
        .filter(f -> f.ruleId().equals("jlint/rule-crash")).count());
    assertThrows(IllegalStateException.class, () -> harness.options(Map.of("order", "public")).lint("class A {}"));
  }

  @Test
  void modernSyntaxIsHandled() {
    harness.assertFindings("""
        package demo;

        import java.util.function.Function;

        /// A markdown doc comment: public static final is just text here.
        public sealed interface Shape permits Circle, Square {}

        record Circle(@Deprecated double radius) implements Shape {
          static final int SIDES = 0;
          Circle {
            if (radius < 0) { throw new IllegalArgumentException(); }
          }
        }

        record Square(int side) implements Shape {
          final static int SIDES = 4; // expect: modifier-order
        }

        enum Color {
          @Deprecated RED, GREEN { void f() {} };
          static final Color DEFAULT = RED;
          void f() {}
        }

        class Uses {
          String text = \"""
              public static final
              \""";

          int run(Object o, Function<Integer, Integer> fn) {
            final var local = 1;
            return switch (o) {
              case Integer i when i > 0 -> i + local;
              case String _ -> 0;
              default -> fn.apply(1);
            };
          }
        }
        """);
  }

  @Test
  void javaFilesWithParseErrorsAreReportedByTheEngine() {
    List<Finding> findings = harness.lint("class A { final static int }");
    assertEquals("jlint/parse-error", findings.getFirst().ruleId());
  }
}

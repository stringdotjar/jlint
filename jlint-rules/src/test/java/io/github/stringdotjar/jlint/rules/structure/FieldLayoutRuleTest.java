/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FieldLayoutRuleTest {

  private final RuleHarness harness = RuleHarness.of(new FieldLayoutRule());

  private static long crashes(List<Finding> findings) {
    return findings.stream().filter(f -> f.ruleId().equals("jlint/rule-crash")).count();
  }

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new FieldLayoutRule());
  }

  @Test
  void acceptsTheDefaultOrder() {
    harness.assertClean("""
        class A {
          public static final long LIMIT = 1L;
          private static int count;
          static char c;
          private static boolean on;
          public double d;
          long l;
          protected int i;
          String s;
          int[] arrays;
          private float f;
          short sh;
          private char ch;
          byte b;
          private boolean flag;
        }
        """);
  }

  @Test
  void staticComesFirstThenTierThenAccess() {
    harness.assertFindings("""
        class A {
          private int a;
          static int b; // expect: field-layout "'b' should come before field 'a'"
        }
        """);
    harness.assertFindings("""
        class A {
          int a;
          long b; // expect: field-layout "'b' should come before field 'a'"
        }
        """);
    harness.assertFindings("""
        class A {
          private long a;
          public long b; // expect: field-layout
        }
        """);
    harness.assertClean("class A { public long a; private long b; int c; }");
  }

  @Test
  void reportsOnlyTheFirstOutOfPlaceField() {
    List<Finding> findings = harness.lint("class A { boolean a; short b; int c; long d; }");
    assertEquals(1, findings.size());
    assertEquals("Field 'b' should come before field 'a'.", findings.getFirst().message());
  }

  @Test
  void fixKeepsCommentsAndAnnotations() {
    String before = """
        class A {

          // the flag
          boolean flag; // trailing

          /** The id. */
          @Deprecated
          private int id = 1;

          /* block */
          public long born;
        }
        """;
    String after = """
        class A {

          /* block */
          public long born;

          /** The id. */
          @Deprecated
          private int id = 1;

          // the flag
          boolean flag; // trailing
        }
        """;
    harness.assertFix(before, after);
  }

  @Test
  void fixLeavesMethodsAndBlankLinesInTheirSlots() {
    harness.assertFix("""
        class A {
          boolean on;

          void run() {}

          long time;
        }
        """, """
        class A {
          long time;

          void run() {}

          boolean on;
        }
        """);
  }

  @Test
  void fixIsStableForEqualKeys() {
    harness.assertFix("class A { int b; long x; int a; long y; }", "class A { long x; long y; int b; int a; }");
  }

  @Test
  void multipleDeclaratorsMoveTogether() {
    harness.assertFix("class A { int a, b; long c; }", "class A { long c; int a, b; }");
  }

  @Test
  void forwardReferenceBlocksTheFix() {
    String source = """
        class A {
          static int base = 1;
          static long total = base + 2L; // expect: field-layout
        }
        """;
    harness.assertFindings(source);
    assertEquals(source, harness.fix(source));
    String clean = "class A { int a = 1; long b = 2; }";
    assertEquals("class A { long b = 2; int a = 1; }", harness.fix(clean));
  }

  @Test
  void initializerBlockBetweenFieldsBlocksTheFix() {
    String source = "class A { int a; static { } long b; }";
    assertEquals(source, harness.fix(source));
    assertEquals(1, harness.lint(source).size());
  }

  @Test
  void enumConstantsAndRecordComponentsAreIgnored() {
    harness.assertClean("""
        enum E {
          ONE, TWO { void f() {} };
          static final long X = 1;
          int y;
        }
        record R(boolean a, long b) {
          static final int Z = 1;
        }
        """);
  }

  @Test
  void interfaceFieldsAreStaticAndPublic() {
    harness.assertFindings("""
        interface I {
          int A = 1;
          long B = 2L; // expect: field-layout
        }
        """);
  }

  @Test
  void nestedTypesAreCheckedSeparately() {
    harness.assertFindings("""
        class Outer {
          long a;
          class Inner {
            boolean x;
            long y; // expect: field-layout
          }
          sealed interface S permits R {}
          record R(int v) implements S {
            static boolean b;
            static long c; // expect: field-layout
          }
        }
        """);
  }

  @Test
  void customOptions() {
    RuleHarness custom = harness.options(Map.of("sort-by", List.of("access", "final"),
        "modifier-order", List.of("private", "public")));
    custom.assertFindings("""
        class A {
          public int a;
          private int b; // expect: field-layout
        }
        """);
    custom.assertFindings("""
        class A {
          private int a;
          private final int b = 1; // expect: field-layout
        }
        """);
    custom.assertClean("class A { private final int a = 1; private int b; public int c; protected int d; }");
    RuleHarness tiers = harness.options(Map.of("tiers", List.of("boolean", "int, long"), "sort-by", List.of("tier")));
    tiers.assertFindings("""
        class A {
          int a;
          boolean b; // expect: field-layout
        }
        """);
    tiers.assertClean("class A { boolean a; int b; long c; String s; double d; }");
  }

  @Test
  void invalidOptionsFail() {
    assertEquals(1, crashes(harness.options(Map.of("tiers", List.of("long", "string"))).lint("class A {}")));
    assertEquals(1, crashes(harness.options(Map.of("tiers", List.of("long", "int, long"))).lint("class A {}")));
    assertEquals(1, crashes(harness.options(Map.of("modifier-order", List.of("open"))).lint("class A {}")));
    assertEquals(1, crashes(harness.options(Map.of("modifier-order", List.of("public", "public"))).lint("class A {}")));
    assertEquals(1, crashes(harness.options(Map.of("sort-by", List.of("size"))).lint("class A {}")));
    assertEquals(1, crashes(harness.options(Map.of("sort-by", List.of("tier", "tier"))).lint("class A {}")));
  }
}

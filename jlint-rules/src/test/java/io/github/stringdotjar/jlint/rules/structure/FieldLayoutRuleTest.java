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

  private static final String SPLIT = """
      class A {
        public static final long A = 1L;
        public static final int B = 2;
        public static String c = "x";
        public static char d = 'v';
        protected static double e = 1.0;
        static final double F = 1.0;
        static final float G = 9.8f;
        private static Object h = new Object();
        private static byte i = 1;

        public final long j;
        private double k;
        public int l;
        protected float m;
        private String n;
        public short o;
        private char p;
        public boolean q;
        private byte r;
      }
      """;

  private static final Map<String, Object> SPLIT_OPTIONS =
      Map.of("static-sort-by", List.of("access", "tier"), "instance-sort-by", List.of("tier", "access"));

  @Test
  void staticAndInstanceGroupsUseTheirOwnKeys() {
    RuleHarness split = harness.options(SPLIT_OPTIONS);
    split.assertClean(SPLIT);
    assertEquals(1, harness.lint(SPLIT).size());
  }

  @Test
  void splitOrderIsFixedToTheExample() {
    RuleHarness split = harness.options(SPLIT_OPTIONS);
    String misordered = """
        class A {
          private static byte i = 1;
          public static char d = 'v';
          static final float G = 9.8f;
          public static final int B = 2;
          private static Object h = new Object();
          public static String c = "x";
          protected static double e = 1.0;
          public static final long A = 1L;
          static final double F = 1.0;

          private byte r;
          public short o;
          private char p;
          protected float m;
          public boolean q;
          private String n;
          public int l;
          private double k;
          public final long j;
        }
        """;
    assertEquals(1, split.lint(misordered).size());
    assertEquals(SPLIT, split.fix(misordered));
  }

  @Test
  void groupKeysOnlyOverrideTheirOwnGroup() {
    RuleHarness onlyStatic = harness.options(Map.of("static-sort-by", List.of("access", "tier")));
    onlyStatic.assertClean("class A { public static byte a; private static int b; private long d; int c; }");
    onlyStatic.assertFindings("""
        class A {
          int c;
          private long d; // expect: field-layout
        }
        """);
    RuleHarness onlyInstance = harness.options(Map.of("instance-sort-by", List.of("access", "tier")));
    onlyInstance.assertClean("class A { private static long a; static int b; public byte c; private long d; }");
  }

  @Test
  void keysBeforeStaticApplyToBothGroups() {
    RuleHarness tierFirst = harness.options(Map.of("sort-by", List.of("tier", "static"),
        "static-sort-by", List.of("access")));
    tierFirst.assertClean("class A { static long a; long b; private static int c; int d; }");
    tierFirst.assertFindings("""
        class A {
          int a;
          static int b; // expect: field-layout
        }
        """);
  }

  @Test
  void invalidGroupOptionsFail() {
    assertEquals(1, crashes(harness.options(Map.of("static-sort-by", List.of("static"))).lint("class A {}")));
    assertEquals(1, crashes(harness.options(Map.of("instance-sort-by", List.of("static"))).lint("class A {}")));
    assertEquals(1, crashes(harness.options(Map.of("static-sort-by", List.of("size"))).lint("class A {}")));
    assertEquals(1, crashes(harness.options(Map.of("instance-sort-by", List.of("tier", "tier"))).lint("class A {}")));
    Map<String, Object> noStatic = Map.of("sort-by", List.of("tier"), "static-sort-by", List.of("access"));
    assertEquals(1, crashes(harness.options(noStatic).lint("class A {}")));
    noStatic = Map.of("sort-by", List.of("tier"), "instance-sort-by", List.of("access"));
    assertEquals(1, crashes(harness.options(noStatic).lint("class A {}")));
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

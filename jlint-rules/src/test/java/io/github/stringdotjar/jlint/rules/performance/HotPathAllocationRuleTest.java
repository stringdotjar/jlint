/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.performance;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HotPathAllocationRuleTest {

  private final RuleHarness harness = RuleHarness.of(new HotPathAllocationRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new HotPathAllocationRule());
  }

  @Test
  void newInsideEveryKindOfLoop() {
    harness.assertFindings("""
        class A {
          void f(int[] xs, Iterable<String> names) {
            for (int i = 0; i < xs.length; i++) {
              Object o = new Object(); // expect: hot-path-allocation "new Object"
            }
            for (String n : names) {
              int[] a = new int[3]; // expect: hot-path-allocation "Array creation"
              int[] b = {1, 2}; // expect: hot-path-allocation
            }
            while (xs.length > 0) {
              Object o = new Object(); // expect: hot-path-allocation "(loop)"
            }
            do {
              Object o = new Object(); // expect: hot-path-allocation
            } while (xs.length > 5);
            Object cold = new Object();
          }
        }
        """);
  }

  @Test
  void loopHeadersFollowTheRuleOfOnce() {
    harness.assertFindings("""
        class A {
          void f(java.util.List<String> names) {
            for (Object o = new Object(); o != null; o = new Object()) { // expect: hot-path-allocation
              break;
            }
            for (String n : new java.util.ArrayList<String>()) {
            }
            for (int i = 0; i < new int[1].length; i++) { // expect: hot-path-allocation
            }
          }
        }
        """);
  }

  @Test
  void hotMethodsByNameAndAnnotation() {
    String source = """
        class A {
          @HotPath
          void a() {
            Object x = new Object(); // expect: hot-path-allocation "method 'a'"
          }
          void update() {
            Object x = new Object(); // expect: hot-path-allocation "method 'update'"
            Runnable r = new Runnable() { // expect: hot-path-allocation
              public void run() {
                Object y = new Object(); // expect: hot-path-allocation
              }
            };
          }
          @other.Marker
          void c() {
            Object x = new Object();
          }
          void cold() {
            Object x = new Object();
            Runnable r = () -> {
              Object y = new Object();
            };
          }
        }
        @interface HotPath {}
        """;
    harness.options(Map.of("methods", List.of("update"), "annotations", List.of("@HotPath", "Marker")))
        .assertFindings(source.replace("@other.Marker\n  void c() {\n    Object x = new Object();",
            "@other.Marker\n  void c() {\n    Object x = new Object(); // expect: hot-path-allocation"));
    harness.assertFindings("""
        class A {
          void update() {
            Object x = new Object();
          }
        }
        """);
  }

  @Test
  void lambdasDeclaredInColdCodeAreCold() {
    harness.assertFindings("""
        class A {
          Runnable field = () -> {
            Object y = new Object();
          };
          void f(int n) {
            Runnable r = () -> {
              Object y = new Object();
              for (int i = 0; i < n; i++) {
                Object z = new Object(); // expect: hot-path-allocation
              }
            };
            for (int i = 0; i < n; i++) {
              Runnable inner = () -> new Object(); // expect: hot-path-allocation
            }
          }
        }
        """);
  }

  @Test
  void throwIsAllowedByDefault() {
    String source = """
        class A {
          void f(int n) {
            for (int i = 0; i < n; i++) {
              if (i < 0) {
                throw new IllegalStateException("bad " + i);
              }
            }
          }
        }
        """;
    harness.assertClean(source);
    harness.options(Map.of("allow-in-throw", false)).assertFindings("""
        class A {
          void f(int n) {
            for (int i = 0; i < n; i++) {
              throw new IllegalStateException("bad " + i); // expect: hot-path-allocation // expect: hot-path-allocation
            }
          }
        }
        """);
  }

  @Test
  void capturingLambdas() {
    harness.assertFindings("""
        import java.util.function.Supplier;

        class A {
          int count;
          static int total;

          int get() {
            return count;
          }

          void f(int n, int[] data) {
            int local = 1;
            for (int i = 0; i < n; i++) {
              Supplier<Integer> a = () -> local; // expect: hot-path-allocation "Capturing lambda"
              Supplier<Integer> b = () -> n + 1; // expect: hot-path-allocation
              Supplier<Integer> c = () -> count; // expect: hot-path-allocation
              Supplier<Integer> d = () -> get(); // expect: hot-path-allocation
              Supplier<Integer> e = () -> this.count; // expect: hot-path-allocation
              Supplier<Integer> g = () -> total;
              Supplier<Integer> h = () -> 42;
              java.util.function.IntUnaryOperator k = x -> x + 1;
              java.util.function.IntUnaryOperator m = x -> { int y = x; return y + local; }; // expect: hot-path-allocation
              java.util.function.IntUnaryOperator p = x -> { int y = x; return y; };
              Runnable r1 = this::get; // expect: hot-path-allocation "method reference"
              Supplier<Integer> r2 = () -> 1;
              java.util.function.Function<Object, String> r3 = String::valueOf;
              Supplier<String> r4 = Integer.valueOf(1)::toString; // expect: hot-path-allocation
              Supplier<Integer> r5 = data::hashCode; // expect: hot-path-allocation
              Supplier<Integer> r6 = A.class::hashCode;
              Supplier<Object> r7 = ArrayList::new;
            }
          }
        }
        """);
  }

  @Test
  void stringConcatenation() {
    harness.assertFindings("""
        class A {
          void f(String[] names, int n) {
            String acc = "";
            for (int i = 0; i < n; i++) {
              String a = "x" + i; // expect: hot-path-allocation "String concatenation"
              String b = i + "x" + n; // expect: hot-path-allocation
              String c = "a" + "b";
              String d = i + n;
              String e = "x" + (i + "y"); // expect: hot-path-allocation // expect: hot-path-allocation
              acc += names[i]; // expect: hot-path-allocation "+="
              acc += "z"; // expect: hot-path-allocation
              n += 2;
              Object o = names; o += "q"; // expect: hot-path-allocation
            }
          }
        }
        """);
  }

  @Test
  void boxing() {
    harness.assertFindings("""
        class A {
          void f(int n) {
            for (int i = 0; i < n; i++) {
              Integer a = 5; // expect: hot-path-allocation "Boxing"
              Long b = 5L + i; // expect: hot-path-allocation
              Boolean c = i > 3; // expect: hot-path-allocation
              Character d = (char) i; // expect: hot-path-allocation
              Integer e = null;
              Integer f = Integer.valueOf(i);
              int g = 5;
              a = 7; // expect: hot-path-allocation
              a++; // expect: hot-path-allocation
              --a; // expect: hot-path-allocation
              a += 2; // expect: hot-path-allocation
              g += 2;
              g++;
              a = f;
              String s = "t";
              Object o = (Object) a;
            }
          }
        }
        """);
  }

  @Test
  void checksCanBeSelected() {
    String source = """
        class A {
          void f(int n) {
            for (int i = 0; i < n; i++) {
              Object o = new Object();
              String s = "x" + i;
              Runnable r = () -> n;
            }
          }
        }
        """;
    assertEquals(3, harness.lint(source).size());
    assertEquals(1, harness.options(Map.of("checks", List.of("new"))).lint(source).size());
    assertEquals(1, harness.options(Map.of("checks", List.of("string-concat"))).lint(source).size());
    assertEquals(1, harness.options(Map.of("checks", List.of("capturing-lambda"))).lint(source).size());
    assertEquals(0, harness.options(Map.of("checks", List.of("varargs", "boxing"))).lint(source).size());
    assertEquals("jlint/rule-crash",
        harness.options(Map.of("checks", List.of("bogus"))).lint(source).getFirst().ruleId());
  }

  @Test
  void modernSyntax() {
    harness.assertFindings("""
        sealed interface S permits R {}
        record R(int a) implements S {
          R {
            for (int i = 0; i < a; i++) {
              Object o = new Object(); // expect: hot-path-allocation
            }
          }
          static int f(Object o) {
            int total = 0;
            for (int i = 0; i < 3; i++) {
              total += switch (o) {
                case Integer n when n > 0 -> new int[1].length; // expect: hot-path-allocation
                case String _ -> 0;
                default -> 1;
              };
            }
            return total;
          }
        }
        enum E {
          ONE { void f() { for (;;) { Object o = new Object(); } } }; // expect: hot-path-allocation
          void g() {}
        }
        """);
  }
}

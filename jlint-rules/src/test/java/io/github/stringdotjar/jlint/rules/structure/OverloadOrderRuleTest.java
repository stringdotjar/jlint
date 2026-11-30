/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import org.junit.jupiter.api.Test;

class OverloadOrderRuleTest {

  private final RuleHarness harness = RuleHarness.of(new OverloadOrderRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new OverloadOrderRule());
  }

  @Test
  void acceptsOrderedAdjacentOverloads() {
    harness.assertClean("""
        class A {
          A() {}
          A(int a) {}
          A(int a, int b) {}
          void f() {}
          void f(int a) {}
          void f(String a) {}
          void f(int a, String b) {}
          void g(int... rest) {}
          static void h() {}
        }
        """);
  }

  @Test
  void reportsOverloadsInTheWrongOrder() {
    harness.assertFindings("""
        class A {
          void f(int a, int b) {}
          void f(int a) {} // expect: overload-order "with 1 parameter should come before the one with 2"
          void f() {} // expect: overload-order "with 0 parameters"
        }
        """);
    harness.assertFindings("""
        class A {
          A(int a, int b) {}
          A(int a) {} // expect: overload-order "constructor"
        }
        """);
  }

  @Test
  void reportsSeparatedOverloads() {
    harness.assertFindings("""
        class A {
          void f() {}
          int x;
          void f(int a) {} // expect: overload-order "next to each other"
          A() {}
          void g() {}
          A(int a) {} // expect: overload-order "Overloads of constructor"
        }
        """);
  }

  @Test
  void worksInEnumsRecordsAndInterfaces() {
    harness.assertFindings("""
        enum E {
          ONE;
          void f(int a) {}
          void f() {} // expect: overload-order
        }
        record R(int a) {
          R(int a, int b) { this(a); }
          R() { this(0); } // expect: overload-order
        }
        interface I {
          void f(int a);
          default void f() {} // expect: overload-order
        }
        """);
  }

  @Test
  void implicitConstructorsAreIgnoredInTypedMode() {
    RuleHarness.of(new OverloadOrderRule()).typed(true).assertClean("""
        class A {
          void run() {}
          void run(int x) {}
        }
        """);
  }
}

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

class MemberOrderRuleTest {

  private final RuleHarness harness = RuleHarness.of(new MemberOrderRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new MemberOrderRule());
  }

  @Test
  void acceptsTheDefaultOrder() {
    harness.assertClean("""
        class A {
          int x;
          static { }
          { }
          A() {}
          A(int x) { this.x = x; }
          void run() { x++; }
          int getX() { return x; }
          int getThis() { return this.x; }
          void setX(int x) { this.x = x; }
          void put(int v) { x = v; }
          class C {}
          record R() {}
          interface I {}
          enum E { ONE }
          @interface N {}
        }
        """);
  }

  @Test
  void reportsTheFirstMemberOutOfPlace() {
    harness.assertFindings("""
        class A {
          A() {}
          int x; // expect: member-order "field 'x' should come before constructor 'new'"
          void f() {}
          int y;
        }
        """);
    harness.assertFindings("""
        class A {
          class C {}
          void f() {} // expect: member-order "method 'f' should come before class 'C'"
        }
        """);
    harness.assertFindings("""
        class A {
          void f() {}
          static { } // expect: member-order "initializer block should come before method 'f'"
        }
        """);
  }

  @Test
  void accessorsFollowTheirShape() {
    harness.assertFindings("""
        class A {
          int x;
          int getX() { return x; }
          void run() { x++; } // expect: member-order "method 'run' should come before accessor 'getX'"
        }
        """);
    harness.assertClean("""
        class A {
          int x;
          void run() {}
          int compute() { return x + 1; }
          int twice(int a) { return a; }
          void noop() { }
          void setBoth(int a, int b) { x = a; }
          void setWrong(int a) { x = 1; }
          <T> T gen() { return null; }
          int getX() { return x; }
        }
        """);
    RuleHarness merged = harness.options(Map.of("accessors-separate", false));
    merged.assertClean("""
        class A {
          int x;
          int getX() { return x; }
          void run() { x++; }
        }
        """);
  }

  @Test
  void onlyRealFieldAccessorsAreAccessors() {
    harness.assertClean("""
        class A {
          int x;
          static final String ID = "a";
          static final int META = 1;
          void other() {}
          A fluent(int x) { this.x = x; return this; }
          int getX() { return x; }
          A withX(int v) { x = v; return this; }
          void setX(int v) { x = v; }
        }
        """);
    harness.assertFindings("""
        class A {
          int x;
          int meta() { return 3; }
          String id() { return "id"; }
          int getOther() { return y; }
          void setSelf(int x) { x = x; }
          int getX() { return x; }
          void run() {} // expect: member-order "method 'run' should come before accessor 'getX'"
        }
        """);
  }

  @Test
  void overridesAreMethodsUnlessIncluded() {
    String source = """
        class A {
          int x;
          @Override
          public int hashCode() { return x; }
          void run() {}
        }
        """;
    harness.assertClean(source);
    harness.options(Map.of("include-overrides", true)).assertFindings("""
        class A {
          int x;
          @Override
          public int hashCode() { return x; }
          void run() {} // expect: member-order "method 'run' should come before accessor 'hashCode'"
        }
        """);
  }

  @Test
  void recordsGroupWithClassesByDefault() {
    harness.assertClean("""
        class A {
          class C {}
          record R(int a) {}
          interface I {}
          enum E { ONE }
        }
        """);
    harness.assertFindings("""
        class A {
          interface I {}
          record R(int a) {} // expect: member-order "record 'R' should come before interface 'I'"
        }
        """);
    RuleHarness separate = harness.options(Map.of("order", List.of("fields", "inner-enums", "inner-records")));
    separate.assertClean("class A { int x; enum E { ONE } record R(int a) {} class C {} }");
    separate.assertFindings("""
        class A {
          record R(int a) {}
          enum E { ONE } // expect: member-order "enum 'E' should come before record 'R'"
        }
        """);
  }

  @Test
  void customOrderIgnoresUnlistedKinds() {
    RuleHarness custom = harness.options(Map.of("order", List.of("methods", "fields")));
    custom.assertFindings("""
        class A {
          int x;
          A() {}
          class C {}
          void f() {} // expect: member-order
        }
        """);
    custom.assertClean("class A { A() {} void f() {} int x; class C {} }");
  }

  @Test
  void enumsRecordsAndNestedTypes() {
    harness.assertFindings("""
        enum E {
          ONE, TWO;
          void f() {}
          int x; // expect: member-order
        }
        record R(int a) {
          static int s;
          R {}
          interface I {
            void f();
            int C = 1; // expect: member-order
          }
        }
        """);
  }

  @Test
  void invalidOrderFails() {
    MemberOrderRule rule = new MemberOrderRule();
    assertEquals("order", RuleHarness.problems(rule, Map.of("order", List.of("fields", "bogus"))).getFirst().option());
    assertEquals(1, RuleHarness.problems(rule, Map.of("order", List.of("fields", "fields"))).size());
  }

  @Test
  void implicitConstructorsAreIgnoredInTypedMode() {
    harness.typed(true).assertClean("""
        class A {
          int x;
          void run() {}
        }
        """);
    harness.typed(true).assertClean("""
        record R(int a) {
          static int count;
          void run() {}
        }
        """);
    harness.typed(true).assertFindings("""
        class A {
          A() {}
          int x; // expect: member-order "field 'x' should come before constructor 'new'"
        }
        """);
  }
}

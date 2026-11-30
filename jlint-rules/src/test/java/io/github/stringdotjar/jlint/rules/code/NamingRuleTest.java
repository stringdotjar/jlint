/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NamingRuleTest {

  private final RuleHarness harness = RuleHarness.of(new NamingRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new NamingRule());
  }

  @Test
  void acceptsConventionalNames() {
    harness.assertClean("""
        package com.example.demo;

        import java.util.function.Function;

        public class Sample<T, K2> {
          public static final int MAX_SIZE = 3;
          static final long serialVersionUID = 1L;
          private static int counter;
          private int fieldName;
          private final String other = "x";

          <U> void doIt(int paramOne, Function<Integer, Integer> fn) {
            final int localFinal = 1;
            int local2 = 2;
            fn.apply(local2 + localFinal + paramOne);
            Function<Integer, Integer> g = lambdaParam -> lambdaParam;
            try {
              g.apply(1);
            } catch (RuntimeException caught) {
              throw caught;
            }
          }
        }

        interface Shape {
          int SIDES = 4;
        }

        enum Color { RED, DARK_GREEN }

        record Point(int xCoord, int y) {}

        @interface Marker {}
        """);
  }

  @Test
  void reportsEveryKind() {
    harness.assertFindings("""
        package Com.Example; // expect: naming "package name 'Com.Example'"

        class bad_class<t> { // expect: naming "class name 'bad_class'" // expect: naming "type parameter name 't'"
          static final int maxSize = 1; // expect: naming "constant name 'maxSize'"
          static int Counter; // expect: naming "static field name 'Counter'"
          int Field; // expect: naming "field name 'Field'"
          void Method(int Param) { // expect: naming "method name 'Method'" // expect: naming "parameter name 'Param'"
            int Local = 1; // expect: naming "local name 'Local'"
            final int LocalFinal = 1; // expect: naming "local final name 'LocalFinal'"
            java.util.function.IntUnaryOperator f = Lam -> Lam; // expect: naming "lambda parameter name 'Lam'"
            try {} catch (RuntimeException Err) {} // expect: naming "catch parameter name 'Err'"
            Object o = null;
            if (o instanceof String Str) {} // expect: naming "pattern variable name 'Str'"
          }
        }
        interface iface {} // expect: naming "interface name 'iface'"
        enum enm { low } // expect: naming "enum name 'enm'" // expect: naming "enum constant name 'low'"
        record rec(int Comp) {} // expect: naming "record name 'rec'" // expect: naming "record component name 'Comp'"
        @interface ann {} // expect: naming "annotation name 'ann'"
        """);
  }

  @Test
  void unnamedVariablesAndConstructorsAreAccepted() {
    harness.assertClean("""
        class Sample {
          Sample() {}
          void f(Object o) {
            try {} catch (Exception _) {}
            java.util.function.Function<Integer, Integer> g = _ -> 1;
            if (o instanceof String _) {}
            for (int _ : new int[0]) {}
            switch (o) {
              case Integer _ -> {}
              default -> {}
            }
          }
          record R(int a) {
            R {}
          }
        }
        """);
  }

  @Test
  void rangeCoversTheName() {
    String source = "class A { void Bad() {} }";
    assertEquals("Bad", RuleHarness.covered(source, harness.lint(source).getFirst()));
    String type = "public final class lower {}";
    assertEquals("lower", RuleHarness.covered(type, harness.lint(type).getFirst()));
  }

  @Test
  void customPatterns() {
    RuleHarness custom = harness.options(Map.of("patterns", Map.of("method", "^[a-z]+$", "field", "^_[a-z]+$")));
    custom.assertFindings("""
        class A {
          int _ok;
          int bad; // expect: naming "field name 'bad'" "x"
          void goodname() {}
          void badName() {} // expect: naming "'^[a-z]+$'"
        }
        """.replace(" \"x\"", ""));
  }

  @Test
  void invalidOptionsFail() {
    for (Map<String, Object> options : List.of(Map.<String, Object>of("patterns", Map.of("bogus", "x")),
        Map.<String, Object>of("patterns", Map.of("method", "[")))) {
      boolean crashed = harness.options(options).lint("class A {}").stream()
          .anyMatch(f -> f.ruleId().equals("jlint/rule-crash"));
      assertTrue(crashed);
    }
  }

  @Test
  void textBlocksAndMarkdownCommentsAreIgnored() {
    harness.assertFindings("""
        /// A markdown comment mentioning class Bad_Name and int Foo.
        class A {
          String s = \"""
              class Bad_Name { int Foo; }
              \""";
          int Foo; // expect: naming
        }
        """);
  }
}

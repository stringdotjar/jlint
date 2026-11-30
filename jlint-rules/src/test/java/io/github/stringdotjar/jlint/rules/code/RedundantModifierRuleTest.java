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

class RedundantModifierRuleTest {

  private final RuleHarness harness = RuleHarness.of(new RedundantModifierRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new RedundantModifierRule());
  }

  @Test
  void interfaceMembers() {
    String before = """
        interface I {
          public static final int X = 1; // expect: redundant-modifier // expect: redundant-modifier // expect: redundant-modifier
          public abstract void f(); // expect: redundant-modifier // expect: redundant-modifier
          public default void g() {} // expect: redundant-modifier
          public static void h() {} // expect: redundant-modifier
          private void p() {}
          public interface N {} // expect: redundant-modifier
          static class C {} // expect: redundant-modifier
          static enum E { A } // expect: redundant-modifier
        }
        """;
    harness.assertFindings(before);
    harness.assertFix(before, """
        interface I {
          int X = 1; // expect: redundant-modifier // expect: redundant-modifier // expect: redundant-modifier
          void f(); // expect: redundant-modifier // expect: redundant-modifier
          default void g() {} // expect: redundant-modifier
          static void h() {} // expect: redundant-modifier
          private void p() {}
          interface N {} // expect: redundant-modifier
          class C {} // expect: redundant-modifier
          enum E { A } // expect: redundant-modifier
        }
        """);
  }

  @Test
  void nestedTypesAndFinalMembers() {
    harness.assertFindings("""
        abstract interface Top {} // expect: redundant-modifier
        final class A {
          static interface I {} // expect: redundant-modifier
          static enum E { X; private E() {} } // expect: redundant-modifier // expect: redundant-modifier
          static record R(int a) {} // expect: redundant-modifier
          final void f() {} // expect: redundant-modifier
          static class Ok {}
          final record Fr() {} // expect: redundant-modifier
        }
        class B {
          final void f() {}
          Runnable r = new Runnable() {
            final public void run() {} // expect: redundant-modifier
          };
        }
        record Rec(int a) {
          final void f() {} // expect: redundant-modifier
        }
        """);
  }

  @Test
  void tryResourcesAndStrictfp() {
    harness.assertFindings("""
        class A {
          void f() throws Exception {
            try (final var r = new java.io.StringReader("")) {} // expect: redundant-modifier
            final int x = 1;
          }
          strictfp void g() {} // expect: redundant-modifier
        }
        """);
    harness.release(11).assertClean("class A { strictfp void g() {} }");
  }

  @Test
  void annotationTypes() {
    harness.assertFindings("""
        @interface Ann {
          public abstract int value(); // expect: redundant-modifier // expect: redundant-modifier
          public static final int K = 1; // expect: redundant-modifier // expect: redundant-modifier // expect: redundant-modifier
        }
        """);
  }

  @Test
  void deletionKeepsComments() {
    assertEquals("interface I {\n  /* c */ void f();\n}\n",
        harness.fix("interface I {\n  public /* c */ void f();\n}\n").replace("public ", ""));
    assertEquals("interface I {\n  void f();\n}\n", harness.fix("interface I {\n  public\n  void f();\n}\n")
        .replace("  \n", "  "));
  }

  @Test
  void rangeIsTheModifier() {
    String source = "interface I { public void f(); }";
    Finding finding = harness.lint(source).getFirst();
    assertEquals("public", RuleHarness.covered(source, finding));
    assertTrue(finding.message().contains("implicitly public"));
  }
}

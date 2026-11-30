/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DocTagsTest {

  private static final RuleHarness DEFAULTS = RuleHarness.of(new DocTags());

  private static final RuleHarness HARNESS = DEFAULTS.options(Map.of("scope", "private"));

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new DocTags());
  }

  @Test
  void completeCommentsPass() {
    HARNESS.assertClean("""
        class A {
          /**
           * Divides.
           *
           * @param <T> the kind
           * @param a the dividend
           * @param b the divisor
           * @return the quotient
           * @throws ArithmeticException if b is zero
           * @throws java.io.IOException never
           */
          <T> int div(int a, int b) throws ArithmeticException, java.io.IOException {
            return a / b;
          }
        }
        """);
  }

  @Test
  void markdownCommentsAreCheckedTheSame() {
    HARNESS.assertClean("""
        class A {
          /// Adds.
          ///
          /// @param a the first
          /// @param b the second
          /// @return the sum
          int add(int a, int b) {
            return a + b;
          }
        }
        """);
    HARNESS.assertFindings("""
        class A {
          /// Adds.
          ///
          /// @param a the first
          int add(int a, int b) { // expect: doc-tags "parameter 'b'" // expect: doc-tags "return"
            return a + b;
          }
        }
        """);
  }

  @Test
  void reportsMissingTagsOnTheDeclarationName() {
    String source = """
        class A {
          /**
           * Adds.
           *
           * @param a the first
           */
          int add(int a, int b) throws Exception {
            return a + b;
          }
        }
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(3, findings.size());
    for (Finding finding : findings) {
      assertEquals("add", RuleHarness.covered(source, finding));
    }
    assertEquals("Missing param tag for parameter 'b'.", findings.get(0).message());
    assertEquals("Missing return tag.", findings.get(1).message());
    assertEquals("Missing throws tag for 'Exception'.", findings.get(2).message());
  }

  @Test
  void optionsTurnChecksOff() {
    String source = """
        class A<T> {
          /**
           * Adds.
           *
           * @param a the first
           */
          int add(int a) throws Exception {
            return a;
          }
        }
        """;
    HARNESS.options(Map.of("scope", "private", "require-return", false, "require-throws", false)).assertFindings("""
        /**
         * Box.
         */
        class Box<T> { // expect: doc-tags "type parameter '<T>'"
        }
        """);
    HARNESS.options(Map.of("scope", "private", "require-return", false, "require-throws", false)).assertClean(source);
    HARNESS.options(Map.of("scope", "private", "require-type-params", false)).assertClean("""
        /** Box. */
        class Box<T> {}
        """);
  }

  @Test
  void flagsUnknownAndDuplicateTags() {
    String source = """
        class A {
          /**
           * Adds.
           *
           * @param a the first
           * @param a again
           * @param z nothing
           * @return one
           * @return two
           * @throws RuntimeException once
           * @throws RuntimeException twice
           */
          int add(int a) {
            return a;
          }
        }
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(4, findings.size());
    assertEquals("Duplicate param tag for 'a'.", findings.get(0).message());
    assertEquals("a", RuleHarness.covered(source, findings.get(0)));
    assertEquals("The param tag documents 'z', which is not a parameter of 'add'.", findings.get(1).message());
    assertEquals("Duplicate return tag.", findings.get(2).message());
    assertEquals("@return", RuleHarness.covered(source, findings.get(2)));
    assertEquals("Duplicate throws tag for 'RuntimeException'.", findings.get(3).message());
    assertEquals("RuntimeException", RuleHarness.covered(source, findings.get(3)));
  }

  @Test
  void inlineReturnAndInheritDocAreAccepted() {
    HARNESS.assertClean("""
        class A {
          /**
           * {@return the value}
           *
           * @param a the input
           */
          int value(int a) {
            return a;
          }

          /** {@inheritDoc} */
          int other(int a) {
            return a;
          }
        }
        """);
  }

  @Test
  void undocumentedDeclarationsAndVoidMethodsNeedNothing() {
    HARNESS.assertClean("""
        class A {
          int add(int a) {
            return a;
          }

          /** Runs. */
          void run() {}

          /** Creates. */
          A() {}
        }
        """);
  }

  @Test
  void constructorsAreNamedAfterTheClass() {
    HARNESS.assertFindings("""
        class Point {
          /** Creates. */
          Point(int x) {} // expect: doc-tags "parameter 'x'"
        }
        """);
  }

  @Test
  void recordComponentsNeedParamTags() {
    HARNESS.assertFindings("""
        /**
         * A pair.
         *
         * @param left the left
         */
        record Pair(int left, int right) {} // expect: doc-tags "parameter 'right'"
        """);
    HARNESS.assertClean("""
        /**
         * A pair.
         *
         * @param left the left
         * @param right the right
         */
        record Pair(int left, int right) {
          /** Compact. */
          Pair {}
        }
        """);
  }

  @Test
  void annotationElementsNeedNoReturnTag() {
    HARNESS.assertClean("""
        @interface Marker {
          /** The value. */
          int value();
        }
        """);
  }

  @Test
  void onlyVisibleDeclarationsAreCheckedByDefault() {
    DEFAULTS.assertFindings("""
        public class A {
          /** Adds. */
          public int add(int a) { // expect: doc-tags "parameter 'a'" // expect: doc-tags "return"
            return a;
          }

          /** Protected. */
          protected int sub(int a) {
            return a;
          }

          /** Package. */
          int mul(int a) {
            return a;
          }

          /** Private. */
          private int div(int a) {
            return a;
          }

          /** Nested. */
          private static class Hidden {
            /** Hidden. */
            public int add(int a) {
              return a;
            }
          }
        }
        """);
  }

  @Test
  void scopeWidensTheCheckedDeclarations() {
    DEFAULTS.options(Map.of("scope", "protected")).assertFindings("""
        public class A {
          /** Protected. */
          protected void sub(int a) {} // expect: doc-tags "parameter 'a'"

          /** Package. */
          void mul(int a) {}
        }
        """);
    DEFAULTS.options(Map.of("scope", "package")).assertFindings("""
        public class A {
          /** Protected. */
          protected void sub(int a) {} // expect: doc-tags "parameter 'a'"

          /** Package. */
          void mul(int a) {} // expect: doc-tags "parameter 'a'"

          /** Private. */
          private void div(int a) {}
        }
        """);
  }

  @Test
  void annotatedOverridesAreSkippedByDefault() {
    DEFAULTS.assertClean("""
        public class A {
          /** Compares. */
          @Override
          public boolean equals(Object other) {
            return false;
          }
        }
        """);
    DEFAULTS.options(Map.of("skip-overrides", false)).assertFindings("""
        public class A {
          /** Compares. */
          @Override
          public boolean equals(Object other) { // expect: doc-tags "'other'" // expect: doc-tags "return"
            return false;
          }
        }
        """);
  }

  @Test
  void typedModeSkipsMethodsThatOverrideASupertypeMethod() {
    String source = """
        public class A implements Comparable<A> {
          /** Compares. */
          public int compareTo(A other) {
            return 0;
          }

          /** Compares. */
          public boolean equals(Object other) {
            return false;
          }

          /** Adds. */
          public int add(int a) { // expect: doc-tags "'a'" // expect: doc-tags "return"
            return a;
          }
        }
        """;
    RuleHarness typed = DEFAULTS.file("A.java").typed(true);
    typed.assertFindings(source);
    typed.options(Map.of("skip-overrides", false)).assertFindings(source
        .replace("public int compareTo(A other) {",
            "public int compareTo(A other) { // expect: doc-tags \"'other'\" // expect: doc-tags \"return\"")
        .replace("public boolean equals(Object other) {",
            "public boolean equals(Object other) { // expect: doc-tags \"'other'\" // expect: doc-tags \"return\""));
  }

  @Test
  void syntaxModeOnlySeesTheOverrideAnnotation() {
    DEFAULTS.assertFindings("""
        public class A {
          /** Compares. */
          public boolean equals(Object other) { // expect: doc-tags "'other'" // expect: doc-tags "return"
            return false;
          }
        }
        """);
  }

  @Test
  void invalidScopeFails() {
    assertThrows(IllegalArgumentException.class,
        () -> RuleHarness.problems(new DocTags(), Map.of("scope", "everything")));
  }
}

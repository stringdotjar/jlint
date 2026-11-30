/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MissingJavadocTest {

  private static final RuleHarness HARNESS = RuleHarness.of(new MissingJavadoc());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new MissingJavadoc());
  }

  @Test
  void reportsUndocumentedPublicDeclarations() {
    HARNESS.assertFindings("""
        public class Point { // expect: missing-javadoc "class 'Point'"
          public int x; // expect: missing-javadoc "field 'x'"
          public Point() {} // expect: missing-javadoc "constructor 'Point'"
          public void move() {} // expect: missing-javadoc "method 'move'"
          protected void hidden() {}
          void local() {}
          private void secret() {}
        }
        """);
  }

  @Test
  void acceptsClassicAndMarkdownComments() {
    HARNESS.assertClean("""
        /** A point. */
        public class Point {
          /// The horizontal position.
          public int x;
          /** Moves. */
          @Deprecated
          public void move() {}
          /* not documentation */
          void local() {}
        }
        """);
  }

  @Test
  void anOrdinaryCommentDoesNotCount() {
    HARNESS.assertFindings("""
        // plain comment
        public class Point {} // expect: missing-javadoc
        """);
  }

  @Test
  void aDocCommentWithPlainCommentBetweenStillCounts() {
    HARNESS.assertClean("""
        /** A point. */
        // keep this
        public class Point {}
        """);
  }

  @Test
  void aDocCommentSeparatedByCodeDoesNotCount() {
    HARNESS.assertFindings("""
        /** The first. */
        class First {}
        public class Second {} // expect: missing-javadoc
        """);
  }

  @Test
  void scopeWidensTheCheckedDeclarations() {
    RuleHarness protectedScope = HARNESS.options(Map.of("scope", "protected"));
    protectedScope.assertFindings("""
        /** A. */
        public class A {
          protected void hidden() {} // expect: missing-javadoc "protected method"
          void local() {}
        }
        """);
    HARNESS.options(Map.of("scope", "package")).assertFindings("""
        /** A. */
        public class A {
          void local() {} // expect: missing-javadoc "package method"
          private void secret() {}
        }
        """);
    HARNESS.options(Map.of("scope", "private")).assertFindings("""
        /** A. */
        public class A {
          private void secret() {} // expect: missing-javadoc "private method"
        }
        """);
  }

  @Test
  void visibilityIsCappedByTheEnclosingType() {
    HARNESS.assertClean("""
        /** A. */
        public class A {
          private static class Inner {
            public void run() {}
          }
        }
        """);
    HARNESS.assertFindings("""
        /** A. */
        public class A {
          /** Inner. */
          public static class Inner {
            public void run() {} // expect: missing-javadoc
          }
        }
        """);
  }

  @Test
  void interfaceMembersAndEnumConstantsArePublic() {
    HARNESS.assertFindings("""
        /** A. */
        public interface A {
          void run(); // expect: missing-javadoc "method 'run'"
          int LIMIT = 3; // expect: missing-javadoc "field 'LIMIT'"
        }
        """);
    HARNESS.assertFindings("""
        /** E. */
        public enum E {
          ONE, // expect: missing-javadoc "enum constant 'ONE'"
          /** Two. */
          TWO;
          E() {}
        }
        """);
  }

  @Test
  void enumConstructorsArePrivate() {
    HARNESS.options(Map.of("scope", "package", "kinds", List.of("constructors"))).assertClean("""
        enum E {
          ONE;
          E() {}
        }
        """);
  }

  @Test
  void skipsOverridesAndAccessorsByDefault() {
    String source = """
        /** A. */
        public class A {
          private int size;
          @Override
          public String toString() {
            return "A";
          }
          public int size() {
            return size;
          }
          public void size(int size) {
            this.size = size;
          }
          public A with(int size) {
            this.size = size;
            return this;
          }
        }
        """;
    HARNESS.assertClean(source);
    HARNESS.options(Map.of("skip-overrides", false)).assertFindings("""
        /** A. */
        public class A {
          @Override
          public String toString() { // expect: missing-javadoc
            return "A";
          }
        }
        """);
    HARNESS.options(Map.of("skip-simple-accessors", false)).assertFindings("""
        /** A. */
        public class A {
          private int size;
          public int size() { // expect: missing-javadoc
            return size;
          }
          public void size(int size) { // expect: missing-javadoc
            this.size = size;
          }
          public A with(int size) { // expect: missing-javadoc
            this.size = size;
            return this;
          }
        }
        """);
  }

  @Test
  void aMethodThatDoesMoreThanReturnAFieldIsNotAnAccessor() {
    HARNESS.assertFindings("""
        /** A. */
        public class A {
          private int size;
          public int size() { // expect: missing-javadoc
            return size + 1;
          }
          public void reset(int a, int b) { // expect: missing-javadoc
            size = a;
          }
          public void log(int a) { // expect: missing-javadoc
            System.out.println(a);
          }
        }
        """);
  }

  @Test
  void kindsLimitsTheCheckedDeclarations() {
    HARNESS.options(Map.of("kinds", List.of("types"))).assertFindings("""
        public class A { // expect: missing-javadoc
          public int x;
          public void run() {}
        }
        """);
  }

  @Test
  void recordComponentsAndLocalTypesAreIgnored() {
    HARNESS.assertFindings("""
        /** R. */
        public record R(int a, int b) {
          public static final int MAX = 3; // expect: missing-javadoc "field 'MAX'"
          /** Runs. */
          public void run() {
            class Local {
              public void x() {}
            }
            Object o = new Object() {
              public void y() {}
            };
          }
        }
        """);
  }

  @Test
  void nestedTypeInsideInterfaceIsPublic() {
    HARNESS.assertFindings("""
        /** I. */
        public interface I {
          class Nested {} // expect: missing-javadoc "class 'Nested'"
        }
        """);
  }

  @Test
  void annotationTypeElementsAreChecked() {
    HARNESS.assertFindings("""
        /** Marker. */
        public @interface Marker {
          int value(); // expect: missing-javadoc "method 'value'"
        }
        """);
  }

  @Test
  void findingCoversTheName() {
    String source = "public class Point {}\n";
    var findings = HARNESS.lint(source);
    assertEquals("Point", RuleHarness.covered(source, findings.getFirst()));
  }

  @Test
  void implicitConstructorsAreNotReportedInTypedMode() {
    HARNESS.file("Point.java").typed(true).assertFindings("""
        public class Point { // expect: missing-javadoc "class 'Point'"
          public int x; // expect: missing-javadoc "field 'x'"
        }
        """);
    HARNESS.file("Pair.java").typed(true).assertFindings("""
        /** A record. */
        public record Pair(int a, int b) {
          public static Pair of() { // expect: missing-javadoc "method 'of'"
            return new Pair(0, 0);
          }
        }
        """);
  }

  @Test
  void writtenConstructorsAreStillReportedInTypedMode() {
    HARNESS.file("Point.java").typed(true).assertFindings("""
        /** A point. */
        public class Point {
          public Point() {} // expect: missing-javadoc "constructor 'Point'"
        }
        """);
    HARNESS.file("Pair.java").typed(true).assertFindings("""
        /** A record. */
        public record Pair(int a, int b) {
          public Pair { // expect: missing-javadoc "constructor 'Pair'"
            a = Math.abs(a);
          }
        }
        """);
  }

  @Test
  void implicitConstructorsAreNotReportedInSyntaxMode() {
    HARNESS.assertFindings("""
        /** A point. */
        public class Point {
          /** The x. */
          public int x;
        }
        """);
  }
}

/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.typed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LinkResolvesRuleTest {

  private final RuleHarness harness = RuleHarness.of(new LinkResolvesRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new LinkResolvesRule());
  }

  @Test
  void classicLinksSeeAndThrowsTagsAreChecked() {
    harness.assertFindings("""
        import java.util.List;

        /** Wraps a {@link List}, not a {@link Missing}. */ // expect: link-resolves "Missing"
        class Test {

          /**
           * Counts.
           *
           * @see #count()
           * @see Gone // expect: link-resolves "Gone"
           * @see "A book"
           * @see <a href="https://example.com">site</a>
           * @throws IllegalStateException if empty
           * @throws Boom if broken // expect: link-resolves "Boom"
           */
          int count() {
            return 0;
          }

          /** Links {@linkplain #count() count}, {@link #nothing()} and {@link java.util.Map#size()}. */ // expect: link-resolves "#nothing()"
          void other() {}
        }
        """);
  }

  @Test
  void markdownReferenceLinksAreChecked() {
    harness.assertFindings("""
        import java.util.List;

        /// A [List] of things, a [Missing] one, [java.util.Map#size()], [java.util.Map#nope()] // expect: link-resolves "java.util.Map#nope()" // expect: link-resolves "Missing"
        /// and array[0], [a link](https://example.com), [text][java.util.Set] and [ref].
        ///
        /// [ref]: https://example.com
        class Test {

          /// Calls [#other()] and [#absent(int)]. // expect: link-resolves "#absent(int)"
          void other() {}
        }
        """);
  }

  @Test
  void membersFieldsTypeVariablesAndNestedTypesResolve() {
    harness.assertClean("""
        import java.util.Map;

        /**
         * See {@link Inner}, {@link Inner#value}, {@link Map.Entry} and {@link #make(Object)}.
         *
         * @param <T> the type
         */
        class Test<T> {

          /** A holder, see {@link Test#make(Object)}. */
          static class Inner {
            int value;
          }

          /**
           * Makes a value.
           *
           * @param t the value
           * @throws RuntimeException never
           * @see Map
           */
          T make(T t) {
            return t;
          }
        }
        """);
  }

  @Test
  void commentsOnFieldsEnumConstantsAndPackagesAreChecked() {
    harness.assertFindings("""
        enum Test {

          /** The {@link Nope} one. */ // expect: link-resolves "Nope"
          ONE;

          /** The {@link Test#ONE} field. */
          int field;

          /** Another {@link Missing} field. */ // expect: link-resolves "Missing"
          int other;
        }
        """);
    harness.file("package-info.java").assertFindings("""
        /** Package of {@link Missing} things. */ // expect: link-resolves "Missing"
        package pkg;
        """);
  }

  @Test
  void linksResolveAcrossFiles() {
    harness.assertFindings(Map.of(
        "a/Target.java", "package a;\npublic class Target {\n  public void go() {}\n}\n",
        "b/User.java", "package b;\nimport a.Target;\n/** Uses {@link Target#go()} and {@link Target#stop()}. */"
            + " // expect: link-resolves \"Target#stop()\"\nclass User {}\n"));
  }

  @Test
  void findingsPointAtTheTargetText() {
    String source = "/** See {@link Missing#thing()}. */\nclass Test {}\n";
    List<Finding> findings = harness.lint(source);
    assertEquals(1, findings.size());
    assertEquals("Missing#thing()", RuleHarness.covered(source, findings.getFirst()));
    assertTrue(findings.getFirst().message().contains("'Missing#thing()'"));
  }
}

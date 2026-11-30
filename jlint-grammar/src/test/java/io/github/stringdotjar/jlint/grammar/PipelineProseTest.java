/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Rule;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Runs every grammar rule through the real engine and prose extractor on realistic comments.
 *
 * <p>The unit tests of each rule feed hand-built prose. These tests make sure the rules also behave on what the
 * extractor really produces for lists, code blocks, links, block tags, adjacent line comments and Markdown.
 */
class PipelineProseTest {

  private static final Map<String, Object> ALL_KINDS = Map.of("kinds",
      List.of("JAVADOC_SUMMARY", "JAVADOC_BODY", "TAG_DESCRIPTION", "LINE_COMMENT", "BLOCK_COMMENT"));

  private static List<String> hits(Rule rule, String source) {
    return hits(rule, source, Map.of());
  }

  private static List<String> hits(Rule rule, String source, Map<String, Object> options) {
    List<String> out = new ArrayList<>();
    for (Finding finding : Pipeline.of(rule, options).lint(source)) {
      if (finding.ruleId().equals(rule.meta().id())) {
        out.add(source.substring(finding.range().start(), finding.range().end()));
      }
    }
    return out;
  }

  private static String fixed(Rule rule, String source) {
    return Pipeline.of(rule).fix(source);
  }

  @Test
  void repeatedWordIgnoresCodeAndFindsRealRepeats() {
    Rule rule = new RepeatedWordRule();
    String source = """
        /**
         * Returns the the size, and {@code the the} stays as is.
         *
         * <pre>{@code
         * the the
         * }</pre>
         *
         * <ul>
         *   <li>string
         *   <li>string array
         * </ul>
         *
         * @param name the the name
         */
        int size(String name) {
          return 0;
        }
        """;
    assertEquals(List.of("the the", "the the"), hits(rule, source));
    String markdown = """
        /// Returns `the the` as text.
        ///
        /// ```java
        /// the the
        /// ```
        ///
        /// Returns the
        /// the size of an AN block.
        int size() {
          return 0;
        }
        """;
    assertEquals(List.of("the\n/// the"), hits(rule, markdown));
    assertEquals(source.replace("Returns the the size", "Returns the size").replace("the the name", "the name"),
        fixed(rule, source));
  }

  @Test
  void repeatedWordWorksOnAdjacentLineComments() {
    Rule rule = new RepeatedWordRule();
    String source = """
        class A {
          // Open the
          // the door.
          int x = 1; // not not
          void f() {}
        }
        """;
    assertEquals(List.of("the\n  // the", "not not"), hits(rule, source));
  }

  @Test
  void articleAgreementUnderstandsSoundsAndMarkup() {
    Rule rule = new ArticleAgreementRule();
    String source = """
        /**
         * Returns a hour, an Xbox, an unanimated clip, a {@code Foo} value and an {@link Bar} thing.
         *
         * <ul>
         *   <li>an user
         *   <li>e.g. a apple
         * </ul>
         *
         * <pre>
         * a hour
         * </pre>
         *
         * @return a error code
         */
        int hour() {
          return 0;
        }
        """;
    assertEquals(List.of("a hour", "an user", "a apple", "a error"), hits(rule, source));
    String markdown = """
        /// Creates an user, then `an user` and an [hour][x].
        ///
        /// ```java
        /// an user
        /// ```
        void create() {}
        """;
    assertEquals(List.of("an user"), hits(rule, markdown));
    String lines = """
        class A {
          // Parses an
          // HTML page, a
          // hour later.
          void f() {}
        }
        """;
    assertEquals(List.of("a\n  // hour"), hits(rule, lines));
  }

  @Test
  void articleAgreementFixesThroughTheEngine() {
    Rule rule = new ArticleAgreementRule();
    assertEquals("/** Returns an hour. */\nint f() {}\n", fixed(rule, "/** Returns a hour. */\nint f() {}\n"));
    assertEquals("/// An hour and a user.\nint f() {}\n", fixed(rule, "/// A hour and an user.\nint f() {}\n"));
  }

  @Test
  void sentenceCaseSkipsListItemsLinksAndQuotes() {
    Rule rule = new SentenceCaseRule();
    String classic = """
        /**
         * Does things.
         *
         * <ul>
         *   <li>first item.
         *   <li>second item.
         *   <li>{@link java.util.List list} - the list.
         * </ul>
         *
         * <p>This is "the end." and then more. {@link Renderer#render} draws it. See "is it so?" and then go on. Use
         * e.g. foo. Done, etc. and more.
         *
         * <p>then a paragraph that starts lower.
         */
        void f() {}
        """;
    assertEquals(List.of("t"), hits(rule, classic));
    String markdown = """
        /// Does things.
        ///
        /// - first item.
        /// - second item.
        /// 1. third item.
        ///
        /// See [the list][java.util.List] and [list] now. Then go.
        void f() {}
        """;
    assertEquals(List.of(), hits(rule, markdown));
    assertEquals(classic.replace("<p>then a", "<p>Then a"), fixed(rule, classic));
  }

  @Test
  void sentenceCaseOnCommentsSkipsTrailingComments() {
    Rule rule = new SentenceCaseRule();
    String source = """
        class A {
          int a = 1; // the count of things
          // starts lower.
          // And goes on. then lower again.
          void f() {}
        }
        """;
    assertEquals(List.of("s", "t"), hits(rule, source, ALL_KINDS));
    assertEquals(List.of(), hits(rule, source));
  }

  @Test
  void sentenceEndSkipsListItemsHeadingsAndCells() {
    Rule rule = new SentenceEndRule();
    String list = """
        /**
         * Does the things in a list.
         *
         * <ul>
         *   <li>first item here
         *   <li>second item here
         * </ul>
         */
        void a() {}
        """;
    assertEquals(List.of(), hits(rule, list));
    String heading = """
        /**
         * Does the things in order.
         *
         * <h2>Example Usage</h2>
         * <pre>{@code
         * foo();
         * }</pre>
         */
        void b() {}
        """;
    assertEquals(List.of(), hits(rule, heading));
    String table = """
        /**
         * Does the things in order.
         *
         * <table><tr><td>one cell here</td></tr></table>
         */
        void c() {}
        """;
    assertEquals(List.of(), hits(rule, table));
    String markdown = """
        /// Does the things in order.
        ///
        /// # Example usage here
        ///
        /// - first item here
        /// - second item here
        ///
        /// | col a | col b |
        /// |-------|-------|
        /// | one cell here |
        void d() {}
        """;
    assertEquals(List.of(), hits(rule, markdown));
  }

  @Test
  void sentenceEndFindsMissingPeriodsAndFixesThemInTheRightPlace() {
    Rule rule = new SentenceEndRule();
    String source = """
        /**
         * Returns the size of the thing
         *
         * <p>The second paragraph has no period either
         *
         * @param name the name of the thing
         * @return the size
         * @see Foo some link text here
         */
        int size(String name) {
          return 0;
        }
        """;
    assertEquals(List.of("thing", "either"), hits(rule, source));
    assertEquals(source.replace("of the thing\n *\n * <p>", "of the thing.\n *\n * <p>").replace("either\n", "either.\n"),
        fixed(rule, source));
    String closing = "/** Returns the size of {@code foo} */\nint size() {}\n";
    List<Finding> findings = Pipeline.of(rule).lint(closing);
    assertEquals(1, findings.size());
    assertNull(findings.getFirst().fix());
    assertEquals(closing, fixed(rule, closing));
    String link = "/** Returns the size of the {@link List} */\nint size() {}\n";
    assertNull(Pipeline.of(rule).lint(link).getFirst().fix());
    assertNotNull(Pipeline.of(rule).lint("/** Returns the size of it */\nint size() {}\n").getFirst().fix());
  }

  @Test
  void sentenceEndWorksOnCommentKinds() {
    Rule rule = new SentenceEndRule();
    String source = """
        class A {
          int a = 1; // the count of things
          // This comment has no end
          // and spans two lines
          void f() {}
        }
        """;
    assertEquals(List.of("lines"), hits(rule, source, ALL_KINDS));
    assertEquals(List.of(), hits(rule, source));
  }

  @Test
  void doubleSpaceSeesTheSourceNotTheFoldedProse() {
    Rule rule = new DoubleSpaceRule();
    String source = """
        /**
         * Returns the size  of the queue.
         *
         * <pre>
         * keep   this
         * </pre>
         *
         * <p>Use {@code a  b} as is.   Three here.
         */
        int size() {
          return 0;
        }
        """;
    assertEquals(List.of("  ", "   "), hits(rule, source));
    assertEquals(source.replace("size  of", "size of").replace("is.   Three", "is. Three"), fixed(rule, source));
    String lines = """
        class A {
          // Two  spaces here
          // and   more.
          void f() {}
        }
        """;
    assertEquals(List.of("  ", "   "), hits(rule, lines));
    String markdown = "/// Two  spaces here.\nvoid f() {}\n";
    assertEquals(List.of("  "), hits(rule, markdown));
    assertEquals("/// Two spaces here.\nvoid f() {}\n", fixed(rule, markdown));
  }

  @Test
  void doubleSpaceHonorsAfterPeriodAndAlignedColumns() {
    Rule rule = new DoubleSpaceRule();
    String sentences = "/** Zero. One.  Two.   Three. */\nvoid f() {}\n";
    assertEquals(List.of("  ", "   "), hits(rule, sentences));
    assertEquals(List.of("   "), hits(rule, sentences, Map.of("allow-after-period", true)));
    String aligned = """
        class A {
          void f() {
            // LP "loop"        -> wrap with modulo.
            // LP "playonce"    -> clamp to the end.
            // LP "singleframe" -> show the frame.
          }
        }
        """;
    assertEquals(List.of(), hits(rule, aligned));
    String notAligned = "class A {\n  // Wrap    here\n  // Next.\n}\n";
    assertEquals(List.of("    "), hits(rule, notAligned));
  }

  @Test
  void spellingSkipsCodeAndMarkupButFindsTypos() {
    Rule rule = new SpellingRule();
    String source = """
        /*
         * Copyright (c) 2026 zyxwvu
         *
         * Licensed under the MIT License.
         */
        /**
         * Returns the recieved message.
         *
         * <p>Use {@code recieved}, <code>recieved</code> and <a href="http://x.y/recieved">the
         * link</a>.
         *
         * <pre>
         * recieved
         * </pre>
         *
         * <p>See {@link #width}x{@link #height} for the size of the thing.
         */
        String message() {
          return "";
        }
        """;
    assertEquals(List.of("recieved"), hits(rule, source));
    String markdown = """
        /// Returns the recieved `recieved` message.
        ///
        /// ```java
        /// recieved
        /// ```
        String message() {
          return "";
        }
        """;
    assertEquals(List.of("recieved"), hits(rule, markdown));
    String lines = "class A {\n  // A recieved note\n  // and a seperate line.\n}\n";
    assertEquals(List.of("recieved", "seperate"), hits(rule, lines));
  }
}

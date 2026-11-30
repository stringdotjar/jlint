/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MarkdownTest {

  @Test
  void textEscapesInlineMarkup() {
    assertEquals("a\\_b\\_c and \\*x\\* in \\`code\\` with \\<p\\> \\| \\[link\\] \\\\",
        Markdown.text("a_b_c and *x* in `code` with <p> | [link] \\"));
    assertEquals("Plain text, with punctuation: done.", Markdown.text("Plain text, with punctuation: done."));
  }

  @Test
  void textEscapesBlockMarkersAtLineStarts() {
    assertEquals("\\# not a heading\n\\- not a list\n1\\. not ordered\n\\> not a quote",
        Markdown.text("# not a heading\n- not a list\n1. not ordered\n> not a quote"));
    assertEquals("a - b\n-x\n2024 was a year\n\\+ plus", Markdown.text("a - b\n-x\n2024 was a year\n+ plus"));
    assertEquals("  \\--", Markdown.text("  --"));
  }

  @Test
  void cellsStayOnOneLineAndEscapePipes() {
    assertEquals("a \\| b c", Markdown.cell(" a | b\nc "));
    assertEquals("x y", Markdown.cell("x\r\ny"));
  }

  @Test
  void codeSpansOutnumberInnerBackticksAndEscapePipes() {
    assertEquals("`a|b`".replace("|", "\\|"), Markdown.code("a|b"));
    assertEquals("``a`b``", Markdown.code("a`b"));
    assertEquals("``` `` ```", Markdown.code("``"));
    assertEquals("`` `x ``", Markdown.code("`x"));
    assertEquals("`[]`", Markdown.code("[]"));
    assertEquals("`a b`", Markdown.code("a\nb"));
  }

  @Test
  void fencesOutnumberInnerBackticks() {
    assertEquals("```java\nint x;\n```\n", Markdown.fence("int x;", "java"));
    assertEquals("````md\nuse ``` here\n````\n", Markdown.fence("use ``` here\n", "md"));
  }

  @Test
  void anchorsFollowGitHub() {
    assertEquals("typed-rules", Markdown.anchor("Typed rules"));
    assertEquals("extends", Markdown.anchor("`extends`"));
    assertEquals("jlintrecommended", Markdown.anchor("jlint:recommended"));
  }
}

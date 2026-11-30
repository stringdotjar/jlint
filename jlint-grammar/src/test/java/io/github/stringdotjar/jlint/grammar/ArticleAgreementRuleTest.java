/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.DocStyle;
import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.LintSettings;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.ProseKind;
import io.github.stringdotjar.jlint.api.ProseText;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ArticleAgreementRuleTest {

  private static final ArticleAgreementRule RULE = new ArticleAgreementRule();

  private static List<Finding> check(String comment) {
    return Lint.run(RULE, "class A {\n  // " + comment + "\n}\n");
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
    "Get a hour|Get an hour", "It is an unit|It is a unit", "That is a honest man|That is an honest man",
    "Give an user a prize|Give a user a prize", "Find an one|Find a one", "Go to an university|Go to a university",
    "Use a MBA|Use an MBA", "Open an URL|Open a URL", "Parse a HTML page|Parse an HTML page",
    "Draw a x-axis|Draw an x-axis", "Press a f-stop|Press an f-stop", "Call an usage|Call a usage",
    "Make a heir|Make an heir", "Eat an uniform|Eat a uniform", "Take an unique one|Take a unique one",
    "Build an utility|Build a utility", "Buy a umbrella|Buy an umbrella", "Say a e.g. here|Say an e.g. here",
    "Find an unary operator|Find a unary operator", "Is a ASCII file|Is an ASCII file",
    "Is an JSON file|Is a JSON file", "Is a SDK ready|Is an SDK ready",
    "Make an euro|Make a euro", "Make a onerous task|Make an onerous task", "Use an URLs list|Use a URLs list",
  })
  void flagsAndFixesAWrongArticle(String comment, String fixed) {
    String src = "class A {\n  // " + comment + "\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals(1, findings.size(), comment);
    assertEquals("class A {\n  // " + fixed + "\n}\n", Lint.apply(src, findings), comment);
    assertEquals("article-agreement", findings.getFirst().ruleId());
    assertNotNull(findings.getFirst().fix());
  }

  @Test
  void reportsTheArticleAndTheWord() {
    String src = "class A {\n  // Wait a hour.\n}\n";
    Finding finding = Lint.run(RULE, src).getFirst();
    assertEquals("a hour", Lint.text(src, finding));
    assertEquals("Use 'an' instead of 'a' before 'hour'.", finding.message());
    assertEquals("Use 'an'.", finding.fix().description());
  }

  @Test
  void keepsTheCapitalLetterAtTheStartOfASentence() {
    String src = "class A {\n  // A hour passes. An unit.\n}\n";
    assertEquals("class A {\n  // An hour passes. A unit.\n}\n", Lint.apply(src, Lint.run(RULE, src)));
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "an hour", "a unit", "a user", "an apple", "a banana", "an SQL", "a SQL", "an herb", "a herb", "an historic day",
    "a historic day", "a UI", "an HTML", "a URL", "a one", "a and b", "a 8-bit value", "a fooBar", "a foo_bar",
    "Plan A and B", "(a) item", "a/an", "an LRA", "a LOC", "a UN", "an ID", "an NPC", "a NOT gate", "an OK",
    "a European", "a useful", "an honor", "an heir", "a ubiquitous", "a uniform", "a one-time", "an x-ray",
    "an e-mail", "a u-turn", "a b-tree", "an e.g. a", "a eu", "an umbrella", "an hourly", "an x", "a y", "a x y",
    "an MIT", "a unanimous", "a unidirectional", "an unidentified", "an uninitialized", "an unimportant",
    "an APIs", "a URLs", "a HUD", "a RAM", "a LAN", "a url", "an id", "an ide", "an os", "an is", "a 3d", "a x86",
    "a hotel", "an hotel", "a(b)", "a", "an", "A cat", "an Ox", "a uniprocessor",
  })
  void acceptsCorrectOrDebatableArticles(String comment) {
    assertTrue(check(comment).isEmpty(), comment);
  }

  @Test
  void aCapitalAIsOnlyCheckedAtTheStartOfASentence() {
    assertTrue(check("Plan A is an easy Option B.").isEmpty());
    assertEquals(1, check("Done. A hour later.").size());
    assertEquals(1, check("A hour later.").size());
  }

  @Test
  void doesNotCrossMarkupOrParagraphs() {
    assertTrue(Lint.run(RULE, "class A {\n  /** Uses a {@code hour} here. */\n}\n").isEmpty());
    assertTrue(Lint.run(RULE, "class A {\n  /**\n   * Ends with a\n   *\n   * hour paragraph.\n   */\n}\n").isEmpty());
    assertEquals(1, Lint.run(RULE, "class A {\n  /**\n   * Ends with a\n   * hour paragraph.\n   */\n}\n").size());
  }

  @Test
  void acronymsBySoundCanBeTurnedOff() {
    String src = "class A {\n  // Use a HTML page and a hour and a url.\n}\n";
    List<Finding> findings = Lint.run(RULE, src, Map.of("acronyms-by-sound", false));
    assertEquals(1, findings.size());
    assertEquals("a hour", Lint.text(src, findings.getFirst()));
  }

  @Test
  void extraWordListsOverrideTheBuiltInSound() {
    String src = "class A {\n  // Use an FIFO and a eta and an zed.\n}\n";
    assertEquals(3, Lint.run(RULE, src).size());
    List<Finding> findings = Lint.run(RULE, src,
        Map.of("an-words", List.of("FIFO", "zed"), "a-words", List.of("Eta")));
    assertTrue(findings.isEmpty());
    List<Finding> swapped = Lint.run(RULE, "class A {\n  // Use a fifo and an hour.\n}\n",
        Map.of("a-words", List.of("hour"), "an-words", List.of("fifo")));
    assertEquals(2, swapped.size());
  }

  @Test
  void allCapsWordsThatCouldBeSpokenAsWordsAreNotJudged() {
    assertTrue(check("Use a NEW one and an ALL item and a NO vote and an MIT license and a NOT gate.").isEmpty());
    assertTrue(check("Use an NEW one and an NOT gate.").isEmpty());
    assertTrue(check("Use a ABCDE thing and an ABCDE thing.").isEmpty());
  }

  @Test
  void onlyRunsForEnglish() {
    LintSettings german = new LintSettings(25, DocStyle.EITHER, "de-DE", List.of(), false);
    assertTrue(Lint.run(RULE, "class A {\n  // Get a hour.\n}\n", Map.of(), german).isEmpty());
    LintSettings british = new LintSettings(25, DocStyle.EITHER, "en-GB", List.of(), false);
    assertEquals(1, Lint.run(RULE, "class A {\n  // Get a hour.\n}\n", Map.of(), british).size());
    LintSettings plain = new LintSettings(25, DocStyle.EITHER, "en", List.of(), false);
    assertEquals(1, Lint.run(RULE, "class A {\n  // Get a hour.\n}\n", Map.of(), plain).size());
    LintSettings other = new LintSettings(25, DocStyle.EITHER, "english", List.of(), false);
    assertTrue(Lint.run(RULE, "class A {\n  // Get a hour.\n}\n", Map.of(), other).isEmpty());
  }

  @Test
  void offersNoFixWhenTheArticleIsNotCopiedVerbatim() {
    String src = "&a; hour";
    ProseText.Builder builder = ProseText.builder(ProseKind.JAVADOC_SUMMARY).append('a', 0, 3).append(' ', 3, 4);
    builder.append("hour", 4);
    List<Prose> prose = List.of(builder.build());
    List<Finding> findings = Lint.runWithProse(RULE, src, prose);
    assertEquals(1, findings.size());
    assertNull(findings.getFirst().fix());
  }

  @Test
  void metadataIsComplete() {
    assertEquals("article-agreement", RULE.meta().id());
    assertTrue(RULE.meta().option("acronyms-by-sound").isPresent());
    assertTrue(RULE.meta().examples().stream().anyMatch(e -> e.compliant()));
    assertTrue(RULE.meta().examples().stream().anyMatch(e -> !e.compliant()));
  }
}

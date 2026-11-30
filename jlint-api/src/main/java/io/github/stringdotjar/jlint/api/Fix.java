/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * An automatic correction for a finding, made of one or more non-overlapping text edits.
 *
 * <p>The edits are stored sorted by offset. Applying a fix replaces every edited range at once, so offsets always
 * refer to the original source text, never to the text after an earlier edit.
 *
 * <p>Example:
 *
 * <pre>{@code
 * Fix fix = Fix.of("Remove the trailing whitespace.", TextEdit.delete(lineEnd - 3, lineEnd));
 * String fixed = fix.apply(source);
 * }</pre>
 *
 * @param description a short sentence telling the user what the fix does
 * @param edits the edits, sorted by start offset and never overlapping
 */
public record Fix(String description, List<TextEdit> edits) {

  /**
   * Creates and validates a fix.
   *
   * @param description what the fix does
   * @param edits the edits, in any order
   * @throws IllegalArgumentException if the description is blank, there are no edits, or two edits overlap
   */
  public Fix {
    if (description.isBlank()) {
      throw new IllegalArgumentException("A fix needs a description.");
    }
    if (edits.isEmpty()) {
      throw new IllegalArgumentException("A fix needs at least one edit.");
    }
    List<TextEdit> sorted = new ArrayList<>(edits);
    sorted.sort(Comparator.comparingInt(TextEdit::start).thenComparingInt(TextEdit::end));
    for (int i = 1; i < sorted.size(); i++) {
      if (sorted.get(i - 1).overlaps(sorted.get(i))) {
        throw new IllegalArgumentException("Fix edits overlap: " + sorted.get(i - 1) + " and " + sorted.get(i) + ".");
      }
    }
    edits = List.copyOf(sorted);
  }

  /**
   * Creates a fix from edits.
   *
   * @param description what the fix does
   * @param edits the edits, in any order
   * @return the new fix
   */
  public static Fix of(String description, TextEdit... edits) {
    return new Fix(description, List.of(edits));
  }

  /**
   * Tells whether this fix and another one edit the same text, so that only one of them can be applied.
   *
   * @param other the other fix
   * @return {@code true} if any edit of this fix overlaps any edit of {@code other}
   */
  public boolean conflictsWith(Fix other) {
    for (TextEdit mine : edits) {
      for (TextEdit theirs : other.edits) {
        if (mine.overlaps(theirs)) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Applies this fix to a source text.
   *
   * @param source the original source text the offsets refer to
   * @return the corrected text
   * @throws IllegalArgumentException if an edit reaches past the end of {@code source}
   */
  public String apply(String source) {
    TextEdit last = edits.getLast();
    if (last.end() > source.length()) {
      throw new IllegalArgumentException(
          "Edit " + last + " reaches past the end of a source of length " + source.length() + ".");
    }
    StringBuilder out = new StringBuilder(source.length() + 16);
    int cursor = 0;
    for (TextEdit edit : edits) {
      out.append(source, cursor, edit.start()).append(edit.replacement());
      cursor = edit.end();
    }
    return out.append(source, cursor, source.length()).toString();
  }
}

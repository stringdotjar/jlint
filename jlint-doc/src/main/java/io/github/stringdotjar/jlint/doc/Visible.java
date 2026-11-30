/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

import io.github.stringdotjar.jlint.api.ProseKind;
import io.github.stringdotjar.jlint.api.ProseText;
import java.util.Arrays;
import org.jspecify.annotations.Nullable;

/**
 * The visible text of a comment region, built character by character with source ranges.
 *
 * <p>Visible text is what is left after code, markup and link syntax are dropped. Runs of whitespace collapse into
 * one space, and paragraph breaks become a single {@code '\n'}.
 */
final class Visible {

  private final StringBuilder text = new StringBuilder();
  private int[] starts = new int[64];
  private int[] ends = new int[64];

  static Visible build(Stripped s, @Nullable DocScanner scan, int from, int to) {
    Visible v = new Visible();
    String t = s.text();
    int pendingSpace = -1;
    int pendingBreak = -1;
    int newlines = 0;
    boolean droppedAfterSpace = false;
    int i = from;
    while (i < to) {
      if (scan != null && scan.brk[i] && pendingBreak < 0) {
        pendingBreak = s.start(i);
      }
      if (scan != null && scan.drop[i]) {
        if (pendingSpace >= 0) {
          droppedAfterSpace = true;
        }
        i++;
        continue;
      }
      char c = t.charAt(i);
      int start = s.start(i);
      int end = start + 1;
      int next = i + 1;
      if (scan != null && scan.ent[i] != 0) {
        c = scan.ent[i];
        end = s.end(scan.entEnd[i] - 1);
        next = scan.entEnd[i];
      } else if (c == '\n') {
        newlines++;
        if (pendingSpace < 0) {
          pendingSpace = start;
        }
        i++;
        continue;
      } else if (Character.isWhitespace(c)) {
        if (pendingSpace < 0) {
          pendingSpace = start;
        }
        i++;
        continue;
      }
      if (v.length() > 0) {
        boolean punct = ".,;:!?".indexOf(c) >= 0;
        if (pendingBreak >= 0) {
          boolean spaceFirst = pendingSpace >= 0 && pendingSpace < pendingBreak;
          int at = spaceFirst ? pendingSpace : pendingBreak;
          v.push('\n', at, spaceFirst ? at + 1 : at);
        } else if (newlines >= 2) {
          v.push('\n', pendingSpace, pendingSpace + 1);
        } else if (pendingSpace >= 0 && !(droppedAfterSpace && punct)) {
          v.push(' ', pendingSpace, pendingSpace + 1);
        }
      }
      v.push(c, start, end);
      pendingSpace = -1;
      pendingBreak = -1;
      newlines = 0;
      droppedAfterSpace = false;
      i = next;
    }
    return v;
  }

  int length() {
    return text.length();
  }

  char charAt(int i) {
    return text.charAt(i);
  }

  int start(int i) {
    return starts[i];
  }

  int end(int i) {
    return ends[i];
  }

  @Nullable ProseText slice(ProseKind kind, @Nullable String tag, int from, int to) {
    boolean words = false;
    ProseText.Builder b = ProseText.builder(kind).tag(tag);
    for (int i = from; i < to; i++) {
      char c = text.charAt(i);
      words |= Character.isLetterOrDigit(c);
      b.append(c, starts[i], ends[i]);
    }
    return words ? b.build() : null;
  }

  private void push(char c, int start, int end) {
    int i = text.length();
    if (i == starts.length) {
      starts = Arrays.copyOf(starts, i * 2);
      ends = Arrays.copyOf(ends, i * 2);
    }
    starts[i] = start;
    ends[i] = end;
    text.append(c);
  }
}

/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import java.util.ArrayList;
import java.util.List;

/** Renders the difference between two texts in the unified diff format with three lines of context. */
final class UnifiedDiff {

  private static final int CONTEXT = 3;

  private UnifiedDiff() {}

  static String diff(String label, String before, String after) {
    if (before.equals(after)) {
      return "";
    }
    List<String> a = lines(before);
    List<String> b = lines(after);
    int prefix = 0;
    while (prefix < a.size() && prefix < b.size() && a.get(prefix).equals(b.get(prefix))) {
      prefix++;
    }
    int suffix = 0;
    while (suffix < a.size() - prefix && suffix < b.size() - prefix
        && a.get(a.size() - 1 - suffix).equals(b.get(b.size() - 1 - suffix))) {
      suffix++;
    }
    List<Op> ops = new ArrayList<>();
    for (int i = 0; i < prefix; i++) {
      ops.add(new Op(' ', a.get(i)));
    }
    middle(a.subList(prefix, a.size() - suffix), b.subList(prefix, b.size() - suffix), ops);
    for (int i = a.size() - suffix; i < a.size(); i++) {
      ops.add(new Op(' ', a.get(i)));
    }
    StringBuilder out = new StringBuilder();
    out.append("--- a/").append(label).append('\n').append("+++ b/").append(label).append('\n');
    hunks(ops, out);
    return out.toString();
  }

  private static List<String> lines(String text) {
    List<String> lines = new ArrayList<>();
    int start = 0;
    while (start < text.length()) {
      int newline = text.indexOf('\n', start);
      int end = newline < 0 ? text.length() : newline + 1;
      lines.add(text.substring(start, end));
      start = end;
    }
    return lines;
  }

  private static void middle(List<String> a, List<String> b, List<Op> ops) {
    int[][] length = new int[a.size() + 1][b.size() + 1];
    for (int i = a.size() - 1; i >= 0; i--) {
      for (int j = b.size() - 1; j >= 0; j--) {
        length[i][j] = a.get(i).equals(b.get(j)) ? length[i + 1][j + 1] + 1
            : Math.max(length[i + 1][j], length[i][j + 1]);
      }
    }
    int i = 0;
    int j = 0;
    while (i < a.size() && j < b.size()) {
      if (a.get(i).equals(b.get(j))) {
        ops.add(new Op(' ', a.get(i++)));
        j++;
      } else if (length[i + 1][j] >= length[i][j + 1]) {
        ops.add(new Op('-', a.get(i++)));
      } else {
        ops.add(new Op('+', b.get(j++)));
      }
    }
    while (i < a.size()) {
      ops.add(new Op('-', a.get(i++)));
    }
    while (j < b.size()) {
      ops.add(new Op('+', b.get(j++)));
    }
  }

  private static void hunks(List<Op> ops, StringBuilder out) {
    int[] oldLine = new int[ops.size() + 1];
    int[] newLine = new int[ops.size() + 1];
    for (int i = 0; i < ops.size(); i++) {
      oldLine[i + 1] = oldLine[i] + (ops.get(i).kind == '+' ? 0 : 1);
      newLine[i + 1] = newLine[i] + (ops.get(i).kind == '-' ? 0 : 1);
    }
    int i = 0;
    while (i < ops.size()) {
      if (ops.get(i).kind == ' ') {
        i++;
        continue;
      }
      int from = Math.max(0, i - CONTEXT);
      int to = i;
      int lastChange = i;
      while (to < ops.size() && to - lastChange <= 2 * CONTEXT) {
        if (ops.get(to).kind != ' ') {
          lastChange = to;
        }
        to++;
      }
      to = Math.min(ops.size(), lastChange + 1 + CONTEXT);
      int oldCount = oldLine[to] - oldLine[from];
      int newCount = newLine[to] - newLine[from];
      out.append("@@ -").append(range(oldLine[from], oldCount)).append(" +").append(range(newLine[from], newCount))
          .append(" @@\n");
      for (int k = from; k < to; k++) {
        Op op = ops.get(k);
        out.append(op.kind).append(op.text);
        if (!op.text.endsWith("\n")) {
          out.append("\n\\ No newline at end of file\n");
        }
      }
      i = to;
    }
  }

  private static String range(int zeroBasedStart, int count) {
    int start = count == 0 ? zeroBasedStart : zeroBasedStart + 1;
    return count == 1 ? Integer.toString(start) : start + "," + count;
  }

  private record Op(char kind, String text) {}
}

/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Set;

/**
 * Walks stripped comment text once and records its structure.
 *
 * <p>The scanner never builds a tree. It fills masks over the text: which characters are dropped from prose, where
 * paragraph breaks fall and which characters are HTML entities. It also lists block tag starts, inline tags, links
 * and code ranges. All indexes are indexes into the stripped text.
 */
final class DocScanner {

  final boolean[] brk;
  final boolean[] drop;
  final char[] ent;
  final int[] entEnd;
  final List<Integer> tagStarts = new ArrayList<>();
  final List<InlineInfo> inlineTags = new ArrayList<>();
  final List<LinkInfo> links = new ArrayList<>();
  final List<int[]> code = new ArrayList<>();
  final List<int[]> pres = new ArrayList<>();
  private static final Set<String> BLOCK_HTML = Set.of(
      "p", "br", "ul", "ol", "li", "div", "h1", "h2", "h3", "h4", "h5", "h6", "table", "tr", "td", "th", "thead",
      "tbody", "blockquote", "hr", "dl", "dt", "dd", "section", "caption");

  private final int n;
  private final int[] jump;
  private final String t;
  private final BitSet closers = new BitSet();
  private final boolean md;
  private boolean inList;
  private boolean prevBlank = true;
  private boolean quiet;

  DocScanner(String text, boolean markdown) {
    this.t = text;
    this.n = text.length();
    this.md = markdown;
    this.drop = new boolean[n + 1];
    this.brk = new boolean[n + 1];
    this.ent = new char[n + 1];
    this.entEnd = new int[n + 1];
    this.jump = new int[n + 1];
  }

  void run() {
    int i = 0;
    while (i < n) {
      if (jump[i] > i) {
        i = jump[i];
        continue;
      }
      if (i == 0 || t.charAt(i - 1) == '\n') {
        int j = lineStart(i);
        if (j != i) {
          i = j;
          continue;
        }
      }
      i = inline(i);
    }
  }

  private int lineStart(int i) {
    int k = i;
    int width = 0;
    while (k < n && (t.charAt(k) == ' ' || t.charAt(k) == '\t')) {
      width += t.charAt(k) == '\t' ? 4 : 1;
      k++;
    }
    int le = t.indexOf('\n', k);
    if (le < 0) {
      le = n;
    }
    if (k >= le) {
      prevBlank = true;
      return i;
    }
    boolean afterBlank = prevBlank;
    prevBlank = false;
    if (afterBlank && width == 0) {
      inList = false;
    }
    char c = t.charAt(k);
    if (md && width >= 4 && afterBlank && !inList) {
      return indentedCode(i, le);
    }
    if (c == '@' && k + 1 < n && Character.isLetter(t.charAt(k + 1))) {
      tagStarts.add(k);
      inList = false;
      return i;
    }
    if (!md) {
      return i;
    }
    if ((c == '`' || c == '~') && Markup.run(t, k, c) >= 3) {
      int r = Markup.run(t, k, c);
      boolean infoOk = c != '`' || t.substring(k + r, le).indexOf('`') < 0;
      if (infoOk) {
        return fence(i, k, le, c, r);
      }
    }
    if (c == '#') {
      int r = Markup.run(t, k, '#');
      if (r <= 6 && (k + r == le || t.charAt(k + r) == ' ')) {
        int after = Math.min(k + r + 1, le);
        mark(k, after);
        brk[i] = true;
        brk[le] = true;
        inList = false;
        return after;
      }
    }
    if (thematic(k, le)) {
      mark(i, le);
      brk[i] = true;
      brk[le] = true;
      return le;
    }
    if (c == '>') {
      int after = k + 1 < le && t.charAt(k + 1) == ' ' ? k + 2 : k + 1;
      mark(k, after);
      brk[k] = true;
      return after;
    }
    int marker = listMarker(k, le);
    if (marker > 0) {
      mark(k, k + marker);
      brk[k] = true;
      inList = true;
      return k + marker;
    }
    return i;
  }

  private int listMarker(int k, int le) {
    char c = t.charAt(k);
    if ((c == '-' || c == '*' || c == '+') && (k + 1 == le || t.charAt(k + 1) == ' ')) {
      return k + 1 < le ? 2 : 1;
    }
    int d = k;
    while (d < le && d - k < 9 && Character.isDigit(t.charAt(d))) {
      d++;
    }
    if (d > k && d < le && (t.charAt(d) == '.' || t.charAt(d) == ')') && (d + 1 == le || t.charAt(d + 1) == ' ')) {
      return d + 1 < le ? d - k + 2 : d - k + 1;
    }
    return 0;
  }

  private boolean thematic(int k, int le) {
    char c = t.charAt(k);
    if (c != '-' && c != '*' && c != '_') {
      return false;
    }
    int count = 0;
    for (int p = k; p < le; p++) {
      char ch = t.charAt(p);
      if (ch == c) {
        count++;
      } else if (ch != ' ' && ch != '\t') {
        return false;
      }
    }
    return count >= 3;
  }

  private int fence(int i, int k, int le, char c, int r) {
    int end = n;
    int p = le;
    while (p < n) {
      int ls = p + 1;
      int le2 = t.indexOf('\n', ls);
      if (le2 < 0) {
        le2 = n;
      }
      int ks = ls;
      while (ks < le2 && (t.charAt(ks) == ' ' || t.charAt(ks) == '\t')) {
        ks++;
      }
      int run = Markup.run(t, ks, c);
      if (run >= r && t.substring(ks + run, le2).isBlank()) {
        end = le2;
        break;
      }
      p = le2;
    }
    mark(i, end);
    brk[i] = true;
    brk[end] = true;
    code.add(new int[] {k, end});
    return end;
  }

  private int indentedCode(int i, int le) {
    int end = le;
    int p = le;
    while (p < n) {
      int ls = p + 1;
      int le2 = t.indexOf('\n', ls);
      if (le2 < 0) {
        le2 = n;
      }
      int ks = ls;
      int width = 0;
      while (ks < le2 && (t.charAt(ks) == ' ' || t.charAt(ks) == '\t')) {
        width += t.charAt(ks) == '\t' ? 4 : 1;
        ks++;
      }
      if (ks < le2) {
        if (width < 4) {
          break;
        }
        end = le2;
      }
      p = le2;
    }
    mark(i, end);
    brk[i] = true;
    brk[end] = true;
    code.add(new int[] {i, end});
    return end;
  }

  private int inline(int i) {
    char c = t.charAt(i);
    if (c == '{') {
      return i + 1 < n && t.charAt(i + 1) == '@' ? inlineTag(i) : i + 1;
    }
    if (c == '<') {
      return html(i);
    }
    if (c == '&') {
      return entity(i);
    }
    if (!md) {
      return i + 1;
    }
    switch (c) {
      case '\\':
        if (i + 1 < n && Markup.isPunct(t.charAt(i + 1))) {
          drop[i] = true;
          return i + 2;
        }
        return i + 1;
      case '`':
        return codeSpan(i);
      case '[':
        return mdLink(i);
      case '*':
      case '_':
      case '~':
        return emphasis(i);
      default:
        return i + 1;
    }
  }

  private int codeSpan(int i) {
    int k = Markup.run(t, i, '`');
    int close = Markup.codeClose(t, i, k);
    if (close < 0) {
      return i + k;
    }
    mark(i, close + k);
    code.add(new int[] {i, close + k});
    return close + k;
  }

  private int emphasis(int i) {
    char c = t.charAt(i);
    int k = Markup.run(t, i, c);
    if (closers.get(i)) {
      return i + k;
    }
    int[] found = Markup.emphasis(t, i);
    if (found == null) {
      return i + k;
    }
    mark(i, i + k);
    mark(found[1], found[1] + k);
    closers.set(found[1]);
    return i + k;
  }

  private int entity(int i) {
    int semi = -1;
    int limit = Math.min(n, i + 12);
    for (int q = i + 1; q < limit; q++) {
      char ch = t.charAt(q);
      if (ch == ';') {
        semi = q;
        break;
      }
      if (!Character.isLetterOrDigit(ch) && !(q == i + 1 && ch == '#')) {
        break;
      }
    }
    if (semi <= i + 1) {
      return i + 1;
    }
    char decoded = Markup.decodeEntity(t.substring(i + 1, semi));
    if (decoded == 0) {
      return i + 1;
    }
    ent[i] = decoded;
    entEnd[i] = semi + 1;
    return semi + 1;
  }

  private int html(int i) {
    if (t.startsWith("<!--", i)) {
      int close = t.indexOf("-->", i + 4);
      int end = close < 0 ? n : close + 3;
      mark(i, end);
      return end;
    }
    int[] tag = Markup.tag(t, i);
    if (tag == null) {
      return i + 1;
    }
    String name = Markup.lower(t.substring(tag[0], tag[1]));
    int tagEnd = tag[2];
    boolean closing = tag[3] == 1;
    if (!closing && name.equals("pre")) {
      return preBlock(i, tagEnd);
    }
    if (!closing && (name.equals("code") || name.equals("tt"))) {
      int close = Markup.indexOfIgnoreCase(t, "</" + name, tagEnd);
      if (close >= 0 && t.substring(tagEnd, close).indexOf("{@") < 0) {
        int gt = t.indexOf('>', close);
        int end = gt < 0 ? n : gt + 1;
        mark(i, end);
        code.add(new int[] {i, end});
        return end;
      }
    }
    mark(i, tagEnd);
    if (BLOCK_HTML.contains(name)) {
      brk[i] = true;
      brk[tagEnd] = true;
    }
    return tagEnd;
  }

  private int preBlock(int i, int tagEnd) {
    int close = Markup.indexOfIgnoreCase(t, "</pre", tagEnd);
    int end = n;
    if (close >= 0) {
      int gt = t.indexOf('>', close);
      end = gt < 0 ? n : gt + 1;
    }
    mark(i, end);
    brk[i] = true;
    brk[end] = true;
    code.add(new int[] {i, end});
    pres.add(new int[] {i, end});
    int limit = close < 0 ? n : close;
    boolean before = quiet;
    quiet = true;
    int p = tagEnd;
    while (p < limit) {
      int at = t.indexOf("{@", p);
      if (at < 0 || at >= limit) {
        break;
      }
      p = Math.max(inlineTag(at), at + 1);
    }
    quiet = before;
    return end;
  }

  private int inlineTag(int i) {
    int p = i + 2;
    while (p < n && Markup.isNameChar(t.charAt(p))) {
      p++;
    }
    if (p == i + 2) {
      return i + 1;
    }
    String name = t.substring(i + 2, p);
    int q = Markup.braceEnd(t, i) - 1;
    if (q < 0) {
      return i + 1;
    }
    int end = q + 1;
    int cs = p;
    while (cs < q && Character.isWhitespace(t.charAt(cs))) {
      cs++;
    }
    inlineTags.add(new InlineInfo(name, i, end, cs, q));
    switch (name) {
      case "code":
      case "snippet":
        mark(i, end);
        code.add(new int[] {i, end});
        return end;
      case "literal":
        mark(i, cs);
        mark(q, end);
        return end;
      case "summary":
      case "index":
      case "systemProperty":
        mark(i, cs);
        mark(q, end);
        return cs;
      case "link":
      case "linkplain":
        return link(name.equals("link") ? LinkKind.INLINE_LINK : LinkKind.INLINE_LINKPLAIN, i, cs, q);
      default:
        mark(i, end);
        return end;
    }
  }

  private int link(LinkKind kind, int i, int cs, int q) {
    int end = q + 1;
    int refEnd = Markup.refEnd(t, cs, q);
    if (refEnd == cs) {
      mark(i, end);
      return end;
    }
    int ls = refEnd;
    while (ls < q && Character.isWhitespace(t.charAt(ls))) {
      ls++;
    }
    int le = q;
    while (le > ls && Character.isWhitespace(t.charAt(le - 1))) {
      le--;
    }
    boolean label = ls < le;
    links.add(new LinkInfo(kind, cs, refEnd, label ? ls : -1, label ? le : -1));
    if (label) {
      mark(i, ls);
      mark(q, end);
      return ls;
    }
    int[] name = Markup.simpleName(t, cs, refEnd);
    mark(i, name[0]);
    mark(name[1], end);
    return end;
  }

  private int mdLink(int i) {
    int q = Markup.closeBracket(t, i);
    if (q < 0) {
      return i + 1;
    }
    int next = q + 1;
    if (next < n && t.charAt(next) == '(') {
      int r = Markup.closeParen(t, next);
      if (r < 0) {
        return i + 1;
      }
      dropLink(i, q, r + 1);
      return i + 1;
    }
    if (next < n && t.charAt(next) == '[') {
      int r = t.indexOf(']', next + 1);
      if (r < 0 || t.substring(next, r).indexOf('\n') >= 0) {
        return i + 1;
      }
      boolean collapsed = t.substring(next + 1, r).isBlank();
      int rs = collapsed ? i + 1 : next + 1;
      int re = collapsed ? q : r;
      if (!Markup.looksLikeRef(t.substring(rs, re), false)) {
        return i + 1;
      }
      int[] span = trimmed(rs, re);
      links.add(new LinkInfo(LinkKind.MARKDOWN, span[0], span[1], i + 1, q));
      dropLink(i, q, r + 1);
      return i + 1;
    }
    String inner = t.substring(i + 1, q);
    boolean definition = next < n && t.charAt(next) == ':';
    if (!definition && inner.indexOf('\n') < 0 && Markup.looksLikeRef(inner, true)) {
      int[] span = trimmed(i + 1, q);
      links.add(new LinkInfo(LinkKind.MARKDOWN, span[0], span[1], -1, -1));
      int[] name = Markup.simpleName(t, span[0], span[1]);
      mark(i, name[0]);
      mark(name[1], q + 1);
      return q + 1;
    }
    return i + 1;
  }

  private void dropLink(int open, int close, int end) {
    drop1(open);
    mark(close, end);
    if (!quiet) {
      jump[close] = end;
    }
    if (open > 0 && t.charAt(open - 1) == '!') {
      drop1(open - 1);
    }
  }

  private int[] trimmed(int a, int b) {
    int s = a;
    int e = b;
    while (s < e && Character.isWhitespace(t.charAt(s))) {
      s++;
    }
    while (e > s && Character.isWhitespace(t.charAt(e - 1))) {
      e--;
    }
    return new int[] {s, e};
  }

  private void mark(int from, int to) {
    if (!quiet) {
      Arrays.fill(drop, from, to, true);
    }
  }

  private void drop1(int i) {
    if (!quiet) {
      drop[i] = true;
    }
  }

  record InlineInfo(String name, int start, int end, int contentStart, int contentEnd) {}

  record LinkInfo(LinkKind kind, int start, int end, int labelStart, int labelEnd) {}
}

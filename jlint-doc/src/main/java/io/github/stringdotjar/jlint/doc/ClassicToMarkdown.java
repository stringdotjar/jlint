/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rewrites a classic documentation comment as Markdown lines.
 *
 * <p>Every construct is either translated exactly or refused with {@link NotConvertible}; nothing is guessed.
 */
final class ClassicToMarkdown {

  private static final Pattern ANCHOR = Pattern.compile("<a\\s+href=\"([^\"\\s()]*)\"\\s*>", Pattern.CASE_INSENSITIVE);
  private static final Pattern LEADING_BLOCK =
      Pattern.compile("(?:#|>|[-+*](?: |$)|\\d{1,9}[.)](?: |$)|```|~~~|[=-]+$).*");

  private ClassicToMarkdown() {}

  static List<String> convert(DocComment doc) {
    String t = doc.content();
    DocScanner scan = doc.scanner();
    int n = t.length();
    int firstTag = scan.tagStarts.isEmpty() ? n : scan.tagStarts.get(0);
    List<String> out = new ArrayList<>();
    int pos = 0;
    for (int[] pre : scan.pres) {
      if (pre[0] < pos || pre[1] > firstTag) {
        continue;
      }
      text(t.substring(pos, pre[0]), out);
      pre(t.substring(pre[0], pre[1]), out);
      pos = pre[1];
    }
    text(t.substring(pos, firstTag), out);
    if (!scan.tagStarts.isEmpty()) {
      if (!out.isEmpty() && blankTail(t, firstTag)) {
        out.add("");
      }
      for (int k = 0; k < scan.tagStarts.size(); k++) {
        int to = k + 1 < scan.tagStarts.size() ? scan.tagStarts.get(k + 1) : n;
        tag(doc, scan.tagStarts.get(k), to, out);
      }
    }
    return out;
  }

  private static boolean blankTail(String t, int firstTag) {
    int newlines = 0;
    for (int i = firstTag - 1; i >= 0 && Character.isWhitespace(t.charAt(i)); i--) {
      if (t.charAt(i) == '\n') {
        newlines++;
      }
    }
    return newlines >= 2;
  }

  private static void tag(DocComment doc, int from, int to, List<String> out) {
    String t = doc.content();
    int end = to;
    while (end > from && Character.isWhitespace(t.charAt(end - 1))) {
      end--;
    }
    BlockTag tag = null;
    int startOffset = doc.sourceStart(from);
    for (BlockTag candidate : doc.tags()) {
      if (candidate.span().start() == startOffset) {
        tag = candidate;
      }
    }
    if (tag == null) {
      throw new NotConvertible("Could not read a block tag.");
    }
    int descStart = tag.description().isEmpty() ? end : doc.stripped().bodyIndex(tag.description().start());
    String header = t.substring(from, descStart).strip();
    if (header.indexOf('\n') >= 0 || header.contains("{@")) {
      throw new NotConvertible("The block tag @" + tag.name() + " has an argument that spans lines or holds a tag.");
    }
    String desc = descStart < end ? inline(normalize(t.substring(descStart, end))) : "";
    String[] lines = desc.isEmpty() ? new String[0] : desc.split("\n", -1);
    out.add(lines.length == 0 ? header : header + " " + lines[0]);
    for (int k = 1; k < lines.length; k++) {
      checkLineStart(lines[k]);
      out.add(lines[k]);
    }
  }

  private static void pre(String block, List<String> out) {
    int open = block.indexOf('>') + 1;
    String rest = block.substring(open);
    int p = 0;
    while (p < rest.length() && Character.isWhitespace(rest.charAt(p))) {
      p++;
    }
    if (!rest.startsWith("{@code", p) || !block.regionMatches(true, 0, "<pre>", 0, 5)) {
      throw new NotConvertible("A <pre> block that is not <pre>{@code ...}</pre> cannot be converted.");
    }
    int close = Markup.braceEnd(rest, p);
    if (close < 0 || !rest.substring(close).strip().equalsIgnoreCase("</pre>")) {
      throw new NotConvertible("A <pre> block holds text outside its {@code} tag.");
    }
    String content = rest.substring(p + "{@code".length(), close - 1);
    boolean sameLine = !content.startsWith("\n");
    if (sameLine) {
      content = content.startsWith(" ") ? content.substring(1) : content;
    } else {
      content = content.substring(1);
    }
    String[] lines = content.split("\n", -1);
    int last = lines.length - 1;
    if (lines[last].isBlank()) {
      last--;
    }
    int indent = Integer.MAX_VALUE;
    for (int k = sameLine ? 1 : 0; k <= last; k++) {
      if (!lines[k].isBlank()) {
        indent = Math.min(indent, lines[k].length() - lines[k].stripLeading().length());
      }
    }
    indent = indent == Integer.MAX_VALUE ? 0 : indent;
    List<String> code = new ArrayList<>();
    int widest = 2;
    for (int k = 0; k <= last; k++) {
      String line = lines[k];
      if (k > 0 || !sameLine) {
        line = line.length() >= indent ? line.substring(indent) : line.strip();
      }
      code.add(line.stripTrailing());
      widest = Math.max(widest, longestRun(line, '`'));
    }
    String fence = "`".repeat(widest + 1);
    blank(out);
    out.add(fence);
    out.addAll(code);
    out.add(fence);
  }

  private static int longestRun(String s, char c) {
    int best = 0;
    for (int i = 0; i < s.length(); i++) {
      if (s.charAt(i) == c) {
        best = Math.max(best, Markup.run(s, i, c));
        i += Markup.run(s, i, c) - 1;
      }
    }
    return best;
  }

  private static void blank(List<String> out) {
    if (!out.isEmpty() && !out.get(out.size() - 1).isEmpty()) {
      out.add("");
    }
  }

  private static void text(String seg, List<String> out) {
    StringBuilder cur = new StringBuilder();
    boolean ordered = false;
    boolean inList = false;
    boolean inItem = false;
    int count = 0;
    int i = 0;
    while (i < seg.length()) {
      char c = seg.charAt(i);
      if (c == '{' && i + 1 < seg.length() && seg.charAt(i + 1) == '@') {
        int end = Markup.braceEnd(seg, i);
        int stop = end < 0 ? i + 1 : end;
        cur.append(seg, i, stop);
        i = stop;
        continue;
      }
      int[] tag = c == '<' ? Markup.tag(seg, i) : null;
      String name = tag == null ? "" : Markup.lower(seg.substring(tag[0], tag[1]));
      boolean closing = tag != null && tag[3] == 1;
      if (tag == null || !(name.equals("p") || name.equals("ul") || name.equals("ol") || name.equals("li"))) {
        cur.append(c);
        i++;
        continue;
      }
      i = tag[2];
      if (name.equals("p")) {
        if (inItem) {
          throw new NotConvertible("A paragraph inside a list item cannot be converted.");
        }
        if (!closing) {
          flush(cur, out);
        }
      } else if (name.equals("li")) {
        if (!inList) {
          throw new NotConvertible("A list item outside a list cannot be converted.");
        }
        if (inItem) {
          item(cur, ordered, count, out);
        } else {
          requireBlank(cur);
        }
        cur.setLength(0);
        if (closing) {
          inItem = false;
        } else {
          inItem = true;
          count++;
        }
      } else if (closing) {
        if (!inList) {
          throw new NotConvertible("A closing list tag has no opening tag.");
        }
        if (inItem) {
          item(cur, ordered, count, out);
        } else {
          requireBlank(cur);
        }
        cur.setLength(0);
        inItem = false;
        inList = false;
      } else {
        if (inList) {
          throw new NotConvertible("Nested lists cannot be converted.");
        }
        flush(cur, out);
        inList = true;
        ordered = name.equals("ol");
        count = 0;
        blank(out);
      }
    }
    if (inList) {
      throw new NotConvertible("A list is not closed.");
    }
    flush(cur, out);
  }

  private static void requireBlank(CharSequence cur) {
    if (!cur.toString().isBlank()) {
      throw new NotConvertible("Text between list items cannot be converted.");
    }
  }

  private static void flush(StringBuilder cur, List<String> out) {
    String p = normalize(cur.toString());
    cur.setLength(0);
    if (p.isEmpty()) {
      return;
    }
    blank(out);
    for (String line : inline(p).split("\n", -1)) {
      checkLineStart(line);
      out.add(line);
    }
  }

  private static void item(StringBuilder cur, boolean ordered, int count, List<String> out) {
    String p = normalize(cur.toString());
    if (p.isEmpty()) {
      throw new NotConvertible("An empty list item cannot be converted.");
    }
    String[] lines = inline(p).split("\n", -1);
    String marker = ordered ? count + ". " : "- ";
    String pad = " ".repeat(marker.length());
    for (int k = 0; k < lines.length; k++) {
      checkLineStart(lines[k]);
      out.add((k == 0 ? marker : pad) + lines[k]);
    }
  }

  private static void checkLineStart(String line) {
    if (LEADING_BLOCK.matcher(line).matches()) {
      throw new NotConvertible("A line starting with '" + line.charAt(0) + "' would become Markdown syntax.");
    }
  }

  private static String normalize(String s) {
    List<String> kept = new ArrayList<>();
    for (String line : s.split("\n", -1)) {
      String trimmed = line.strip();
      if (!trimmed.isEmpty()) {
        kept.add(trimmed);
      }
    }
    return String.join("\n", kept);
  }

  static String inline(String s) {
    StringBuilder sb = new StringBuilder();
    int i = 0;
    int n = s.length();
    while (i < n) {
      char c = s.charAt(i);
      if (c == '{' && i + 1 < n && s.charAt(i + 1) == '@') {
        int end = Markup.braceEnd(s, i);
        if (end < 0) {
          throw new NotConvertible("An inline tag is not closed.");
        }
        inlineTag(s.substring(i, end), sb);
        i = end;
      } else if (c == '<') {
        i = html(s, i, sb);
      } else {
        plain(s, i, sb);
        i++;
      }
    }
    return sb.toString();
  }

  private static void plain(String s, int i, StringBuilder sb) {
    char c = s.charAt(i);
    switch (c) {
      case '*', '`', '[', ']', '\\' -> throw new NotConvertible("The character '" + c + "' would become Markdown syntax.");
      case '_' -> {
        boolean inWord = i > 0 && i + 1 < s.length() && Character.isLetterOrDigit(s.charAt(i - 1))
            && Character.isLetterOrDigit(s.charAt(i + 1));
        if (!inWord) {
          throw new NotConvertible("An underscore would become Markdown emphasis.");
        }
      }
      case '~' -> {
        if (i + 1 < s.length() && s.charAt(i + 1) == '~') {
          throw new NotConvertible("A double tilde would become Markdown strikethrough.");
        }
      }
      default -> {}
    }
    sb.append(c);
  }

  private static void inlineTag(String tag, StringBuilder sb) {
    int p = 2;
    while (p < tag.length() && Markup.isNameChar(tag.charAt(p))) {
      p++;
    }
    String name = tag.substring(2, p);
    String content = tag.substring(p, tag.length() - 1).strip();
    switch (name) {
      case "code" -> {
        if (content.isEmpty()) {
          throw new NotConvertible("An empty {@code} tag cannot be converted.");
        }
        sb.append(codeSpan(collapse(content)));
      }
      case "literal" -> {
        String text = collapse(content);
        for (int k = 0; k < text.length(); k++) {
          if ("<>&".indexOf(text.charAt(k)) >= 0) {
            throw new NotConvertible("A {@literal} tag holds HTML special characters.");
          }
          plain(text, k, new StringBuilder());
        }
        sb.append(text);
      }
      case "linkplain" -> link(content, false, sb);
      case "link" -> link(content, true, sb);
      default -> sb.append(tag);
    }
  }

  private static void link(String content, boolean code, StringBuilder sb) {
    int refEnd = Markup.refEnd(content, 0, content.length());
    String ref = content.substring(0, refEnd);
    String label = content.substring(refEnd).strip();
    if (label.isEmpty()) {
      if (!code) {
        throw new NotConvertible("{@linkplain} without a label has no Markdown form.");
      }
      if (!Markup.looksLikeRef(ref, true)) {
        throw new NotConvertible("The link target '" + ref + "' cannot be written as a Markdown reference.");
      }
      sb.append('[').append(ref).append(']');
      return;
    }
    if (!Markup.looksLikeRef(ref, false)) {
      throw new NotConvertible("The link target '" + ref + "' cannot be written as a Markdown reference.");
    }
    String text;
    if (code) {
      String plain = collapse(label);
      if (plain.indexOf('{') >= 0 || plain.indexOf('<') >= 0 || plain.indexOf('&') >= 0) {
        throw new NotConvertible("A {@link} label holds markup, which has no code-font Markdown form.");
      }
      text = codeSpan(plain);
    } else {
      text = inline(collapse(label));
    }
    if (!code && (text.indexOf('[') >= 0 || text.indexOf(']') >= 0)
        || code && (label.indexOf('[') >= 0 || label.indexOf(']') >= 0)) {
      throw new NotConvertible("A link label holds brackets.");
    }
    sb.append('[').append(text).append("][").append(ref).append(']');
  }

  private static int html(String s, int i, StringBuilder sb) {
    int[] tag = Markup.tag(s, i);
    if (tag == null) {
      sb.append('<');
      return i + 1;
    }
    String name = Markup.lower(s.substring(tag[0], tag[1]));
    if (tag[3] == 1) {
      throw new NotConvertible("A closing </" + name + "> tag has no opening tag.");
    }
    switch (name) {
      case "em", "i", "strong", "b" -> {
        String content = enclosed(s, tag, name);
        String inner = inline(content);
        boolean edge = inner.isEmpty() || Character.isWhitespace(inner.charAt(0))
            || Character.isWhitespace(inner.charAt(inner.length() - 1));
        int end = tag[2] + content.length() + name.length() + 3;
        boolean glued = i > 0 && Character.isLetterOrDigit(s.charAt(i - 1))
            || end < s.length() && Character.isLetterOrDigit(s.charAt(end));
        if (edge || glued) {
          throw new NotConvertible("The <" + name + "> element cannot be written as Markdown emphasis.");
        }
        String mark = name.equals("em") || name.equals("i") ? "_" : "**";
        sb.append(mark).append(inner).append(mark);
        return end;
      }
      case "code", "tt" -> {
        String content = enclosed(s, tag, name);
        if (content.indexOf('<') >= 0 || content.contains("{@")) {
          throw new NotConvertible("A <" + name + "> element holds markup.");
        }
        String decoded = content.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
        sb.append(codeSpan(collapse(decoded.strip())));
        return tag[2] + content.length() + name.length() + 3;
      }
      case "a" -> {
        Matcher m = ANCHOR.matcher(s.substring(i, tag[2]));
        if (!m.matches()) {
          throw new NotConvertible("Only <a href=\"...\"> anchors can be converted.");
        }
        String content = enclosed(s, tag, name);
        String inner = inline(collapse(content));
        if (inner.indexOf('[') >= 0 || inner.indexOf(']') >= 0) {
          throw new NotConvertible("An anchor text holds brackets.");
        }
        sb.append('[').append(inner).append("](").append(m.group(1)).append(')');
        return tag[2] + content.length() + name.length() + 3;
      }
      default -> throw new NotConvertible("The HTML element <" + name + "> cannot be converted.");
    }
  }

  private static String enclosed(String s, int[] tag, String name) {
    int close = Markup.indexOfIgnoreCase(s, "</" + name + ">", tag[2]);
    if (close < 0) {
      throw new NotConvertible("The <" + name + "> element is not closed.");
    }
    String content = s.substring(tag[2], close);
    if (Markup.indexOfIgnoreCase(content, "<" + name, 0) >= 0) {
      throw new NotConvertible("Nested <" + name + "> elements cannot be converted.");
    }
    return content;
  }

  static String collapse(String s) {
    StringBuilder sb = new StringBuilder();
    boolean space = false;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '\n' || c == '\r') {
        space = true;
      } else if (space && (c == ' ' || c == '\t')) {
        continue;
      } else {
        if (space) {
          sb.append(' ');
          space = false;
        }
        sb.append(c);
      }
    }
    return sb.toString();
  }

  static String codeSpan(String content) {
    int k = 1;
    while (hasRun(content, k)) {
      k++;
    }
    String fence = "`".repeat(k);
    boolean pad = content.startsWith("`") || content.endsWith("`")
        || content.startsWith(" ") && content.endsWith(" ") && !content.isBlank();
    return pad ? fence + " " + content + " " + fence : fence + content + fence;
  }

  private static boolean hasRun(String s, int k) {
    for (int i = 0; i < s.length(); i++) {
      if (s.charAt(i) == '`') {
        int r = Markup.run(s, i, '`');
        if (r == k) {
          return true;
        }
        i += r - 1;
      }
    }
    return false;
  }
}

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
import org.jspecify.annotations.Nullable;

/**
 * Rewrites a Markdown documentation comment as classic Javadoc lines.
 *
 * <p>Every construct is either translated exactly or refused with {@link NotConvertible}; nothing is guessed.
 */
final class MarkdownToClassic {

  private static final Pattern LIST =
      Pattern.compile("( {0,3})([-*+]|\\d{1,9}[.)])( +(.*)|)");
  private static final Pattern DEFINITION = Pattern.compile("\\s{0,3}\\[[^\\]]+\\]:.*");
  private static final Pattern URL = Pattern.compile("[^\\s\"<>]*");
  private static final Pattern ENTITY = Pattern.compile("&(?:[A-Za-z][A-Za-z0-9]*|#[0-9]+|#[xX][0-9A-Fa-f]+);");

  private MarkdownToClassic() {}

  static List<String> convert(DocComment doc) {
    String[] lines = doc.content().split("\n", -1);
    List<String> out = new ArrayList<>();
    boolean pendingBlank = false;
    boolean tags = false;
    int i = 0;
    while (i < lines.length) {
      String line = lines[i];
      if (line.isBlank()) {
        pendingBlank = true;
        i++;
        continue;
      }
      if (tags || isTag(line)) {
        if (!tags && pendingBlank && !out.isEmpty()) {
          out.add("");
        }
        i = tagLine(lines, i, out, tags);
        tags = true;
        pendingBlank = false;
        continue;
      }
      String stripped = line.stripLeading();
      int width = line.length() - stripped.length();
      if (width >= 4 && pendingBlank) {
        throw new NotConvertible("Indented code blocks cannot be converted.");
      }
      Matcher fence = Pattern.compile("(`{3,}|~{3,})(.*)").matcher(stripped);
      if (fence.matches()) {
        i = fenced(lines, i, width, fence.group(1), out);
      } else if (stripped.startsWith("#") && (stripped.length() == 1 || stripped.matches("#{1,6}( .*)?"))) {
        throw new NotConvertible("Markdown headings cannot be converted.");
      } else if (stripped.startsWith(">")) {
        throw new NotConvertible("Block quotes cannot be converted.");
      } else if (stripped.matches("([-*_])( ?\\1){2,} *")) {
        throw new NotConvertible("Thematic breaks cannot be converted.");
      } else if (DEFINITION.matcher(line).matches()) {
        throw new NotConvertible("Link reference definitions cannot be converted.");
      } else if (LIST.matcher(line).matches()) {
        i = list(lines, i, out);
      } else {
        i = paragraph(lines, i, out);
      }
      pendingBlank = false;
    }
    return out;
  }

  private static boolean isTag(String line) {
    return line.length() > 1 && line.charAt(0) == '@' && Character.isLetter(line.charAt(1));
  }

  private static int tagLine(String[] lines, int from, List<String> out, boolean inTags) {
    int i = from;
    List<String> text = new ArrayList<>();
    text.add(lines[i].strip());
    i++;
    while (i < lines.length && !lines[i].isBlank() && !isTag(lines[i])) {
      String line = lines[i].strip();
      if (LIST.matcher(line).matches() || line.startsWith("```") || line.startsWith("~~~")) {
        throw new NotConvertible("A block tag description holds a list or code block.");
      }
      text.add(line);
      i++;
    }
    String joined = String.join("\n", text);
    if (!inTags && !isTag(lines[from])) {
      throw new NotConvertible("Unexpected text.");
    }
    for (String line : inline(joined).split("\n", -1)) {
      out.add(line);
    }
    return i;
  }

  private static int fenced(String[] lines, int from, int indent, String fence, List<String> out) {
    char c = fence.charAt(0);
    int i = from + 1;
    List<String> code = new ArrayList<>();
    boolean closed = false;
    while (i < lines.length) {
      String stripped = lines[i].strip();
      if (stripped.length() >= fence.length() && stripped.chars().allMatch(ch -> ch == c)) {
        closed = true;
        i++;
        break;
      }
      String line = lines[i];
      int skip = 0;
      while (skip < indent && skip < line.length() && line.charAt(skip) == ' ') {
        skip++;
      }
      code.add(line.substring(skip));
      i++;
    }
    if (!closed) {
      throw new NotConvertible("A code fence is not closed.");
    }
    int depth = 0;
    for (String line : code) {
      if (line.contains("*/")) {
        throw new NotConvertible("Code that contains a comment terminator cannot be converted.");
      }
      for (int k = 0; k < line.length(); k++) {
        if (line.charAt(k) == '{') {
          depth++;
        } else if (line.charAt(k) == '}' && --depth < 0) {
          throw new NotConvertible("Code with unbalanced braces cannot be written inside {@code}.");
        }
      }
    }
    if (depth != 0) {
      throw new NotConvertible("Code with unbalanced braces cannot be written inside {@code}.");
    }
    if (!out.isEmpty() && !out.get(out.size() - 1).isEmpty()) {
      out.add("");
    }
    out.add("<pre>{@code");
    out.addAll(code);
    out.add("}</pre>");
    return i;
  }

  private static int list(String[] lines, int from, List<String> out) {
    Matcher first = LIST.matcher(lines[from]);
    first.matches();
    boolean ordered = Character.isDigit(first.group(2).charAt(0));
    List<List<String>> items = new ArrayList<>();
    int i = from;
    while (i < lines.length) {
      Matcher m = LIST.matcher(lines[i]);
      if (!m.matches() || Character.isDigit(m.group(2).charAt(0)) != ordered) {
        break;
      }
      List<String> item = new ArrayList<>();
      item.add(m.group(4) == null ? "" : m.group(4).strip());
      int width = m.group(1).length() + m.group(2).length() + 1;
      i++;
      while (i < lines.length && !lines[i].isBlank()) {
        if (LIST.matcher(lines[i]).matches()) {
          String stripped = lines[i].stripLeading();
          if (lines[i].length() - stripped.length() >= 2) {
            throw new NotConvertible("Nested lists cannot be converted.");
          }
          break;
        }
        if (isTag(lines[i]) || lines[i].stripLeading().startsWith("```")) {
          break;
        }
        item.add(lines[i].strip());
        i++;
      }
      items.add(item);
      int look = i;
      while (look < lines.length && lines[look].isBlank()) {
        look++;
      }
      if (look > i && look < lines.length) {
        Matcher next = LIST.matcher(lines[look]);
        int indent = lines[look].length() - lines[look].stripLeading().length();
        if (next.matches() && indent < 2 && Character.isDigit(next.group(2).charAt(0)) == ordered) {
          i = look;
        } else if (indent >= width) {
          throw new NotConvertible("A list item with several paragraphs cannot be converted.");
        }
      }
    }
    if (!out.isEmpty() && !out.get(out.size() - 1).isEmpty()) {
      out.add("");
    }
    out.add(ordered ? "<ol>" : "<ul>");
    for (List<String> item : items) {
      String[] converted = inline(String.join("\n", item)).split("\n", -1);
      for (int k = 0; k < converted.length; k++) {
        out.add(k == 0 ? "  <li>" + converted[k] : "  " + converted[k]);
      }
    }
    out.add(ordered ? "</ol>" : "</ul>");
    return i;
  }

  private static int paragraph(String[] lines, int from, List<String> out) {
    List<String> text = new ArrayList<>();
    int i = from;
    while (i < lines.length && !lines[i].isBlank()) {
      String stripped = lines[i].stripLeading();
      if (i > from && (isTag(lines[i]) || LIST.matcher(lines[i]).matches() || stripped.startsWith("```")
          || stripped.startsWith("~~~") || stripped.startsWith("#") || stripped.startsWith(">"))) {
        break;
      }
      if (lines[i].endsWith("  ") || lines[i].endsWith("\\")) {
        throw new NotConvertible("Hard line breaks cannot be converted.");
      }
      text.add(stripped.stripTrailing());
      i++;
    }
    String[] converted = inline(String.join("\n", text)).split("\n", -1);
    if (!out.isEmpty()) {
      if (!out.get(out.size() - 1).isEmpty()) {
        out.add("");
      }
      converted[0] = "<p>" + converted[0];
    }
    for (String line : converted) {
      out.add(line);
    }
    return i;
  }

  static String inline(String s) {
    StringBuilder sb = new StringBuilder();
    int n = s.length();
    int i = 0;
    while (i < n) {
      char c = s.charAt(i);
      switch (c) {
        case '\\' -> {
          if (i + 1 < n && Markup.isPunct(s.charAt(i + 1))) {
            html(s.charAt(i + 1), sb);
            i += 2;
          } else {
            sb.append(c);
            i++;
          }
        }
        case '`' -> i = codeSpan(s, i, sb);
        case '{' -> {
          int end = i + 1 < n && s.charAt(i + 1) == '@' ? Markup.braceEnd(s, i) : 0;
          if (end < 0) {
            throw new NotConvertible("An inline tag is not closed.");
          }
          if (end == 0) {
            sb.append(c);
            i++;
          } else {
            sb.append(s, i, end);
            i = end;
          }
        }
        case '[' -> i = link(s, i, sb);
        case '*', '_', '~' -> i = emphasis(s, i, sb);
        case '<' -> i = angle(s, i, sb);
        case '>' -> {
          sb.append("&gt;");
          i++;
        }
        case '&' -> {
          Matcher m = ENTITY.matcher(s);
          m.region(i, n);
          if (m.lookingAt()) {
            sb.append(m.group());
            i = m.end();
          } else {
            sb.append("&amp;");
            i++;
          }
        }
        default -> {
          sb.append(c);
          i++;
        }
      }
    }
    return sb.toString();
  }

  private static void html(char c, StringBuilder sb) {
    switch (c) {
      case '<' -> sb.append("&lt;");
      case '>' -> sb.append("&gt;");
      case '&' -> sb.append("&amp;");
      default -> sb.append(c);
    }
  }

  private static int codeSpan(String s, int i, StringBuilder sb) {
    int k = Markup.run(s, i, '`');
    int close = Markup.codeClose(s, i, k);
    if (close < 0) {
      sb.append(s, i, i + k);
      return i + k;
    }
    String content = s.substring(i + k, close).replace('\n', ' ');
    if (content.length() >= 2 && content.startsWith(" ") && content.endsWith(" ") && !content.isBlank()) {
      content = content.substring(1, content.length() - 1);
    }
    if (content.isBlank()) {
      throw new NotConvertible("An empty code span cannot be converted.");
    }
    if (content.contains("*/")) {
      throw new NotConvertible("Code that contains a comment terminator cannot be converted.");
    }
    int depth = 0;
    for (int p = 0; p < content.length(); p++) {
      if (content.charAt(p) == '{') {
        depth++;
      } else if (content.charAt(p) == '}' && --depth < 0) {
        throw new NotConvertible("Code with unbalanced braces cannot be written inside {@code}.");
      }
    }
    if (depth != 0) {
      throw new NotConvertible("Code with unbalanced braces cannot be written inside {@code}.");
    }
    sb.append("{@code ").append(content).append('}');
    return close + k;
  }

  private static @Nullable String singleCodeSpan(String label) {
    String s = label.strip();
    if (s.isEmpty() || s.charAt(0) != '`') {
      return null;
    }
    int k = Markup.run(s, 0, '`');
    int close = Markup.codeClose(s, 0, k);
    if (close < 0 || close + k != s.length()) {
      return null;
    }
    String content = s.substring(k, close).replace('\n', ' ');
    if (content.length() >= 2 && content.startsWith(" ") && content.endsWith(" ") && !content.isBlank()) {
      content = content.substring(1, content.length() - 1);
    }
    return content.isBlank() ? null : content;
  }

  private static int link(String s, int i, StringBuilder sb) {
    if (i > 0 && s.charAt(i - 1) == '!') {
      throw new NotConvertible("Images cannot be converted.");
    }
    int q = Markup.closeBracket(s, i);
    if (q < 0) {
      sb.append('[');
      return i + 1;
    }
    int next = q + 1;
    String inner = s.substring(i + 1, q);
    if (next < s.length() && s.charAt(next) == '(') {
      int r = Markup.closeParen(s, next);
      String url = r < 0 ? "" : s.substring(next + 1, r).strip();
      if (r < 0 || url.isEmpty() || !URL.matcher(url).matches()) {
        throw new NotConvertible("Only plain inline links can be converted.");
      }
      String label = inline(inner);
      sb.append("<a href=\"").append(url).append("\">").append(label).append("</a>");
      return r + 1;
    }
    if (next < s.length() && s.charAt(next) == '[') {
      int r = s.indexOf(']', next + 1);
      if (r < 0) {
        throw new NotConvertible("A reference link is not closed.");
      }
      String ref = s.substring(next + 1, r).strip();
      if (ref.isEmpty()) {
        throw new NotConvertible("A collapsed reference link has no unambiguous classic form.");
      }
      if (!Markup.looksLikeRef(ref, false)) {
        throw new NotConvertible("The link reference '" + ref + "' is not a Java reference.");
      }
      String code = singleCodeSpan(inner);
      if (code != null) {
        if (code.indexOf('{') >= 0 || code.indexOf('}') >= 0) {
          throw new NotConvertible("A link label holds braces.");
        }
        StringBuilder text = new StringBuilder();
        for (int k = 0; k < code.length(); k++) {
          html(code.charAt(k), text);
        }
        sb.append("{@link ").append(ref).append(' ').append(text).append('}');
      } else {
        String label = inline(inner);
        if (label.indexOf('{') >= 0) {
          throw new NotConvertible("A link label holds an inline tag.");
        }
        sb.append("{@linkplain ").append(ref).append(' ').append(label).append('}');
      }
      return r + 1;
    }
    boolean definition = next < s.length() && s.charAt(next) == ':';
    if (definition) {
      throw new NotConvertible("Link reference definitions cannot be converted.");
    }
    if (inner.indexOf('\n') < 0 && Markup.looksLikeRef(inner, true)) {
      sb.append("{@link ").append(inner.strip()).append('}');
      return q + 1;
    }
    sb.append('[');
    return i + 1;
  }

  private static int emphasis(String s, int i, StringBuilder sb) {
    char c = s.charAt(i);
    int k = Markup.run(s, i, c);
    int[] found = Markup.emphasis(s, i);
    if (found == null) {
      sb.append(s, i, i + k);
      return i + k;
    }
    if (c == '~') {
      throw new NotConvertible("Strikethrough cannot be converted.");
    }
    if (k == 3) {
      throw new NotConvertible("Combined bold and italic emphasis cannot be converted.");
    }
    String inner = inline(s.substring(i + k, found[1]));
    String tag = k == 2 ? "strong" : "em";
    sb.append('<').append(tag).append('>').append(inner).append("</").append(tag).append('>');
    return found[1] + k;
  }

  private static int angle(String s, int i, StringBuilder sb) {
    int[] tag = Markup.tag(s, i);
    if (tag != null) {
      sb.append(s, i, tag[2]);
      return tag[2];
    }
    int close = s.indexOf('>', i);
    if (close > i + 1) {
      String url = s.substring(i + 1, close);
      if ((url.startsWith("http://") || url.startsWith("https://")) && URL.matcher(url).matches()) {
        sb.append("<a href=\"").append(url).append("\">").append(url).append("</a>");
        return close + 1;
      }
    }
    sb.append("&lt;");
    return i + 1;
  }
}

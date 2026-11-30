/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.jspecify.annotations.Nullable;

/**
 * A file path pattern, as used by {@code exclude:} and {@code overrides:} in the configuration.
 *
 * <p>Patterns are matched against paths relative to the directory of the configuration file, always written with
 * forward slashes, such as {@code src/main/java/Foo.java}. The syntax is:
 *
 * <ul>
 *   <li>{@code *} matches any run of characters within one path segment.
 *   <li>{@code **} matches any run of characters across segments; {@code **}{@code /} also matches no directory at
 *       all, so {@code **}{@code /Foo.java} matches {@code Foo.java} in every directory, including the top one.
 *   <li>{@code ?} matches one character other than {@code /}.
 *   <li>{@code [abc]} and {@code [!abc]} match one character in, or not in, the set; ranges such as {@code [a-z]}
 *       work too.
 *   <li>{@code {a,b}} matches either alternative. Alternatives cannot be nested.
 *   <li>A backslash makes the next character literal.
 * </ul>
 *
 * <p>A leading {@code ./} or {@code /} is ignored, because patterns are always relative. A pattern must match the
 * whole path; there is no implicit "anywhere in the tree" rule, so use {@code **}{@code /} for that. Instances are
 * immutable and safe to share between threads.
 */
public final class Glob {

  private final String pattern;
  private final Pattern regex;

  private Glob(String pattern, Pattern regex) {
    this.pattern = pattern;
    this.regex = regex;
  }

  /**
   * Compiles a pattern.
   *
   * @param pattern the glob pattern
   * @return the compiled glob
   * @throws IllegalArgumentException if the pattern is blank or has an unclosed {@code [} or <code>{</code>
   */
  public static Glob compile(String pattern) {
    if (pattern.isBlank()) {
      throw new IllegalArgumentException("A path pattern must not be blank.");
    }
    String body = pattern;
    if (body.startsWith("./")) {
      body = body.substring(2);
    }
    while (body.startsWith("/")) {
      body = body.substring(1);
    }
    try {
      return new Glob(pattern, Pattern.compile(toRegex(pattern, body)));
    } catch (PatternSyntaxException e) {
      throw new IllegalArgumentException("Invalid path pattern '" + pattern + "'.", e);
    }
  }

  /**
   * Tells whether a relative path matches this pattern.
   *
   * @param relativePath the path relative to the configuration directory, with forward slashes
   * @return {@code true} if the whole path matches
   */
  public boolean matches(String relativePath) {
    return regex.matcher(relativePath).matches();
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof Glob that && pattern.equals(that.pattern);
  }

  @Override
  public int hashCode() {
    return pattern.hashCode();
  }

  @Override
  public String toString() {
    return pattern;
  }

  private static String toRegex(String original, String glob) {
    StringBuilder out = new StringBuilder(glob.length() * 2);
    boolean inGroup = false;
    int i = 0;
    while (i < glob.length()) {
      char c = glob.charAt(i);
      switch (c) {
        case '*' -> {
          if (i + 1 < glob.length() && glob.charAt(i + 1) == '*') {
            if (i + 2 < glob.length() && glob.charAt(i + 2) == '/') {
              out.append("(?:.*/)?");
              i += 3;
            } else {
              out.append(".*");
              i += 2;
            }
            continue;
          }
          out.append("[^/]*");
        }
        case '?' -> out.append("[^/]");
        case '{' -> {
          if (inGroup) {
            throw new IllegalArgumentException("Nested '{' in path pattern '" + original + "'.");
          }
          inGroup = true;
          out.append("(?:");
        }
        case '}' -> {
          if (inGroup) {
            inGroup = false;
            out.append(')');
          } else {
            out.append("\\}");
          }
        }
        case ',' -> out.append(inGroup ? "|" : ",");
        case '[' -> {
          int close = glob.indexOf(']', i + 1);
          if (close < 0) {
            throw new IllegalArgumentException("Unclosed '[' in path pattern '" + original + "'.");
          }
          String set = glob.substring(i + 1, close);
          out.append('[');
          if (set.startsWith("!")) {
            out.append('^');
            set = set.substring(1);
          }
          out.append(set.replace("\\", "\\\\").replace("[", "\\[").replace("&", "\\&")).append(']');
          i = close;
        }
        case '\\' -> {
          if (i + 1 >= glob.length()) {
            throw new IllegalArgumentException("Path pattern '" + original + "' ends with a backslash.");
          }
          i++;
          out.append(Pattern.quote(String.valueOf(glob.charAt(i))));
        }
        default -> {
          if ("().+^$|".indexOf(c) >= 0) {
            out.append('\\');
          }
          out.append(c);
        }
      }
      i++;
    }
    if (inGroup) {
      throw new IllegalArgumentException("Unclosed '{' in path pattern '" + original + "'.");
    }
    return out.toString();
  }

  /**
   * Returns the pattern as written.
   *
   * @return the original pattern text
   */
  public String pattern() {
    return pattern;
  }
}

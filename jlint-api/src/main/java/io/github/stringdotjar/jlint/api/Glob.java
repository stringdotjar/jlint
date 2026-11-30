/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.jspecify.annotations.Nullable;

/**
 * A file path pattern, as used by {@code exclude:} and {@code overrides:} in the configuration and by rule options
 * that list files, such as {@code allow-in}.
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
 *
 * <p>{@link #matches(String)} needs the whole path. Rules that receive an absolute file path use
 * {@link #matchesFile(Path)} or {@link #matchesAny(List, Path)} instead, which also accept a match against any
 * trailing part of the path that starts after a slash, so {@code src/test/**} works wherever the project is stored.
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
   * Tells whether any of the patterns matches a file, as {@link #matchesFile(Path)} does.
   *
   * @param patterns the glob patterns as written in the configuration
   * @param file the file to test
   * @return {@code true} if at least one pattern matches
   * @throws IllegalArgumentException if a pattern is invalid
   */
  public static boolean matchesAny(List<String> patterns, Path file) {
    for (String pattern : patterns) {
      if (compile(pattern).matchesFile(file)) {
        return true;
      }
    }
    return false;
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

  /**
   * Tells whether this pattern matches a file, either as a whole or by a trailing part of its path.
   *
   * @param file the file; backslashes are read as slashes
   * @return {@code true} if the whole path, or a part of it that starts after a slash, matches
   */
  public boolean matchesFile(Path file) {
    String path = file.toString().replace('\\', '/');
    if (regex.matcher(path).matches()) {
      return true;
    }
    for (int slash = path.indexOf('/'); slash >= 0; slash = path.indexOf('/', slash + 1)) {
      if (regex.matcher(path.substring(slash + 1)).matches()) {
        return true;
      }
    }
    return false;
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

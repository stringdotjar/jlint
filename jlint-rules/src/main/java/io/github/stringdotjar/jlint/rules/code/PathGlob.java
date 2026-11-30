/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Matches file paths against simple glob patterns.
 *
 * <p>{@code *} matches any characters except a slash, {@code **} matches anything including slashes, and {@code ?}
 * matches one character except a slash. A pattern matches a path when it matches the whole path or any trailing part
 * that starts after a slash, so {@code src/test/**} works wherever the project is stored.
 */
public final class PathGlob {

  private final Pattern pattern;

  private PathGlob(Pattern pattern) {
    this.pattern = pattern;
  }

  /**
   * Compiles a glob pattern.
   *
   * @param glob the pattern, such as {@code src/test/**}
   * @return the compiled glob
   */
  public static PathGlob compile(String glob) {
    StringBuilder regex = new StringBuilder();
    int i = 0;
    while (i < glob.length()) {
      char c = glob.charAt(i);
      if (c == '*') {
        if (i + 1 < glob.length() && glob.charAt(i + 1) == '*') {
          if (i + 2 < glob.length() && glob.charAt(i + 2) == '/') {
            regex.append("(?:.*/)?");
            i += 3;
          } else {
            regex.append(".*");
            i += 2;
          }
        } else {
          regex.append("[^/]*");
          i++;
        }
      } else if (c == '?') {
        regex.append("[^/]");
        i++;
      } else {
        regex.append(Pattern.quote(String.valueOf(c)));
        i++;
      }
    }
    return new PathGlob(Pattern.compile(regex.toString()));
  }

  /**
   * Tells whether any of the globs matches a file path.
   *
   * @param globs the compiled globs
   * @param file the path of the file, with either kind of separator
   * @return {@code true} if at least one glob matches
   */
  public static boolean matchesAny(List<PathGlob> globs, Path file) {
    String path = file.toString().replace('\\', '/');
    for (PathGlob glob : globs) {
      if (glob.matches(path)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Tells whether this glob matches a path.
   *
   * @param path the path with forward slashes
   * @return {@code true} if the glob matches the whole path or a trailing part of it
   */
  public boolean matches(String path) {
    if (pattern.matcher(path).matches()) {
      return true;
    }
    for (int slash = path.indexOf('/'); slash >= 0; slash = path.indexOf('/', slash + 1)) {
      if (pattern.matcher(path.substring(slash + 1)).matches()) {
        return true;
      }
    }
    return false;
  }
}

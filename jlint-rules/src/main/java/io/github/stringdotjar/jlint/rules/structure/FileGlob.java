/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Matches file paths against simple glob patterns, for rules that skip some files.
 *
 * <p>{@code *} matches any characters except a slash, {@code **} matches anything including slashes, and {@code ?}
 * matches one character except a slash. A pattern matches a path when it matches the whole path or any trailing part
 * that starts after a slash, so {@code **}{@code /package-info.java} works wherever the project is stored.
 */
public final class FileGlob {

  private final Pattern pattern;

  private FileGlob(Pattern pattern) {
    this.pattern = pattern;
  }

  /**
   * Compiles one glob pattern.
   *
   * @param glob the pattern, for example {@code src/test/**}
   * @return the compiled glob
   */
  public static FileGlob compile(String glob) {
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
    return new FileGlob(Pattern.compile(regex.toString()));
  }

  /**
   * Tells whether any of the patterns matches a file.
   *
   * @param globs patterns given as strings
   * @param file the file to test; backslashes are read as slashes
   * @return true when at least one pattern matches
   */
  public static boolean matchesAny(List<String> globs, Path file) {
    String path = file.toString().replace('\\', '/');
    List<FileGlob> compiled = new ArrayList<>(globs.size());
    for (String glob : globs) {
      compiled.add(compile(glob));
    }
    for (FileGlob glob : compiled) {
      if (glob.matches(path)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Tells whether this pattern matches a path.
   *
   * @param path a path with forward slashes
   * @return true when the whole path, or a part starting after a slash, matches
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

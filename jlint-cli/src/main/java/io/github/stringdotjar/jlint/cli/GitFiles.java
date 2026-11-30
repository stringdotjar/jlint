/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Asks git which files differ from the last commit. */
final class GitFiles {

  private GitFiles() {}

  /**
   * Lists the Java files that git reports as modified, added, renamed or untracked.
   *
   * <p>Deleted files are left out. Untracked files inside new directories are listed one by one.
   *
   * @param directory a directory inside the working tree
   * @return absolute, normalized paths of existing {@code .java} files
   * @throws UsageException if git cannot be started or the directory is not inside a git repository
   */
  static List<Path> changed(Path directory) throws UsageException {
    String top = new String(git(directory, "rev-parse", "--show-toplevel"), StandardCharsets.UTF_8).strip();
    Path root = Path.of(top);
    byte[] status = git(directory, "status", "--porcelain=v1", "-z", "--untracked-files=all");
    String[] entries = new String(status, StandardCharsets.UTF_8).split("\0");
    List<Path> files = new ArrayList<>();
    for (int i = 0; i < entries.length; i++) {
      String entry = entries[i];
      if (entry.length() < 4) {
        continue;
      }
      char index = entry.charAt(0);
      char tree = entry.charAt(1);
      if (index == 'R' || index == 'C') {
        i++;
      }
      if (index == 'D' || tree == 'D' || !entry.endsWith(".java")) {
        continue;
      }
      Path file = root.resolve(entry.substring(3)).toAbsolutePath().normalize();
      if (Files.isRegularFile(file)) {
        files.add(file);
      }
    }
    return files;
  }

  private static byte[] git(Path directory, String... arguments) throws UsageException {
    List<String> command = new ArrayList<>();
    command.add("git");
    command.addAll(List.of(arguments));
    ProcessBuilder builder = new ProcessBuilder(command).directory(directory.toFile());
    builder.redirectError(ProcessBuilder.Redirect.DISCARD);
    try {
      Process process = builder.start();
      byte[] output = process.getInputStream().readAllBytes();
      if (process.waitFor() != 0) {
        throw new UsageException("--changed needs a git repository, but " + directory + " is not inside one.");
      }
      return output;
    } catch (IOException e) {
      throw new UsageException("--changed needs git, which cannot be run: " + e.getMessage());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new UsageException("Interrupted while asking git for the changed files.");
    }
  }
}

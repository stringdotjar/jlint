/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChangedFilesTest {

  @TempDir
  Path dir;

  Project project;

  @BeforeEach
  void setUp() throws IOException {
    project = new Project(dir);
  }

  private static boolean git(Path where, String... args) {
    String[] command = new String[args.length + 7];
    command[0] = "git";
    command[1] = "-c";
    command[2] = "user.name=Test";
    command[3] = "-c";
    command[4] = "user.email=test@example.com";
    command[5] = "-c";
    command[6] = "commit.gpgsign=false";
    System.arraycopy(args, 0, command, 7, args.length);
    try {
      Process process = new ProcessBuilder(command).directory(where.toFile()).redirectErrorStream(true)
          .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
      return process.waitFor(30, TimeUnit.SECONDS) && process.exitValue() == 0;
    } catch (IOException | InterruptedException e) {
      return false;
    }
  }

  private void repository() throws IOException {
    assumeTrue(git(dir, "init", "-q"));
    project.write("src/Old.java", "class Old { // TODO\n}\n");
    project.write("src/Gone.java", "class Gone { // TODO\n}\n");
    project.write("src/Renamed.java", "class Renamed {}\n");
    assertTrue(git(dir, "add", "-A"));
    assertTrue(git(dir, "commit", "-q", "-m", "first"));
  }

  @Test
  void onlyChangedFilesAreLinted() throws IOException {
    repository();
    Project.Result untouched = project.check("--changed");
    assertEquals(0, untouched.status());
    assertTrue(untouched.err().contains("No changed Java files."));

    project.write("src/New.java", "class New { // TODO\n}\n");
    Files.delete(dir.resolve("src/Gone.java"));
    Project.Result result = project.check("--changed");
    assertEquals(1, result.status());
    assertTrue(result.out().contains("src/New.java"));
    assertTrue(!result.out().contains("Old.java"));
  }

  @Test
  void modifiedStagedAndRenamedFilesCount() throws IOException {
    repository();
    project.write("src/Old.java", "class Old { // TODO again\n}\n");
    assertTrue(git(dir, "mv", "src/Renamed.java", "src/Moved.java"));
    project.write("src/Moved.java", "class Moved { // TODO\n}\n");
    project.write("notes.txt", "TODO\n");
    Project.Result result = project.check("--changed");
    assertEquals(1, result.status());
    assertTrue(result.out().contains("src/Old.java"));
    assertTrue(result.out().contains("src/Moved.java"));
    assertTrue(result.out().contains("2 problems"));
  }

  @Test
  void pathsNarrowTheChangedFiles() throws IOException {
    repository();
    project.write("src/New.java", "class New { // TODO\n}\n");
    project.write("other/Other.java", "class Other { // TODO\n}\n");
    Project.Result result = project.check("--changed", "other");
    assertEquals(1, result.status());
    assertTrue(result.out().contains("other/Other.java"));
    assertTrue(!result.out().contains("New.java"));
  }

  @Test
  void fixWorksOnChangedFiles() throws IOException {
    repository();
    project.write("src/New.java", "class New { // TODO\n}\n");
    Project.Result result = project.run("fix", "--changed", "--no-cache");
    assertEquals(0, result.status());
    assertTrue(project.read("src/New.java").contains("DONE"));
    assertTrue(project.read("src/Old.java").contains("TODO"));
  }

  @Test
  void outsideARepositoryIsAUsageError(@TempDir Path plain) throws IOException {
    Project.Result result = new Project(plain).check("--changed");
    assumeTrue(result.status() == 2, "the system temp directory is itself inside a git repository");
    assertTrue(result.err().contains("--changed needs"));
  }
}

/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** A temporary project directory that runs the command against itself. */
final class Project {

  static final String CONFIG = "extends: []\nrules:\n  fixture/no-todo: error\n  fixture/no-fixme: warn\n";

  final Path dir;

  Project(Path dir) throws IOException {
    this.dir = dir;
    write("jlint.yml", CONFIG);
  }

  Path write(String relative, String text) throws IOException {
    Path file = dir.resolve(relative);
    Files.createDirectories(file.getParent());
    Files.writeString(file, text, StandardCharsets.UTF_8);
    return file;
  }

  String read(String relative) throws IOException {
    return Files.readString(dir.resolve(relative), StandardCharsets.UTF_8);
  }

  Result run(String... args) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ByteArrayOutputStream err = new ByteArrayOutputStream();
    int status = Main.run(args, new PrintStream(out, true, StandardCharsets.UTF_8),
        new PrintStream(err, true, StandardCharsets.UTF_8), dir);
    return new Result(status, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
  }

  Result check(String... args) {
    String[] all = new String[args.length + 2];
    all[0] = "check";
    all[1] = "--no-cache";
    System.arraycopy(args, 0, all, 2, args.length);
    return run(all);
  }

  record Result(int status, String out, String err) {}
}

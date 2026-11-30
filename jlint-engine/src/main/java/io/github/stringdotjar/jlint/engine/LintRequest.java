/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Describes one lint run: which files to check and how much compiler work is allowed.
 *
 * <p>Think of it as the order slip you hand to the {@link Linter}. Build it with {@link #builder()}:
 *
 * <pre>{@code
 * LintRequest request = LintRequest.builder()
 *     .root(Path.of("src/main/java"))
 *     .typed(true)
 *     .classpath(List.of(Path.of("libs/dep.jar")))
 *     .build();
 * }</pre>
 *
 * <p>Relative paths are resolved against the base directory, never against the process working directory. Files and
 * discovered roots are both filtered by the {@code exclude} globs of the configuration.
 *
 * @param files source files to check
 * @param roots directories searched recursively for {@code .java} files
 * @param baseDirectory the directory relative paths are resolved against, or {@code null} for the configuration's
 *     base directory
 * @param classpath the class path used when {@code typed} is {@code true}
 * @param release the Java release passed to javac, or {@code null} for the configured one
 * @param typed whether typed rules may run, which makes javac attribute the sources
 * @param baseline the baseline file to apply, or {@code null} for the one named in the configuration
 * @param useBaseline whether a baseline is applied at all
 * @param cacheDir the directory of the incremental cache, or {@code null} to run without a cache
 * @param batchSize how many files share one javac task
 */
public record LintRequest(List<Path> files, List<Path> roots, @Nullable Path baseDirectory, List<Path> classpath,
    @Nullable Integer release, boolean typed, @Nullable Path baseline, boolean useBaseline,
    @Nullable Path cacheDir, int batchSize) {

  /** The default number of files parsed by one javac task. */
  public static final int DEFAULT_BATCH_SIZE = 200;

  /**
   * Validates and copies the components.
   *
   * @throws IllegalArgumentException if the batch size is below 1 or the release is below 8
   */
  public LintRequest {
    files = List.copyOf(files);
    roots = List.copyOf(roots);
    classpath = List.copyOf(classpath);
    if (batchSize < 1) {
      throw new IllegalArgumentException("batchSize must be at least 1, got " + batchSize);
    }
    if (release != null && release < 8) {
      throw new IllegalArgumentException("release must be at least 8, got " + release);
    }
  }

  /**
   * Starts a builder with no files, untyped analysis, the configured baseline and no cache.
   *
   * @return a new builder
   */
  public static Builder builder() {
    return new Builder();
  }

  /** Builds {@link LintRequest} values. */
  public static final class Builder {

    private final List<Path> files = new ArrayList<>();
    private final List<Path> roots = new ArrayList<>();
    private List<Path> classpath = List.of();
    private @Nullable Path baseDirectory;
    private @Nullable Integer release;
    private @Nullable Path baseline;
    private @Nullable Path cacheDir;
    private int batchSize = DEFAULT_BATCH_SIZE;
    private boolean typed;
    private boolean useBaseline = true;

    private Builder() {}

    /**
     * Adds a source file.
     *
     * @param file the file to check
     * @return this builder
     */
    public Builder file(Path file) {
      files.add(file);
      return this;
    }

    /**
     * Adds several source files.
     *
     * @param more the files to check
     * @return this builder
     */
    public Builder files(List<Path> more) {
      files.addAll(more);
      return this;
    }

    /**
     * Adds a directory that is searched recursively for {@code .java} files.
     *
     * @param root the directory
     * @return this builder
     */
    public Builder root(Path root) {
      roots.add(root);
      return this;
    }

    /**
     * Sets the class path for typed analysis.
     *
     * @param entries jar files or class directories
     * @return this builder
     */
    public Builder classpath(List<Path> entries) {
      this.classpath = List.copyOf(entries);
      return this;
    }

    /**
     * Creates the request.
     *
     * @return the request
     */
    public LintRequest build() {
      return new LintRequest(files, roots, baseDirectory, classpath, release, typed, baseline, useBaseline, cacheDir,
          batchSize);
    }

    /**
     * Sets the base directory for relative paths and for paths printed in a baseline.
     *
     * @param directory the directory
     * @return this builder
     */
    public Builder baseDirectory(Path directory) {
      this.baseDirectory = directory;
      return this;
    }

    /**
     * Sets the Java release handed to javac, overriding the configured one.
     *
     * @param value the release, at least 8
     * @return this builder
     */
    public Builder release(int value) {
      this.release = value;
      return this;
    }

    /**
     * Turns typed analysis on or off.
     *
     * @param value {@code true} to let typed rules run
     * @return this builder
     */
    public Builder typed(boolean value) {
      this.typed = value;
      return this;
    }

    /**
     * Sets the baseline file, overriding the one in the configuration.
     *
     * @param file the baseline file
     * @return this builder
     */
    public Builder baseline(Path file) {
      this.baseline = file;
      return this;
    }

    /**
     * Turns the baseline off, which is how a new baseline is generated from all findings.
     *
     * @param value {@code false} to ignore any baseline
     * @return this builder
     */
    public Builder useBaseline(boolean value) {
      this.useBaseline = value;
      return this;
    }

    /**
     * Sets the incremental cache directory.
     *
     * @param directory the directory, created when needed
     * @return this builder
     */
    public Builder cacheDir(Path directory) {
      this.cacheDir = directory;
      return this;
    }

    /**
     * Sets how many files are parsed by one javac task.
     *
     * @param size the batch size, at least 1
     * @return this builder
     */
    public Builder batchSize(int size) {
      this.batchSize = size;
      return this;
    }

  }
}

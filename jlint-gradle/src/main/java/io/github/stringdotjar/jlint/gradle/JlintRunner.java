/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import java.util.ServiceLoader;

/**
 * The entry point of the linter inside the worker process.
 *
 * <p>The plugin itself is compiled for an old JDK so that it loads on any Gradle daemon, but the linter needs the
 * newest one. This small interface bridges the two: it is compiled with the plugin, while its only implementation
 * lives in the worker jar that is resolved with the {@code jlint} configuration and found through
 * {@link ServiceLoader}. The daemon never loads that implementation.
 */
public interface JlintRunner {

  /**
   * Runs the linter as described by the parameters.
   *
   * @param parameters what to do and where to write the results
   * @throws Exception if the run cannot be carried out; findings are not failures and go to the result file
   */
  void run(JlintWorkParameters parameters) throws Exception;
}

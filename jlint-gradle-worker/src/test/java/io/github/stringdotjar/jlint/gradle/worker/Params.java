/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle.worker;

import io.github.stringdotjar.jlint.gradle.JlintWorkParameters;

/** A concrete parameter object that Gradle can instantiate for tests. */
public abstract class Params implements JlintWorkParameters {

  /** Creates the parameters. */
  public Params() {}
}

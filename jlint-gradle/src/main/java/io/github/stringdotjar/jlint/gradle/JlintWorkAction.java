/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import java.util.Iterator;
import java.util.ServiceLoader;
import org.gradle.api.GradleException;
import org.gradle.workers.WorkAction;

/**
 * The work action that Gradle starts in the forked worker process.
 *
 * <p>It does nothing but look up the {@link JlintRunner} of the worker jar and call it, so this class never refers
 * to a class that was compiled for a newer JDK than the daemon's.
 */
public abstract class JlintWorkAction implements WorkAction<JlintWorkParameters> {

  /** Creates the action; Gradle calls this inside the worker. */
  public JlintWorkAction() {}

  @Override
  public void execute() {
    Iterator<JlintRunner> runners = ServiceLoader.load(JlintRunner.class, JlintRunner.class.getClassLoader())
        .iterator();
    if (!runners.hasNext()) {
      throw new GradleException("The jlint worker jar is missing from the 'jlint' configuration.");
    }
    try {
      runners.next().run(getParameters());
    } catch (RuntimeException e) {
      throw e;
    } catch (Exception e) {
      throw new GradleException("jlint failed: " + e.getMessage(), e);
    }
  }
}

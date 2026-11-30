/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.report;

import io.github.stringdotjar.jlint.api.Finding;
import java.io.IOException;
import java.util.Collection;

/**
 * Writes a set of findings in one output format.
 *
 * <p>A reporter receives every finding of a run at once, so formats that need a document around the findings (JSON,
 * SARIF) or a summary line (console) can produce it. Reporters sort findings with {@link Finding#ORDER} so that
 * output is stable, and they never close the output they write to.
 */
public interface Reporter {

  /**
   * Writes the findings.
   *
   * @param findings every finding of the run, in any order; may be empty
   * @param out where to write the report
   * @throws IOException if writing to {@code out} fails
   */
  void write(Collection<Finding> findings, Appendable out) throws IOException;
}

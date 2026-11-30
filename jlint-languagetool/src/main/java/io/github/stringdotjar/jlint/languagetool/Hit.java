/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.languagetool;

import java.util.List;

/**
 * One finding of LanguageTool, in the coordinates of the text that was checked.
 *
 * @param from the first index of the match in the checked text
 * @param to the exclusive end index of the match in the checked text
 * @param message the message, already cleaned of LanguageTool markup, with the rule id and suggestions
 * @param suggestions the suggested replacements, at most three
 * @param single whether LanguageTool offered exactly one replacement
 * @param replacement the one replacement when {@code single}, otherwise an empty string
 */
record Hit(int from, int to, String message, List<String> suggestions, boolean single, String replacement) {}

/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionException;
import io.github.stringdotjar.jlint.api.OptionProblem;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.api.TextEdit;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks that the modifiers and annotations of a declaration are written in a consistent order.
 *
 * <p>Think of modifiers as the words of a sentence: {@code public static final int X} reads naturally, while
 * {@code final static public int X} is legal but jarring. A fixed order makes every declaration look the same, so
 * your eyes learn where to find the visibility and the {@code static} or {@code final} part.
 *
 * <p>The order comes from the {@code order} option and defaults to the order recommended by the Java Language
 * Specification. Annotations must come before keyword modifiers, with one exception: annotations written directly in
 * front of the type, as in {@code public @Nullable String name()}, are allowed by default because they may be type
 * annotations, which a syntax-only tool cannot tell apart from declaration annotations.
 *
 * <p>The fix rewrites the modifiers in the right order and keeps the whitespace between them as it was.
 */
public final class ModifierOrderRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "modifier-order";

  private static final String ANNOTATIONS = "annotations";

  private static final List<String> DEFAULT_ORDER = List.of(ANNOTATIONS, "public", "protected", "private",
      "abstract", "static", "final", "sealed", "non-sealed", "transient", "volatile", "synchronized", "native",
      "strictfp", "default");

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.STYLE)
      .fixable()
      .tier(Tier.SYNTAX)
      .level(Level.WARN)
      .summary("Requires modifiers and annotations to be written in a consistent order.")
      .description("""
          Modifiers such as public, static and final can be written in any order, but a fixed order makes \
          declarations easier to scan. The default order is the one recommended by the Java Language \
          Specification: annotations, public, protected, private, abstract, static, final, sealed, non-sealed, \
          transient, volatile, synchronized, native, strictfp, default. The rule reports the first modifier that is \
          out of place and offers a fix that sorts all of them.""")
      .option(OptionSpec.stringList("order", DEFAULT_ORDER, """
          The modifiers from first to last. Use the keyword itself (such as "public") or "annotations" for \
          annotations. Modifiers that are not listed are not checked."""))
      .option(OptionSpec.bool("annotations-first", true, """
          Whether annotations must come before all keyword modifiers. When false, annotations are ordered by their \
          position in the order option, and ignored if "annotations" is not listed."""))
      .option(OptionSpec.bool("allow-trailing-annotations", true, """
          Whether annotations written after the last keyword modifier are allowed, as in "public @Nullable String \
          name()". They may be type annotations, which belong next to the type."""))
      .example(CodeExample.good("""
          public class Counter {

            private static final int LIMIT = 10;

            @Override
            public synchronized String toString() {
              return "Counter";
            }
          }
          """))
      .example(CodeExample.good("""
          public class Names {

            public @Deprecated String name() {
              return "name";
            }
          }
          """, "An annotation directly in front of the type is allowed by default."))
      .example(CodeExample.bad("""
          public class Counter {

            final static private int LIMIT = 10;
          }
          """, "Write the modifiers as private static final."))
      .example(CodeExample.bad("""
          public class Counter {

            public @Deprecated static void reset() {}
          }
          """, "The annotation is followed by a keyword modifier, so it must move to the front."))
      .build();

  /** Creates the rule. */
  public ModifierOrderRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public List<OptionProblem> validate(RuleOptions options) {
    return OptionProblem.collect(() -> ranks(options));
  }

  @Override
  public FileCheck start(RuleContext ctx) {
    RuleOptions options = ctx.options();
    return new Check(ctx, ranks(options), options.bool("annotations-first"),
        options.bool("allow-trailing-annotations"));
  }

  private static Map<String, Integer> ranks(RuleOptions options) {
    Map<String, Integer> ranks = new HashMap<>();
    List<String> order = options.stringList("order");
    for (int i = 0; i < order.size(); i++) {
      String entry = order.get(i);
      if (!entry.equals(ANNOTATIONS) && !Modifiers.KEYWORDS.contains(entry)) {
        throw new OptionException("order", "Option 'order' of rule '" + ID + "' lists '" + entry
            + "', which is not a modifier. Use one of " + Modifiers.KEYWORDS + " or 'annotations'.");
      }
      if (ranks.put(entry, i) != null) {
        throw new OptionException("order", "Option 'order' of rule '" + ID + "' lists '" + entry + "' twice.");
      }
    }
    return ranks;
  }

  private static final class Check implements FileCheck {

    private final RuleContext ctx;
    private final Map<String, Integer> ranks;
    private final Set<Integer> seen = new HashSet<>();
    private final boolean annotationsFirst;
    private final boolean allowTrailing;

    Check(RuleContext ctx, Map<String, Integer> ranks, boolean annotationsFirst, boolean allowTrailing) {
      this.ctx = ctx;
      this.ranks = ranks;
      this.annotationsFirst = annotationsFirst;
      this.allowTrailing = allowTrailing;
    }

    @Override
    public Set<Tree.Kind> kinds() {
      return Modifiers.DECLARATIONS;
    }

    @Override
    public void enter(TreePath path) {
      List<ModifierToken> tokens = Modifiers.lex(ctx, Modifiers.of(path.getLeaf()));
      if (tokens.size() < 2 || !seen.add(tokens.getFirst().start())) {
        return;
      }
      int lastKeyword = -1;
      for (int i = 0; i < tokens.size(); i++) {
        if (!tokens.get(i).annotation()) {
          lastKeyword = i;
        }
      }
      List<ModifierToken> slots = new ArrayList<>();
      List<Integer> slotRanks = new ArrayList<>();
      for (int i = 0; i < tokens.size(); i++) {
        ModifierToken token = tokens.get(i);
        Integer rank;
        if (token.annotation()) {
          if (annotationsFirst) {
            rank = i > lastKeyword && allowTrailing ? null : Integer.valueOf(-1);
          } else {
            rank = ranks.get(ANNOTATIONS);
          }
        } else {
          rank = ranks.get(token.text());
        }
        if (rank != null) {
          slots.add(token);
          slotRanks.add(rank);
        }
      }
      ModifierToken offender = null;
      ModifierToken culprit = null;
      int max = Integer.MIN_VALUE;
      ModifierToken maxToken = null;
      for (int i = 0; i < slots.size(); i++) {
        int rank = slotRanks.get(i);
        if (rank < max && culprit == null) {
          culprit = slots.get(i);
          offender = maxToken;
        }
        if (rank >= max) {
          max = rank;
          maxToken = slots.get(i);
        }
      }
      if (culprit == null) {
        return;
      }
      List<Integer> sortedIndexes = new ArrayList<>();
      for (int i = 0; i < slots.size(); i++) {
        sortedIndexes.add(i);
      }
      sortedIndexes.sort((a, b) -> Integer.compare(slotRanks.get(a), slotRanks.get(b)));
      List<TextEdit> edits = new ArrayList<>();
      for (int i = 0; i < slots.size(); i++) {
        ModifierToken slot = slots.get(i);
        ModifierToken replacement = slots.get(sortedIndexes.get(i));
        if (slot != replacement) {
          edits.add(TextEdit.replace(slot.start(), slot.end(), replacement.text()));
        }
      }
      String message = (culprit.annotation() ? "Annotation" : "Modifier") + " '" + culprit.name()
          + "' should come before '" + offender.name() + "'.";
      ctx.report(message, culprit.start(), culprit.end(), new Fix("Put the modifiers in the configured order.", edits));
    }
  }
}

/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ModifiersTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import io.github.stringdotjar.jlint.api.RuleContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Reads the modifiers of a declaration from the source text, in the order they were written.
 *
 * <p>The javac tree only offers the modifiers as an unordered set of flags, and it adds flags the author never wrote
 * (such as {@code public static final} on an enum constant). Reading the text gives the truth.
 */
final class Modifiers {

  static final Set<String> KEYWORDS = Set.of("public", "protected", "private", "abstract", "static", "final",
      "sealed", "non-sealed", "transient", "volatile", "synchronized", "native", "strictfp", "default");

  static final Set<Tree.Kind> DECLARATIONS = Set.of(Tree.Kind.CLASS, Tree.Kind.INTERFACE, Tree.Kind.ENUM,
      Tree.Kind.RECORD, Tree.Kind.ANNOTATION_TYPE, Tree.Kind.METHOD, Tree.Kind.VARIABLE);

  private Modifiers() {}

  static @Nullable ModifiersTree of(Tree declaration) {
    return switch (declaration) {
      case ClassTree c -> c.getModifiers();
      case MethodTree m -> m.getModifiers();
      case VariableTree v -> v.getModifiers();
      default -> null;
    };
  }

  static List<ModifierToken> lex(RuleContext ctx, @Nullable ModifiersTree mods) {
    List<ModifierToken> out = new ArrayList<>();
    if (mods == null) {
      return out;
    }
    long first = ctx.positions().getStartPosition(ctx.compilationUnit(), mods);
    long last = ctx.positions().getEndPosition(ctx.compilationUnit(), mods);
    if (first < 0 || last < first) {
      return out;
    }
    String s = ctx.source();
    int end = (int) last;
    int pos = (int) first;
    while (pos < end) {
      pos = Source.skipTrivia(s, pos, end);
      if (pos >= end) {
        break;
      }
      char c = s.charAt(pos);
      if (c == '@') {
        int nameStart = Source.skipTrivia(s, pos + 1, end);
        int nameEnd = Source.identEnd(s, nameStart, end);
        if (nameEnd == nameStart || s.startsWith("interface", nameStart) && nameEnd - nameStart == 9) {
          break;
        }
        int q = nameEnd;
        while (true) {
          int dot = Source.skipTrivia(s, q, end);
          if (dot >= end || s.charAt(dot) != '.') {
            break;
          }
          int segment = Source.skipTrivia(s, dot + 1, end);
          int segmentEnd = Source.identEnd(s, segment, end);
          if (segmentEnd == segment) {
            break;
          }
          q = segmentEnd;
        }
        int paren = Source.skipTrivia(s, q, end);
        if (paren < end && s.charAt(paren) == '(') {
          q = Source.matchParen(s, paren, end);
        }
        out.add(new ModifierToken(s.substring(pos, q), pos, q, true));
        pos = q;
      } else if (Character.isJavaIdentifierStart(c)) {
        int wordEnd = Source.identEnd(s, pos, end);
        if (wordEnd - pos == 3 && s.startsWith("non", pos) && s.startsWith("-sealed", wordEnd)) {
          wordEnd += 7;
        }
        String word = s.substring(pos, wordEnd);
        if (KEYWORDS.contains(word)) {
          out.add(new ModifierToken(word, pos, wordEnd, false));
        }
        pos = wordEnd;
      } else {
        pos++;
      }
    }
    return out;
  }
}

/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.TextEdit;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.lang.model.element.Modifier;

/**
 * Reports modifiers that the Java language already implies, so writing them adds noise and no meaning.
 *
 * <p>Think of it as removing "wet water" from a text. For example, every method of an interface is already
 * {@code public}, so {@code public void run();} says the same thing twice. The rule knows these cases:
 *
 * <ul>
 *   <li>{@code public} and {@code abstract} on interface and annotation methods.
 *   <li>{@code public}, {@code static} and {@code final} on interface fields.
 *   <li>{@code public} and {@code static} on types nested in an interface.
 *   <li>{@code static} on nested interfaces, enums, records and annotation types, which are always static.
 *   <li>{@code abstract} on interfaces and {@code final} on records.
 *   <li>{@code private} on enum constructors, which are always private.
 *   <li>{@code final} on methods of final classes, records and anonymous classes.
 *   <li>{@code final} on try-with-resources variables.
 *   <li>{@code strictfp} when the configured Java release is 17 or newer.
 * </ul>
 *
 * <p>The fix deletes the modifier and the whitespace after it.
 */
public final class RedundantModifierRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "redundant-modifier";

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.STYLE)
      .fixable()
      .tier(Tier.SYNTAX)
      .level(Level.WARN)
      .summary("Reports modifiers that the language already implies.")
      .description("""
          Some modifiers are implied by where a declaration appears: interface methods are public and abstract, \
          interface fields are public static final, nested interfaces, enums and records are static, records are \
          final, enum constructors are private, and so on. Writing them out is noise. The rule reports each such \
          modifier and offers a fix that deletes it.""")
      .example(CodeExample.good("""
          public interface Shape {

            double SIDES = 4;

            double area();
          }
          """))
      .example(CodeExample.good("""
          public class Box {

            public static final int SIZE = 3;

            public final void open() {}
          }
          """, "Class members are not implicitly public, static or final."))
      .example(CodeExample.bad("""
          public interface Shape {

            public static final double SIDES = 4;

            public abstract double area();
          }
          """, "Interface fields and methods already have these modifiers."))
      .example(CodeExample.bad("""
          public final class Box {

            public static enum Size { SMALL, LARGE }

            public final void open() {}
          }
          """, "A nested enum is always static, and a method of a final class cannot be overridden anyway."))
      .build();

  /** Creates the rule. */
  public RedundantModifierRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public FileCheck start(RuleContext ctx) {
    return new Check(ctx);
  }

  private static final class Check implements FileCheck {

    private final RuleContext ctx;
    private final Set<Integer> seen = new HashSet<>();
    private final boolean strictImplied;

    Check(RuleContext ctx) {
      this.ctx = ctx;
      this.strictImplied = ctx.settings().javaRelease() >= 17;
    }

    @Override
    public Set<Tree.Kind> kinds() {
      return Modifiers.DECLARATIONS;
    }

    @Override
    public void enter(TreePath path) {
      List<ModifierToken> tokens = Modifiers.lex(ctx, Modifiers.of(path.getLeaf()));
      if (tokens.isEmpty() || !seen.add(tokens.getFirst().start())) {
        return;
      }
      Tree leaf = path.getLeaf();
      Tree parent = path.getParentPath().getLeaf();
      for (ModifierToken token : tokens) {
        if (token.annotation()) {
          continue;
        }
        String reason = reason(leaf, parent, token.text());
        if (reason != null) {
          int end = deletionEnd(token);
          ctx.report("The modifier '" + token.text() + "' is redundant " + reason + ".", token.start(),
              token.end(), Fix.of("Remove the redundant modifier.", TextEdit.delete(token.start(), end)));
        }
      }
    }

    private String reason(Tree leaf, Tree parent, String modifier) {
      boolean inInterface = Declarations.isInterfaceLike(parent);
      if (modifier.equals("strictfp") && strictImplied) {
        return "because floating-point math is always strict since Java 17";
      }
      return switch (leaf) {
        case MethodTree method -> methodReason(method, parent, inInterface, modifier);
        case VariableTree _ -> variableReason(parent, inInterface, modifier);
        case ClassTree type -> typeReason(type, parent, inInterface, modifier);
        default -> null;
      };
    }

    private String methodReason(MethodTree method, Tree parent, boolean inInterface, String modifier) {
      if (inInterface && (modifier.equals("public") || modifier.equals("abstract"))) {
        return "because interface methods are implicitly " + modifier;
      }
      if (parent.getKind() == Tree.Kind.ENUM && method.getName().contentEquals("<init>")
          && modifier.equals("private")) {
        return "because enum constructors are always private";
      }
      if (modifier.equals("final") && parent instanceof ClassTree owner && isEffectivelyFinal(owner)) {
        return "because the methods of a final class, record or anonymous class cannot be overridden";
      }
      return null;
    }

    private String variableReason(Tree parent, boolean inInterface, String modifier) {
      if (inInterface && (modifier.equals("public") || modifier.equals("static") || modifier.equals("final"))) {
        return "because interface fields are implicitly public, static and final";
      }
      if (parent.getKind() == Tree.Kind.TRY && modifier.equals("final")) {
        return "because try-with-resources variables are implicitly final";
      }
      return null;
    }

    private String typeReason(ClassTree type, Tree parent, boolean inInterface, String modifier) {
      Tree.Kind kind = type.getKind();
      if (modifier.equals("abstract") && kind == Tree.Kind.INTERFACE) {
        return "because interfaces are implicitly abstract";
      }
      if (modifier.equals("final") && kind == Tree.Kind.RECORD) {
        return "because records are implicitly final";
      }
      if (!Declarations.isType(parent)) {
        return null;
      }
      if (inInterface && (modifier.equals("public") || modifier.equals("static"))) {
        return "because types nested in an interface are implicitly public and static";
      }
      if (modifier.equals("static") && kind != Tree.Kind.CLASS) {
        String what = kind == Tree.Kind.ANNOTATION_TYPE ? "annotation type" : kind.name().toLowerCase(Locale.ROOT);
        return "because a nested " + what + " is implicitly static";
      }
      return null;
    }

    private boolean isEffectivelyFinal(ClassTree owner) {
      return owner.getKind() == Tree.Kind.RECORD
          || owner.getKind() == Tree.Kind.CLASS && owner.getSimpleName().isEmpty()
          || owner.getModifiers().getFlags().contains(Modifier.FINAL);
    }

    private int deletionEnd(ModifierToken token) {
      String s = ctx.source();
      int next = token.end();
      while (next < s.length() && Character.isWhitespace(s.charAt(next))) {
        next++;
      }
      if (s.startsWith("//", next) || s.startsWith("/*", next)) {
        next = token.end();
        while (next < s.length() && (s.charAt(next) == ' ' || s.charAt(next) == '\t')) {
          next++;
        }
      }
      return next;
    }
  }
}

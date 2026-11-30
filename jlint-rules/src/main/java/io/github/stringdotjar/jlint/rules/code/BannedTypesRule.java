/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Glob;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionProblem;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Bans the use of chosen types, such as a collection class that a project replaces with its own leaner one.
 *
 * <p>List the fully qualified names in the {@code types} option. Every place the type shows up is reported:
 * declarations of fields, locals, parameters and return types, type arguments, {@code extends} and
 * {@code implements} clauses, instantiations ({@code new X<>()}, {@code X::new}), static member access
 * ({@code X.of(...)}) and fully qualified uses ({@code java.util.X}). Imports themselves are not reported, because
 * every use is.
 *
 * <p>The rule is import based, because it sees syntax only and never resolves types. A simple name such as
 * {@code ArrayList} is matched to the banned type {@code java.util.ArrayList} when the file has the single-type
 * import {@code import java.util.ArrayList;}, when it has a star import of the same package
 * ({@code import java.util.*;}), or when the type lives in {@code java.lang}. A type from the file's own package
 * and a local variable that shares a type's simple name are not understood, so a rare false positive or false
 * negative is possible.
 *
 * <p>Use {@code allow-in} to let some files, such as tests, use the types.
 */
public final class BannedTypesRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "banned-types";

  private static final Map<String, Object> EXAMPLE_OPTIONS = Map.of("types", List.of("java.util.Vector"));

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.STYLE)
      .tier(Tier.SYNTAX)
      .level(Level.OFF)
      .summary("Bans the use of the types listed in the types option.")
      .description("""
          Reports every use of the fully qualified types listed in the types option: declarations, type \
          arguments, extends and implements clauses, instantiations, method references such as X::new, static \
          member access and fully qualified names. Simple names are resolved through the imports of the file, so \
          the rule works without compiling the project. Nothing is banned by default. Files that match a glob of \
          the allow-in option are skipped.""")
      .option(OptionSpec.stringList("types", List.of(), """
          Fully qualified names of the banned types, for example "java.util.ArrayList". A nested type is written \
          with dots, for example "java.util.Map.Entry"."""))
      .option(OptionSpec.string("message", "The type '{type}' is banned here.", """
          The message of each finding. The text {type} is replaced by the fully qualified name of the banned \
          type."""))
      .option(OptionSpec.stringList("allow-in", List.of(), """
          Globs of file paths where the banned types may be used, such as "src/test/**". A glob matches the whole \
          path or any trailing part of it. Supported are * (no slash), ** (any path) and ?."""))
      .example(CodeExample.good("""
          import java.util.List;

          class Names {

            private final List<String> names = List.of("a", "b");
          }
          """, "Other types are fine.").with(EXAMPLE_OPTIONS))
      .example(CodeExample.bad("""
          import java.util.Vector;

          class Names {

            private final Vector<String> names = new Vector<>();
          }
          """, "The declaration and the instantiation are reported.").with(EXAMPLE_OPTIONS))
      .build();

  /** Creates the rule. */
  public BannedTypesRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public List<OptionProblem> validate(RuleOptions options) {
    return OptionProblem.invalidGlobs("allow-in", options.stringList("allow-in"));
  }

  @Override
  public @Nullable FileCheck start(RuleContext ctx) {
    List<String> types = ctx.options().stringList("types");
    if (types.isEmpty()) {
      return null;
    }
    if (Glob.matchesAny(ctx.options().stringList("allow-in"), ctx.file())) {
      return null;
    }
    return new Check(ctx, new HashSet<>(types), ctx.options().string("message"));
  }

  private static final class Check implements FileCheck {

    private final RuleContext ctx;
    private final Set<String> banned;
    private final String message;
    private final Map<String, String> firstSegments = new HashMap<>();
    private final int importsEnd;

    Check(RuleContext ctx, Set<String> banned, String message) {
      this.ctx = ctx;
      this.banned = banned;
      this.message = message;
      Set<String> stars = new HashSet<>();
      stars.add("java.lang");
      Map<String, String> singles = new HashMap<>();
      int limit = ctx.compilationUnit().getPackage() == null ? 0
          : Declarations.end(ctx, ctx.compilationUnit().getPackage());
      for (ImportTree tree : ctx.compilationUnit().getImports()) {
        limit = Math.max(limit, Declarations.end(ctx, tree));
        if (tree.isStatic()) {
          continue;
        }
        String name = tree.getQualifiedIdentifier().toString();
        if (name.endsWith(".*")) {
          stars.add(name.substring(0, name.length() - 2));
        } else {
          singles.put(name.substring(name.lastIndexOf('.') + 1), name);
        }
      }
      this.importsEnd = limit;
      for (String type : banned) {
        for (String star : stars) {
          if (type.startsWith(star + ".")) {
            String rest = type.substring(star.length() + 1);
            int dot = rest.indexOf('.');
            String first = dot < 0 ? rest : rest.substring(0, dot);
            firstSegments.put(first, star + "." + first);
          }
        }
      }
      firstSegments.putAll(singles);
    }

    @Override
    public Set<Tree.Kind> kinds() {
      return Set.of(Tree.Kind.IDENTIFIER, Tree.Kind.MEMBER_SELECT);
    }

    @Override
    public void enter(TreePath path) {
      Tree leaf = path.getLeaf();
      if (Declarations.start(ctx, leaf) < importsEnd) {
        return;
      }
      String resolved = switch (leaf) {
        case IdentifierTree identifier -> firstSegments.get(identifier.getName().toString());
        case MemberSelectTree select -> resolve(select);
        default -> null;
      };
      if (resolved != null && banned.contains(resolved)) {
        ctx.report(message.replace("{type}", resolved), leaf);
      }
    }

    private @Nullable String resolve(MemberSelectTree select) {
      String dotted = dotted(select);
      if (dotted == null) {
        return null;
      }
      int dot = dotted.indexOf('.');
      String mapped = firstSegments.get(dotted.substring(0, dot));
      return mapped == null ? dotted : mapped + dotted.substring(dot);
    }

    private @Nullable String dotted(Tree tree) {
      return switch (tree) {
        case IdentifierTree identifier -> identifier.getName().toString();
        case MemberSelectTree select -> {
          String inner = dotted(select.getExpression());
          yield inner == null ? null : inner + "." + select.getIdentifier();
        }
        default -> null;
      };
    }
  }
}

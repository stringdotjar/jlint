/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.PrimitiveTypeTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionException;
import io.github.stringdotjar.jlint.api.OptionProblem;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.lang.model.type.TypeKind;
import org.jspecify.annotations.Nullable;

/**
 * Checks that the members of a type appear in a consistent order.
 *
 * <p>Think of a house where every kitchen has the stove in the same corner: you find things without looking. The
 * option {@code order} lists the kinds of members from first to last. Members that sit before a member of a later kind
 * are reported once per type, naming the first member that is out of place.
 *
 * <p>Accessors are simple getters and setters, recognized by the shape of their body: a getter has no parameter and
 * only {@code return x;} or {@code return this.x;}, and a setter has one parameter and only {@code x = p;} or
 * {@code this.x = p;} with that parameter (a setter may also end with {@code return this;}). The field must be declared
 * in the same type, and methods annotated with {@code @Override} are never accessors unless
 * {@code include-overrides} is true. Records are ordered like inner classes unless {@code inner-records} is listed in
 * {@code order}. Set {@code accessors-separate} to false to treat them as ordinary methods.
 * Enum constants and record components are not members the author can order, so they are ignored. Kinds that are not
 * listed in {@code order} are not checked. There is no fix, because moving members around is a design decision.
 */
public final class MemberOrderRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "member-order";

  private static final List<String> KINDS = List.of("fields", "initializers", "constructors", "methods",
      "accessors", "inner-classes", "inner-interfaces", "inner-enums", "inner-records", "inner-annotations");

  private static final List<String> DEFAULT_ORDER = List.of("fields", "initializers", "constructors", "methods",
      "accessors", "inner-classes", "inner-interfaces", "inner-enums", "inner-annotations");

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.STRUCTURE)
      .tier(Tier.SYNTAX)
      .level(Level.OFF)
      .summary("Requires the members of a type to appear in a consistent order.")
      .description("""
          The default order is fields, initializer blocks, constructors, methods, accessors (simple getters and \
          setters), then inner classes and records, interfaces, enums and annotation types. The rule is opinionated, \
          so the presets leave it off. It reports the first member that sits behind a member of a later kind and \
          names that member. There is no fix.""")
      .option(OptionSpec.stringList("order", DEFAULT_ORDER, """
          The kinds of members from first to last: fields, initializers, constructors, methods, accessors, \
          inner-classes, inner-interfaces, inner-enums, inner-records and inner-annotations. Records count as \
          inner-classes unless inner-records is listed, which then orders them as a kind of their own. Kinds \
          that are not listed are not checked."""))
      .option(OptionSpec.bool("accessors-separate", true, """
          Whether simple getters and setters form their own kind. When false they count as methods."""))
      .option(OptionSpec.bool("include-overrides", false, """
          Whether simple getters and setters annotated with @Override can count as accessors."""))
      .example(CodeExample.good("""
          class Counter {

            private int count;

            Counter() {}

            void inc() {
              count = count + 2;
            }

            int getCount() {
              return count;
            }

            static class Helper {}
          }
          """))
      .example(CodeExample.bad("""
          class Counter {

            Counter() {}

            private int count;
          }
          """, "The field should come before the constructor."))
      .example(CodeExample.bad("""
          class Counter {

            static class Helper {}

            void inc() {}
          }
          """, "The method should come before the inner class."))
      .build();

  /** Creates the rule. */
  public MemberOrderRule() {}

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
    Map<String, Integer> ranks = ranks(ctx.options());
    boolean separate = ctx.options().bool("accessors-separate");
    boolean overrides = ctx.options().bool("include-overrides");
    boolean records = ranks.containsKey("inner-records");
    return new FileCheck() {
      @Override
      public Set<Tree.Kind> kinds() {
        return Members.TYPES;
      }

      @Override
      public void enter(TreePath path) {
        ClassTree type = (ClassTree) path.getLeaf();
        int max = -1;
        String maxName = "";
        for (Tree member : type.getMembers()) {
          String kind = kindOf(ctx, member, type, separate, overrides, records);
          Integer rank = kind == null ? null : ranks.get(kind);
          if (rank == null) {
            continue;
          }
          if (rank < max) {
            ctx.report(describe(kind, member) + " should come before " + maxName + ".", member);
            return;
          }
          if (rank > max) {
            max = rank;
            maxName = describe(kind, member);
          }
        }
      }
    };
  }

  private static Map<String, Integer> ranks(RuleOptions options) {
    Map<String, Integer> ranks = new HashMap<>();
    List<String> order = options.stringList("order");
    for (int i = 0; i < order.size(); i++) {
      if (!KINDS.contains(order.get(i))) {
        throw new OptionException("order", "Option 'order' of rule '" + ID + "' lists '" + order.get(i)
            + "'. Use one of " + KINDS + ".");
      }
      if (ranks.put(order.get(i), i) != null) {
        throw new OptionException("order", "Option 'order' of rule '" + ID + "' lists '" + order.get(i)
            + "' twice.");
      }
    }
    return ranks;
  }

  private static @Nullable String kindOf(RuleContext ctx, Tree member, ClassTree type, boolean separate,
      boolean overrides, boolean records) {
    return switch (member) {
      case VariableTree _ -> Members.isField(ctx, member, type) ? "fields" : null;
      case BlockTree _ -> "initializers";
      case MethodTree method when ctx.isGenerated(method) -> null;
      case MethodTree method -> method.getName().contentEquals("<init>") ? "constructors"
          : separate && isAccessor(method, type, overrides) ? "accessors" : "methods";
      case ClassTree inner -> switch (inner.getKind()) {
        case INTERFACE -> "inner-interfaces";
        case ENUM -> "inner-enums";
        case RECORD -> records ? "inner-records" : "inner-classes";
        case ANNOTATION_TYPE -> "inner-annotations";
        default -> "inner-classes";
      };
      default -> null;
    };
  }

  private static String describe(@Nullable String kind, Tree member) {
    return switch (member) {
      case VariableTree field -> "field '" + field.getName() + "'";
      case BlockTree _ -> "initializer block";
      case MethodTree method -> ("accessors".equals(kind) ? "accessor '" : "constructors".equals(kind)
          ? "constructor '" : "method '") + (method.getName().contentEquals("<init>") ? "new" : method.getName()) + "'";
      case ClassTree inner -> inner.getKind().name().toLowerCase(Locale.ROOT).replace('_', ' ') + " '"
          + inner.getSimpleName() + "'";
      default -> "member";
    };
  }

  static boolean isAccessor(MethodTree method, ClassTree type, boolean includeOverrides) {
    if (method.getBody() == null || !method.getTypeParameters().isEmpty() || method.getReturnType() == null
        || !includeOverrides && overrides(method)) {
      return false;
    }
    List<? extends StatementTree> body = method.getBody().getStatements();
    int params = method.getParameters().size();
    if (params == 0) {
      return body.size() == 1 && !isVoid(method.getReturnType()) && body.getFirst() instanceof ReturnTree ret
          && ret.getExpression() != null && isFieldRef(ret.getExpression(), type, "");
    }
    if (params != 1 || body.isEmpty() || body.size() > 2) {
      return false;
    }
    String param = method.getParameters().getFirst().getName().toString();
    boolean chained = body.size() == 2;
    if (chained ? isVoid(method.getReturnType()) || !returnsThis(body.get(1)) : !isVoid(method.getReturnType())) {
      return false;
    }
    return body.getFirst() instanceof ExpressionStatementTree statement
        && statement.getExpression() instanceof AssignmentTree assignment
        && isFieldRef(assignment.getVariable(), type, param)
        && assignment.getExpression() instanceof IdentifierTree value && value.getName().contentEquals(param);
  }

  private static boolean overrides(MethodTree method) {
    for (AnnotationTree annotation : method.getModifiers().getAnnotations()) {
      String name = annotation.getAnnotationType().toString();
      if (name.equals("Override") || name.equals("java.lang.Override")) {
        return true;
      }
    }
    return false;
  }

  private static boolean returnsThis(StatementTree statement) {
    return statement instanceof ReturnTree ret && ret.getExpression() instanceof IdentifierTree id
        && id.getName().contentEquals("this");
  }

  private static boolean isVoid(Tree type) {
    return type instanceof PrimitiveTypeTree primitive && primitive.getPrimitiveTypeKind() == TypeKind.VOID;
  }

  private static boolean isFieldRef(ExpressionTree expression, ClassTree type, String shadowed) {
    String name;
    if (expression instanceof IdentifierTree id) {
      name = id.getName().toString();
      if (name.equals(shadowed)) {
        return false;
      }
    } else if (expression instanceof MemberSelectTree select && select.getExpression() instanceof IdentifierTree id
        && id.getName().contentEquals("this")) {
      name = select.getIdentifier().toString();
    } else {
      return false;
    }
    for (Tree member : type.getMembers()) {
      if (member instanceof VariableTree field && field.getName().contentEquals(name)) {
        return true;
      }
    }
    return false;
  }
}

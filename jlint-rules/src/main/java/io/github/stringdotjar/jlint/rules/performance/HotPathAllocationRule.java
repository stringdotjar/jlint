/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.performance;

import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompoundAssignmentTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.PrimitiveTypeTree;
import com.sun.source.tree.ThrowTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreeScanner;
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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.lang.model.element.Modifier;
import org.jspecify.annotations.Nullable;

/**
 * Reports code that creates objects in places that run over and over, such as loops.
 *
 * <p>Think of a kitchen during a rush: every new plate you pull from the cupboard costs a moment, and the dishwasher
 * (the garbage collector) has to clean up afterwards. Code that runs thousands of times per second, like the body of a
 * game loop, should reuse its objects instead.
 *
 * <p>Hot code is the body of every loop, plus the whole body of a method named in {@code methods} or marked with an
 * annotation named in {@code annotations}. The checks are:
 *
 * <ul>
 *   <li>{@code new}: object and array creation (array initializers such as {@code {1, 2}} count as well).
 *   <li>{@code capturing-lambda}: a lambda or method reference that uses a local variable, a parameter, {@code this}
 *       or an instance member of the enclosing class. Such a lambda needs a new object every time it is evaluated;
 *       one that captures nothing is created once and reused. Instance members inherited from a superclass cannot be
 *       seen without types, so uses of them are not detected.
 *   <li>{@code string-concat}: {@code +} with a string literal operand, and {@code +=} on a local declared as
 *       {@code String} or with a string literal. A concatenation of only literals is a constant and is fine.
 *   <li>{@code boxing}: only the cases that are visible in the syntax: a local declared as a wrapper type
 *       ({@code Integer}, {@code Long} and so on) that is initialized or assigned a literal or an arithmetic
 *       expression, or that is incremented. Boxing hidden behind types, such as adding to a {@code List<Integer>},
 *       is not detected.
 *   <li>{@code varargs}: needs types to see which call uses a varargs method, so it has no effect in this syntax
 *       tier. The name is accepted so that configurations stay valid when type-based checks arrive.
 * </ul>
 *
 * <p>With {@code allow-in-throw} (the default), code inside a {@code throw} statement is ignored, because failing is
 * not the hot path.
 */
public final class HotPathAllocationRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "hot-path-allocation";

  private static final List<String> CHECKS =
      List.of("new", "capturing-lambda", "varargs", "string-concat", "boxing");

  private static final Set<String> BOXED =
      Set.of("Integer", "Long", "Short", "Byte", "Character", "Boolean", "Double", "Float");

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.PERFORMANCE)
      .tier(Tier.SYNTAX)
      .level(Level.OFF)
      .summary("Reports object allocations in loops and in methods marked as hot.")
      .description("""
          Allocating objects in code that runs many times per second creates garbage and causes pauses. The rule \
          finds allocations in loop bodies, and in the bodies of methods named in the methods option or marked \
          with an annotation from the annotations option. It checks object creation, lambdas that capture \
          variables, string concatenation and (where the syntax shows it) boxing. It is off in the presets \
          because loops are often not performance critical; turn it on for games and other real-time code, \
          ideally with methods or annotations to mark the hot methods. There is no fix.""")
      .option(OptionSpec.stringList("checks", CHECKS, """
          The checks to run: new, capturing-lambda, varargs, string-concat and boxing. The varargs check needs \
          type information and has no effect in the syntax tier."""))
      .option(OptionSpec.bool("allow-in-throw", true, """
          Whether code inside a throw statement is ignored, such as "throw new IllegalStateException(...)"."""))
      .option(HotScanner.methodsOption())
      .option(HotScanner.annotationsOption())
      .example(CodeExample.good("""
          class Mover {

            private final float[] scratch = new float[2];

            void move(float[] xs) {
              for (int i = 0; i < xs.length; i++) {
                scratch[0] = xs[i];
                xs[i] = scratch[0] * 2;
              }
              if (xs.length == 0) {
                throw new IllegalStateException("No positions");
              }
            }
          }
          """))
      .example(CodeExample.bad("""
          class Mover {

            void move(float[] xs) {
              for (int i = 0; i < xs.length; i++) {
                float[] pair = new float[2];
                pair[0] = xs[i];
                xs[i] = pair[0] * 2;
              }
            }
          }
          """, "A new array is created on every pass of the loop."))
      .example(CodeExample.bad("""
          class Logger {

            void log(String[] names) {
              for (String name : names) {
                System.out.println("name: " + name);
              }
            }
          }
          """, "The concatenation creates a new string on every pass."))
      .example(CodeExample.good("""
          class Logger {

            void log(String[] names) {
              for (String name : names) {
                System.out.println("name: " + name);
              }
            }
          }
          """, "String concatenation is not checked when only new is selected.")
          .with(Map.of("checks", List.of("new"))))
      .example(CodeExample.bad("""
          class Mover {

            void update(float dx) {
              float[] delta = new float[] {dx, 0};
            }
          }
          """, "The method update is named as hot code, so its whole body is checked.")
          .with(Map.of("methods", List.of("update"))))
      .build();

  /** Creates the rule. */
  public HotPathAllocationRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public List<OptionProblem> validate(RuleOptions options) {
    return OptionProblem.collect(() -> checks(options));
  }

  @Override
  public FileCheck start(RuleContext ctx) {
    Set<String> checks = checks(ctx.options());
    boolean allowInThrow = ctx.options().bool("allow-in-throw");
    return new FileCheck() {
      @Override
      public void finish() {
        new Scanner(ctx, checks, allowInThrow).scan(ctx.compilationUnit(), null);
      }
    };
  }

  private static Set<String> checks(RuleOptions options) {
    Set<String> checks = new HashSet<>();
    for (String check : options.stringList("checks")) {
      if (!CHECKS.contains(check)) {
        throw new OptionException("checks", "Option 'checks' of rule '" + ID + "' lists '" + check
            + "'. Use one of " + CHECKS + ".");
      }
      checks.add(check);
    }
    return checks;
  }

  private static final class ClassInfo {

    private final Set<String> instanceNames = new HashSet<>();
    private final Set<String> staticNames = new HashSet<>();

    ClassInfo(ClassTree type) {
      for (Tree member : type.getMembers()) {
        if (member instanceof VariableTree variable) {
          (variable.getModifiers().getFlags().contains(Modifier.STATIC) ? staticNames : instanceNames)
              .add(variable.getName().toString());
        } else if (member instanceof MethodTree method && !method.getName().contentEquals("<init>")) {
          (method.getModifiers().getFlags().contains(Modifier.STATIC) ? staticNames : instanceNames)
              .add(method.getName().toString());
        }
      }
      instanceNames.removeAll(staticNames);
    }
  }

  private static final class Scanner extends HotScanner {

    private final Set<String> checks;
    private final boolean allowInThrow;
    private final Deque<Map<String, String>> scopes = new ArrayDeque<>();
    private final Deque<ClassInfo> classes = new ArrayDeque<>();
    private final Set<Tree> covered = Collections.newSetFromMap(new IdentityHashMap<>());
    private int throwDepth;

    Scanner(RuleContext ctx, Set<String> checks, boolean allowInThrow) {
      super(ctx);
      this.checks = checks;
      this.allowInThrow = allowInThrow;
    }

    private boolean active(String check) {
      return hot() != null && throwDepth == 0 && checks.contains(check);
    }

    private void flag(String check, String text, Tree node) {
      ctx.report(text + " in hot code (" + hot() + ") [" + check + "].", node);
    }

    @Override
    public Void visitClass(ClassTree node, Void unused) {
      classes.push(new ClassInfo(node));
      scopes.push(new HashMap<>());
      for (Tree member : node.getMembers()) {
        if (member instanceof VariableTree variable) {
          scan(variable.getInitializer(), unused);
        } else {
          scan(member, unused);
        }
      }
      scopes.pop();
      classes.pop();
      return null;
    }

    @Override
    void enterMethod(MethodTree node) {
      scopes.push(new HashMap<>());
    }

    @Override
    void exitMethod(MethodTree node) {
      scopes.pop();
    }

    @Override
    public Void visitVariable(VariableTree node, Void unused) {
      String type = node.getType() == null ? "" : node.getType().toString();
      if (!scopes.isEmpty()) {
        scopes.peek().put(node.getName().toString(), type);
      }
      ExpressionTree init = node.getInitializer();
      if (init != null && BOXED.contains(type) && active("boxing") && isPrimitiveValue(init)) {
        flag("boxing", "Boxing of a primitive value into '" + type + "'", init);
      }
      return super.visitVariable(node, unused);
    }

    @Override
    public Void visitThrow(ThrowTree node, Void unused) {
      if (allowInThrow) {
        throwDepth++;
      }
      super.visitThrow(node, unused);
      if (allowInThrow) {
        throwDepth--;
      }
      return null;
    }

    @Override
    public Void visitNewClass(NewClassTree node, Void unused) {
      if (active("new")) {
        flag("new", "Object creation with 'new " + node.getIdentifier() + "'", node);
      }
      return super.visitNewClass(node, unused);
    }

    @Override
    public Void visitNewArray(NewArrayTree node, Void unused) {
      if (active("new")) {
        flag("new", "Array creation", node);
      }
      return super.visitNewArray(node, unused);
    }

    @Override
    public Void visitLambdaExpression(LambdaExpressionTree node, Void unused) {
      if (active("capturing-lambda") && capturesLambda(node)) {
        flag("capturing-lambda", "Capturing lambda", node);
      }
      Map<String, String> own = new HashMap<>();
      for (VariableTree parameter : node.getParameters()) {
        own.put(parameter.getName().toString(), parameter.getType() == null ? "" : parameter.getType().toString());
      }
      scopes.push(own);
      super.visitLambdaExpression(node, unused);
      scopes.pop();
      return null;
    }

    @Override
    public Void visitMemberReference(MemberReferenceTree node, Void unused) {
      if (active("capturing-lambda") && capturesReference(node.getQualifierExpression())) {
        flag("capturing-lambda", "Capturing method reference", node);
      }
      return super.visitMemberReference(node, unused);
    }

    @Override
    public Void visitBinary(BinaryTree node, Void unused) {
      if (node.getKind() == Tree.Kind.PLUS && active("string-concat") && !covered.contains(node)) {
        List<ExpressionTree> operands = new ArrayList<>();
        flatten(node, operands);
        boolean text = false;
        boolean constant = true;
        for (ExpressionTree operand : operands) {
          text |= operand instanceof LiteralTree literal && literal.getValue() instanceof String;
          constant &= operand instanceof LiteralTree;
        }
        if (text && !constant) {
          flag("string-concat", "String concatenation", node);
          covered.addAll(chain(node));
        }
      }
      return super.visitBinary(node, unused);
    }

    @Override
    public Void visitCompoundAssignment(CompoundAssignmentTree node, Void unused) {
      String type = node.getVariable() instanceof IdentifierTree id ? typeOf(id.getName().toString()) : null;
      if (node.getKind() == Tree.Kind.PLUS_ASSIGNMENT && active("string-concat")
          && ("String".equals(type) || "java.lang.String".equals(type)
              || node.getExpression() instanceof LiteralTree literal && literal.getValue() instanceof String)) {
        flag("string-concat", "String concatenation with '+='", node);
      } else if (type != null && BOXED.contains(type) && active("boxing")) {
        flag("boxing", "Boxing in a compound assignment to '" + type + "'", node);
      }
      return super.visitCompoundAssignment(node, unused);
    }

    @Override
    public Void visitAssignment(AssignmentTree node, Void unused) {
      String type = node.getVariable() instanceof IdentifierTree id ? typeOf(id.getName().toString()) : null;
      if (type != null && BOXED.contains(type) && active("boxing") && isPrimitiveValue(node.getExpression())) {
        flag("boxing", "Boxing of a primitive value into '" + type + "'", node);
      }
      return super.visitAssignment(node, unused);
    }

    @Override
    public Void visitUnary(UnaryTree node, Void unused) {
      switch (node.getKind()) {
        case POSTFIX_INCREMENT, POSTFIX_DECREMENT, PREFIX_INCREMENT, PREFIX_DECREMENT -> {
          String type = node.getExpression() instanceof IdentifierTree id ? typeOf(id.getName().toString()) : null;
          if (type != null && BOXED.contains(type) && active("boxing")) {
            flag("boxing", "Boxing in an increment of '" + type + "'", node);
          }
        }
        default -> { }
      }
      return super.visitUnary(node, unused);
    }

    private @Nullable String typeOf(String name) {
      for (Map<String, String> scope : scopes) {
        String type = scope.get(name);
        if (type != null) {
          return type;
        }
      }
      return null;
    }

    private boolean isLocal(String name) {
      return typeOf(name) != null;
    }

    private boolean isInstanceMember(String name) {
      for (ClassInfo info : classes) {
        if (info.instanceNames.contains(name)) {
          return true;
        }
      }
      return false;
    }

    private boolean capturesLambda(LambdaExpressionTree lambda) {
      Set<String> own = new HashSet<>();
      boolean[] found = {false};
      new TreeScanner<Void, Void>() {
        @Override
        public Void visitVariable(VariableTree node, Void unused) {
          own.add(node.getName().toString());
          return super.visitVariable(node, unused);
        }
      }.scan(lambda, null);
      new TreeScanner<Void, Void>() {
        @Override
        public Void visitIdentifier(IdentifierTree node, Void unused) {
          String name = node.getName().toString();
          if (own.contains(name)) {
            return null;
          }
          if (name.equals("this") || name.equals("super") || isLocal(name) || isInstanceMember(name)) {
            found[0] = true;
          }
          return null;
        }
      }.scan(lambda.getBody(), null);
      return found[0];
    }

    private boolean capturesReference(ExpressionTree qualifier) {
      ExpressionTree root = qualifier;
      while (root instanceof MemberSelectTree select) {
        root = select.getExpression();
      }
      if (root instanceof IdentifierTree id) {
        String name = id.getName().toString();
        return name.equals("this") || name.equals("super") || isLocal(name) || isInstanceMember(name);
      }
      return root instanceof MethodInvocationTree || root instanceof NewClassTree;
    }

    private static boolean isPrimitiveValue(ExpressionTree expression) {
      return switch (expression) {
        case LiteralTree literal -> literal.getValue() != null && !(literal.getValue() instanceof String);
        case BinaryTree _, UnaryTree _ -> true;
        case ParenthesizedTree parens -> isPrimitiveValue(parens.getExpression());
        case TypeCastTree cast -> cast.getType() instanceof PrimitiveTypeTree;
        default -> false;
      };
    }

    private static void flatten(ExpressionTree tree, List<ExpressionTree> out) {
      if (tree instanceof BinaryTree binary && binary.getKind() == Tree.Kind.PLUS) {
        flatten(binary.getLeftOperand(), out);
        flatten(binary.getRightOperand(), out);
      } else {
        out.add(tree);
      }
    }

    private static List<Tree> chain(BinaryTree top) {
      List<Tree> nodes = new ArrayList<>();
      Tree current = top;
      while (current instanceof BinaryTree binary && binary.getKind() == Tree.Kind.PLUS) {
        nodes.add(current);
        if (binary.getRightOperand() instanceof BinaryTree right && right.getKind() == Tree.Kind.PLUS) {
          nodes.addAll(chain(right));
        }
        current = binary.getLeftOperand();
      }
      return nodes;
    }
  }
}

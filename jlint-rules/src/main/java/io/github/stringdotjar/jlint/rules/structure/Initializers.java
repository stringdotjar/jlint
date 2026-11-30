/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.PrimitiveTypeTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.lang.model.element.Modifier;
import org.jspecify.annotations.Nullable;

/**
 * Tells how much a field initializer can depend on, or change, the order in which fields are initialized.
 *
 * <p>Fields are initialized top to bottom when a class is loaded (static fields) or when an object is created
 * (instance fields). An initializer that calls a method or creates an object can read or write other fields without
 * naming them, for example a constructor that adds the new object to a registry held in another field. Moving such a
 * field, or a field it silently depends on, changes the program. This class sorts initializers into three levels so
 * that the field layout fix only moves fields when nothing can notice.
 */
final class Initializers {

  private final Map<String, VariableTree> fields = new HashMap<>();
  private final Set<String> visiting = new HashSet<>();
  private final boolean interfaceLike;

  Initializers(ClassTree type) {
    this.interfaceLike = Members.isInterfaceLike(type);
    for (Tree member : type.getMembers()) {
      if (member instanceof VariableTree variable) {
        fields.put(variable.getName().toString(), variable);
      }
    }
  }

  Level levelOf(VariableTree variable) {
    ExpressionTree init = variable.getInitializer();
    if (init == null) {
      return Level.INERT;
    }
    Level level = scan(init);
    if (level == Level.INERT && !isFinal(variable)) {
      return Level.SIMPLE;
    }
    return level;
  }

  private Level scan(ExpressionTree tree) {
    return switch (tree) {
      case ParenthesizedTree parenthesized -> scan(parenthesized.getExpression());
      case UnaryTree unary -> switch (unary.getKind()) {
        case UNARY_PLUS, UNARY_MINUS, BITWISE_COMPLEMENT, LOGICAL_COMPLEMENT -> scan(unary.getExpression());
        default -> Level.ACTIVE;
      };
      case BinaryTree binary -> max(scan(binary.getLeftOperand()), scan(binary.getRightOperand()));
      case ConditionalExpressionTree conditional -> max(scan(conditional.getCondition()),
          max(scan(conditional.getTrueExpression()), scan(conditional.getFalseExpression())));
      case TypeCastTree cast -> max(scan(cast.getExpression()),
          isValueType(cast.getType()) ? Level.INERT : Level.SIMPLE);
      case IdentifierTree id -> constantRef(id.getName().toString());
      case MemberSelectTree select -> select.getIdentifier().contentEquals("class") ? Level.SIMPLE : Level.ACTIVE;
      case NewArrayTree array -> array(array);
      default -> switch (tree.getKind()) {
        case INT_LITERAL, LONG_LITERAL, FLOAT_LITERAL, DOUBLE_LITERAL, CHAR_LITERAL, STRING_LITERAL,
            BOOLEAN_LITERAL -> Level.INERT;
        case NULL_LITERAL -> Level.SIMPLE;
        default -> Level.ACTIVE;
      };
    };
  }

  private Level array(NewArrayTree array) {
    Level level = Level.SIMPLE;
    for (ExpressionTree dimension : array.getDimensions()) {
      level = max(level, scan(dimension));
    }
    if (array.getInitializers() != null) {
      for (ExpressionTree element : array.getInitializers()) {
        level = max(level, scan(element));
      }
    }
    return level;
  }

  private Level constantRef(String name) {
    VariableTree target = fields.get(name);
    if (target == null || target.getInitializer() == null || !isFinal(target) || !visiting.add(name)) {
      return Level.ACTIVE;
    }
    try {
      return scan(target.getInitializer()) == Level.INERT ? Level.INERT : Level.ACTIVE;
    } finally {
      visiting.remove(name);
    }
  }

  private boolean isFinal(VariableTree variable) {
    return interfaceLike || variable.getModifiers().getFlags().contains(Modifier.FINAL);
  }

  private static boolean isValueType(@Nullable Tree type) {
    return type instanceof PrimitiveTypeTree || type != null && type.toString().equals("String");
  }

  private static Level max(Level a, Level b) {
    return a.compareTo(b) >= 0 ? a : b;
  }

  /** How much an initializer can matter for the initialization order, from the least to the most. */
  enum Level {

    /** No initializer, or a final field set to a compile-time constant, which the compiler inlines. */
    INERT,

    /** A side-effect-free initializer that is still a real read at run time, such as null or a constant array. */
    SIMPLE,

    /** Anything else: a method call, an object creation, a lambda, or a reference to a non-constant field. */
    ACTIVE
  }
}

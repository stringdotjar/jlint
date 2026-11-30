/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.performance;

import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NoReflectionRuleTest {

  private final RuleHarness harness = RuleHarness.of(new NoReflectionRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new NoReflectionRule());
  }

  @Test
  void importsAndTypeNames() {
    harness.assertFindings("""
        import java.lang.reflect.Method; // expect: no-reflection "import"
        import java.lang.reflect.*; // expect: no-reflection
        import java.lang.reflect; // expect: no-reflection
        import java.lang.String;

        class A {
          java.lang.reflect.Field f; // expect: no-reflection "type"
          java.lang.StringBuilder b;
        }
        """);
  }

  @Test
  void callsThatLoadOrInspectClasses() {
    harness.assertFindings("""
        class A {
          void f(Object o) throws Exception {
            Class.forName("x"); // expect: no-reflection "Class.forName"
            java.lang.Class.forName("x"); // expect: no-reflection
            Foo.forName("x");
            o.getClass().getDeclaredMethod("run"); // expect: no-reflection "getDeclaredMethod"
            A.class.getDeclaredFields(); // expect: no-reflection
            o.getClass().getDeclaredConstructors(); // expect: no-reflection
            o.getClass().getMethod("run"); // expect: no-reflection
            A.class.getMethods(); // expect: no-reflection
            A.class.getField("x"); // expect: no-reflection
            A.class.getConstructor(String.class, int.class); // expect: no-reflection
            A.class.getConstructors(); // expect: no-reflection
            Class.forName("y").getFields(); // expect: no-reflection // expect: no-reflection
            o.getDeclaredField("x"); // expect: no-reflection
            o.setAccessible(true); // expect: no-reflection
            o.trySetAccessible(); // expect: no-reflection
          }
        }
        """);
  }

  @Test
  void namesThatMerelyLookSimilarAreFine() {
    harness.assertClean("""
        class A {
          Object table;
          void f(Table t, Object o, String name) {
            t.getField(name);
            t.getMethod(name);
            t.getField(1);
            t.getField();
            t.getConstructor(name);
            t.getConstructor();
            t.getFields();
            t.getMethods();
            o.hashCode();
            getField("x");
            lookup();
            Foo.lookup();
            t.lookup().other();
          }
        }
        """);
  }

  @Test
  void literalArgumentsRevealMemberLookups() {
    harness.assertFindings("""
        class A {
          void f(Table t) {
            t.getField("x"); // expect: no-reflection
            t.getMethod("x", int.class); // expect: no-reflection
            t.getConstructor(String.class); // expect: no-reflection
            t.getConstructor(String.class, 1);
          }
        }
        """);
  }

  @Test
  void methodHandles() {
    harness.assertFindings("""
        import java.lang.invoke.MethodHandles;

        class A {
          void f() throws Exception {
            var lookup = MethodHandles.lookup(); // expect: no-reflection "lookup"
            lookup.findVirtual(A.class, "x", null); // expect: no-reflection "findVirtual"
            java.lang.invoke.MethodHandles.lookup().findStatic(A.class, "x", null); // expect: no-reflection
            MethodHandles.lookup().findGetter(A.class, "x", int.class); // expect: no-reflection
            lookup.unreflect(null); // expect: no-reflection
          }
        }
        """);
  }

  @Test
  void allowedFilesAreSkipped() {
    String source = "import java.lang.reflect.Method;\nclass A {}\n";
    RuleHarness allow = harness.options(Map.of("allow-in", List.of("**/plugin/**")));
    allow.file("src/main/java/plugin/A.java").assertClean(source);
    allow.file("src/main/java/core/A.java").assertFindings("import java.lang.reflect.Method; // expect: no-reflection\nclass A {}\n");
  }
}

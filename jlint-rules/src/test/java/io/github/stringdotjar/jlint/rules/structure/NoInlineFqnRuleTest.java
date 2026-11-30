/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import org.junit.jupiter.api.Test;

class NoInlineFqnRuleTest {

  private final RuleHarness harness = RuleHarness.of(new NoInlineFqnRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new NoInlineFqnRule());
  }

  @Test
  void shortensAndAddsTheImportInSortedPosition() {
    harness.assertFix("""
        package demo;

        import java.util.ArrayList;
        import java.util.Set;

        class A {
          java.util.List<String> a = new ArrayList<>();
          java.util.List<String> b;
        }
        """, """
        package demo;

        import java.util.ArrayList;
        import java.util.List;
        import java.util.Set;

        class A {
          List<String> a = new ArrayList<>();
          List<String> b;
        }
        """);
  }

  @Test
  void insertsAfterTheLastImportBeforeFirstAndWithoutImports() {
    harness.assertFix("import java.util.Map;\nclass A { java.util.Set<String> s; }\n",
        "import java.util.Map;\nimport java.util.Set;\nclass A { Set<String> s; }\n");
    harness.assertFix("import java.util.Set;\nclass A { java.util.List<String> s; }\n",
        "import java.util.List;\nimport java.util.Set;\nclass A { List<String> s; }\n");
    harness.assertFix("package demo;\n\nclass A { java.util.List<String> s; }\n",
        "package demo;\n\nimport java.util.List;\n\nclass A { List<String> s; }\n");
    harness.assertFix("/** Doc. */\nclass A { java.util.List<String> s; }\n",
        "import java.util.List;\n\n/** Doc. */\nclass A { List<String> s; }\n");
    harness.assertFix("import static java.lang.Math.abs;\n\nclass A { java.util.List<String> s; }\n",
        "import static java.lang.Math.abs;\n\nimport java.util.List;\n\nclass A { List<String> s; }\n");
  }

  @Test
  void usesFoundInManyPlaces() {
    harness.assertFindings("""
        import java.util.Map;

        @java.lang.Deprecated // expect: no-inline-fqn
        class A extends java.util.ArrayList<java.lang.Integer> { // expect: no-inline-fqn // expect: no-inline-fqn
          java.util.Map.Entry<String, String> e; // expect: no-inline-fqn
          Object o = (java.util.List<?>) null; // expect: no-inline-fqn
          int n = java.util.Collections.emptyList().size(); // expect: no-inline-fqn
          void f() throws java.io.IOException { // expect: no-inline-fqn
            java.util.function.Supplier<String> s = java.util.Objects::toString; // expect: no-inline-fqn // expect: no-inline-fqn
          }
        }
        """);
  }

  @Test
  void javaLangAndSamePackageNeedNoImport() {
    harness.assertFix("package a.b;\n\nclass A { java.lang.Integer i; a.b.Other o; }\n",
        "package a.b;\n\nclass A { Integer i; Other o; }\n");
  }

  @Test
  void skipsAmbiguousOrClashingNames() {
    harness.assertClean("""
        import java.awt.List;

        class A {
          java.util.List<String> a;
        }
        """);
    harness.assertClean("class A { java.util.List<String> a; java.awt.List b; }");
    harness.assertClean("class List {} class A { java.util.List<String> a; }");
    harness.assertClean("class A<Map> { java.util.Map<String, String> a; }");
    harness.assertClean("class A { List<String> a; java.util.List<String> b; }");
    harness.assertClean("class A { com.example.String s; }");
    harness.assertClean("class A { void f(Object util) { Object x = util.Missing; } }");
    harness.assertClean("class A { void f(Object java) { Object x = java.util.List.of(); } }");
    harness.assertClean("class A { Object o = util.List.of(); }");
    harness.assertClean("class A { Object o = Foo.bar.Baz.get(); Object p = a.B; }");
  }

  @Test
  void importsAndSpecialFilesAreSkipped() {
    harness.assertClean("import java.util.List;\nimport static java.util.Map.Entry;\nclass A { List<String> l; }\n");
    harness.file("pkg/package-info.java").assertClean("package java.util;\n");
    harness.file("module-info.java").assertClean("");
    assertEquals(0, harness.lint("package java.util.concurrent;\n").size());
  }

  @Test
  void alreadyImportedNamesAreOnlyShortened() {
    harness.assertFix("import java.util.List;\nclass A { java.util.List<String> a; List<String> b; }\n",
        "import java.util.List;\nclass A { List<String> a; List<String> b; }\n");
  }

  @Test
  void worksWithModernSyntax() {
    harness.assertFix("""
        sealed interface S permits R {}
        record R(java.util.List<String> names) implements S {
          R {
            java.util.Objects.requireNonNull(names);
          }
        }
        class E {
          Object f(Object o) {
            return switch (o) {
              case java.lang.String _ -> 1;
              case java.util.List<?> l -> l.size();
              default -> 0;
            };
          }
        }
        """, """
        import java.util.List;
        import java.util.Objects;

        sealed interface S permits R {}
        record R(List<String> names) implements S {
          R {
            Objects.requireNonNull(names);
          }
        }
        class E {
          Object f(Object o) {
            return switch (o) {
              case String _ -> 1;
              case List<?> l -> l.size();
              default -> 0;
            };
          }
        }
        """);
  }
}

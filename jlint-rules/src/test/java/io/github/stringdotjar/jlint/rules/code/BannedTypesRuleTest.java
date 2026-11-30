/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BannedTypesRuleTest {

  private static final Map<String, Object> ARRAY_LIST = Map.of("types", List.of("java.util.ArrayList"));

  private final RuleHarness harness = RuleHarness.of(new BannedTypesRule()).options(ARRAY_LIST);

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new BannedTypesRule(), Map.of("types", List.of("java.util.Vector")));
  }

  @Test
  void nothingIsBannedByDefault() {
    RuleHarness.of(new BannedTypesRule()).assertClean("import java.util.ArrayList;\nclass A { ArrayList<String> a; }");
  }

  @Test
  void flagsEveryKindOfUse() {
    harness.assertFindings("""
        import java.util.ArrayList;
        import java.util.List;
        import java.util.function.Supplier;

        class A extends ArrayList<String> { // expect: banned-types
          ArrayList<String> field = new ArrayList<>(); // expect: banned-types // expect: banned-types
          List<ArrayList<String>> nested; // expect: banned-types
          ArrayList<String> make(ArrayList<String> p) { // expect: banned-types // expect: banned-types
            Supplier<ArrayList<String>> s = ArrayList::new; // expect: banned-types // expect: banned-types
            java.util.ArrayList<String> q = new java.util.ArrayList<>(); // expect: banned-types // expect: banned-types
            Object o = ArrayList.class; // expect: banned-types
            return (ArrayList<String>) o; // expect: banned-types
          }
        }
        interface I extends Supplier<ArrayList<String>> {} // expect: banned-types
        """);
  }

  @Test
  void importsAreNotReportedAndStarImportsResolve() {
    harness.assertFindings("""
        import java.util.*;

        class A {
          ArrayList<String> a; // expect: banned-types
          List<String> b;
        }
        """);
    harness.assertClean("""
        import java.util.List;

        class A {
          List<String> a;
          String ArrayList2;
        }
        """);
    harness.assertClean("class A { java.util.List<String> a; }");
  }

  @Test
  void unrelatedSimpleNamesAreNotMatchedWithoutImport() {
    harness.assertClean("class A { ArrayList<String> a; }");
    harness.assertClean("import com.other.ArrayList;\nclass A { ArrayList<String> a; }");
  }

  @Test
  void nestedTypesAndLangPackage() {
    RuleHarness nested = RuleHarness.of(new BannedTypesRule())
        .options(Map.of("types", List.of("java.util.Map.Entry", "java.lang.Thread")));
    nested.assertFindings("""
        import java.util.Map;

        class A {
          Map.Entry<String, String> e; // expect: banned-types
          Map<String, String> m;
          Thread t = new Thread(); // expect: banned-types // expect: banned-types
          java.util.Map.Entry<String, String> f; // expect: banned-types
        }
        """);
  }

  @Test
  void customMessageAndAllowIn() {
    RuleHarness custom = harness.options(Map.of("types", List.of("java.util.ArrayList"),
        "message", "Use FlexList instead of {type}.", "allow-in", List.of("src/test/**")));
    String source = "import java.util.ArrayList;\nclass A { ArrayList<String> a; }";
    List<Finding> findings = custom.lint(source);
    assertEquals(1, findings.size());
    assertEquals("Use FlexList instead of java.util.ArrayList.", findings.getFirst().message());
    custom.file("src/test/java/ATest.java").assertClean(source);
    custom.file("src/main/java/A.java").lint(source).size();
    assertEquals(1, custom.file("src/main/java/A.java").lint(source).size());
  }

  @Test
  void staticMemberAccess() {
    RuleHarness statics = RuleHarness.of(new BannedTypesRule())
        .options(Map.of("types", List.of("java.util.Collections")));
    statics.assertFindings("""
        import java.util.Collections;

        class A {
          Object o = Collections.emptyList(); // expect: banned-types
        }
        """);
  }
}

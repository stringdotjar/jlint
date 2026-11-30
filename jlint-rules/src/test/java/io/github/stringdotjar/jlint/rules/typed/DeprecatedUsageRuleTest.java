/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.typed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DeprecatedUsageRuleTest {

  private final RuleHarness harness = RuleHarness.of(new DeprecatedUsageRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new DeprecatedUsageRule());
  }

  @Test
  void methodsConstructorsAndMethodReferencesAreReported() {
    harness.assertFindings("""
        import java.util.Date;
        import java.util.function.Function;

        class Test {
          int run(Date d) {
            Function<Date, Integer> f = Date::getMonth; // expect: deprecated-usage
            new Date(2020, 1, 1); // expect: deprecated-usage
            return d.getYear() + d.getDate(); // expect: deprecated-usage // expect: deprecated-usage
          }

          long fine(Date d) {
            return d.getTime();
          }
        }
        """);
  }

  private static final Map<String, String> OLD = Map.of("Old.java", """
      class Old {
        @Deprecated(forRemoval = true)
        static void gone() {}

        @Deprecated
        static void aging() {}
      }
      """);

  private Map<String, String> withOld(String other) {
    Map<String, String> files = new LinkedHashMap<>(OLD);
    files.put("Other.java", other);
    return files;
  }

  @Test
  void messageSaysWhetherTheElementIsDeprecatedForRemoval() {
    List<Finding> findings = harness.lint(withOld("class Other { void run() { Old.gone(); Old.aging(); } }"));
    assertEquals(2, findings.size());
    assertTrue(findings.get(0).message().contains("Old#gone()"), findings.get(0).message());
    assertTrue(findings.get(0).message().contains("marked for removal"), findings.get(0).message());
    assertTrue(findings.get(1).message().contains("Old#aging()"), findings.get(1).message());
    assertFalse(findings.get(1).message().contains("removal"), findings.get(1).message());
  }

  @Test
  void forRemovalOnlyIgnoresPlainDeprecations() {
    harness.options(Map.of("include-for-removal-only", true)).assertFindings(withOld("""
        class Other {
          void run() {
            Old.gone(); // expect: deprecated-usage
            Old.aging();
            new java.util.Date().getYear();
          }
        }
        """));
  }

  @Test
  void allowedApisAreIgnored() {
    harness.options(Map.of("allow", List.of("java.util.Date#getYear", "java.util.Date#<init>"))).assertFindings("""
        import java.util.Date;

        class Test {
          void run(Date d) {
            d.getYear();
            new Date(2020, 1, 1);
            d.getMonth(); // expect: deprecated-usage
          }
        }
        """);
  }

  @Test
  void usesInsideDeprecatedDeclarationsAreIgnored() {
    harness.assertFindings("""
        import java.util.Date;

        class Test {
          @Deprecated
          int old(Date d) {
            return d.getYear();
          }

          /** Old way.
           *
           * @deprecated use something else
           */
          int older(Date d) {
            return d.getYear();
          }

          @Deprecated
          static class Legacy {
            int run(Date d) {
              return d.getYear();
            }
          }

          int current(Date d) {
            return d.getYear(); // expect: deprecated-usage
          }
        }
        """);
  }

  @Test
  void usesInsideTheDeclaringTopLevelTypeAreIgnored() {
    harness.assertFindings(Map.of(
        "Old.java", """
            class Old {
              @Deprecated
              static void gone() {}

              @Deprecated
              static class Inner {}

              static void inside() {
                gone();
                new Inner();
              }
            }
            """,
        "Other.java", """
            class Other {
              void run() {
                Old.gone(); // expect: deprecated-usage
                new Old.Inner(); // expect: deprecated-usage
              }
            }
            """));
  }

  @Test
  void deprecatedTypesAndFieldsAreReportedAtEveryUseButNotInImports() {
    harness.assertFindings(Map.of(
        "Old.java", """
            @Deprecated
            class Old {
              @Deprecated
              static int LEVEL = 1;
            }
            """,
        "Other.java", """
            class Other {
              Old field; // expect: deprecated-usage

              int run() {
                return Old.LEVEL; // expect: deprecated-usage // expect: deprecated-usage
              }
            }
            """));
  }

  @Test
  void importsOfDeprecatedTypesAreNotReported() {
    harness.assertFindings(Map.of(
        "p/Old.java", "package p;\n@Deprecated\npublic class Old {}\n",
        "q/Other.java", "package q;\nimport p.Old;\nclass Other {\n  Old field; // expect: deprecated-usage\n}\n"));
  }
}

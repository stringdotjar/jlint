/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OptionSpecTest {

  @Test
  void factoriesCreateTypedSpecs() {
    assertEquals(OptionType.STRING, OptionSpec.string("prefix", "m", "The prefix.").type());
    assertEquals(120, OptionSpec.integer("max", 120, "The limit.").defaultValue());
    assertEquals(true, OptionSpec.bool("strict", true, "Strictness.").defaultValue());
    assertEquals(List.of("a"), OptionSpec.stringList("names", List.of("a"), "Names.").defaultValue());
    assertEquals(Map.of("k", "v"), OptionSpec.stringMap("pairs", Map.of("k", "v"), "Pairs.").defaultValue());
    OptionSpec choice = OptionSpec.choice("style", "upper", "Casing.", "upper", "lower");
    assertEquals(List.of("upper", "lower"), choice.allowedValues());
  }

  @Test
  void rejectsInvalidNames() {
    assertThrows(IllegalArgumentException.class, () -> OptionSpec.integer("maxLength", 1, "Bad."));
    assertThrows(IllegalArgumentException.class, () -> OptionSpec.integer("max_length", 1, "Bad."));
    assertThrows(IllegalArgumentException.class, () -> OptionSpec.string("level", "x", "Reserved."));
  }

  @Test
  void rejectsBlankDescriptionAndBadAllowedValues() {
    assertThrows(IllegalArgumentException.class, () -> OptionSpec.integer("max", 1, " "));
    assertThrows(IllegalArgumentException.class, () -> OptionSpec.choice("style", "a", "Casing."));
    assertThrows(IllegalArgumentException.class,
        () -> new OptionSpec("max", OptionType.INT, 1, "Limit.", List.of("1")));
    assertThrows(IllegalArgumentException.class, () -> OptionSpec.choice("style", "c", "Casing.", "a", "b"));
  }

  @Test
  void normalizesIntegersFromAnyIntegralType() {
    OptionSpec spec = OptionSpec.integer("max", 1, "Limit.");
    assertEquals(5, spec.normalize(5));
    assertEquals(5, spec.normalize(5L));
    assertEquals(5, spec.normalize((short) 5));
    assertEquals(5, spec.normalize(BigInteger.valueOf(5)));
    assertEquals(Integer.MIN_VALUE, spec.normalize((long) Integer.MIN_VALUE));
  }

  @Test
  void rejectsOutOfRangeAndNonIntegralNumbers() {
    OptionSpec spec = OptionSpec.integer("max", 1, "Limit.");
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> spec.normalize(Integer.MAX_VALUE + 1L));
    assertTrue(e.getMessage().contains("32-bit"));
    assertThrows(IllegalArgumentException.class, () -> spec.normalize(BigInteger.TEN.pow(20)));
    assertThrows(IllegalArgumentException.class, () -> spec.normalize(1.5));
    assertThrows(IllegalArgumentException.class, () -> spec.normalize("5"));
    assertThrows(IllegalArgumentException.class, () -> spec.normalize(null));
  }

  @Test
  void stringAndBoolAreStrict() {
    OptionSpec text = OptionSpec.string("prefix", "m", "Prefix.");
    assertEquals("x", text.normalize("x"));
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> text.normalize(5));
    assertTrue(e.getMessage().contains("the number 5"));
    OptionSpec flag = OptionSpec.bool("strict", false, "Strictness.");
    assertEquals(true, flag.normalize(true));
    assertThrows(IllegalArgumentException.class, () -> flag.normalize("true"));
  }

  @Test
  void listsAreCopiedAndChecked() {
    OptionSpec spec = OptionSpec.stringList("names", List.of(), "Names.");
    List<String> source = Arrays.asList("a", "b");
    Object normalized = spec.normalize(source);
    assertEquals(List.of("a", "b"), normalized);
    assertThrows(UnsupportedOperationException.class, () -> ((List<?>) normalized).clear());
    assertThrows(IllegalArgumentException.class, () -> spec.normalize(List.of("a", 1)));
    assertThrows(IllegalArgumentException.class, () -> spec.normalize("a"));
  }

  @Test
  void mapsKeepOrderAndAreChecked() {
    OptionSpec spec = OptionSpec.stringMap("pairs", Map.of(), "Pairs.");
    Map<String, String> source = new LinkedHashMap<>();
    source.put("z", "1");
    source.put("a", "2");
    @SuppressWarnings("unchecked")
    Map<String, String> normalized = (Map<String, String>) spec.normalize(source);
    assertEquals(List.of("z", "a"), List.copyOf(normalized.keySet()));
    assertThrows(IllegalArgumentException.class, () -> spec.normalize(Map.of("a", 1)));
    assertThrows(IllegalArgumentException.class, () -> spec.normalize(List.of()));
  }

  @Test
  void enumsAcceptOnlyAllowedValues() {
    OptionSpec spec = OptionSpec.choice("style", "upper", "Casing.", "upper", "lower");
    assertEquals("lower", spec.normalize("lower"));
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> spec.normalize("camel"));
    assertTrue(e.getMessage().contains("upper, lower"));
    assertThrows(IllegalArgumentException.class, () -> spec.normalize(List.of()));
    assertThrows(IllegalArgumentException.class, () -> spec.normalize(Map.of()));
    assertThrows(IllegalArgumentException.class, () -> spec.normalize(new Object()));
  }
}

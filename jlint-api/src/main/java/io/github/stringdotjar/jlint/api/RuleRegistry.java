/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.TreeMap;

/**
 * The rules of every registered {@link RuleProvider}, indexed by identifier.
 *
 * <p>A registry is the single list of known rules that the configuration loader validates against and the engine
 * runs. Rules are kept sorted by identifier so that every listing is stable. Instances are immutable and safe to
 * share between threads.
 *
 * <p>Example:
 *
 * <pre>{@code
 * RuleRegistry registry = RuleRegistry.load(Thread.currentThread().getContextClassLoader());
 * for (RuleMeta meta : registry.metas()) {
 *   System.out.println(meta.id() + ": " + meta.summary());
 * }
 * }</pre>
 */
public final class RuleRegistry {

  private final List<RuleProvider> providers;
  private final Map<String, Rule> rules;
  private final Map<String, String> owners;
  private final List<RuleMeta> metas;

  private RuleRegistry(List<RuleProvider> providers, Map<String, Rule> rules, Map<String, String> owners) {
    this.providers = providers;
    this.rules = rules;
    this.owners = owners;
    List<RuleMeta> list = new ArrayList<>(rules.size());
    for (Rule rule : rules.values()) {
      list.add(rule.meta());
    }
    this.metas = Collections.unmodifiableList(list);
  }

  /**
   * Discovers every provider visible to a class loader.
   *
   * @param loader the class loader to search with {@link ServiceLoader}
   * @return the registry of all discovered rules
   * @throws IllegalStateException if two rules share an identifier or two providers share an identifier
   */
  public static RuleRegistry load(ClassLoader loader) {
    List<RuleProvider> found = new ArrayList<>();
    for (RuleProvider provider : ServiceLoader.load(RuleProvider.class, loader)) {
      found.add(provider);
    }
    return of(found);
  }

  /**
   * Creates a registry from explicit providers.
   *
   * @param providers the providers, in any order
   * @return the registry of their rules
   * @throws IllegalStateException if two rules share an identifier or two providers share an identifier
   */
  public static RuleRegistry of(Iterable<? extends RuleProvider> providers) {
    List<RuleProvider> list = new ArrayList<>();
    Map<String, Rule> rules = new TreeMap<>();
    Map<String, String> owners = new LinkedHashMap<>();
    Map<String, RuleProvider> providerIds = new LinkedHashMap<>();
    for (RuleProvider provider : providers) {
      RuleProvider previousProvider = providerIds.putIfAbsent(provider.id(), provider);
      if (previousProvider != null) {
        throw new IllegalStateException("Two rule providers use the id '" + provider.id() + "'.");
      }
      list.add(provider);
      for (Rule rule : provider.rules()) {
        String id = rule.meta().id();
        String previousOwner = owners.putIfAbsent(id, provider.id());
        if (previousOwner != null) {
          throw new IllegalStateException("Rule '" + id + "' is provided by both '" + previousOwner + "' and '"
              + provider.id() + "'.");
        }
        rules.put(id, rule);
      }
    }
    return new RuleRegistry(List.copyOf(list), Collections.unmodifiableMap(rules), owners);
  }

  /**
   * Looks up a rule by identifier.
   *
   * @param id the rule identifier
   * @return the rule, or an empty optional if no provider registered it
   */
  public Optional<Rule> rule(String id) {
    return Optional.ofNullable(rules.get(id));
  }

  /**
   * Looks up the metadata of a rule by identifier.
   *
   * @param id the rule identifier
   * @return the metadata, or an empty optional if no provider registered the rule
   */
  public Optional<RuleMeta> meta(String id) {
    Rule rule = rules.get(id);
    return rule == null ? Optional.empty() : Optional.of(rule.meta());
  }

  /**
   * Returns the identifier of the provider that registered a rule.
   *
   * @param id the rule identifier
   * @return the provider identifier, or an empty optional if no provider registered the rule
   */
  public Optional<String> providerOf(String id) {
    return Optional.ofNullable(owners.get(id));
  }

  /**
   * Returns every rule, sorted by identifier.
   *
   * @return an unmodifiable list of rules
   */
  public List<Rule> rules() {
    return List.copyOf(rules.values());
  }

  /**
   * Returns the metadata of every rule, sorted by identifier.
   *
   * @return an unmodifiable list of metadata
   */
  public List<RuleMeta> metas() {
    return metas;
  }

  /**
   * Returns every provider, in registration order.
   *
   * @return an unmodifiable list of providers
   */
  public List<RuleProvider> providers() {
    return providers;
  }
}

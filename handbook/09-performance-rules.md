# 9. Performance rules

Previous: [Documentation and grammar](08-docs-and-grammar.md) | Next: [Writing your own rule](10-writing-a-rule.md)

Most code doesn't need to be fast; it needs to be clear. But some code runs thousands of times per second: the update
loop of a game, a price ticker, a request handler under heavy load. There, small habits like creating an object in a
loop add up to garbage collection pauses that users notice. jlint's performance rules help in exactly those places.

All four rules on this page are **off in every preset**, because they would be noise in ordinary code. You turn them
on, and you tell them which code is hot.

## `field-layout`: fields in memory order

Every object in memory is a block of bytes holding its fields. Fields have different sizes: a `long` or `double` takes
8 bytes, an `int`, `float` or (usually) a reference 4, a `short` or `char` 2, and a `boolean` or `byte` 1. Fields
also have to start at an address that is a multiple of their size, so a careless mix leaves unused gaps, called
*padding*, between them. Packing the widest fields first and the narrowest last keeps the gaps small, like packing a
suitcase with the big items first and filling the corners with socks.

Many JVMs reorder fields for you, but not every runtime does, and the source order is what people read. With
`field-layout`, the order in the source is the memory-friendly order, so it is easy to reason about how big an
object is and where the padding goes.

```yaml
rules:
  field-layout:
    level: warn
    sort-by: [static, tier, access]
```

`sort-by` lists what decides the order, most important first:

- `static`: static fields come before instance fields.
- `tier`: wide types first. The tiers are, by default, `long` and `double`, then `int`, `float` and references, then
  `short` and `char`, then `boolean` and `byte`. The `tiers` option changes them.
- `access`: `public`, then `protected`, package-private and `private`.
- `final`: final fields before non-final ones.

Fields with an equal key keep their order from the source.

### Different orders for static and instance fields

Static fields live once per class, not once per object, so their layout barely matters for memory. Many teams prefer
to order them for readability instead, such as public constants first. The options `static-sort-by` and
`instance-sort-by` give each group its own key (they need `static` in `sort-by`, which splits the two groups):

```yaml
rules:
  field-layout:
    level: warn
    sort-by: [static, tier, access]
    static-sort-by: [access, tier]     # static fields: public constants first
    instance-sort-by: [tier, access]   # instance fields: by size first, which is what saves memory
```

`jlint fix` reorders the fields together with their comments, but only when that cannot change the order in which
initializers run. [Page 4](04-fixing.md#staying-safe) shows what happens otherwise.

## `hot-path-allocation`: no garbage in hot code

Creating an object is cheap, but creating a million of them per second keeps the garbage collector busy. This rule
reports allocations in *hot code*: object creation with `new`, lambdas that capture variables, string concatenation
and, where the syntax shows it, boxing (turning an `int` into an `Integer`).

What counts as hot code? Loop bodies always do. Beyond that, you decide, in one of two ways:

- **By method name**, with `methods`. Good when your framework calls methods with well-known names every frame, such
  as `update` or `render`.
- **By annotation**, with `annotations`. Good when hot methods have all kinds of names. Declare your own marker
  annotation, such as `@HotPath`, and put it on them. jlint matches the simple name, so the annotation can live in any
  package.

```yaml
rules:
  hot-path-allocation:
    level: warn
    methods: [tick, render]     # these run every frame of the price ticker
    annotations: [HotPath]      # and so does every method marked @HotPath
```

```text
src/main/java/com/example/shop/Ticker.java:19:22: warn [hot-path-allocation] String concatenation in hot code (method 'tick') [string-concat].
src/main/java/com/example/shop/Ticker.java:28:25: warn [hot-path-allocation] Object creation with 'new ArrayList<>' in hot code (method 'total') [new].
```

`throw new IllegalStateException(...)` is never reported, because a throw is not on the fast path (turn that off
with `allow-in-throw: false`). The `checks` option picks which kinds of allocation to look for.

## `iterator-in-hot-path`: indexed loops in hot code

`for (Price p : prices)` over a `List` creates an `Iterator` object every time the loop starts. In hot code, an
indexed loop (`for (int i = 0; i < prices.size(); i++)`) avoids that. A for-each loop over an *array* is fine, because
the compiler already turns it into an indexed loop.

The rule uses the same idea of hot code: loops inside other loops, plus the `methods` and `annotations` you list.

```yaml
rules:
  iterator-in-hot-path:
    level: warn
    methods: [tick, render]
    annotations: [HotPath]
```

This rule reads only the syntax, so it guesses which expressions are arrays. Its
[reference page](../docs/rules/iterator-in-hot-path.md) explains the guess.

## `no-reflection`: no surprises at run time

Reflection (`Class.forName`, `getDeclaredMethod`, `setAccessible` and friends) is slow, breaks when code is compiled
ahead of time or shrunk, and fails only at run time when someone renames a method. The rule reports imports of
`java.lang.reflect`, its types and the reflective calls. Most projects need reflection in one or two places, so list
them in `allow-in`:

```yaml
rules:
  no-reflection:
    level: error
    allow-in: ["**/plugin/**"]   # the plugin loader really needs it
```

```text
src/main/java/com/example/shop/Lookup.java:16:12: error [no-reflection] Reflection is not allowed: call to 'Class.forName'.
```

---

Previous: [Documentation and grammar](08-docs-and-grammar.md) | Next: [Writing your own rule](10-writing-a-rule.md)

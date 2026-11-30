# 2. Your first configuration

Previous: [Installing jlint](01-installing.md) | Next: [Running checks and reading reports](03-running.md)

Every team has its own idea of "good code". The configuration file, `jlint.yml`, is where you write yours down. It
lives in the root of your project, next to `build.gradle.kts` or your source folders, and it is plain YAML, so it is
easy to read in a code review.

You don't have to start with a blank page.

## Let jlint write a starter file

```sh
jlint init
```

This writes a commented `jlint.yml` into the current folder (it never overwrites an existing one unless you add
`--force`). The heart of it is just two lines:

```yaml
extends:
  - jlint:recommended
```

Everything else in the starter file is a comment that shows what you could add later. No `jlint.yml` at all works
too: jlint then behaves as if the file said exactly the two lines above.

## The shape of `jlint.yml`

Here is a small but realistic file for a `com.example.shop` project. Every key is optional:

```yaml
extends:
  - jlint:recommended    # start from a preset

java: 21                 # the Java release your sources are written for

rules:
  naming: error          # make a rule stricter
  no-inline-fqn: off     # turn a rule off
  missing-javadoc:       # set a level and an option together
    level: warn
    scope: public

exclude:
  - "**/generated/**"    # files that are never linted
```

The [configuration reference](../docs/configuration.md) lists every key. The rest of this page covers the three you
will touch most: `extends`, `rules` and the options of a rule.

## Presets: layered recipe cards

A *preset* is a ready-made set of rule levels. Think of presets as recipe cards stacked on top of each other: the
card at the bottom says "a pinch of salt", the next card says "make that two pinches", and your own notes on top win
over both. jlint reads the layers in this order, and a later layer wins for whatever it mentions:

1. Every rule starts switched off.
2. Each entry of `extends:`, in the order you list them.
3. The `rules:` of your own file.
4. Any matching `overrides:` (see [page 6](06-overrides.md)).

jlint ships two presets:

| Preset | Use it when |
|--------|-------------|
| `jlint:recommended` | You want sensible defaults. Real problems are on; opinionated rules are off. |
| `jlint:strict` | You want a clean build to mean clean code. Most warnings become errors. |

`extends:` can also name your own files, relative to the file that names them. That is handy when several projects
share a team configuration:

```yaml
extends:
  - jlint:recommended
  - config/jlint-team.yml    # applied after the preset, so it wins
```

To start from nothing and turn on only what you choose, write `extends: []`.

[Presets](../docs/presets.md) shows exactly which rule each preset turns on.

## Levels: how loud a rule is

Each rule has one of four levels:

| Level | What happens |
|-------|--------------|
| `off` | The rule does not run. |
| `info` | Findings are shown, but never fail the build. |
| `warn` | Findings are shown. They fail the build only beyond a warning limit you can set. |
| `error` | Findings fail the build. |

A good habit when adopting a new rule: add it at `warn`, clean up the findings, then raise it to `error` so nobody
brings the problem back.

## Options: tuning a rule

Many rules have options. Write the rule as a mapping and put the options next to `level`:

```yaml
rules:
  banned-types:
    level: error
    types: [java.util.Vector, java.util.Hashtable]
  field-layout:
    level: warn
    sort-by: [static, tier, access]
```

A mapping without `level` keeps the level from the earlier layers and only changes the options it names.

To find out which options a rule has, ask jlint:

```sh
jlint explain banned-types
```

It prints what the rule checks and why, every option with its default, and examples. The same text is on the rule's
page in the [rule reference](../docs/rules/README.md), together with a snippet that lists every option.

## Typos never slip through

jlint checks the whole file when it loads. An unknown rule, option or level stops the run with the exact line and
column, and usually a suggestion:

```text
Invalid jlint configuration:
  /home/me/shop/jlint.yml:4:3: Unknown rule 'need-brace'. Did you mean 'need-braces'?
```

## Autocomplete in your editor

jlint can describe `jlint.yml` as a JSON Schema. Editors that understand YAML use it to complete rule ids, option
names and values, and to underline mistakes while you type.

1. Write the schema next to your configuration:

   ```sh
   jlint schema --output jlint.schema.json
   ```

2. Add this comment as the first line of `jlint.yml`:

   ```yaml
   # yaml-language-server: $schema=./jlint.schema.json
   extends:
     - jlint:recommended
   ```

This works in every editor that uses the YAML language server, such as VS Code with its YAML extension. The
[configuration reference](../docs/configuration.md#editor-completion) also shows the setup for IntelliJ IDEA and
how to map the schema once for a whole workspace.

Generating the schema yourself has a bonus: it includes the options of any third-party rules you load with
`--rules-path` (see [page 10](10-writing-a-rule.md)).

---

Previous: [Installing jlint](01-installing.md) | Next: [Running checks and reading reports](03-running.md)

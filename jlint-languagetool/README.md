# jlint-languagetool

An optional rule, `languagetool`, that checks the grammar of comments and documentation with
[LanguageTool](https://languagetool.org), a full open source grammar checker (version 6.8). It finds mistakes the
light rules of `jlint-grammar` cannot, such as "This methods returns" or a pronoun that does not agree with its verb.
Matches are reported at exact source offsets. A fix is offered when LanguageTool has exactly one suggestion.

The module is optional on purpose: it is heavy, so it is not part of the default rule set and does nothing until you
opt in.

## Enable it

1. Put the module and LanguageTool on the class path of the linter.
   - Gradle: nothing to do. The plugin reads `jlint.yml` and adds the module to its `jlint` configuration by
     itself when `grammar.languagetool.enabled` is `true`.
   - Command line: pass every jar (the module and its dependencies, in a folder or separated by the path separator)
     with `jlint check --rules-path <jars>`. The preset fragments of the module are picked up from those jars too.
2. Switch it on in `jlint.yml`:

   ```yaml
   grammar:
     languagetool:
       enabled: true
   rules:
     languagetool: warn        # already set by the jlint:recommended and jlint:strict presets
   ```

The module depends on `slf4j-nop` at run time. LanguageTool logs through SLF4J, and without a backend it prints
`No SLF4J providers were found` warnings on every start. The no-op backend discards the messages instead. Keep it in
the folder you pass to `--rules-path`; a project that wants LanguageTool's logs can exclude it and bring its own backend.

Without `grammar.languagetool.enabled: true` the rule returns at once, so having the jar around is harmless. Only
English is supported; for another language the rule does nothing. The presets add `languagetool: warn`
(`recommended`) and `languagetool: error` (`strict`).

The [rule page](../docs/rules/languagetool.md) lists every option with its default and examples.

## What it costs

Measured on a slow development machine with LanguageTool 6.8:

| Cost                    | Value                                                                   |
|-------------------------|-------------------------------------------------------------------------|
| Download                | about 68 MB of jars (LanguageTool core, the English module and its data) |
| Start up                | about 3.6 seconds for the first check in a JVM, while the rules load     |
| Each further text       | a few tens of milliseconds                                               |
| Memory                  | about 210 MB of heap after loading                                       |

The engine is created lazily, once per thread, and results are cached by a hash of the text and the options, so text
that appears again during a run is checked only once. The linter's own file cache avoids rechecking unchanged files
between runs.

## Options

| Option               | Default                                   | Meaning                                                              |
|----------------------|-------------------------------------------|----------------------------------------------------------------------|
| `disabled-rules`     | whitespace, quote, capitalization, spelling, a/an and repeated-word rules (see `jlint rules`) | LanguageTool rule ids to turn off. |
| `enabled-rules`      | `[]`                                      | LanguageTool rule ids to turn on; wins over `disabled-rules`.        |
| `disabled-categories`| `TYPOS`, `CASING`, `TYPOGRAPHY`          | LanguageTool category ids to turn off.                               |
| `kinds`              | `JAVADOC_SUMMARY`, `JAVADOC_BODY`, `TAG_DESCRIPTION` | Which prose to check; add `LINE_COMMENT` or `BLOCK_COMMENT`. |
| `ignore-words`       | `[]`                                      | Words whose matches are dropped; merged with `grammar.words`.        |
| `min-words`          | `4`                                       | Shorter prose is skipped.                                            |
| `max-prose-length`   | `4000`                                    | Longer prose is skipped.                                             |

LanguageTool ignores ids it does not know, so a typo in `disabled-rules`, `enabled-rules` or `disabled-categories` would
do nothing. Loading the list of known ids needs the engine, so the check cannot run when the configuration loads;
instead the run prints one note for each unknown id after the first text is checked.

Spelling is switched off by default because the `spelling` rule of `jlint-grammar` covers it and knows about
identifiers. Rule ids appear in each message, for example `(THIS_NNS)`, so you can copy one into `disabled-rules`.

## How it reads comments

Inline code and links are removed from the prose, which leaves holes in sentences. While checking, each hole is
filled with a neutral placeholder word, and matches that touch a placeholder are dropped, since a hole can only cause
false alarms.

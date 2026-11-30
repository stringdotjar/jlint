# jlint-grammar

Lightweight grammar and spelling rules for comments and documentation. The rules work on the prose that
`jlint-doc` extracts, need no network and no external service, and report at exact source offsets. They only support
English today.

All rules have the category `grammar` and run on the syntax tier. They avoid false alarms on purpose: when a word or
sentence is ambiguous, the rule stays quiet.

| Rule                | Checks                                                              | Fix                          |
|---------------------|---------------------------------------------------------------------|------------------------------|
| `repeated-word`     | A word written twice in a row ("the the"), also across line breaks. | Deletes the second copy.     |
| `article-agreement` | "a" versus "an" by sound ("an hour", "a unit", "an HTML").          | Swaps the article.           |
| `sentence-case`     | Sentences start with a capital letter.                              | Capitalizes the first letter.|
| `sentence-end`      | Documentation text ends with `.`, `?` or `!`.                       | Appends a period when safe.  |
| `double-space`      | Two or more spaces between words.                                   | Collapses to one space.      |
| `spelling`          | Words against an en-US dictionary, aware of identifiers.            | None (suggestions only).     |

## Options

The [rule reference](../docs/rules/README.md#grammar) has a generated page for each rule with every option, its
default and examples. In short:

| Rule                | Option               | Default                                    | Meaning                                                  |
|---------------------|----------------------|--------------------------------------------|----------------------------------------------------------|
| `repeated-word`     | `allow`              | `that that`, `had had`, `bye bye`, ...     | Pairs that may repeat.                                   |
| `article-agreement` | `acronyms-by-sound`  | `true`                                     | Judge acronyms by their first letter's sound.            |
| `article-agreement` | `a-words`            | `[]`                                       | Extra words that take "a".                               |
| `article-agreement` | `an-words`           | `[]`                                       | Extra words that take "an".                              |
| `sentence-case`     | `kinds`              | `JAVADOC_SUMMARY`, `JAVADOC_BODY`          | Prose kinds to check. Add `LINE_COMMENT` for `//`.       |
| `sentence-case`     | `words`              | `[]`                                       | Lowercase words that may start a sentence.               |
| `sentence-end`      | `kinds`              | `JAVADOC_SUMMARY`, `JAVADOC_BODY`          | Prose kinds to check.                                    |
| `sentence-end`      | `min-words`          | `3`                                        | Shorter fragments are treated as labels.                 |
| `double-space`      | `allow-after-period` | `false`                                    | Accept exactly two spaces after a period.                |
| `spelling`          | `words`              | `[]`                                       | Extra accepted words.                                    |
| `spelling`          | `max-acronym`        | `6`                                        | All-capital words up to this length are acronyms.        |
| `spelling`          | `min-length`         | `3`                                        | Shorter words are not checked.                           |
| `spelling`          | `check-identifiers`  | `false`                                    | Also check pieces of camelCase and snake_case words.     |

Words that every grammar rule should accept (project names, jargon) belong in the shared `grammar.words` setting of
`jlint.yml`, which `spelling` and `sentence-case` honor.

## What the rules skip

The rules are tested against the real prose extractor, so they know where text comes from:

- Code (`<pre>`, fenced blocks, `{@code}`, backtick spans) and license headers are never checked.
- The last words of a list item, table cell, heading or Markdown quote need no final period, and a list item may
  start in lowercase.
- Words inside links (`{@link Type#member}`, `[label]`) are names, not sentence starts.
- A `//` comment that trails code on the same line is a label and is not checked by `sentence-case` or
  `sentence-end`.
- `double-space` counts the spaces in the source (the extracted prose folds them) and ignores aligned columns.

## Presets

The module ships `jlint/presets/recommended.yml` (spelling, repeated-word, article-agreement and the sentence rules
at `warn`, double-space at `info`) and `jlint/presets/strict.yml` (everything at `error`). The configuration loader
merges these fragments with the ones from other modules.

## Spelling

- The dictionary is `en_US.txt.gz`, a plain word list of about 164,000 lowercase words including inflected forms. It
  is derived from the `en_US-large` Hunspell dictionary (release 2026.02.25) of SCOWL (Spell Checker Oriented Word
  Lists, https://wordlist.aspell.net). The Hunspell affix rules were expanded into plain forms, and only words made of
  the letters a to z and apostrophes were kept. It is about 430 KB compressed.
- The SCOWL license is a permissive, MIT-style license. It requires the copyright notice and the permission text to
  travel with the word list, which is why `SCOWL-LICENSE.txt` is bundled next to it. The license text there is copied
  from the upstream README.
- The list loads lazily, once per JVM, into one sorted byte array (a few megabytes) and is searched without creating
  objects. Suggestions (up to three) come from words within two edits, searched by length bucket.
- A small built-in list of programming terms (`javadoc`, `enum`, `stdout`, ...) is accepted too, in
  `tech-words.txt`.
- Never reported: URLs, paths, qualified names, numbers, versions, hex, all-capital acronyms, names the file declares
  or uses, identifier-like words, capitalized words the dictionary does not know (probably names), words without a
  vowel (abbreviations), words made of two dictionary words, and common prefixes and endings on known words.
- Only `en-US` is supported. For any other `docs.language`, the `spelling` rule does nothing. The `article-agreement`
  rule runs for any `en` language tag.

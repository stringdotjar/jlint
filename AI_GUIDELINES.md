# AI Guidelines: What is and isn't allowed, and how to use it to contribute

We welcome AI assistance with open arms. We believe that AI (if used correctly) is an incredibly powerful tool and a
real aid for development; however, we put the emphasis on "assistance". While AI can be very useful, it's not a
replacement. You can't outsource your thinking to AI if you weren't thinking in the first place.

To keep the codebase stable, we ask everyone to follow these simple rules when using AI in their workflow:

## Where AI *IS* allowed to be used

- **Using AI to write code**. Let's be honest: the raw code itself isn't what matters, it's the design and
  reasoning behind it, and this has always been true, both before and after AI came into our lives. We don't
  mind if you use AI to write your code, so long as it's reviewable and you can back up the reasoning behind it.
  We judge the code itself, not how it was made.
- **Finding a fix for a bug**. We know how hard it can be to chase a tricky bug without knowing where to look.
  AI has made this process a **lot** easier. We don't mind you using an LLM to hunt down a bug, but we **do**
  require YOU to be the one who verifies that the bug actually exists and that the fix works.
- **Smoothing out your messages (for non-native English speakers)**. One of AI's biggest strengths isn't just
  programming assistance, it's also translation. If English isn't your first language, that's 100% okay by us.
  Just let us know beforehand!
- **Drafting and creating pull requests**. We're going to be very specific about this one. We do **NOT** mean
  "let the AI do everything for you and vibe it out until it works". If you use AI heavily in your workflow, you
  still need to be able to define a problem and break a complex situation into smaller pieces. We also don't mean
  you can stuff a bunch of bloat into a single pull request. Nobody wants to wake up to a diff with thousands of
  lines.

## Where AI *ISN'T* allowed to be used

- **Any conversational area that requires back-and-forth communication**. This includes, but isn't limited to,
  GitHub issues, pull request conversations, review comments and discussions. It's rude and unethical to use a
  chatbot to talk to other humans for you. Treat collaborators with dignity and respect. This is a **human** run
  project.
- **Blaming your broken or rejected code on the AI**. Think of it like this: your skill is a base number, and AI
  multiplies it. If you know what you're doing and care about real engineering work, the result is a large number.
  If you have no idea what you're doing, and you couldn't do the same thing by hand, the multiplier has nothing to
  work with.
- **Creating feature requests or bug reports**. AI can help you find a bug, but YOU have to be the one presenting
  the issue. Feature requests follow the same rule.

## How to use it to contribute to jlint

When using AI to contribute, we recommend **Claude Code**. The repository is set up for AI assistants:

- [`AGENTS.md`](AGENTS.md) holds every project rule: code style, member and field order, documentation rules, the
  module map and the Git workflow. Assistants that support it read it automatically.
- [`CLAUDE.md`](CLAUDE.md) points Claude Code at `AGENTS.md`, so both stay in one place.

Whatever tool you use, the result has to pass `./gradlew build`, follow `AGENTS.md`, and be something you can explain
and defend in review yourself. If an assistant opens a pull request, it identifies itself on the last line of the
description, as described in `AGENTS.md`.

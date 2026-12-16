# Project conventions

- Fluvetro owns Android rendering, UIKit system glass integration, native motion,
  resource policy and public integration contracts. Keep business navigation, application themes
  and framework runtimes outside the library. Use system materials on iOS.
- Name files, modules, variables and APIs by lasting responsibility and behavior.
  Use consistent terminology and state meanings. Do not encode priorities,
  development stages or replacement history; real product and protocol versions
  remain explicit.
- Decompose by responsibility, dependencies, lifecycle and reasons to change.
  Avoid mechanical file-size limits, forwarding-only layers and speculative
  abstractions.
- Preserve the pinned optical programs, default recipe, compositing and motion
  rules. Geometry, content, effective appearance and interaction semantics are
  inputs. Component-specific optical or motion exceptions require actual scene
  evidence and explicit user agreement; do not introduce them silently.
- Do not hide missing capabilities or errors with placeholders, guessed fields,
  swallowed failures, false success or unrelated fallbacks. Distinguish unknown,
  unavailable, unsupported, failed and valid results.
- Write consumer documentation for readers who have not seen development chats.
  Explain capabilities, integration, behavior and concrete limitations. Keep
  implementation verification, investigation and progress out of product copy.
- Give product entry points, integration instructions, development procedures,
  release procedures and version history their own appropriate homes. Maintain
  one authoritative source for each fact and preserve unique information before
  removing duplication. Add documents and tools only when actually needed.
- Keep documentation complete and proportionate. Organize it by the reader's
  task; neither excessive cross-links nor one oversized entry point improves it.
  Do not expose internal fields to users without a useful reason.
- Keep code, public APIs, examples, metadata and documentation consistent.
  Distinguish planned, implemented, verified and published capabilities. Describe
  facts and observable behavior without progress slogans or self-assessment.
- Use clear English for code and API comments. Explain contracts, invariants,
  lifecycle, concurrency and non-obvious reasons rather than restating code.
  Review English grammar and terminology. Maintain the root README and Android
  integration guide in Simplified Chinese and English, updating both together.
  Other documentation may be English.
- Track only maintainable delivery materials. Keep internal plans, investigations
  and verification evidence in ignored `doc/dev/`; never link public documents
  there. Keep private data, credentials, local paths and generated outputs out of
  Git. Remove task-owned disposable artifacts when their purpose ends, preserving
  user work and active development inputs and caches.
- Make independent, evidence-based decisions. Prefer suitable mature solutions
  after reviewing behavior, dependencies, licensing and host impact. Preserve
  source attribution, required notices and modification records.
- Check real interaction, information hierarchy, visual feedback and practical
  usability. Functional correctness alone does not establish experience quality;
  consistency does not justify mechanically applying one control everywhere.
- Report compilation, automated tests, emulator behavior, physical-device
  behavior and application acceptance separately. Never present a build as
  runtime proof or invent outcomes. Run relevant checks and repeat them only
  after related changes, failures or unresolved concerns.
- Respect the current scope and authorization. Read-only work stays read-only;
  staging does not authorize commits. Make local commits at independently
  verified milestones within the authorized implementation scope. Use a concise
  Chinese title, a blank line and 3–5 focused bullets; do not fragment changes
  arbitrarily or bundle unrelated work. Pushes and remote publication require
  separate explicit authorization for this task.
- Run at most one Android emulator and one iOS simulator across projects. Reuse
  existing devices and images; stop task-owned idle processes without disrupting
  other work. Coordinate both platforms with other active projects.

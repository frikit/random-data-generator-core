## Summary

<!-- 1–3 sentences. What does this PR change and why? Lead with the why. -->

## Changes

<!--
Bulleted list of the meaningful changes. Group by module if relevant
(core / bom / docs / build).
-->

-

## Test plan

<!-- How did you verify the change? New tests, manual run, etc. -->

-

## Pre-submit checklist

- [ ] `./scripts/pre_commit_check.sh` passes locally (formatting, compile,
      tests, Javadoc, exact 100% coverage gate, and critical-path mutation gate).
- [ ] Public-API changes are reflected in `README.md`, `docs-site/`, and
      `CHANGELOG.md` `[Unreleased]`.
- [ ] Public-API changes follow [VERSIONING.md](../VERSIONING.md): nothing is removed or changed
      incompatibly outside a major release (before 1.0.0, a `0.N` minor release), deprecations name
      their replacement, and existing seeded output changes only to restore a documented contract or,
      before 1.0.0, in a `0.N` minor release whose changelog lists the change.
- [ ] No committed credentials, tokens, or `org.gradle.java.home` overrides.
- [ ] Locale data changes follow the
      [locale contribution guide](../docs/locale-contribution-guide.md).

## Related

<!-- Linked issues, PRs, migration docs, or current roadmap items. For example: closes #123. -->

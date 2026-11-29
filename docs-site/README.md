# docs-site

The documentation site of the random-data-generator family: the core and its Java API, and the Java, Kotlin and
Scala integrations of the other three repositories. It is a Jekyll site with the `minima` theme, published by the
`github-pages` workflow to `https://frikit.github.io/random-data-generator-core/` once GitHub Pages is enabled for
this repository; until then the workflow is disabled and nothing is published.

## Checks

`scripts/verify_docs_site_links.sh` checks the site's internal links, and `scripts/verify_documentation_facts.sh`
the facts the pages state (versions, coordinates, locale counts). Both run in the gate.

## Local preview (optional)

The workflow builds with `actions/jekyll-build-pages` v1.0.13, which runs the Docker image
`ghcr.io/actions/jekyll-build-pages:v1.0.13` (the `github-pages` gem, with `minima` 2.5). A local build that should
match the published site uses that image rather than a Jekyll of your own. `docs-site/` has no `Gemfile`.

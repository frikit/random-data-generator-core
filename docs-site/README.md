# docs-site

The documentation site of the random-data-generator family: the core and its Java API, and the Java, Kotlin and
Scala integrations of the other three repositories. It is a Jekyll site with the `minima` theme. The `github-pages`
workflow publishes it to `https://frikit.github.io/random-data-generator-core/` on every push to `main` that changes
`docs-site/`; GitHub Pages is enabled for this repository, with GitHub Actions as its source.

## Checks

`scripts/verify_docs_site_links.sh` checks the site's internal links, and `scripts/verify_documentation_facts.sh`
the facts the pages state (versions, coordinates, locale counts). Both run in the gate.

Jekyll runs Liquid over every page before Markdown, in code blocks too, so `{{` and `{%` in an example render as
nothing. Put an example that needs them between `{% raw %}` and `{% endraw %}`, each on a line of its own outside
the code fence; the link check fails on braces outside such a block, other than a `relative_url` link.

## Local preview (optional)

The workflow builds with `actions/jekyll-build-pages` v1.0.13, which runs the Docker image
`ghcr.io/actions/jekyll-build-pages:v1.0.13` (the `github-pages` gem, with `minima` 2.5). A local build that should
match the published site uses that image rather than a Jekyll of your own. `docs-site/` has no `Gemfile`.

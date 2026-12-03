# Quarkus Website (quarkusio.github.io)

## Skills

When performing specific tasks, read the relevant skill file for detailed
guidance before starting work:

- **Building blog** — Read `.agents/skills/building-blog/SKILL.md`
  when previewing, testing, or troubleshooting blog post changes locally.
- **Release announcement** — Read `.agents/skills/release-announcement/SKILL.md`
  when creating a Quarkus minor or micro release announcement blog post.

## Project Structure

- `content/posts/` — Blog posts (`.adoc`, `.asciidoc`, or `.md` with `YYYY-MM-DD-slug` naming, in year folders; a post with images is a `YYYY-MM-DD-slug/` folder holding `index.adoc` and its images)
- `content/` — Site pages (`.md` or `.adoc`)
- `content/_generated-doc/` — Guides synced from the main Quarkus repo (do not edit here)
- `templates/` — Qute layout templates (`layouts/`) and partials (`partials/`)
- `_data/` — YAML data files (`authors.yaml`, `siteConfig.yml`, events, books)
- `web/` — SCSS stylesheets and static assets
- `theme/` — The Quarkus Roq theme (layout, header, navigation, footers, colours), used in place by the site and packaged as a jar for other sites (see `theme/README.md`)
- `public/` — Static assets (images, JavaScript, fonts)
- `config/application.properties` — Main Roq/Quarkus configuration
- `config/application-noguides.properties` — Profile that excludes guides for fast builds
- `config/application-only-latest-guides.properties` — Profile with only latest guides
- `src/` — Java source (Roq extensions, site configuration beans) and tests
- `pom.xml` — Maven build descriptor

## Running Locally

```sh
./serve.sh                     # full site (includes guides)
./serve-noguides.sh            # fast startup, no guides
./serve-only-latest-guides.sh  # only latest + main guides
```

Requires Java 21+. Site is served at http://localhost:8042.

## Running Tests

```sh
./mvnw test                          # unit tests and tests that start the app
./mvnw test -Pfullsite                       # slower tests that need the full site
```

## Blog Post Conventions

- Location: `content/posts/YYYY/YYYY-MM-DD-slug.adoc`, or, for a post with
  images, a folder `content/posts/YYYY/YYYY-MM-DD-slug/index.adoc`
- Front matter: `layout: post`, `title`, `tags`, `synopsis`, `author`
- Author must be defined in `_data/authors.yaml`
- Tags: lowercase, space-separated
- Permalink pattern: `/blog/:Name/` (configured in `config/application.properties`);
  for a folder post, the name is the folder name without the date
- Images: put them in the post folder next to `index.adoc` and reference them
  by relative path (`image::diagram.webp[]`), with no `:imagesdir:`. The same goes
  for `socialimage` and `thumbnailimage` in front matter. Images shared by several
  posts, and older social cards, stay in `public/assets/images/posts/` and are
  referenced by absolute path (`/assets/images/posts/...`)
- Links to future-dated posts must be conditional, or they 404 until the
  target publishes — see "Linking to a Future-Dated Post" in
  `.agents/skills/building-blog/SKILL.md`

---
name: building-blog
description: >
  How to preview blog posts locally using the Roq-based dev server:
  blog-preview.sh detects your changed posts and opens them automatically
  in your default browser; serve-noguides.sh starts the server only,
  for when you prefer to navigate to the URL yourself.
---

# Building Blog Posts

## Supported Platforms

This workflow is supported on Linux, macOS, and Windows through WSL2.
Java 21+ is required. The repository includes a `./mvnw` wrapper — no
separate Maven install is needed.

## Quick Start

Run the full preview pipeline in one command — starts the Roq dev
server, waits for it to be ready, detects which posts you changed, and
opens the right URLs in your browser:

```bash
just blog-preview
```

Or directly:

```bash
bash blog-preview.sh
```

To start the dev server without the auto-open behaviour:

```bash
./serve-noguides.sh
```

Then browse to [http://localhost:8042/blog/](http://localhost:8042/blog/).

## How It Works

The site is built with [Quarkus Roq](https://docs.quarkiverse.io/quarkus-roq/dev/index.html),
a Quarkus-based static site generator. `./mvnw quarkus:dev` starts a
live-reload dev server — edits to content files are picked up
automatically without a server restart.

`blog-preview.sh` starts the dev server in the background, waits for
it to be ready (up to 300 seconds), then detects recently changed posts
and opens the right URLs in your browser. Press Ctrl-C to stop.

### Detect and Open

The script auto-detects what you were working on and opens the right page:

| Changed posts | Preview URLs |
|---|---|
| 1 post | `/blog/` (listing) + `/blog/<slug>/` (deep-link) |
| 2–4 posts | `/blog/` (listing) + a tab for each post |
| 5+ posts | `/blog/` (listing only), unless git narrows it |
| No changes | `/blog/` (listing only) |

The slug is derived from the filename: strip the `YYYY-MM-DD-` prefix
and the file extension (`.adoc`, `.asciidoc`, or `.md`). For a folder
post, it is the folder name without the date. Changing an image in a
post folder counts as a change to that post.

Change detection uses a `.blog-preview-last-run` timestamp file on
repeat runs, and falls back to `git diff`/`git log` on first run.
Delete `.blog-preview-last-run` to reset.

### Profiles

| Script | Profile | What it includes |
|---|---|---|
| `./serve.sh` | (default) | Full site with all guides |
| `./serve-noguides.sh` | `noguides` | Site without guides (fast) |
| `./serve-only-latest-guides.sh` | `only-latest-guides` | Site with latest + main guides |

For blog-only work, `serve-noguides.sh` is the fastest option.

## Blog Post File Conventions

- Location: `content/posts/YYYY/YYYY-MM-DD-slug.adoc` (or `.asciidoc`, `.md`)
- A post with images is a folder instead:
  `content/posts/YYYY/YYYY-MM-DD-slug/index.adoc`, with the images next
  to `index.adoc` (see below)
- Front matter fields: `layout: post`, `title`, `tags`, `synopsis`, `author`
- `author` must match a key in `_data/authors.yaml`
- Tags: lowercase, space-separated — e.g. `tags: extension kafka`

### Images

Put a post's images in its folder and reference them by relative path:

```
content/posts/2026/2026-11-25-my-post/
├── index.adoc
├── architecture.webp
└── social.webp
```

```asciidoc
---
layout: post
title: My post
socialimage: social.webp
...
---

image::architecture.webp[Architecture diagram]
```

- **No `:imagesdir:`.** Roq publishes every non-page file in the folder
  next to the post (`/blog/my-post/architecture.webp`), so relative paths
  work on the site and in IDE or GitHub previews.
- **`socialimage`** (the `og:image` card) and **`thumbnailimage`** (the
  user-stories band) can also be relative; the templates resolve them
  against the post folder. They must name a file that exists there, or the
  build fails.
- **Don't put other `.adoc`, `.md` or `.html` files in the folder** — Roq
  would publish them as pages.
- **Images shared by several posts** stay in
  `public/assets/images/posts/<dir>/` and are referenced by absolute path
  (`image::/assets/images/posts/<dir>/x.webp[]`). Social cards of posts
  published before posts moved into folders also stay there, because
  social networks cache their URLs: don't move them.
- The RSS feed rewrites relative image URLs to absolute ones, so feed
  readers show them too.

## Quarkus Insights Summary Posts

Summary posts for a Quarkus Insights episode carry an extra front-matter
field with the episode number:

```yaml
tags: quarkus-insights
insights-episode: 268
```

This adds a banner to the post (link to the video from
`_data/insights-videos.yaml`, plus a link to the episode list), and adds a
"Blog summary" link to that episode's row on `/insights/`. The number must
match the `episode` in `_data/insights-videos.yaml`.

## Future-Dated Posts

Posts with a `date` value in the future are served normally by the
local dev server and by the pull request preview. No special flag or
workaround is needed; production hides them until their date.

### Linking to a Future-Dated Post

A link from a published post to a future-dated one is a 404 in
production until the target's date. The PR link crawler cannot catch
this, because PR builds include future-dated posts, so
`FutureDatedLinkCheckerTest` (part of `./mvnw test`) checks the post
sources instead: it fails on any unguarded link to a post dated later
than the linking post and not yet published.
Make the link conditional on the target page existing:

```asciidoc
:qute:

...

{#if site.document('posts/2026/2026-11-17-target-slug.adoc')}
See the link:/blog/target-slug/[companion post].
{#else}
A companion post next week will cover ...
{/if}
```

The production site is rebuilt daily, and every page is regenerated in
the same build, so the link appears in the build that publishes the
target post. Things to get right:

- **`:qute:` is required.** AsciiDoc posts are not processed by Qute
  by default. Without it, the `{#if}` tags render as literal text and
  both branches appear, with no build error. Once enabled, any other
  `{#...}` or `{/...}` in the post (e.g. in code samples) is parsed
  by Qute too.
- **The path is relative to `content/`** and includes any year
  directory and the file extension. For a folder post, it ends in
  `/index.adoc`. A wrong path silently returns
  null, so the link never appears.
- **The dev server always shows the link**, because it serves future
  posts. To check production behaviour, run a static build:

  ```bash
  QUARKUS_PROFILE=prod,noguides QUARKUS_ROQ_GENERATOR_BATCH=true ./mvnw package quarkus:run -DskipTests
  ```

  and inspect `target/roq/blog/<slug>/index.html`. Re-run with
  `SITE_FUTURE=true` to confirm the link appears once the target is
  published.

## Iteration Loop

```
Edit content/posts/YYYY/YYYY-MM-DD-slug.adoc (or …/YYYY-MM-DD-slug/index.adoc) → save → Roq rebuilds → browser refreshes
```

Quarkus dev mode watches for file changes and triggers an incremental
rebuild automatically.

## Troubleshooting

**Port already in use** — Both `blog-preview.sh` and `./serve-noguides.sh`
default to port 8042.
First, check whether it is a leftover preview from a previous run
(e.g. a `java` process launched by `mvnw`). If so, kill it and retry.
**Always tell the user before using a different port** — do not
silently switch ports without informing them. If the conflict cannot
be resolved, ask the user which port to use, then set the environment
variable:

```bash
QUARKUS_HTTP_PORT=8081 bash blog-preview.sh
```

or for the bare server:

```bash
QUARKUS_HTTP_PORT=8081 ./serve-noguides.sh
```

**Changes not appearing** — Quarkus dev mode watches source files. If a
change is not picked up, press `s` in the terminal running the dev
server to force a restart, or stop and re-run `./serve-noguides.sh`.

**Post not appearing** — Check that the file is in `content/posts/`
with the correct `YYYY-MM-DD-slug.adoc` (or `.asciidoc`, `.md`)
naming, or is the `index.adoc` of a `YYYY-MM-DD-slug/` folder, and that the front matter `layout: post` and `author` fields
are present and valid.

**Image not showing** — For a folder post, check the image is in the
same folder as `index.adoc` and that the post has no `:imagesdir:` line
left over. A relative path in a single-file post doesn't work: turn the
post into a folder.

**Slow first start** — The first run downloads Maven dependencies.
Subsequent starts are fast.

**`blog-preview.sh` exits with "Server process exited unexpectedly"**
— Maven started but then died. Scroll up in the terminal to find the
build error. Common causes: corrupted local Maven repository, a
missing or broken dependency, or a compile error in the project.

**`blog-preview.sh` exits with "neither mvnw nor mvn found"** — The
`./mvnw` wrapper is missing or not executable. Run `chmod +x mvnw`
to restore it. Do not attempt to install Maven system-wide — the
wrapper is the correct entry point for this project.

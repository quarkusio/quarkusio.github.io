# Quarkus Minor Release Announcement

Step-by-step guide for creating a Quarkus minor release announcement blog
post.

## Overview

A minor release announcement requires:

1. A blog post in `content/posts/`
2. An update to `_data/versions.yaml`

**Note:** The first release of a new minor series is not always `.0` — it
can be `.1` or higher (e.g. 3.39.1). The distinction between a minor and
micro announcement is whether this is the **first release of a new minor
series**, not whether the micro version is `0`. When in doubt, the user
will clarify.

## Step 1 — Gather Information

Before writing anything, collect all the data. Ask the user for:

- **The version number** (e.g. `3.39`)
- **The notable features** — the user will provide these, typically as
  a list of PR numbers and descriptions
- **The contributor count** from the GitHub UI (see below)

### Contributor count

The count displayed on https://github.com/quarkusio/quarkus (Contributors
section in the right sidebar) **cannot be reliably obtained via the GitHub
API**:

- The REST API `GET /repos/quarkusio/quarkus/contributors` is capped at
  500 results.
- The GraphQL `mentionableUsers` field includes all users with repo
  access, not just contributors.

**It must be obtained manually** by the user visiting
https://github.com/quarkusio/quarkus and reading the number from the
"Contributors" link in the right sidebar.

### Contributor list

Run the following in the `../quarkus/` repository, adjusting the version
range:

```bash
git -C ../quarkus fetch upstream --tags
git -C ../quarkus shortlog -s '<previous>.0'..'<current>.<latest_micro>' \
  | cut -d$'\t' -f 2 \
  | grep -v dependabot \
  | grep -v quarkusbot \
  | sort -d -f -i \
  | paste -sd ',' - \
  | sed 's/,/, /g'
```

- The **start** of the range is always the `.0` of the **previous** minor
  (e.g. `3.38.0` when announcing 3.39).
- The **end** of the range is the **latest released micro** of the current
  minor at the time of the announcement (e.g. `3.39.0`, or `3.39.2` if
  micro releases have already been published). Check the tags to find the
  latest micro.

**Post-processing the contributor list:**

1. **Deduplicate names with diacritics/accents**: some contributors have
   commits under both an ASCII and an accented version of their name
   (e.g. `Phillip Kruger` / `Phillip Krüger`, or `brunobat` / `Bruno
   Baptista`). Keep the version with diacritics/accents, or the real
   name over a username when both exist.
2. **Add `and ` before the last name** in the list.

### Platform component updates

Compare the previous and current minor branches of the
`quarkusio/quarkus-platform` repository:

```bash
gh api repos/quarkusio/quarkus-platform/compare/<previous>...<current> \
  --jq '.commits[].commit.message'
```

Filter for commits starting with `Update` or `Upgrade` (ignoring Quarkus
core upgrades, dependabot, and maven-release-plugin). For components not
covered by these commits (e.g. CXF, Flow), check the platform `pom.xml`
on the current branch to see if their versions changed:

```bash
gh api repos/quarkusio/quarkus-platform/contents/pom.xml?ref=<current> \
  --jq '.content' | base64 -d | grep -iE "cxf|flow"
```

When listing components, link to release notes when available:

- **Camel Quarkus**: `https://camel.apache.org/releases/q-<version>/`
  — these are **not available** at Quarkus announcement time; they are
  published later. Do not check or link them; just list the version.
- **Quarkus CXF**: `https://docs.quarkiverse.io/quarkus-cxf/dev/release-notes/<version>.html`
  (e.g. `https://docs.quarkiverse.io/quarkus-cxf/dev/release-notes/3.38.0.html`)
  — these are typically available; link when they exist. If CXF went
  through multiple versions (visible in the platform commit history),
  check and link release notes for each intermediate version. Use the
  term "release notes" (not "changelog") in link text to match the CXF
  documentation terminology.

## Step 2 — Create the Blog Post

### File location and naming

Create the file at:

```
content/posts/YYYY/YYYY-MM-DD-quarkus-<major>-<minor>-released.adoc
```

For example: `content/posts/2026/2026-09-30-quarkus-3-39-released.adoc`

If the post has a social card or other images, make it a folder instead,
with the images next to `index.adoc` (see "Social card image" below):

```
content/posts/YYYY/YYYY-MM-DD-quarkus-<major>-<minor>-released/index.adoc
```

### Social card image

Pre-made social cards may exist at
`public/assets/images/posts/quarkus-<major>-<minor>-<micro>-released/release-<major>-<minor>-<micro>.webp`
(`<micro>` is `0` for a minor release, e.g. `release-3-39-0.webp`).
If there is one for this release:

1. Create the post as a folder (`.../YYYY-MM-DD-quarkus-<...>-released/index.adoc`).
2. Move the card into it, and remove the empty directory it leaves behind:
   `git mv public/assets/images/posts/quarkus-3-39-0-released/release-3-39-0.webp content/posts/2026/2026-09-30-quarkus-3-39-released/`
3. Reference it by file name in the front matter: `socialimage: release-3-39-0.webp`

If there is no card, use a plain file and leave `socialimage` out; the
site's default card is used. Other images in the post go in the same
folder and are referenced by file name (`image::dev-ui.webp[]`), with no
`:imagesdir:`.


### Front matter

```yaml
---
layout: post
title: 'Quarkus <version> - <headline features summary>'
tags: release
synopsis: 'We released Quarkus <version>, which comes with <brief feature list>.'
author: gsmet
---
```

- `socialimage`: optional, see "Social card image" above
- `layout`: always `post`
- `tags`: always `release` for release announcements
- `author`: must match a key in `_data/authors.yaml`
- `title`: include the version and a comma-separated summary of the
  most notable features (2-4 items)
- `synopsis`: one sentence summarizing what the release brings

### Blog post structure

Follow this exact structure (see recent posts in `content/posts/` for
reference):

```asciidoc
We're pleased to announce the release of Quarkus <version>.

This release brings several notable features:

* https://github.com/quarkusio/quarkus/pull/<number>[#<number>] - <description>
* ...

== Update

To update to Quarkus <version>, we recommend updating to the latest version of the Quarkus CLI and run:

[source,bash]
----
quarkus update
----

Note that `quarkus update` can update your applications from any version of Quarkus (including 2.x) to Quarkus <version>.

For more information about the adjustments you need to make to your applications, please refer to the https://github.com/quarkusio/quarkus/wiki/Migration-Guide-<version>[Quarkus <version> migration guide].

== What's new?

=== <Feature 1 title>

<Description of feature 1>

=== <Feature 2 title>

<Description of feature 2>

...

=== Platform updates

Various Platform components were upgraded including:

- <Component> to <version>
- ...

== Full changelog

You can get the full changelog of https://github.com/quarkusio/quarkus/releases/tag/<version>.0.CR1[<version>.0.CR1] and https://github.com/quarkusio/quarkus/releases/tag/<version>.0[<version>.0] on GitHub.

== Contributors

The Quarkus community is growing and has now https://github.com/quarkusio/quarkus/graphs/contributors[<count>] contributors.
Many many thanks to each and everyone of them.

In particular for the <version> release, thanks to <contributor list>.

== Come Join Us

We value your feedback a lot so please report bugs, ask for improvements... Let's build something great together!

If you are a Quarkus user or just curious, don't be shy and join our welcoming community:

 * provide feedback on https://github.com/quarkusio/quarkus/issues[GitHub];
 * craft some code and https://github.com/quarkusio/quarkus/pulls[push a PR];
 * discuss with us on https://quarkusio.zulipchat.com/[Zulip] and on the https://groups.google.com/d/forum/quarkus-dev[mailing list];
 * ask your questions on https://stackoverflow.com/questions/tagged/quarkus[Stack Overflow].
```

### Notes on the structure

- The introductory paragraph can vary: if it's a lighter release (most
  features going to the next major), say so. See recent posts for tone.
- The bullet list at the top links PRs by number. Each item is a GitHub
  PR link followed by a short description.
- Each feature in "What's new?" gets its own `===` subsection.
- Platform updates go under their own `=== Platform updates` subsection,
  with an optional `==== Component upgrades` sub-subsection, or an
  `==== <Component name>` sub-subsection if a component deserves a
  paragraph of description (e.g. a new addition to the platform).
- When a platform component went through multiple version bumps (e.g.
  CXF 3.39.0 → 3.39.1), list the **final version** as the upgrade
  target, then link each version's release notes in parentheses:
  `Quarkus CXF to 3.39.1 (link[3.39.0 release notes], link[3.39.1 release notes])`

## Step 3 — Update `_data/versions.yaml`

Set `quarkus.version` to the new version and `quarkus.announce` to the
blog post path:

```yaml
quarkus:
  version: <version>.0
  announce: /blog/quarkus-<major>-<minor>-released/
```

For example:

```yaml
quarkus:
  version: 3.39.0
  announce: /blog/quarkus-3-39-released/
```

Only update `quarkus.version` and `quarkus.announce`. Do not touch
the other fields (`graalvm`, `jdk`, `maven`, `documentation`) unless
the user specifically asks.

## Step 4 — Preview

After creating the post and updating versions, suggest the user preview
locally. The blog preview skill (`.agents/skills/building-blog/SKILL.md`)
has full instructions. If `just blog-preview` or `blog-preview.sh` are
available, use them. Otherwise, the Roq dev mode can be started with:

```bash
./mvnw quarkus:dev
```

## Micro Release Announcements

Micro releases (e.g. 3.38.3) are much simpler. The structure is:

```
content/posts/YYYY/YYYY-MM-DD-quarkus-<major>-<minor>-<micro>-released.adoc
```

(or a `.../YYYY-MM-DD-quarkus-<major>-<minor>-<micro>-released/index.adoc`
folder if there is a pre-made social card for it; see "Social card image")

Front matter:

```yaml
---
layout: post
title: 'Quarkus <version> - Maintenance release'
date: YYYY-MM-DD
tags: release
synopsis: 'We released Quarkus <version>, a regular maintenance release.'
author: gsmet
---
```

Body (much shorter, no feature descriptions or contributor list):

```asciidoc
Today, we released Quarkus <version>, a maintenance release for our <minor> release train.

This release contains bugfixes and documentation improvements.
It should be a safe upgrade for anyone already using <minor>.

== Update

To update to Quarkus <minor>, we recommend updating to the latest version of the Quarkus CLI and run:

[source,bash]
----
quarkus update
----

Note that `quarkus update` can update your applications from any version of Quarkus (including 2.x) to Quarkus <minor>.

For more information about the adjustments you need to make to your applications, please refer to the https://github.com/quarkusio/quarkus/wiki/Migration-Guide-<minor>[Quarkus <minor> migration guide].

== Full changelog

You can get the full changelog of https://github.com/quarkusio/quarkus/releases/tag/<version>[<version>] on GitHub.
```

For micro releases, also update `_data/versions.yaml` with the new
micro version number and set the announce path accordingly.

## LTS Emergency Release Announcements

Emergency releases are published for the LTS streams (and sometimes for
the latest minor) to fix CVEs outside of the regular maintenance
schedule. Their version has four segments (e.g. `3.33.5.1`, `3.40.2.1`).
They are usually published for several streams at once: write **one post
per version**, with the same content apart from the version and stream.

See `content/posts/2026/2026-12-15-quarkus-3-40-2-1-released.adoc`
(detailed, critical CVEs in Quarkus itself) and
`content/posts/2026/2026-09-22-quarkus-3-27-5-3-released.adoc`
(plain list of CVEs) for reference.

### Gather information

- Find the exact versions from the tags of the `../quarkus/` repository
  (`git -C ../quarkus fetch upstream --tags`) and list what each release
  contains: `git -C ../quarkus log <previous>..<version>`.
- The commits fixing vulnerabilities in Quarkus itself reference GitHub
  security advisories. Read them, as they may still be drafts:
  `gh api repos/quarkusio/quarkus/security-advisories/<GHSA id>`.
  They provide the CVE id, severity, affected version ranges, impact and
  workarounds.
- For CVEs fixed by dependency upgrades, get the CVE ids from the
  release notes of the dependency, or ask the user.
- `_data/cves.yaml` and `_data/pending-cves.yaml` are synced
  automatically; do not edit them.

### File and front matter

```
content/posts/YYYY/YYYY-MM-DD-quarkus-<major>-<minor>-<micro>-<n>-released.adoc
```

```yaml
---
layout: post
title: 'Quarkus <version> released - LTS emergency release'
date: YYYY-MM-DD
tags: release
synopsis: 'We released Quarkus <version>, an emergency release for the <minor> LTS stream fixing a set of CVEs'
author: gsmet
---
```

### Body

```asciidoc
Today, we released Quarkus <version>, an emergency release for the <minor> LTS stream.

This release fixes the following CVEs:

- https://nvd.nist.gov/vuln/detail/CVE-YYYY-NNNNN[CVE-YYYY-NNNNN] - <Component>: <short description>
- ...

It should be a safe upgrade for anyone already using <minor>.

== Update

To update to Quarkus <minor>, we recommend updating to the latest version of the Quarkus CLI and run:

[source,bash]
----
quarkus update --stream=<minor>
----

Note that `quarkus update` can update your applications from any version of Quarkus (including 2.x) to Quarkus <minor>.

== Full changelog

You can get https://github.com/quarkusio/quarkus/releases/tag/<version>[the full changelog of <version> on GitHub].

== Come Join Us

<same section as in the minor release announcement>
```

Notes:

- Use `quarkus update --stream=<minor>`, as the stream is usually not the
  latest one, and do not link to a migration guide.
- When a fix has no CVE assigned or published yet, link the GHSA or the
  release notes of the dependency and say so in the description.
- If the release also contains a notable non-security fix, mention it in
  a sentence after the list.
- For **high/critical CVEs in Quarkus itself**, be more precise, with the
  following sections between the list of CVEs and `== Update`:
  - `== Am I affected?`: the affected versions of the stream, and the
    extensions and configurations that are affected and the ones that
    are not;
  - `== Mitigation`: only recommend updating to the release, and state
    that it only contains the fixes for these issues when that is the
    case. Do not list the workarounds of the advisory;
  - `== Behavior change`: if the fix changes the behavior of
    applications.

  Describe the conditions and the impact, **never how to exploit the
  issue**: no example requests, payloads or step-by-step explanations of
  the flaw, even when the advisory contains them.
- Do not credit the reporters in the announcement: the credits are in
  the CVEs/advisories already.
- When the emergency release is for a stream that is not an LTS (e.g.
  the latest minor), use `Emergency release` instead of `LTS emergency
  release` in the title, drop `LTS` from the text, and keep the link to
  the migration guide of the stream in the `== Update` section.
- If the Platform release comes with component updates, list them in a
  `== Platform updates` section before `== Update` (see
  `content/posts/2026/2026-12-16-quarkus-4-0-2-1-released.adoc`).
- If other streams are affected and their release is not out yet, say so
  in an `== Other streams` section (e.g. "An emergency release for 4.0
  is coming shortly").

### `_data/versions.yaml`

Update `quarkus.version` and `quarkus.announce` **only if the emergency
release is for the latest stream**, i.e. the one currently in
`_data/versions.yaml`. Leave the file alone for the older LTS streams.

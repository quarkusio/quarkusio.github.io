# Change detection for site previews

Composite actions that work out what a PR changes in the generated site. Their inputs are documented
in each `action.yml`. They need only `bash`, `git`, `rsync` and `jq`.

- `pr-changed-files`: the source files a PR changes, compared with the commit it is merged onto.
- `changed-pages`: the pages that differ from the live site, as deployed on the `gh-pages` branch
  (see `deploy.yml`). Writes a JSON summary with `output-file`.
- `changed-pages-comment`: turns that summary into markdown for the preview comment. It validates the
  summary, so it can run in a privileged `workflow_run` job, from a checkout the PR's artifact cannot
  overwrite.

Used by `build.yml` and `preview.yml` here, and by `doc-build.yml` and `preview.yml` in quarkusio/quarkus.

To try a script locally, set its inputs as environment variables (`SITE_DIR`, `EXCLUDE`, ...);
without `GITHUB_OUTPUT`, the outputs are printed:

```sh
SITE_DIR=target/roq EXCLUDE='^version/main/' .github/actions/changed-pages/changed-pages.sh
```

#!/bin/bash
# Works out which HTML pages of a built site differ from the site deployed on the gh-pages branch.
# See action.yml for the inputs, given as environment variables. Runs from a clone of the repository
# whose gh-pages branch holds the live site, with that repository as origin.
#
# Writes the outputs to $GITHUB_OUTPUT (stdout when unset) and, if OUTPUT_FILE is set, a JSON summary:
#   {"pages": "skip|partial|full", "paths": [...], "count": 12, "infra": false, "reason": "",
#    "newLinked": [...], "linkNoise": 0}
# "pages" is the outcome of the comparison. The "mode" output is the scope of the checks, which is the
# same except that it is always full when INFRA is true.
set -u -o pipefail

SITE_DIR=${SITE_DIR:-target/roq}
INCLUDE=${INCLUDE:-}
EXCLUDE=${EXCLUDE:-}
BASE_COMMIT=${BASE_COMMIT:-}
IGNORE=${IGNORE:-}
MAX_PAGES=${MAX_PAGES:-200}
INFRA=${INFRA:-false}
LINK_EXCLUDE=${LINK_EXCLUDE:-}
NEW_PAGE_LINKS=${NEW_PAGE_LINKS:-}
NEW_PAGE_LINK_MARKUP=${NEW_PAGE_LINK_MARKUP:-'<a href="[^"]*{page}/?">[^<]*</a>'}
OUTPUT_FILE=${OUTPUT_FILE:-}
OUT=${GITHUB_OUTPUT:-/dev/stdout}
WORKTREE=${RUNNER_TEMP:-/tmp}/changed-pages-gh-pages

[ "$INFRA" = "true" ] || INFRA=false
[ "$INFRA" = "true" ] && echo "The change can affect any page, the checks will be full"

csv() { grep -v '^$' | paste -sd, -; }

NEW_LINKED=""
LINK_NOISE=0

finish() { # pages, reason, count, paths (one per line)
  local pages=$1 reason=${2:-} count=${3:-} paths=${4:-} mode=$1
  [ "$INFRA" = "true" ] && mode=full
  local link_paths=$paths
  [ -n "$LINK_EXCLUDE" ] && link_paths=$(grep -Ev -- "$LINK_EXCLUDE" <<< "$paths" || true)
  {
    echo "pages=$pages"
    echo "mode=$mode"
    echo "reason=$reason"
    echo "count=$count"
    echo "paths=$(csv <<< "$paths")"
    echo "link-paths=$(csv <<< "$link_paths")"
    echo "new-linked=$(csv <<< "$NEW_LINKED")"
    echo "link-noise=$LINK_NOISE"
  } >> "$OUT"
  if [ -n "$OUTPUT_FILE" ]; then
    jq -n --arg pages "$pages" --arg paths "$paths" --arg count "$count" --argjson infra "$INFRA" \
      --arg reason "$reason" --arg newLinked "$NEW_LINKED" --argjson linkNoise "$LINK_NOISE" '
      def lines: split("\n") | map(select(. != ""));
      {pages: $pages, paths: ($paths | lines), count: ($count | tonumber? // null), infra: $infra,
       reason: $reason, newLinked: ($newLinked | lines), linkNoise: $linkNoise}' > "$OUTPUT_FILE"
  fi
  git worktree remove --force "$WORKTREE" 2>/dev/null || true
  exit 0
}

# Only the trees are fetched; the worktree below materialises just the HTML files.
git fetch origin gh-pages --filter=blob:none 2>/dev/null || {
  echo "Could not fetch gh-pages, running full checks"
  finish full fetch-failed
}

# Compare with the deployment of the commit the build is based on, rather than the latest
# deployment, so what has landed since then is not counted as a change. Each deploy commit on
# gh-pages is titled "deploy: <source sha>"; use the newest one whose source is an ancestor of
# BASE_COMMIT, or the latest if there is none.
DEPLOYED=origin/gh-pages
if [ -n "$BASE_COMMIT" ]; then
  while read -r commit subject; do
    source_sha=${subject#deploy: }
    [[ $source_sha =~ ^[0-9a-f]{40}$ ]] || continue
    if git merge-base --is-ancestor "$source_sha" "$BASE_COMMIT" 2>/dev/null; then
      DEPLOYED=$commit
      break
    fi
  done < <(git log origin/gh-pages --max-count=500 --format='%H %s')
fi
echo "Comparing the built site with gh-pages commit $DEPLOYED (base ${BASE_COMMIT:-none})"

{
  git worktree add --detach --no-checkout "$WORKTREE" "$DEPLOYED" \
    && git -C "$WORKTREE" sparse-checkout set --no-cone '*.html' \
    && git -C "$WORKTREE" checkout -q
} >/dev/null 2>&1 || {
  echo "Could not check out gh-pages, running full checks"
  finish full checkout-failed
}

# One line per changed file: ">f+++++++++ path" for a new one, ">fc........ path" for a changed one
RSYNC_OUT=$(rsync -rcn --out-format='%i %n' --include='*/' --include='*.html' --exclude='*' \
  "$SITE_DIR/" "$WORKTREE/" 2>/dev/null) || {
  echo "Site comparison failed, running full checks"
  finish full compare-failed
}

# The changed files, relative to the site, keeping those INCLUDE and EXCLUDE select
select_files() {
  grep -v '/$' | grep -v '^$' \
    | { [ -n "$INCLUDE" ] && grep -E -- "$INCLUDE" || cat; } \
    | { [ -n "$EXCLUDE" ] && grep -Ev -- "$EXCLUDE" || cat; }
}
CHANGED_FILES=$(sed -n 's/^>f[^ ]* //p' <<< "$RSYNC_OUT" | select_files)
ADDED_FILES=$(sed -n 's/^>f+++++++++ //p' <<< "$RSYNC_OUT" | select_files)

# A new page that many pages link to, such as the page of a new blog tag in a sidebar listing every
# tag, would make all those pages count as changed. Leave out the pages whose only difference is
# the links to the new pages matching NEW_PAGE_LINKS, so what is reported and checked is the pages
# that really changed (including the new pages themselves).
if [ -n "$NEW_PAGE_LINKS" ] && [ -n "$ADDED_FILES" ]; then
  STRIP=()
  while IFS= read -r f; do
    [[ $f =~ $NEW_PAGE_LINKS ]] || continue
    page=/${f%index.html}
    page=${page%/}
    # the name shown in the comment: the first group of NEW_PAGE_LINKS, or the page
    NEW_LINKED+="${BASH_REMATCH[1]:-$page/}"$'\n'
    escaped=$(sed 's/[][\.*^$+?(){}|#]/\\&/g' <<< "$page")
    STRIP+=(-e "s#${NEW_PAGE_LINK_MARKUP//'{page}'/$escaped}##g")
  done <<< "$ADDED_FILES"
  if [ "${#STRIP[@]}" -gt 0 ]; then
    echo "New pages linked from other pages: $(csv <<< "$NEW_LINKED")"
    # the stripped pages are compared without whitespace, as removing a link can leave a blank line
    normalize() { sed -E "${STRIP[@]}" "$1" | tr -d '[:space:]'; }
    REAL=""
    while IFS= read -r f; do
      [ -n "$f" ] || continue
      if [ -e "$WORKTREE/$f" ] && [ "$(normalize "$WORKTREE/$f")" = "$(normalize "$SITE_DIR/$f")" ]; then
        LINK_NOISE=$((LINK_NOISE + 1))
      else
        REAL+="$f"$'\n'
      fi
    done <<< "$CHANGED_FILES"
    CHANGED_FILES=$REAL
    echo "$LINK_NOISE page(s) changed only by the links to the new pages"
  fi
fi

# File paths to page paths (x/index.html is the page /x/), without the IGNORE pages
PATHS=$(grep -v '^$' <<< "$CHANGED_FILES" \
  | sed 's|index\.html$||; s|^|/|' \
  | { [ -n "$IGNORE" ] && grep -vxF -f <(tr ', ' '\n\n' <<< "$IGNORE" | grep -v '^$') || cat; })

if [ -z "$PATHS" ]; then
  echo "No HTML files changed compared to the live site"
  finish skip
fi

COUNT=$(grep -c . <<< "$PATHS")
echo "$COUNT changed HTML file(s)"
sed 's|/[^/]*/$|/|' <<< "$PATHS" | sort | uniq -c | sort -rn | head -20

if [ "$COUNT" -gt "$MAX_PAGES" ]; then
  echo "More than $MAX_PAGES files changed, running full checks"
  finish full "" "$COUNT"
fi
echo "Targeted check: $(csv <<< "$PATHS")"
finish partial "" "$COUNT" "$PATHS"

#!/bin/bash
SCRIPTDIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd) || exit 1
cd "$SCRIPTDIR" || exit 1

for cmd in find curl grep sed sort comm head basename dirname date wc tr java; do
  if ! command -v "$cmd" >/dev/null 2>&1; then
    echo "ERROR: required command not found: $cmd"
    exit 1
  fi
done

MVN="${SCRIPTDIR}/mvnw"
if [ ! -x "$MVN" ]; then
  MVN="mvn"
  if ! command -v mvn >/dev/null 2>&1; then
    echo "ERROR: neither ${SCRIPTDIR}/mvnw nor mvn found on PATH"
    exit 1
  fi
fi

PREVIEW_REF="$SCRIPTDIR/.blog-preview-last-run"
PORT="${QUARKUS_HTTP_PORT:-8042}"
BASE_URL="http://127.0.0.1:${PORT}"

# --- Environment detection ---

if command -v wslview >/dev/null 2>&1; then BROWSER_CMD="wslview"
elif command -v xdg-open >/dev/null 2>&1; then BROWSER_CMD="xdg-open"
elif command -v open >/dev/null 2>&1; then BROWSER_CMD="open"
else BROWSER_CMD=""; fi

# --- Post detection helpers ---

# Posts are either a file (content/posts/YYYY/YYYY-MM-DD-slug.adoc) or, when they
# have images, a folder (content/posts/YYYY/YYYY-MM-DD-slug/index.adoc) holding them.
# Map any changed path (post file, index file or image in a post folder) to its post.
to_post_files() {
  local f dir
  while IFS= read -r f; do
    [ -n "$f" ] || continue
    case "$(basename "$f")" in
      [0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]-*.adoc|[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]-*.asciidoc|[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]-*.md)
        [ -f "$f" ] && echo "$f" ;;
      *)
        dir=$(dirname "$f")
        case "$(basename "$dir")" in
          [0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]-*)
            for index in "$dir"/index.adoc "$dir"/index.asciidoc "$dir"/index.md; do
              [ -f "$index" ] && echo "$index"
            done ;;
        esac ;;
    esac
  done | sort -u
}

all_posts_after() {
  local ref="$1"
  [ -d "$SCRIPTDIR/content/posts" ] || return 0
  [ -f "$ref" ] || return 0
  find "$SCRIPTDIR/content/posts" -type f -newer "$ref" -print 2>/dev/null | to_post_files
}

my_changed_posts() {
  {
    git -C "$SCRIPTDIR" diff --name-only --diff-filter=AM HEAD -- 'content/posts/' 2>/dev/null
    git -C "$SCRIPTDIR" diff --name-only --diff-filter=AM --cached HEAD -- 'content/posts/' 2>/dev/null
    git -C "$SCRIPTDIR" log -1 --diff-filter=AM --name-only --pretty=format: HEAD -- 'content/posts/' 2>/dev/null
  } | sed "s#^#$SCRIPTDIR/#" | to_post_files
}

# Post name as used in the /blog/<slug>/ URL (the folder name for a folder post)
post_name() {
  local name
  name=$(basename "$1")
  case "$name" in
    index.*) name=$(basename "$(dirname "$1")") ;;
  esac
  echo "$name"
}

post_slug() {
  post_name "$1" | sed 's/^[0-9]\{4\}-[0-9]\{2\}-[0-9]\{2\}-//; s/\.\(asciidoc\|adoc\|md\)$//'
}

# --- Port conflict check ---

port_in_use() {
  curl --connect-timeout 1 --max-time 2 -s -o /dev/null "http://127.0.0.1:${1}" 2>/dev/null
}

if port_in_use "$PORT"; then
  echo "ERROR: Port ${PORT} is already in use. Set QUARKUS_HTTP_PORT to a free port and retry."
  exit 1
fi

# --- Start dev server in background ---

echo "=== Starting preview server (noguides profile) ==="
QUARKUS_HTTP_PORT="$PORT" QUARKUS_PROFILE=noguides "$MVN" quarkus:dev "$@" &
SERVER_PID=$!

cleanup() {
  local pid="$SERVER_PID"
  SERVER_PID=""
  [ -n "$pid" ] && kill "$pid" 2>/dev/null && wait "$pid" 2>/dev/null
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

# --- Wait for server to be ready ---

TIMEOUT=300
echo "  Waiting for server on port ${PORT}..."
START=$(date +%s)
while true; do
  ELAPSED=$(( $(date +%s) - START ))
  if [ "$ELAPSED" -ge "$TIMEOUT" ]; then
    echo "  Timeout after ${TIMEOUT}s waiting for server."
    exit 1
  fi
  if ! kill -0 "$SERVER_PID" 2>/dev/null; then
    echo "  Server process exited unexpectedly."
    exit 1
  fi
  if [ "$(curl --connect-timeout 1 --max-time 2 -s -o /dev/null -w '%{http_code}' "${BASE_URL}" 2>/dev/null)" = "200" ]; then
    printf '  Ready in %ds\n' "$ELAPSED"
    break
  fi
  if [ -t 1 ]; then
    printf '\r  Waiting... %ds ' "$ELAPSED"
  fi
  sleep 2
done

# --- Detect changed posts ---

CHANGED_POSTS=""

if [ -f "$PREVIEW_REF" ]; then
  CHANGED_POSTS=$(all_posts_after "$PREVIEW_REF")
elif command -v git >/dev/null 2>&1 \
    && git -C "$SCRIPTDIR" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  CHANGED_POSTS=$(my_changed_posts)
fi

POST_COUNT=0
if [ -n "$CHANGED_POSTS" ]; then
  POST_COUNT=$(printf '%s\n' "$CHANGED_POSTS" | wc -l | tr -d ' ')
fi

if [ "$POST_COUNT" -ge 5 ] \
    && command -v git >/dev/null 2>&1 \
    && git -C "$SCRIPTDIR" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  GIT_POSTS=$(my_changed_posts)
  if [ -n "$GIT_POSTS" ]; then
    INTERSECTED=$(comm -12 \
      <(printf '%s\n' "$CHANGED_POSTS" | sort) \
      <(printf '%s\n' "$GIT_POSTS" | sort))
    if [ -n "$INTERSECTED" ]; then
      INT_COUNT=$(printf '%s\n' "$INTERSECTED" | wc -l | tr -d ' ')
      if [ "$INT_COUNT" -lt "$POST_COUNT" ]; then
        CHANGED_POSTS="$INTERSECTED"
        POST_COUNT="$INT_COUNT"
      fi
    fi
  fi
fi

PREVIEW_URLS=("${BASE_URL}/blog/")

if [ "$POST_COUNT" -eq 1 ]; then
  POST_FILE=$(printf '%s\n' "$CHANGED_POSTS" | head -1)
  SLUG=$(post_slug "$POST_FILE")
  PREVIEW_URLS+=("${BASE_URL}/blog/${SLUG}/")
  echo "Detected: blog post ($(post_name "$POST_FILE"))"
elif [ "$POST_COUNT" -ge 2 ] && [ "$POST_COUNT" -le 4 ]; then
  echo "Detected: $POST_COUNT posts modified"
  while IFS= read -r pf; do
    SLUG=$(post_slug "$pf")
    PREVIEW_URLS+=("${BASE_URL}/blog/${SLUG}/")
    echo "  - $(post_name "$pf")"
  done <<< "$CHANGED_POSTS"
elif [ "$POST_COUNT" -ge 5 ]; then
  echo "Detected: $POST_COUNT posts modified."
else
  echo "No recent changes detected."
fi

touch "$PREVIEW_REF" \
  || echo "WARNING: Could not update .blog-preview-last-run — next-run change detection may be inaccurate."

echo ""
if [ -n "$BROWSER_CMD" ]; then
  for url in "${PREVIEW_URLS[@]}"; do
    echo "Opening: $url"
    "$BROWSER_CMD" "$url" 2>/dev/null
    sleep 1
  done
else
  echo "Open in your browser:"
  for url in "${PREVIEW_URLS[@]}"; do
    echo "  $url"
  done
fi

echo ""
echo "Preview is running. Edit a post and save — Roq will rebuild automatically."
echo "Press Ctrl-C to stop."
echo ""

# Wait for the server process to finish (keeps the script alive for Ctrl-C).
wait "$SERVER_PID"

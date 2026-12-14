#!/bin/bash
# Lists the files a pull request changes, among PATHS. See action.yml for the inputs, given as
# environment variables. Needs the history of the checkout (fetch-depth: 0, filter: blob:none is enough).
set -u -o pipefail

PATHS=${PATHS:-}
BASE_SHA=${BASE_SHA:-}
OUT=${GITHUB_OUTPUT:-/dev/stdout}

# The checkout of a pull_request event is the merge of the PR into the base branch as it is *now*,
# which can be well ahead of pull_request.base.sha (the base tip when the PR was opened or last
# pushed). Diffing against base.sha would count everything merged since as part of this PR, so use
# the first parent of the merge commit (the base tip that was merged) instead. Fall back to the merge
# base if HEAD is not a merge commit.
if git rev-parse -q --verify HEAD^2 >/dev/null; then
  BASE_COMMIT=$(git rev-parse HEAD^1)
elif [ -n "$BASE_SHA" ]; then
  BASE_COMMIT=$(git merge-base "$BASE_SHA" HEAD 2>/dev/null || true)
else
  BASE_COMMIT=""
fi

PATHSPECS=()
while IFS= read -r p; do
  [ -n "$p" ] && PATHSPECS+=("$p")
done < <(tr ' ' '\n' <<< "$PATHS")

if [ -z "$BASE_COMMIT" ]; then
  # Not a pull request, or no history: say everything changed, the safe answer
  echo "Could not find the base of the pull request, reporting a change"
  CHANGED=true
  FILES=""
else
  FILES=$(git diff --no-renames --name-only "$BASE_COMMIT" HEAD -- "${PATHSPECS[@]}" 2>/dev/null)
  if [ -n "$FILES" ]; then CHANGED=true; else CHANGED=false; fi
  echo "Changed since $BASE_COMMIT: ${FILES:-nothing}"
fi

delimiter="EOF_FILES_$RANDOM$RANDOM"
{
  echo "base-commit=$BASE_COMMIT"
  echo "changed=$CHANGED"
  echo "files<<$delimiter"
  echo "$FILES"
  echo "$delimiter"
} >> "$OUT"

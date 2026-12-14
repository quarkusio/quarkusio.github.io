#!/bin/bash
# Turns the JSON summary written by the changed-pages action into markdown for a PR comment.
# See action.yml for the inputs, given as environment variables.
#
# The file comes from the PR build, so it is untrusted: every field is validated, and only the
# messages given as inputs or paths made of plain characters make it into the comment.
set -u -o pipefail

FILE=${FILE:-changed-pages.json}
BASE_URL=${BASE_URL%/}
MAX_LISTED=${MAX_LISTED:-12}
GROUP_PATTERN=${GROUP_PATTERN:-}
GROUP_LABEL=${GROUP_LABEL:-pages}
INFRA_MESSAGE=${INFRA_MESSAGE:-🏗️ This PR changes how the site is built, so any page could be affected.}
NEW_LINKED_MESSAGE=${NEW_LINKED_MESSAGE:-'🔗 This PR adds {names}, so {count} pages changed only by gaining links to them. They are not listed or counted below, only the pages that changed otherwise.'}
OUT=${GITHUB_OUTPUT:-/dev/stdout}

links=""
if [ -f "$FILE" ] && jq -e 'type == "object"' "$FILE" >/dev/null 2>&1; then
  mode=$(jq -r '.pages | strings' "$FILE")
  count=$(jq -r '.count | numbers | floor' "$FILE")
  infra=$(jq -r 'if .infra == true then "true" else "false" end' "$FILE")
  reason=$(jq -r '.reason | strings' "$FILE")
  mapfile -t paths < <(jq -r '.paths | arrays | .[] | strings' "$FILE" | grep -E '^/[A-Za-z0-9_./-]*$')
  mapfile -t new_linked < <(jq -r '.newLinked | arrays | .[] | strings' "$FILE" | grep -E '^[A-Za-z0-9_./-]+$')
  link_noise=$(jq -r '.linkNoise | numbers | floor' "$FILE")

  [ "$infra" = "true" ] && links=$'\n'"$INFRA_MESSAGE"
  if [ "${#new_linked[@]}" -gt 0 ]; then
    names=$(printf '`%s`, ' "${new_linked[@]}")
    message=${NEW_LINKED_MESSAGE//'{names}'/"${names%, }"}
    links+=$'\n'"${message//'{count}'/"${link_noise:-0}"}"
  fi
  case "$mode" in
    skip)
      links+=$'\n'"🤔 It looks like nothing changed compared to the live site."
      ;;
    full)
      if [ -n "$count" ]; then
        links+=$'\n'"🌊 Many pages changed (${count}), so they are not listed individually."
      else
        case "$reason" in
          fetch-failed) why="the gh-pages branch holding the live site could not be fetched" ;;
          checkout-failed) why="the live site could not be checked out from the gh-pages branch" ;;
          compare-failed) why="comparing the built pages with the live site failed" ;;
          *) why="the build did not record why" ;;
        esac
        links+=$'\n'"🌫️ Changed pages are not listed because the build could not compare the site with the live site: ${why}."
      fi
      ;;
    partial)
      # Pages matching GROUP_PATTERN (such as the blog pagination, which shifts whenever a post is
      # added or removed) are counted as one group instead of as individual changes
      shown=()
      grouped=0
      for p in "${paths[@]}"; do
        if [ -n "$GROUP_PATTERN" ] && [[ $p =~ $GROUP_PATTERN ]]; then
          grouped=$((grouped + 1))
        else
          shown+=("$p")
        fi
      done
      note=""
      [ "$grouped" -gt 0 ] && note=" (and ${grouped} ${GROUP_LABEL})"
      if [ "${#shown[@]}" -ge "$MAX_LISTED" ]; then
        links+=$'\n'"🌊 Many pages changed (${#shown[@]}), so they are not listed individually${note}."
      elif [ "${#shown[@]}" -gt 0 ]; then
        list=""
        for p in "${shown[@]}"; do
          list+="- ${BASE_URL}${p}"$'\n'
        done
        links+=$'\n'"👀 Changed pages${note}:"$'\n\n'"${list}"
      elif [ -n "$note" ]; then
        links+=$'\n'"📚 Nothing changed apart from ${grouped} ${GROUP_LABEL}."
      fi
      ;;
  esac
  links=${links%$'\n'}
  [ -n "$links" ] && links+=$'\n\n'"_Change detection can sometimes be wrong, so treat this as a guide only._"
fi

delimiter="EOF_LINKS_$RANDOM$RANDOM"
{
  echo "links<<$delimiter"
  echo "$links"
  echo "$delimiter"
} >> "$OUT"

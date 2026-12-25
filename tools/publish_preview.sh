#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Aktualisiert das fortlaufende Vorschau-Release an Ort und Stelle (Aufruf in .github/workflows/ci.yml).
#
#   GITHUB_REPOSITORY=… GITHUB_SHA=… tools/publish_preview.sh <apk> <titel> <beschreibung.md>
#
# Release und Tag werden nie gelöscht: GitHub setzt ein Release auf „Entwurf“, wenn sein Tag gelöscht wird, und
# verarbeitet das verzögert. Am 25.12.2026 traf es so das gerade neu angelegte Release, der öffentliche Link war weg.
set -euo pipefail

apk=$1 title=$2 notes=$3
tag=vorschau
name=$(basename "$apk")
repo=$GITHUB_REPOSITORY

# Ein vorhandener Tag wandert zum gebauten Commit; einen fehlenden legt GitHub beim Veröffentlichen an.
move_tag() {
  if gh api "repos/$repo/git/ref/tags/$tag" >/dev/null 2>&1; then
    gh api -X PATCH "repos/$repo/git/refs/tags/$tag" -f sha="$GITHUB_SHA" -F force=true >/dev/null
  fi
}

if gh release view "$tag" --repo "$repo" >/dev/null 2>&1; then
  # Erst die neue APK, dann Tag und Text, zuletzt die alten Dateien: Der Download bleibt durchgehend möglich.
  gh release upload "$tag" "$apk" --repo "$repo" --clobber
  move_tag
  gh release edit "$tag" --repo "$repo" --target "$GITHUB_SHA" --title "$title" --notes-file "$notes" --prerelease --draft=false
  gh release view "$tag" --repo "$repo" --json assets --jq '.assets[].name' | while IFS= read -r old; do
    [ "$old" = "$name" ] || gh release delete-asset "$tag" "$old" --repo "$repo" --yes
  done
else
  move_tag
  gh release create "$tag" "$apk" --repo "$repo" --prerelease --target "$GITHUB_SHA" --title "$title" --notes-file "$notes"
fi

# Grün heißt: öffentlich abrufbar, richtiger Commit, richtige APK.
for attempt in 1 2 3 4 5; do
  sleep "${PUBLISH_CHECK_SECONDS:-5}"
  state=$(gh api "repos/$repo/releases/tags/$tag" --jq '"\(.draft) \([.assets[].name] | join(","))"' 2>/dev/null || true)
  commit=$(gh api "repos/$repo/git/ref/tags/$tag" --jq .object.sha 2>/dev/null || true)
  if [ "$state" = "false $name" ] && [ "$commit" = "$GITHUB_SHA" ]; then
    echo "Vorschau veröffentlicht: https://github.com/$repo/releases/tag/$tag ($name)"
    exit 0
  fi
  echo "Versuch $attempt: Release „${state:-nicht öffentlich}“, Tag ${commit:-fehlt}"
done
echo "::error::Das Release $tag ist nicht wie erwartet öffentlich."
exit 1

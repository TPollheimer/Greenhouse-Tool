#!/usr/bin/env bash
# Uploads this Minecraft version's jar to Modrinth as a new version of the project.
# Needs: MODRINTH_TOKEN (secret, scope "Create versions"), MODRINTH_PROJECT_ID, MC (e.g. 26.2), TAG (e.g. v1.7.0).
set -euo pipefail
API=https://api.modrinth.com/v2
UA="TPollheimer/Greenhouse-Tool release workflow (github.com/TPollheimer/Greenhouse-Tool)"

if [ -z "${MODRINTH_TOKEN:-}" ]; then echo "No MODRINTH_TOKEN secret: skipping Modrinth."; exit 0; fi

jar=$(ls versions/"$MC"/build/libs/*.jar | grep -v -- '-sources' | head -1)
version=$(grep '^mod_version=' gradle.properties | cut -d= -f2)

# Modrinth only takes Minecraft versions it knows (a version that isn't out yet would be refused)
if ! curl -fsS -A "$UA" "$API/tag/game_version" | jq -e --arg v "$MC" 'any(.[]; .version == $v)' > /dev/null; then
  echo "::warning::Modrinth doesn't list Minecraft $MC yet: not uploading the $MC jar."
  exit 0
fi

data=$(jq -n \
  --arg project "$MODRINTH_PROJECT_ID" \
  --arg name "Greenhouse Tool $version for $MC" \
  --arg number "$version+$MC" \
  --arg mc "$MC" \
  --arg changelog "See the GitHub release: https://github.com/TPollheimer/Greenhouse-Tool/releases/tag/$TAG" \
  '{project_id: $project, name: $name, version_number: $number, changelog: $changelog,
    game_versions: [$mc], loaders: ["fabric"], version_type: "release", featured: true,
    dependencies: [
      {project_id: "P7dR8mSH", dependency_type: "required"},
      {project_id: "y6DuFGwJ", dependency_type: "required"}],
    file_parts: ["jar"], primary_file: "jar"}')

echo "Uploading $(basename "$jar") as $version+$MC"
curl -fsS -A "$UA" -H "Authorization: $MODRINTH_TOKEN" \
  -F "data=$data" -F "jar=@$jar;type=application/java-archive" \
  "$API/version" | jq '{id, version_number, game_versions}'

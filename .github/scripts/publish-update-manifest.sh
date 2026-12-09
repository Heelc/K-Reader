#!/usr/bin/env bash
set -euo pipefail

repo="${GITHUB_REPOSITORY:?缺少仓库名}"
branch=update-manifests
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
gh api --paginate --slurp "repos/$repo/releases?per_page=100" | jq 'add // []' > "$tmp/releases.json"

git init -q -b "$branch" "$tmp/manifests"
git -C "$tmp/manifests" remote add origin "$(git remote get-url origin)"
# 复用检出步骤配置的 GitHub 凭据，以便推送清单分支。
header="$(git config --local --get http.https://github.com/.extraheader || true)"
if [[ -n "$header" ]]; then
  git -C "$tmp/manifests" config http.https://github.com/.extraheader "$header"
fi
cd "$tmp/manifests"
if [[ -n "$(git ls-remote --heads origin "refs/heads/$branch")" ]]; then
  git fetch -q --depth=1 origin "$branch"
  git reset -q --hard FETCH_HEAD
fi

for channel in official beta; do
  if [[ "$channel" == official ]] && jq -e 'any(.[]; (.draft or .prerelease) | not)' "$tmp/releases.json" >/dev/null; then
    gh api "repos/$repo/releases/latest" > "$tmp/selected.json"
  else
    jq --arg channel "$channel" '
      [.[] | select(.draft == false and .prerelease == ($channel == "beta"))]
      | max_by(.published_at) // {tag_name: "", prerelease: ($channel == "beta"), assets: []}
    ' "$tmp/releases.json" > "$tmp/selected.json"
  fi
  jq '{tag_name, name, body, prerelease, created_at, assets: [.assets[] | {
    browser_download_url, content_type, created_at, download_count: 0, id, name, state, url
  }]}' "$tmp/selected.json" > "$channel.json"
done

git add official.json beta.json
if ! git diff --cached --quiet; then
  git -c user.name='github-actions[bot]' -c user.email='41898282+github-actions[bot]@users.noreply.github.com' commit -qm '同步 K-Reader 发布清单'
  git push origin "HEAD:refs/heads/$branch"
fi

#!/usr/bin/env bash
# One-time setup for .github/workflows/sdk-mirrors.yml.
# For each public SDK repository: creates an SSH key, registers it there as a deploy key
# with write access (only to that repository), and stores the private half as a secret
# of the private repository. The keys never touch the disk outside a temporary folder.
set -euo pipefail

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

# Pass the SDKs to set up (for example: go); without arguments, all of them.
sdks="${*:-node python php java dotnet go mcp woocommerce}"

for sdk in $sdks; do
  ssh-keygen -q -t ed25519 -N "" -C "fiskit-sync-$sdk" -f "$tmp/$sdk"
  gh repo deploy-key add "$tmp/$sdk.pub" -R "FidelGenre/fiskit-$sdk" -w -t "Sync from private repository"
  gh secret set "SYNC_KEY_$(echo "$sdk" | tr '[:lower:]' '[:upper:]')" -R FidelGenre/fiskit < "$tmp/$sdk"
  echo "$sdk: ok"
done

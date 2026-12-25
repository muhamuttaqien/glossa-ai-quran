#!/bin/sh
# Only these files may enter the build context. Never upload the Android workspace.
set -eu
cd "$(dirname "$0")"
out=$(mktemp -d)
mkdir "$out/assets"
cp Dockerfile package.json api.mjs main.mjs quota.mjs study.mjs "$out/"
for file in qpc_hafs_v22.dat surahs.json daily_ayah.csv; do
    cp "../app/src/main/assets/$file" "$out/assets/"
done
printf '%s\n' "$out"

#!/bin/sh
# A deployable source directory must include a verified dependency lock.
set -eu
cd "$(dirname "$0")"
exec node prepare.mjs --bundle

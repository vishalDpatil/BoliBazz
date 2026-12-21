#!/usr/bin/env bash
set -euo pipefail
"$(dirname "$0")/../mvnw" -B verify "$@"

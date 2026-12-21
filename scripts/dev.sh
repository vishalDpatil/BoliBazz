#!/usr/bin/env bash
set -euo pipefail
"$(dirname "$0")/../mvnw" -pl app spring-boot:test-run

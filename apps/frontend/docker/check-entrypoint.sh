#!/bin/sh
set -eu

tar \
  --exclude='./node_modules' \
  --exclude='./build' \
  -C /source \
  -cf - \
  . | tar -C /workspace -xf -

npm ci
exec "$@"

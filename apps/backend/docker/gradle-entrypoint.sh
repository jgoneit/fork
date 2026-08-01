#!/bin/sh
set -eu

cp /source/gradlew /source/settings.gradle.kts /source/build.gradle.kts /workspace/
cp -R /source/gradle /source/src /workspace/

cd /workspace
exec /bin/sh ./gradlew --no-daemon "$@"

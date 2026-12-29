#!/bin/sh
# Compiles the sea and the sky (art/materials/*.mat) for phones, after a change of either.
# MATC is Filament's compiler of the very version in gradle/libs.versions.toml: filament-v<version>-mac.tgz or -linux.tgz
# from github.com/google/filament/releases, bin/matc.
set -e
cd "$(dirname "$0")/.."
for name in sea sky; do
  "${MATC:-matc}" -p mobile -a opengl -a vulkan -o "app/src/main/assets/materials/$name.filamat" "art/materials/$name.mat"
done

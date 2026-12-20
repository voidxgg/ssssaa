#!/usr/bin/env bash
# SoulBound 1.0.0 - by tf.void
# Builds target/SoulBound-1.0.0.jar (needs JDK 25 + Maven) and zips the resource pack.
set -e
mvn -B package
( cd resourcepack && rm -f ../SoulBound-ResourcePack-1.0.0.zip && zip -r ../SoulBound-ResourcePack-1.0.0.zip . )
echo
echo "Done:"
echo "  Plugin        -> target/SoulBound-1.0.0.jar"
echo "  Resource pack -> SoulBound-ResourcePack-1.0.0.zip"

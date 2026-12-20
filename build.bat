@echo off
REM SoulBound 1.0.0 - by tf.void
REM Builds target\SoulBound-1.0.0.jar (needs JDK 25 + Maven on PATH)
call mvn -B package
echo.
echo Plugin: target\SoulBound-1.0.0.jar
echo Resource pack: zip the CONTENTS of the "resourcepack" folder (pack.mcmeta must sit at the zip root).

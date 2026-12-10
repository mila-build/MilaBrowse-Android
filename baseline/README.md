# Baseline APK input

Upload the original signed APK to this directory. GitHub may append a timestamp to the filename; the reconstruction workflow normalizes a single matching `MilaBrowse-v0.42.0-release-signed*.apk` file automatically.

Do not replace or modify the original APK. It is retained as the immutable reference for decompilation and regression comparisons.

Expected SHA-256:

`fa715b17ce60e5d4ced9dd16fa551ef4deaced9795efc5a0926f26cc6b480550`

The APK was verified as a valid Android package archive and its ZIP integrity test passed. The checksum must match after upload before decoding begins.

The decoder workflow also retains partial JADX source output and its log when individual obfuscated classes fail decompilation.

Do not upload private keystores or signing passwords here.

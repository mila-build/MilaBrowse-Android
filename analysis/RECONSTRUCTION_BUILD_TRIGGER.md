# Experimental reconstruction build trigger

This file triggers the first CI compile experiment from the successful APK decompilation artifact.

The experiment:
- retrieves GitHub Actions artifact 16421519892 from the successful decompilation run;
- creates an Android project shell with decoded resources, manifest, native libraries and decompiled app Java-like code;
- uses AGP 9.5.3, Gradle 9.6.0 and SDK 37;
- attempts a Java compile and debug APK assembly if compilation succeeds;
- uploads the recovered project and diagnostics either way.

This is not yet a releasable build. JADX emitted 2,904 Java-like files and reported 82 decompilation errors. The goal is to measure the compile gap and repair it in small steps.

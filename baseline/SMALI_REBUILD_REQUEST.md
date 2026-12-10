# Trigger baseline smali rebuild validation

The APK reconstruction workflow now attempts to rebuild an unsigned APK using Apktool 3.0.3 from the original decoded smali, Android manifest, resources, assets and native libraries. This validates a bytecode-preserving build path that does not depend on JADX-generated Java compiling.

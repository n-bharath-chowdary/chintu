# Keep class names so a crash report stays readable.
-dontobfuscate
# The mail library loads its protocols and content handlers by name.
-keep class com.sun.mail.** { *; }
-keep class javax.mail.** { *; }
-keep class javax.activation.** { *; }
-keep class com.sun.activation.** { *; }
-keep class myjava.awt.datatransfer.** { *; }
-keep class org.apache.harmony.** { *; }
-dontwarn java.awt.**
-dontwarn java.beans.**
-dontwarn javax.security.**

# The on-phone model's native code calls back into these classes by name.
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class com.google.ai.edge.litert.** { *; }
-dontwarn com.google.ai.edge.**

# The wake word library's native code reads these classes' fields by name.
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Shizuku starts the call helper by its class name.
-keep class com.chintu.assistant.calls.CallBridge { *; }

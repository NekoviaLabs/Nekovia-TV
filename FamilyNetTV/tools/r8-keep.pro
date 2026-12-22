# Optional size/optimization experiment, not an obfuscation/anti-detection measure.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*
# Components are constructed by Android from AndroidManifest.xml.
-keep class ru.nekovia.tv.MainActivity { *; }
-keep class ru.nekovia.tv.OverlayClockService { *; }
-keep class ru.nekovia.tv.UpdateProvider { *; }
# Keep app resource identifiers; linked aapt2 resources are intentionally not shrunk.
-keep class ru.nekovia.tv.R { *; }
-keep class ru.nekovia.tv.R$* { *; }
# The WebSocket transport and SLF4J logging/provider mechanisms may call public
# implementations from the runtime. Preserve them in this conservative experiment.
-keep class org.java_websocket.** { *; }
-keep class org.slf4j.** { *; }
# Preserve the QR writer and its publicly exposed data objects; unused non-QR
# barcode formats from the ZXing core may be removed.
-keep class com.google.zxing.qrcode.QRCodeWriter { *; }
-keep class com.google.zxing.common.BitMatrix { *; }

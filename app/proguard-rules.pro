# OkHttp 는 있으면 쓰는 TLS 제공자들을 이름으로만 참조한다. 안드로이드에는 없고 필요도 없다.
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

# 오류 기록에서 줄 번호를 알아볼 수 있게 남긴다.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

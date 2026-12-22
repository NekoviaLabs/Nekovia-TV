package ru.nekovia.tv;

import android.content.Context;
import android.content.pm.*;
import android.os.Build;
import java.io.*;
import java.util.*;

final class ApkValidation {
    static final int MAX_BYTES=24*1024*1024;
    @SuppressWarnings("deprecation") static PackageInfo validate(Context context,File apk)throws Exception{
        PackageManager pm=context.getPackageManager();
        int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo candidate=pm.getPackageArchiveInfo(apk.getAbsolutePath(),flags);
        if(candidate==null||!context.getPackageName().equals(candidate.packageName))throw new IOException("APK другого приложения или повреждён");
        PackageInfo installed=pm.getPackageInfo(context.getPackageName(),flags);
        long nv=versionCode(candidate);
        long ov=versionCode(installed);
        if(nv<=ov)throw new IOException("Требуется более новая версия");
        Signature[] a=Build.VERSION.SDK_INT>=28&&candidate.signingInfo!=null?candidate.signingInfo.getApkContentsSigners():candidate.signatures;
        Signature[] b=Build.VERSION.SDK_INT>=28&&installed.signingInfo!=null?installed.signingInfo.getApkContentsSigners():installed.signatures;
        if(a==null||b==null||a.length==0||!new HashSet<>(Arrays.asList(a)).equals(new HashSet<>(Arrays.asList(b))))throw new IOException("Подпись APK не совпадает с установленным приложением");
        if(!OfficialBuild.SIGNER_PIN.isEmpty()){
            // Compare actual current certificate bytes, never the history or a
            // digest supplied by the download metadata. Keep installed-signer
            // equality above as an independent mandatory check.
            byte[][] certificates=new byte[a.length][];
            for(int i=0;i<a.length;i++)certificates[i]=a[i].toByteArray();
            if(!OfficialSigner.matches(certificates,OfficialBuild.SIGNER_PIN))
                throw new IOException("Подпись APK не соответствует официальному сертификату Nekovia TV");
        }
        return candidate;
    }
    @SuppressWarnings("deprecation") static long versionCode(PackageInfo info){return Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;}
}

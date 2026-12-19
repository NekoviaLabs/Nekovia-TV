package ru.familynet.tv;

import java.io.IOException;
import java.net.URI;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class GithubReleasePolicy {
    static final String REPO="infernal2210/FamilyNet-TV";
    static final String ASSET="FamilyNet-TV.apk";
    static final String LATEST="https://api.github.com/repos/"+REPO+"/releases/latest";
    static final String RECENT="https://api.github.com/repos/"+REPO+"/releases?per_page=10";
    private static final String VERSION="[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}";
    private static final Pattern CODE=Pattern.compile("(?m)^FamilyNet-TV-Version-Code:[ \\t]*([1-9][0-9]{0,9})[ \\t]*\\r?$");

    static String name(String tag) throws IOException {
        return name(tag,false);
    }
    static String name(String tag,boolean prerelease) throws IOException {
        if(tag==null||!tag.matches("v"+VERSION+(prerelease?"-beta\\.[1-9][0-9]{0,5}":"")))throw new IOException("Invalid channel version tag");
        return tag.substring(1);
    }
    static long code(String body) throws IOException {
        Matcher m=CODE.matcher(body==null?"":body);
        if(!m.find())throw new IOException("Release version code missing");
        long code=Long.parseLong(m.group(1));
        if(m.find()||code>Integer.MAX_VALUE)throw new IOException("Invalid version code");
        return code;
    }
    static String sha256(String digest) throws IOException {
        if(digest==null||!digest.matches("sha256:[a-f0-9]{64}"))throw new IOException("Release checksum missing");
        return digest.substring(7);
    }
    static URI asset(String tag,String raw) throws IOException {
        return asset(tag,raw,false);
    }
    static URI asset(String tag,String raw,boolean prerelease) throws IOException {
        name(tag,prerelease);
        String expected="https://github.com/"+REPO+"/releases/download/"+tag+"/"+ASSET;
        if(!expected.equals(raw))throw new IOException("Unexpected asset URL");
        return URI.create(expected);
    }
    static URI redirect(URI current,String location) throws IOException {
        if(location==null||location.length()>12000)throw new IOException("Missing asset redirect");
        try{
            URI next=current.resolve(location);
            String host=next.getHost();
            if(!"https".equals(next.getScheme())||next.getRawUserInfo()!=null||next.getRawFragment()!=null||
                (next.getPort()!=-1&&next.getPort()!=443)||
                !("release-assets.githubusercontent.com".equals(host)||"objects.githubusercontent.com".equals(host)||
                  "github-releases.githubusercontent.com".equals(host)))
                throw new IOException("Unexpected asset redirect");
            return next;
        }catch(IllegalArgumentException e){throw new IOException("Invalid asset redirect",e);}
    }

    private GithubReleasePolicy(){}
}

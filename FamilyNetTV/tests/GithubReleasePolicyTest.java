package ru.nekovia.tv;

import java.io.IOException;
import java.net.URI;

public final class GithubReleasePolicyTest {
    interface Checked {void run() throws IOException;}
    static void fail(Checked c)throws Exception {try{c.run();throw new AssertionError("Unexpected success");}catch(IOException expected){}}
    static void must(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        String tag="v0.4.2";
        String link="https://github.com/NekoviaLabs/Nekovia-TV/releases/download/v0.4.2/Nekovia-TV.apk";
        String hex=new String(new char[64]).replace('\0','a');
        must(GithubReleasePolicy.name(tag).equals("0.4.2"));
        must(GithubReleasePolicy.code("Changes\nNekovia-TV-Version-Code: 200001\r\n") == 200001L);
        must(GithubReleasePolicy.sha256("sha256:"+hex).equals(hex));
        URI start=GithubReleasePolicy.asset(tag,link);
        must(GithubReleasePolicy.redirect(start,"https://release-assets.githubusercontent.com/object?key=x").getHost().equals("release-assets.githubusercontent.com"));
        fail(()->GithubReleasePolicy.name("v0.4.2-beta"));
        fail(()->GithubReleasePolicy.code("Nekovia-TV-Version-Code: 2147483648"));
        fail(()->GithubReleasePolicy.code("Nekovia-TV-Version-Code: 1\nNekovia-TV-Version-Code: 2"));
        fail(()->GithubReleasePolicy.code("No metadata"));
        fail(()->GithubReleasePolicy.code("FamilyNet-TV-Version-Code: 200019"));
        fail(()->GithubReleasePolicy.asset(tag,link.replace("NekoviaLabs/Nekovia-TV","infernal2210/FamilyNet-TV")));
        fail(()->GithubReleasePolicy.asset(tag,link.replace("Nekovia-TV.apk","FamilyNet-TV.apk")));
        fail(()->GithubReleasePolicy.sha256("sha1:"+hex));
        fail(()->GithubReleasePolicy.asset(tag,link.replace("/Nekovia-TV/","/App-android/")));
        fail(()->GithubReleasePolicy.redirect(start,"http://release-assets.githubusercontent.com/object"));
        fail(()->GithubReleasePolicy.redirect(start,"https://release-assets.githubusercontent.com.example.org/object"));
        fail(()->GithubReleasePolicy.redirect(start,"https://username@release-assets.githubusercontent.com/object"));
        fail(()->GithubReleasePolicy.redirect(start,"https://objects.githubusercontent.com:8443/object"));
        System.out.println("GithubReleasePolicyTest passed");
    }
}

package ru.familynet.tv;
public class PrereleaseTest {
    private static void invalid(String tag,boolean beta)throws Exception{
        try{GithubReleasePolicy.name(tag,beta);}catch(java.io.IOException expected){return;}throw new AssertionError(tag);
    }
    public static void main(String[] args)throws Exception{
        if(!"0.4.4-beta.1".equals(GithubReleasePolicy.name("v0.4.4-beta.1",true)))throw new AssertionError();
        invalid("v0.4.4-beta.1",false);invalid("v0.4.4",true);invalid("v0.4.4-beta.01",true);
        invalid("v0.4.4/../test-beta.1",true);
        var url="https://github.com/infernal2210/FamilyNet-TV/releases/download/v0.4.4-beta.1/FamilyNet-TV.apk";
        if(!GithubReleasePolicy.asset("v0.4.4-beta.1",url,true).toString().equals(url))throw new AssertionError();
    }
}

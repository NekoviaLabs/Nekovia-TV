package ru.nekovia.tv;
import java.nio.charset.StandardCharsets;

public final class OfficialSignerTest {
    private static void expect(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args){
        byte[] cert="abc".getBytes(StandardCharsets.UTF_8), altered="abd".getBytes(StandardCharsets.UTF_8);
        String digest="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        expect(OfficialSigner.matches(new byte[][]{cert},digest));
        expect(!OfficialSigner.matches(new byte[][]{altered},digest));
        expect(!OfficialSigner.matches(new byte[][]{cert,cert},digest));
        expect(!OfficialSigner.matches(new byte[][]{cert,altered},digest));
        expect(!OfficialSigner.matches(new byte[][]{},digest));
        expect(!OfficialSigner.matches(null,digest));
        expect(!OfficialSigner.matches(new byte[][]{null},digest));
        expect(!OfficialSigner.matches(new byte[][]{new byte[0]},digest));
        expect(!OfficialSigner.matches(new byte[][]{cert},""));
        expect(!OfficialSigner.matches(new byte[][]{cert},"invalid"));
        System.out.println("OfficialSignerTest OK");
    }
}

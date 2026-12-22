package ru.nekovia.tv;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Additional trust anchor for explicitly opted-in official releases only. */
final class OfficialSigner {
    // Official APKs have exactly one current signer (no key rotation is in use).
    static boolean matches(byte[][] currentCerts,String expectedSha256){
        if(currentCerts==null||currentCerts.length!=1||currentCerts[0]==null||
            currentCerts[0].length==0||expectedSha256==null||!expectedSha256.matches("[0-9a-f]{64}"))return false;
        try{
            byte[] actual=MessageDigest.getInstance("SHA-256").digest(currentCerts[0]);
            byte[] expected=new byte[32];
            for(int i=0;i<32;i++)expected[i]=(byte)Integer.parseInt(expectedSha256.substring(i*2,i*2+2),16);
            return MessageDigest.isEqual(actual,expected);
        }catch(NoSuchAlgorithmException e){return false;}
    }
    private OfficialSigner(){}
}

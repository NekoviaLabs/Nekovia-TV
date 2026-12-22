package ru.nekovia.tv;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** Run with javac/java and org.json on the JVM classpath. No network calls. */
public final class YandexQrLoginTest {
    private static final String TEST_TOKEN="placeholder_test_access_token";
    private static final String VALID="{\"token_type\":\"bearer\",\"expires_in\":1800,\"access_token\":\""+TEST_TOKEN+"\"}";
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private interface Step { void run() throws YandexQrLogin.Failure; }
    private static void fails(Step step,String text) throws Exception {
        try{step.run();throw new AssertionError();}
        catch(YandexQrLogin.Failure e){check(e.userMessage.contains(text));}
    }
    public static void main(String[] args) throws Exception {
        AtomicLong time=new AtomicLong();
        // RFC 7636 Appendix B example.
        String verifier="dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";
        YandexQrLogin.Session s=new YandexQrLogin.Session(verifier,time::get,body->{
            check(body.contains("grant_type=authorization_code"));
            check(body.contains("&code=0123456&"));
            check(body.endsWith("code_verifier="+verifier));
            check(!body.contains("client_secret"));
            return YandexQrLogin.parse(200,VALID);
        });
        check(s.authorizationUrl.startsWith("https://oauth.yandex.ru/authorize?"));
        check(s.authorizationUrl.contains("code_challenge=E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"));
        check(s.authorizationUrl.endsWith("code_challenge_method=S256"));
        check(s.authorizationUrl.contains("redirect_uri=https%3A%2F%2Foauth.yandex.ru%2Fverification_code"));
        check(s.authorizationUrl.contains("scope=iot%3Aview+iot%3Acontrol"));
        check(!s.authorizationUrl.contains(verifier));
        check(!YandexQrLogin.begin().authorizationUrl.equals(YandexQrLogin.begin().authorizationUrl));
        fails(()->s.exchange("code=0123456"),"код подтверждения");
        YandexQrLogin.Credential cred=s.exchange(" 0123456 ");
        check(cred.accessToken.equals(TEST_TOKEN)&&cred.expiresInSeconds==1800);
        fails(()->s.exchange("0123456"),"новый QR");
        String shown="aBcD0123eFgH4567";
        YandexQrLogin.Session mixed=new YandexQrLogin.Session(verifier,time::get,body->{
            check(body.contains("&code="+shown+"&"));
            return YandexQrLogin.parse(200,VALID);
        });
        check(YandexQrLogin.acceptsCode(shown));
        check(YandexQrLogin.acceptsCode("Ab09_cD-efG.hIJK"));
        check(!YandexQrLogin.acceptsCode("https://oauth.yandex.ru/verification_code?code="+shown));
        check(!YandexQrLogin.acceptsCode("ab cd12345678901"));
        check(!YandexQrLogin.acceptsCode("123"));
        StringBuilder tooLong=new StringBuilder();for(int i=0;i<257;i++)tooLong.append('a');
        check(!YandexQrLogin.acceptsCode(tooLong.toString()));
        check(mixed.exchange(" "+shown+" ").accessToken.equals(TEST_TOKEN));
        YandexQrLogin.Session stale=new YandexQrLogin.Session(verifier,time::get,body->{throw new AssertionError();});
        time.set(TimeUnit.MINUTES.toNanos(10));
        fails(()->stale.exchange("0123456"),"новый QR");
        final YandexQrLogin.Session[] pending=new YandexQrLogin.Session[1];
        pending[0]=new YandexQrLogin.Session(verifier,time::get,body->{
            pending[0].cancel();return YandexQrLogin.parse(200,VALID);
        });
        fails(()->pending[0].exchange("0123456"),"новый QR");
        fails(()->YandexQrLogin.parse(400,"{\"error\":\"invalid_grant\"}"),"истёк");
        fails(()->YandexQrLogin.parse(200,VALID.replace("1800","0")),"токен");
        fails(()->YandexQrLogin.parse(200,VALID.substring(0,VALID.length()-1)+",\"scope\":\"iot:view\"}"),"управление");
        YandexQrLogin.Stored stored=YandexQrLogin.Stored.decode(cred.stored());
        check(stored.token.equals(TEST_TOKEN)&&stored.expiresAtMs==cred.expiresAtMs);
        check(!stored.expired(cred.expiresAtMs-1)&&stored.expired(cred.expiresAtMs));
        YandexQrLogin.Stored legacy=YandexQrLogin.Stored.decode(TEST_TOKEN);
        check(legacy.token.equals(TEST_TOKEN)&&!legacy.expired(Long.MAX_VALUE));
        check(YandexQrLogin.Stored.decode("{\"version\":1,\"access_token\":\"bad\"}").token.isEmpty());
        fails(()->YandexQrLogin.parse(200,VALID.replace("1800","9223372036854775807")),"срок действия");
        System.out.println("Yandex OAuth screen code and persisted expiry contract passed");
    }
}

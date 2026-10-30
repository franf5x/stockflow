package stockflow.security;
import java.security.*;
import java.util.HexFormat;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
/** Contraseñas derivadas con sal aleatoria; nunca se registran en logs. */
public final class Passwords {
    private Passwords() {}
    public static String token(){byte[] b=new byte[24];new SecureRandom().nextBytes(b);return HexFormat.of().formatHex(b);}
    private static byte[] derive(String raw,String salt)throws Exception{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(raw.toCharArray(),HexFormat.of().parseHex(salt),120000,256)).getEncoded();}
    public static String hash(String raw)throws Exception {
        if(raw.length()<8||raw.length()>128)throw new IllegalArgumentException("Contraseña: entre 8 y 128 caracteres.");
        String salt=token();return salt+":"+HexFormat.of().formatHex(derive(raw,salt));
    }
    public static boolean verify(String raw,String saved)throws Exception {
        if(raw.length()>128)return false;
        String[] parts=saved.split(":");return MessageDigest.isEqual(derive(raw,parts[0]),HexFormat.of().parseHex(parts[1]));
    }
}

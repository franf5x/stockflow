package stockflow.security;
import java.security.*;
import java.util.HexFormat;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
/** PBKDF2 compatible with existing salt:hash records (120000 rounds). */
public final class Passwords {
    private static final SecureRandom RANDOM = new SecureRandom();
    private Passwords() {}
    public static String token(){byte[] b=new byte[24];RANDOM.nextBytes(b);return HexFormat.of().formatHex(b);}
    private static byte[] derive(String raw,String salt)throws GeneralSecurityException {
        char[] chars=raw.toCharArray();
        PBEKeySpec spec=new PBEKeySpec(chars,HexFormat.of().parseHex(salt),120000,256);
        java.util.Arrays.fill(chars,'\0');
        try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}
        finally{spec.clearPassword();}
    }
    public static String hash(String raw)throws Exception {
        if(raw==null||raw.length()<8||raw.length()>128)throw new IllegalArgumentException("Contraseña: entre 8 y 128 caracteres.");
        String salt=token();return salt+":"+HexFormat.of().formatHex(derive(raw,salt));
    }
    public static boolean verify(String raw,String saved)throws Exception {
        if(raw==null||raw.length()<8||raw.length()>128||saved==null||saved.length()!=113
            ||!saved.matches("[0-9a-fA-F]{48}:[0-9a-fA-F]{64}"))return false;
        return MessageDigest.isEqual(derive(raw,saved.substring(0,48)),HexFormat.of().parseHex(saved.substring(49)));
    }
}

package stockflow.security;
import java.util.*;
import java.time.*;
/** Sesiones con expiración absoluta de 30 minutos; no se persisten. */
public final class Sessions {
    private record Session(long user,Instant expires) {}
    private final Map<String,Session> values=new HashMap<>();
    public String create(long user){values.entrySet().removeIf(e->e.getValue().expires().isBefore(Instant.now()));String key=Passwords.token();values.put(key,new Session(user,Instant.now().plusSeconds(1800)));return key;}
    public Long find(String token){var s=values.get(token);if(s==null)return null;if(!s.expires().isAfter(Instant.now())){values.remove(token);return null;}return s.user();}
    public void remove(String token){values.remove(token);}
}

package stockflow.security;
import java.util.*;
import java.time.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
/** Bounded, atomic in-memory sessions with absolute expiry. */
public final class Sessions {
    private record Session(long user,Instant expires,String csrf) {}
    private final Map<String,Session> values=new HashMap<>();
    private final Clock clock;
    private final Duration lifetime;
    private final int capacity;
    public Sessions(){this(Clock.systemUTC(),Duration.ofMinutes(30),10000);}
    public Sessions(Clock clock,Duration lifetime,int capacity){
        this.clock=Objects.requireNonNull(clock);this.lifetime=Objects.requireNonNull(lifetime);
        if(lifetime.isNegative()||lifetime.isZero()||capacity<1)throw new IllegalArgumentException("Invalid session limits");
        this.capacity=capacity;
    }
    public synchronized String create(long user){
        cleanup();
        if(values.size()>=capacity)throw new IllegalStateException("Capacidad de sesiones agotada.");
        String key;do{key=Passwords.token();}while(values.containsKey(key));
        String csrf;do{csrf=Passwords.token();}while(csrf.equals(key));
        values.put(key,new Session(user,clock.instant().plus(lifetime),csrf));return key;
    }
    public synchronized Long find(String token){cleanup();var s=values.get(token);return s==null?null:s.user();}
    /** Returns a separate stable CSRF secret, or null for an invalid/expired session. */
    public synchronized String csrf(String token){cleanup();var s=values.get(token);return s==null?null:s.csrf();}
    /** Compares fixed-length ASCII secrets without String.equals secret comparison. */
    public synchronized boolean validCsrf(String token,String submitted){
        String expected=csrf(token);
        if(expected==null||submitted==null||submitted.length()!=48)return false;
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),submitted.getBytes(StandardCharsets.UTF_8));
    }
    public synchronized void remove(String token){values.remove(token);}
    /** Removes all expired entries, including at the exact expiry instant. */
    public synchronized int cleanup(){
        Instant now=clock.instant();int before=values.size();
        values.entrySet().removeIf(e->!e.getValue().expires().isAfter(now));return before-values.size();
    }
}

package stockflow.security;
import java.time.*;
import java.util.*;
/** Fixed-window attempt budget: call BEFORE verification, including successes.
 * Never evicts live budgets: unknown keys are denied when capacity is full.
 * Process-local, no background threads or persistent account lockout.
 */
public final class LoginThrottle {
    private static final class Budget {
        final Instant expires;int attempts;
        Budget(Instant expires){this.expires=expires;}
    }
    private final Map<String,Budget> budgets=new HashMap<>();
    private final Clock clock;
    private final Duration window;
    private final int limit,capacity;
    public LoginThrottle(){this(Clock.systemUTC(),Duration.ofMinutes(5),5,4096);}
    public LoginThrottle(Clock clock,Duration window,int limit,int capacity){
        this.clock=Objects.requireNonNull(clock);this.window=Objects.requireNonNull(window);
        if(window.isNegative()||window.isZero()||limit<1||capacity<1)throw new IllegalArgumentException("Invalid throttle limits");
        this.limit=limit;this.capacity=capacity;
    }
    /** Atomic reservation. Rejected attempts do not extend the fixed window. */
    public synchronized boolean tryAcquire(String key){
        if(key==null||key.isBlank()||key.length()>256)return false;
        cleanup();Budget b=budgets.get(key);
        if(b==null){
            if(budgets.size()>=capacity)return false;
            b=new Budget(clock.instant().plus(window));budgets.put(key,b);
        }
        if(b.attempts>=limit)return false;
        b.attempts++;return true;
    }
    public synchronized int cleanup(){
        Instant now=clock.instant();int before=budgets.size();
        budgets.entrySet().removeIf(e->!e.getValue().expires.isAfter(now));return before-budgets.size();
    }
}

package stockflow;
import org.junit.jupiter.api.Test;
import stockflow.security.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import static org.junit.jupiter.api.Assertions.*;
class SecurityTest {
    private static final class TestClock extends Clock {
        Instant now=Instant.parse("2026-01-01T00:00:00Z");
        public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId zone){return this;}
        public Instant instant(){return now;}
        void advance(Duration amount){now=now.plus(amount);}
    }
    @Test void passwordRoundTripSaltAndWrongPassword()throws Exception{
        String a=Passwords.hash("strong-password"),b=Passwords.hash("strong-password");
        assertNotEquals(a,b);assertEquals(113,a.length());
        assertTrue(Passwords.verify("strong-password",a));
        assertFalse(Passwords.verify("wrong-password",a));
        assertFalse(Passwords.verify("Strong-password",a));
    }
    @Test void legacyPbkdf2RecordRemainsReadable()throws Exception{
        String salt="0123456789abcdef".repeat(3);
        PBEKeySpec spec=new PBEKeySpec("old-password".toCharArray(),HexFormat.of().parseHex(salt),120000,256);
        String saved=salt+":"+HexFormat.of().formatHex(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded());
        spec.clearPassword();assertTrue(Passwords.verify("old-password",saved));
    }
    @Test void passwordBoundsAndNoImplicitTrimming()throws Exception{
        for(String value:new String[]{null,"","1234567","x".repeat(129)})
            assertThrows(IllegalArgumentException.class,()->Passwords.hash(value));
        for(String value:new String[]{"12345678","x".repeat(128)," contraseña "})
            assertTrue(Passwords.verify(value,Passwords.hash(value)));
        assertFalse(Passwords.verify("password",Passwords.hash(" password ")));
    }
    @Test void corruptRecordsFailClosed()throws Exception{
        String good=Passwords.hash("password");
        for(String bad:new String[]{null,"",":","a:b",good+":extra",good.substring(1),"z"+good.substring(1),good+":","x".repeat(10000)})
            assertFalse(Passwords.verify("password",bad));
        for(String bad:new String[]{null,"","1234567","x".repeat(129)})
            assertFalse(Passwords.verify(bad,good));
    }
    @Test void tokensHaveExpectedShapeAndAreDistinct(){
        Set<String> tokens=new HashSet<>();
        for(int i=0;i<1000;i++){String token=Passwords.token();assertTrue(token.matches("[0-9a-f]{48}"));assertTrue(tokens.add(token));}
    }
    @Test void sessionsExpireExactlyAndDoNotSlide(){
        TestClock clock=new TestClock();Sessions sessions=new Sessions(clock,Duration.ofMinutes(30),3);
        String token=sessions.create(7);
        clock.advance(Duration.ofMinutes(29));assertEquals(7L,sessions.find(token));
        clock.advance(Duration.ofMinutes(1));assertNull(sessions.find(token));
        assertNull(sessions.find(null));assertNull(sessions.find("unknown"));
    }
    @Test void csrfIsSeparateStableAndBoundToSession(){
        Sessions sessions=new Sessions();String a=sessions.create(1),b=sessions.create(1);
        String csrf=sessions.csrf(a);
        assertTrue(csrf.matches("[0-9a-f]{48}"));assertNotEquals(a,csrf);
        assertEquals(csrf,sessions.csrf(a));assertNotEquals(csrf,sessions.csrf(b));
        assertTrue(sessions.validCsrf(a,csrf));assertFalse(sessions.validCsrf(a,a));
        assertFalse(sessions.validCsrf(b,csrf));
        for(String invalid:new String[]{null,"","x".repeat(47),"x".repeat(49),"é".repeat(48),
                (csrf.charAt(0)=='0'?"1":"0")+csrf.substring(1),csrf.substring(0,47)+(csrf.charAt(47)=='0'?"1":"0")})
            assertFalse(sessions.validCsrf(a,invalid));
    }
    @Test void csrfExpiresExactlyWithoutExtendingSession(){
        TestClock clock=new TestClock();Sessions sessions=new Sessions(clock,Duration.ofSeconds(10),1);
        String sid=sessions.create(1),csrf=sessions.csrf(sid);
        clock.advance(Duration.ofSeconds(9));assertTrue(sessions.validCsrf(sid,csrf));
        clock.advance(Duration.ofSeconds(1));assertFalse(sessions.validCsrf(sid,csrf));
        assertNull(sessions.csrf(sid));assertNull(sessions.find(sid));assertEquals(0,sessions.cleanup());
    }
    @Test void csrfFailsClosedAfterLogoutOrForUnknownSession(){
        Sessions sessions=new Sessions();String sid=sessions.create(1),csrf=sessions.csrf(sid);
        sessions.remove(sid);
        for(String invalid:new String[]{sid,null,"","unknown"}){
            assertNull(sessions.csrf(invalid));assertFalse(sessions.validCsrf(invalid,csrf));
            assertFalse(sessions.validCsrf(invalid,null));
        }
    }
    @Test void sessionCleanupCapacityAndLogout(){
        TestClock clock=new TestClock();Sessions sessions=new Sessions(clock,Duration.ofSeconds(10),2);
        String a=sessions.create(1),b=sessions.create(2);
        assertThrows(IllegalStateException.class,()->sessions.create(3));
        assertEquals(1L,sessions.find(a));sessions.remove(a);assertNull(sessions.find(a));
        sessions.create(3);clock.advance(Duration.ofSeconds(10));
        assertEquals(2,sessions.cleanup());assertEquals(0,sessions.cleanup());assertNull(sessions.find(b));
        assertNotNull(sessions.create(4));
    }
    @Test void unrelatedLookupCleansExpiredSessions(){
        TestClock clock=new TestClock();Sessions sessions=new Sessions(clock,Duration.ofSeconds(1),1);
        sessions.create(1);clock.advance(Duration.ofSeconds(1));assertNull(sessions.find("unknown"));
        assertEquals(0,sessions.cleanup());assertNotNull(sessions.create(2));
    }
    @Test void throttleBudgetBoundaryAndIndependentKeys(){
        TestClock clock=new TestClock();LoginThrottle throttle=new LoginThrottle(clock,Duration.ofSeconds(10),2,3);
        assertTrue(throttle.tryAcquire("a"));assertTrue(throttle.tryAcquire("a"));assertFalse(throttle.tryAcquire("a"));
        assertTrue(throttle.tryAcquire("b"));clock.advance(Duration.ofSeconds(9));
        assertFalse(throttle.tryAcquire("a"));clock.advance(Duration.ofSeconds(1));
        assertTrue(throttle.tryAcquire("a"));assertTrue(throttle.tryAcquire("a"));assertFalse(throttle.tryAcquire("a"));
    }
    @Test void throttleCapacityFailsClosedWithoutEvictingLiveBudgets(){
        TestClock clock=new TestClock();LoginThrottle throttle=new LoginThrottle(clock,Duration.ofSeconds(10),1,2);
        assertTrue(throttle.tryAcquire("a"));assertTrue(throttle.tryAcquire("b"));
        for(int i=0;i<100;i++)assertFalse(throttle.tryAcquire("new"+i));
        assertFalse(throttle.tryAcquire("a"));assertFalse(throttle.tryAcquire("b"));
        clock.advance(Duration.ofSeconds(10));assertEquals(2,throttle.cleanup());assertTrue(throttle.tryAcquire("new"));
    }
    @Test void invalidKeysDoNotConsumeCapacity(){
        LoginThrottle throttle=new LoginThrottle(Clock.systemUTC(),Duration.ofMinutes(1),1,1);
        for(String key:new String[]{null,""," ","x".repeat(257)})assertFalse(throttle.tryAcquire(key));
        assertTrue(throttle.tryAcquire("valid"));
    }
    @Test void invalidConfigurationRejected(){
        assertThrows(IllegalArgumentException.class,()->new Sessions(Clock.systemUTC(),Duration.ZERO,1));
        assertThrows(IllegalArgumentException.class,()->new Sessions(Clock.systemUTC(),Duration.ofSeconds(1),0));
        assertThrows(IllegalArgumentException.class,()->new LoginThrottle(Clock.systemUTC(),Duration.ofSeconds(-1),1,1));
        assertThrows(IllegalArgumentException.class,()->new LoginThrottle(Clock.systemUTC(),Duration.ofSeconds(1),0,1));
        assertThrows(IllegalArgumentException.class,()->new LoginThrottle(Clock.systemUTC(),Duration.ofSeconds(1),1,0));
    }
    @Test void concurrentReservationsRespectLimit()throws Exception{
        LoginThrottle throttle=new LoginThrottle(Clock.systemUTC(),Duration.ofMinutes(5),5,10);
        ExecutorService pool=Executors.newFixedThreadPool(8);AtomicInteger accepted=new AtomicInteger();
        try{List<Callable<Void>> tasks=new ArrayList<>();
            for(int i=0;i<100;i++)tasks.add(()->{if(throttle.tryAcquire("same"))accepted.incrementAndGet();return null;});
            for(Future<Void> result:pool.invokeAll(tasks))result.get();
            assertEquals(5,accepted.get());
        }finally{pool.shutdownNow();}
    }
    @Test void concurrentSessionsRespectCapacity()throws Exception{
        Sessions sessions=new Sessions(Clock.systemUTC(),Duration.ofMinutes(5),10);
        ExecutorService pool=Executors.newFixedThreadPool(8);Set<String> tokens=ConcurrentHashMap.newKeySet();
        try{List<Callable<Void>> tasks=new ArrayList<>();
            for(int i=0;i<100;i++)tasks.add(()->{try{tokens.add(sessions.create(1));}catch(IllegalStateException full){}return null;});
            for(Future<Void> result:pool.invokeAll(tasks))result.get();
            assertEquals(10,tokens.size());for(String token:tokens)assertEquals(1L,sessions.find(token));
        }finally{pool.shutdownNow();}
    }
}

package edu.usm.ppdk.test.integration;

import edu.usm.ppdk.api.dto.TeacherSeedRequestDTO;
import edu.usm.ppdk.cases.identity.IIdentitySeedCase;
import edu.usm.ppdk.cases.curriculum.ICurriculumSeedCase;
import edu.usm.ppdk.domain.identity.adapter.port.ICredentialPort;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import javax.sql.DataSource;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** 恢复/关闭/过期及两种close-upload顺序使用真实PG/HTTPS、独立Session与实际锁屏障。 */
@EnabledIfEnvironmentVariable(named="SERVICE_DB_IT",matches="true")
@ActiveProfiles({"test","db"})
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "server.ssl.enabled=${PPDK_HTTPS_IT:false}","server.ssl.key-store=${PPDK_TEST_KEYSTORE:}",
        "server.ssl.key-store-password=${PPDK_TEST_KEYSTORE_PASSWORD:}","server.ssl.key-store-type=PKCS12"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ContextLifecycleHttpTest {
    @LocalServerPort int port;
    @Autowired IIdentitySeedCase identities;
    @Autowired ICurriculumSeedCase content;
    @Autowired DataSource database;
    @Autowired ICredentialPort credentials;
    final JsonMapper json=JsonMapper.builder().build();
    final UUID teacherA=UUID.randomUUID(),teacherB=UUID.randomUUID();
    final String usernameA="context-life-"+teacherA,usernameB="context-life-"+teacherB,password="test-only-"+UUID.randomUUID();
    HttpClient client;String base;List<String> definitions;

    @BeforeAll void setup() throws Exception {
        identities.seedTeachers(List.of(new TeacherSeedRequestDTO(teacherA,usernameA,password),new TeacherSeedRequestDTO(teacherB,usernameB,password)));
        try(var input=getClass().getClassLoader().getResourceAsStream("seed/activities.json")){
            definitions=((List<?>)json.readValue(input,Map.class).get("activities")).stream().map(json::writeValueAsString).toList();
        }
        assertEquals(6,content.seedContent(definitions,false));
        boolean tls="true".equals(System.getenv("PPDK_HTTPS_IT"));var builder=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5));
        if(tls){
            var trust=KeyStore.getInstance(KeyStore.getDefaultType());trust.load(null,null);
            try(var input=Files.newInputStream(Path.of(System.getenv("PPDK_TEST_CA")))){trust.setCertificateEntry("local-test-ca",CertificateFactory.getInstance("X.509").generateCertificate(input));}
            var factory=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());factory.init(trust);
            var ssl=SSLContext.getInstance("TLS");ssl.init(null,factory.getTrustManagers(),null);builder.sslContext(ssl);
        }
        client=builder.build();base=(tls?"https":"http")+"://127.0.0.1:"+port+"/api/v1";
    }
    @AfterAll void close(){if(client!=null)client.close();}


    @Test void teacherResumeAfterProfileAndPlanEditsUsesOriginalSnapshotAndDoesNotRewriteContext() throws Exception {
        var f=prepared(usernameA);activate(f);String context=contextRow(f.context);var original=body(f.state.send("GET","/learning-contexts/"+f.context,null,null,false));
        var owner=login(usernameA);String cookie=owner.cookie,oldCsrf=owner.csrf;
        assertEquals(200,owner.send("PATCH","/students/"+f.student,json.writeValueAsString(Map.of("alias","Changed Current Profile","settings",settings(2,true,true,"LEAF"))),"\"1\"",true).statusCode());
        assertEquals(200,owner.send("PUT","/students/"+f.student+"/plan",plan("quantity-one-five"),"\"1\"",true).statusCode());
        var resume=owner.send("POST","/learning-contexts/"+f.context+"/activate",activation(f),null,true);assertEquals(200,resume.statusCode());assertEquals(true,body(resume).get("replayed"));assertEquals(original.get("activatedAt"),body(resume).get("activatedAt"));assertTrue(resume.headers().allValues("Set-Cookie").isEmpty());assertTrue(cookie.equals(owner.cookie));
        owner.csrf=(String)body(owner.send("GET","/auth/csrf",null,null,false)).get("token");assertFalse(oldCsrf.equals(owner.csrf));
        var session=body(owner.send("GET","/auth/session",null,null,false));assertEquals("LEARNER",session.get("mode"));assertEquals(f.context,session.get("contextId"));assertFalse(session.containsKey("teacherId"));
        String hash=credentials.hash(owner.cookie.split("=",2)[1]),sessionBefore=sessionRow(hash);
        assertEquals(200,owner.send("POST","/learning-contexts/"+f.context+"/activate",activation(f),null,true).statusCode());assertEquals(sessionBefore,sessionRow(hash));assertEquals(context,contextRow(f.context));
        assertEquals(28800,scalar("SELECT EXTRACT(EPOCH FROM (expires_at-last_seen_at))::bigint FROM browser_session WHERE credential_hash='"+hash+"'"));
        assertEquals(f.bundle,body(owner.send("GET","/learning-contexts/"+f.context+"/bundle",null,null,false)));assertEquals(f.bundle,body(f.state.send("GET","/learning-contexts/"+f.context+"/bundle",null,null,false)));
        var p=payload(f);var receipt=f.state.send("PUT","/attempts/"+p.get("attemptId"),json.writeValueAsString(p),null,true);assertEquals(201,receipt.statusCode());assertEquals("STAR",body(receipt).get("rewardKind"));rows(p,1,5,1);
        assertEquals(1,scalar("SELECT count(*) FROM learning_context WHERE student_id='"+f.student+"'::uuid"));
    }

    @Test void absoluteLearnerExpiryDoesNotCloseContextAndFreshTeacherRecoveryCannotReviveOldCredential() throws Exception {
        var f=prepared(usernameA);activate(f);String before=contextRow(f.context),cookie=f.state.cookie,csrf=f.state.csrf,hash=credentials.hash(cookie.split("=",2)[1]);
        execute("UPDATE browser_session SET created_at=CURRENT_TIMESTAMP(3)-INTERVAL '9 hours',last_seen_at=CURRENT_TIMESTAMP(3)-INTERVAL '1 minute',expires_at=CURRENT_TIMESTAMP(3)-INTERVAL '1 hour' WHERE credential_hash='"+hash+"'");String expired=sessionRow(hash);
        var stale=new State();stale.cookie=cookie;stale.csrf=csrf;var p=payload(f);code(401,"AUTH_REQUIRED",stale.send("PUT","/attempts/"+p.get("attemptId"),json.writeValueAsString(p),null,true));rows(p,0,0,0);assertEquals(expired,sessionRow(hash));assertEquals(before,contextRow(f.context));
        var owner=login(usernameA);assertEquals(200,owner.send("POST","/learning-contexts/"+f.context+"/activate",activation(f),null,true).statusCode());owner.csrf=(String)body(owner.send("GET","/auth/csrf",null,null,false)).get("token");assertEquals(before,contextRow(f.context));assertEquals(f.bundle,body(owner.send("GET","/learning-contexts/"+f.context+"/bundle",null,null,false)));
        stale.cookie=cookie;code(401,"AUTH_REQUIRED",stale.send("GET","/learning-contexts/"+f.context+"/bundle",null,null,false));assertEquals(expired,sessionRow(hash));
        assertEquals(201,owner.send("PUT","/attempts/"+p.get("attemptId"),json.writeValueAsString(p),null,true).statusCode());rows(p,1,5,1);
    }

    @Test void logoutRevokesOnlyCredentialAndOwnerCanLaterCloseAndUploadHistory() throws Exception {
        var f=prepared(usernameA);activate(f);String before=contextRow(f.context);var revoked=new State();revoked.cookie=f.state.cookie;revoked.csrf=f.state.csrf;
        assertEquals(204,f.state.send("POST","/auth/logout",null,null,true).statusCode());assertEquals(before,contextRow(f.context));var p=payload(f);code(401,"AUTH_REQUIRED",revoked.send("PUT","/attempts/"+p.get("attemptId"),json.writeValueAsString(p),null,true));rows(p,0,0,0);
        var owner=login(usernameA);assertEquals("ACTIVE",body(owner.send("GET","/learning-contexts/"+f.context,null,null,false)).get("status"));assertEquals(200,owner.send("POST","/learning-contexts/"+f.context+"/close",null,null,true).statusCode());assertEquals(201,owner.send("PUT","/attempts/"+p.get("attemptId"),json.writeValueAsString(p),null,true).statusCode());rows(p,1,5,1);
    }

    @Test void closingPreparedIsIdempotentButNeverCreatesUploadableHistoryOrReopensOnPrepareReplay() throws Exception {
        var f=prepared(usernameA);var close=f.state.send("POST","/learning-contexts/"+f.context+"/close",null,null,true);assertEquals(200,close.statusCode());assertNull(body(close).get("activatedAt"));assertEquals("CLOSED",body(close).get("status"));String before=contextRow(f.context);
        assertEquals(body(close),body(f.state.send("POST","/learning-contexts/"+f.context+"/close",null,null,true)));assertEquals(before,contextRow(f.context));
        var p=payload(f);code(403,"CONTEXT_NOT_ACTIVATED",f.state.send("PUT","/attempts/"+p.get("attemptId"),json.writeValueAsString(p),null,true));rows(p,0,0,0);code(409,"CONTEXT_CLOSED",f.state.send("POST","/learning-contexts/"+f.context+"/activate",activation(f),null,true));
        var replay=f.state.send("POST","/learning-contexts",prepareBody(f.context,f.student,(String)f.bundle.get("planRevisionId"),1,f.device),null,true);assertEquals(200,replay.statusCode());assertEquals(body(close),body(replay));assertEquals(before,contextRow(f.context));assertEquals(f.bundle,body(f.state.send("GET","/learning-contexts/"+f.context+"/bundle",null,null,false)));
        var b=login(usernameB);code(404,"RESOURCE_NOT_FOUND",b.send("POST","/learning-contexts/"+f.context+"/close",null,null,true));code(404,"RESOURCE_NOT_FOUND",b.send("PUT","/attempts/"+p.get("attemptId"),json.writeValueAsString(p),null,true));assertEquals(before,contextRow(f.context));
    }

    @Test void closedActiveKeepsStableReceiptAllowsNewStoppedHistoryAndHidesAllObjectsFromOtherTeacher() throws Exception {
        var f=prepared(usernameA);activate(f);var p=payload(f);String path="/attempts/"+p.get("attemptId");var accepted=f.state.send("PUT",path,json.writeValueAsString(p),null,true);assertEquals(201,accepted.statusCode());var receipt=body(accepted);var owner=login(usernameA);
        assertEquals(200,owner.send("POST","/learning-contexts/"+f.context+"/close",null,null,true).statusCode());String context=contextRow(f.context);assertEquals(200,owner.send("POST","/learning-contexts/"+f.context+"/close",null,null,true).statusCode());assertEquals(context,contextRow(f.context));
        String revokedCookie=f.state.cookie;
        assertEquals("ANONYMOUS",body(f.state.send("GET","/auth/session",null,null,false)).get("mode"));
        f.state.cookie=revokedCookie;code(401,"AUTH_REQUIRED",f.state.send("PUT",path,json.writeValueAsString(p),null,true));
        f.state.cookie=revokedCookie;code(401,"AUTH_REQUIRED",f.state.send("GET","/learning-contexts/"+f.context+"/bundle",null,null,false));
        var replay=owner.send("PUT",path,json.writeValueAsString(p),null,true);assertEquals(200,replay.statusCode());var expected=new LinkedHashMap<Object,Object>(receipt);expected.put("replayed",true);assertEquals(expected,body(replay));rows(p,1,5,1);
        var stopped=sample(f,4);var pending=owner.send("PUT","/attempts/"+stopped.get("attemptId"),json.writeValueAsString(stopped),null,true);assertEquals(201,pending.statusCode());assertEquals("ended_early",body(pending).get("state"));assertNull(body(pending).get("rewardKind"));rows(stopped,1,5,0);
        var detail=body(owner.send("GET",path,null,null,false));assertEquals(f.bundle,detail.get("bundle"));assertEquals(p,detail.get("evidence"));assertEquals("CLOSED",((Map<?,?>)detail.get("context")).get("status"));
        var b=login(usernameB);for(String resource:List.of("/learning-contexts/"+f.context,"/learning-contexts/"+f.context+"/bundle",path))code(404,"RESOURCE_NOT_FOUND",b.send("GET",resource,null,null,false));code(404,"RESOURCE_NOT_FOUND",b.send("PUT",path,json.writeValueAsString(p),null,true));
        assertEquals(context,contextRow(f.context));rows(p,1,5,1);rows(stopped,1,5,0);
    }

    @Test void closeSqlFailureRollsBackContextAndSessionThenLearnerContinuesUntilSuccessfulClose() throws Exception {
        var f=prepared(usernameA);activate(f);var owner=login(usernameA);String before=contextRow(f.context),hash=credentials.hash(owner.cookie.split("=",2)[1]),session=sessionRow(hash),name="b11_close_fail_"+UUID.randomUUID().toString().replace("-","");
        execute("CREATE FUNCTION "+name+"() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.id='"+f.context+"'::uuid AND NEW.status='CLOSED' THEN RAISE EXCEPTION 'Owned close failure'; END IF; RETURN NEW; END $$");
        try{execute("CREATE TRIGGER "+name+" BEFORE UPDATE ON learning_context FOR EACH ROW EXECUTE FUNCTION "+name+"()");try{code(500,"INTERNAL_ERROR",owner.send("POST","/learning-contexts/"+f.context+"/close",null,null,true));assertEquals(before,contextRow(f.context));assertEquals(session,sessionRow(hash));}finally{execute("DROP TRIGGER "+name+" ON learning_context");}}finally{execute("DROP FUNCTION "+name+"()");}
        var p=payload(f);assertEquals(201,f.state.send("PUT","/attempts/"+p.get("attemptId"),json.writeValueAsString(p),null,true).statusCode());assertEquals(200,owner.send("POST","/learning-contexts/"+f.context+"/close",null,null,true).statusCode());code(401,"AUTH_REQUIRED",f.state.send("PUT","/attempts/"+p.get("attemptId"),json.writeValueAsString(p),null,true));rows(p,1,5,1);
    }

    @Test void unrelatedUniqueFailureDuringActivationIsNotTranslatedToActiveContextConflict() throws Exception {
        var f=prepared(usernameA);String before=contextRow(f.context),hash=credentials.hash(f.state.cookie.split("=",2)[1]),session=sessionRow(hash),name="b11_other_unique_"+UUID.randomUUID().toString().replace("-","");
        execute("CREATE FUNCTION "+name+"() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.id='"+f.context+"'::uuid AND NEW.status='ACTIVE' THEN RAISE EXCEPTION USING ERRCODE='23505',MESSAGE='Owned unrelated unique fault',CONSTRAINT='b11_other_unique'; END IF; RETURN NEW; END $$");
        try{execute("CREATE TRIGGER "+name+" BEFORE UPDATE ON learning_context FOR EACH ROW EXECUTE FUNCTION "+name+"()");try{code(500,"INTERNAL_ERROR",f.state.send("POST","/learning-contexts/"+f.context+"/activate",activation(f),null,true));assertEquals(before,contextRow(f.context));assertEquals(session,sessionRow(hash));}finally{execute("DROP TRIGGER "+name+" ON learning_context");}}finally{execute("DROP FUNCTION "+name+"()");}
        activate(f);assertEquals("ACTIVE",body(f.state.send("GET","/learning-contexts/"+f.context,null,null,false)).get("status"));
    }

    @Test void uploadWinsActualBarrierThenCloseKeepsWholeAttemptAndOwnerReplay() throws Exception { closeUploadRace(true); }
    @Test void closeWinsActualBarrierThenLearnerHasNoRowsAndOwnerCanRetryOriginalId() throws Exception { closeUploadRace(false); }

    @Test void twoDevicesContendThenClosingWinnerAllowsPreparedLoserToActivateWithoutReusingOldContext() throws Exception {
        var f=prepared(usernameA);var second=login(usernameA);String id=UUID.randomUUID().toString(),device=UUID.randomUUID().toString();var response=second.send("POST","/learning-contexts",prepareBody(id,f.student,(String)f.bundle.get("planRevisionId"),1,device),null,true);assertEquals(201,response.statusCode());var other=new Fixture(second,f.student,id,device,(String)body(response).get("bundleDigest"),body(second.send("GET","/learning-contexts/"+id+"/bundle",null,null,false)));var executor=Executors.newFixedThreadPool(2);
        try(var blocker=database.getConnection()){blocker.setAutoCommit(false);try(var s=blocker.createStatement()){s.execute("SELECT id FROM student_profile WHERE id='"+f.student+"'::uuid FOR UPDATE");}
            Future<HttpResponse<String>> one=null,two=null;try{one=executor.submit(()->f.state.send("POST","/learning-contexts/"+f.context+"/activate",activation(f),null,true));two=executor.submit(()->second.send("POST","/learning-contexts/"+id+"/activate",activation(other),null,true));waitForLocks("query LIKE '%student_profile%'",2);}finally{blocker.commit();}
            var a=one.get(15,TimeUnit.SECONDS);var b=two.get(15,TimeUnit.SECONDS);assertEquals(List.of(200,409),java.util.stream.Stream.of(a.statusCode(),b.statusCode()).sorted().toList());code(409,"ACTIVE_CONTEXT_EXISTS",a.statusCode()==409?a:b);var winner=a.statusCode()==200?f:other;var loser=a.statusCode()==409?f:other;
            assertEquals("TEACHER",body(loser.state.send("GET","/auth/session",null,null,false)).get("mode"));winner.state.csrf=(String)body(winner.state.send("GET","/auth/csrf",null,null,false)).get("token");var owner=login(usernameA);assertEquals(200,owner.send("POST","/learning-contexts/"+winner.context+"/close",null,null,true).statusCode());String closed=contextRow(winner.context);activate(loser);
            code(401,"AUTH_REQUIRED",winner.state.send("GET","/learning-contexts/"+winner.context+"/bundle",null,null,false));assertEquals(closed,contextRow(winner.context));assertEquals(1,scalar("SELECT count(*) FROM learning_context WHERE student_id='"+f.student+"'::uuid AND status='ACTIVE'"));assertEquals(2,scalar("SELECT count(*) FROM learning_context WHERE student_id='"+f.student+"'::uuid"));
        }finally{executor.shutdownNow();}
    }

    @Test void knownContextHelpRejectsWrongTeacherThenRotatesResumesAndClosesOnlyLearningBrowser() throws Exception {
        var f=prepared(usernameA);activate(f);var other=prepared(usernameA);activate(other);var management=login(usernameA);
        String frozen=contextRow(f.context),otherFrozen=contextRow(other.context),oldCookie=f.state.cookie;
        String learnerHash=credentials.hash(oldCookie.split("=",2)[1]),learnerBefore=sessionRow(learnerHash);
        String managementCookie=management.cookie,otherCookie=other.state.cookie;
        String otherBefore=sessionRow(credentials.hash(otherCookie.split("=",2)[1]));
        String path="/learning-contexts/"+f.context;
        code(401,"INVALID_CREDENTIALS",f.state.send("POST",path+"/teacher-session",json.writeValueAsString(Map.of("username",usernameB,"password",password)),null,true));
        assertEquals(oldCookie,f.state.cookie);assertEquals(learnerBefore,sessionRow(learnerHash));
        code(404,"RESOURCE_NOT_FOUND",f.state.send("POST","/learning-contexts/"+other.context+"/teacher-session",json.writeValueAsString(Map.of("username",usernameA,"password",password)),null,true));
        assertEquals(learnerBefore,sessionRow(learnerHash));
        code(403,"ROLE_FORBIDDEN",f.state.send("POST","/auth/login",json.writeValueAsString(Map.of("username",usernameB,"password",password)),null,true));
        assertEquals(learnerBefore,sessionRow(learnerHash));
        var stale=new State();stale.cookie=oldCookie;stale.csrf=f.state.csrf;
        var help=f.state.send("POST",path+"/teacher-session",json.writeValueAsString(Map.of("username",usernameA,"password",password)),null,true);
        assertEquals(200,help.statusCode());assertEquals("TEACHER",body(help).get("mode"));assertFalse(oldCookie.equals(f.state.cookie));
        code(401,"AUTH_REQUIRED",stale.send("GET",path+"/bundle",null,null,false));
        f.state.csrf=(String)body(f.state.send("GET","/auth/csrf",null,null,false)).get("token");String teacherCookie=f.state.cookie;
        assertEquals(200,f.state.send("POST",path+"/resume",null,null,true).statusCode());assertFalse(teacherCookie.equals(f.state.cookie));
        f.state.csrf=(String)body(f.state.send("GET","/auth/csrf",null,null,false)).get("token");
        assertEquals("LEARNER",body(f.state.send("GET","/auth/session",null,null,false)).get("mode"));
        assertEquals(frozen,contextRow(f.context));assertEquals(f.bundle,body(f.state.send("GET",path+"/bundle",null,null,false)));
        assertEquals(managementCookie,management.cookie);assertEquals("TEACHER",body(management.send("GET","/auth/session",null,null,false)).get("mode"));
        assertEquals(otherBefore,sessionRow(credentials.hash(otherCookie.split("=",2)[1])));assertEquals(otherFrozen,contextRow(other.context));
        var p=payload(f);assertEquals(201,f.state.send("PUT","/attempts/"+p.get("attemptId"),json.writeValueAsString(p),null,true).statusCode());
        assertEquals(200,f.state.send("POST",path+"/teacher-session",json.writeValueAsString(Map.of("username",usernameA,"password",password)),null,true).statusCode());
        f.state.csrf=(String)body(f.state.send("GET","/auth/csrf",null,null,false)).get("token");
        assertEquals(200,f.state.send("POST",path+"/close",null,null,true).statusCode());rows(p,1,5,1);
        code(409,"CONTEXT_CLOSED",f.state.send("POST",path+"/resume",null,null,true));
        assertEquals(otherBefore,sessionRow(credentials.hash(otherCookie.split("=",2)[1])));assertEquals(otherFrozen,contextRow(other.context));
    }

    @Test void nonOwnerTeacherHelpDoesNotClearTargetTeacherFailureWindow() throws Exception {
        UUID probeId = UUID.randomUUID();
        String probeUser = "context-probe-" + probeId;
        identities.seedTeachers(List.of(new TeacherSeedRequestDTO(probeId, probeUser, password)));
        var f = prepared(usernameA); activate(f);
        String path = "/learning-contexts/" + f.context + "/teacher-session";
        for (int i = 0; i < 9; i++) {
            code(401, "INVALID_CREDENTIALS", f.state.send("POST", path, json.writeValueAsString(Map.of("username", probeUser, "password", "wrong")), null, true));
        }
        code(401, "INVALID_CREDENTIALS", f.state.send("POST", path, json.writeValueAsString(Map.of("username", probeUser, "password", password)), null, true));
        var limited = f.state.send("POST", path, json.writeValueAsString(Map.of("username", probeUser, "password", password)), null, true);
        code(429, "RATE_LIMITED", limited);
        assertTrue(Integer.parseInt(limited.headers().firstValue("Retry-After").orElseThrow()) >= 1);
    }

    private void closeUploadRace(boolean uploadFirst) throws Exception {
        var f=prepared(usernameA);activate(f);var owner=login(usernameA);var p=payload(f);String path="/attempts/"+p.get("attemptId"),name="b11_order_"+UUID.randomUUID().toString().replace("-","");long key=Math.abs(UUID.randomUUID().getMostSignificantBits()/2);String table=uploadFirst?"attempt":"learning_context";
        String condition=uploadFirst?"NEW.id='"+p.get("attemptId")+"'::uuid":"NEW.id='"+f.context+"'::uuid AND NEW.status='CLOSED'";
        execute("CREATE FUNCTION "+name+"() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF "+condition+" THEN PERFORM pg_advisory_xact_lock("+key+"); END IF; RETURN NEW; END $$");var executor=Executors.newFixedThreadPool(2);
        try{execute("CREATE TRIGGER "+name+" BEFORE "+(uploadFirst?"INSERT":"UPDATE")+" ON "+table+" FOR EACH ROW EXECUTE FUNCTION "+name+"()");
            try(var blocker=database.getConnection()){blocker.setAutoCommit(false);try(var s=blocker.createStatement()){s.execute("SELECT pg_advisory_xact_lock("+key+")");}
                Future<HttpResponse<String>> close=null,upload=null;
                try{if(uploadFirst)upload=executor.submit(()->f.state.send("PUT",path,json.writeValueAsString(p),null,true));else close=executor.submit(()->owner.send("POST","/learning-contexts/"+f.context+"/close",null,null,true));
                    waitForLocks("wait_event='advisory' AND query LIKE '%"+(uploadFirst?"INSERT INTO attempt":"UPDATE learning_context")+"%'",1);
                    if(uploadFirst)close=executor.submit(()->owner.send("POST","/learning-contexts/"+f.context+"/close",null,null,true));else upload=executor.submit(()->f.state.send("PUT",path,json.writeValueAsString(p),null,true));waitForLocks("query LIKE '%student_profile%'",1);
                }finally{blocker.commit();}
                var closed=close.get(15,TimeUnit.SECONDS);var received=upload.get(15,TimeUnit.SECONDS);assertEquals(200,closed.statusCode());assertEquals("CLOSED",body(closed).get("status"));
                if(uploadFirst){assertEquals(201,received.statusCode());rows(p,1,5,1);var retry=owner.send("PUT",path,json.writeValueAsString(p),null,true);assertEquals(200,retry.statusCode());assertEquals(body(received).get("receivedAt"),body(retry).get("receivedAt"));}
                else{code(403,"CONTEXT_CLOSED",received);rows(p,0,0,0);assertEquals(201,owner.send("PUT",path,json.writeValueAsString(p),null,true).statusCode());rows(p,1,5,1);}
                var late=payload(f);code(401,"AUTH_REQUIRED",f.state.send("PUT","/attempts/"+late.get("attemptId"),json.writeValueAsString(late),null,true));rows(late,0,0,0);
            }finally{execute("DROP TRIGGER "+name+" ON "+table);}
        }finally{executor.shutdownNow();execute("DROP FUNCTION "+name+"()");}
    }
    private Map<String,Object> sample(Fixture f,int index) throws Exception {try(var input=getClass().getClassLoader().getResourceAsStream("evidence-fixtures/golden-attempts.json")){var source=(Map<?,?>)((Map<?,?>)((List<?>)json.readValue(input,Map.class).get("cases")).get(index)).get("request");Map<String,Object> p=json.readValue(json.writeValueAsString(source),Map.class);p.put("attemptId",UUID.randomUUID().toString());p.put("contextId",f.context);p.put("deviceId",f.device);return p;}}
    private void rows(Map<?,?> p,int attempts,int items,int rewards) throws Exception {String id=(String)p.get("attemptId");assertEquals(attempts,scalar("SELECT count(*) FROM attempt WHERE id='"+id+"'::uuid"));assertEquals(items,scalar("SELECT count(*) FROM item_result WHERE attempt_id='"+id+"'::uuid"));assertEquals(rewards,scalar("SELECT count(*) FROM reward_grant WHERE attempt_id='"+id+"'::uuid"));}
    private void waitForLocks(String predicate,int minimum) throws Exception {long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(8),waiting=0;while(System.nanoTime()<until){waiting=scalar("SELECT count(*) FROM pg_stat_activity WHERE datname=current_database() AND wait_event_type='Lock' AND "+predicate);if(waiting>=minimum)break;Thread.sleep(25);}assertTrue(waiting>=minimum,"Both operations must reach the real database ordering barriers");}

    private Fixture prepared(String username) throws Exception {var a=login(username);String student=create(a,"Context Demo");var plan=body(a.send("PUT","/students/"+student+"/plan",plan("object-recognition"),"\"0\"",true));String context=UUID.randomUUID().toString(),device=UUID.randomUUID().toString();var response=a.send("POST","/learning-contexts",prepareBody(context,student,(String)plan.get("revisionId"),1,device),null,true);assertEquals(201,response.statusCode());var bundle=body(a.send("GET","/learning-contexts/"+context+"/bundle",null,null,false));return new Fixture(a,student,context,device,(String)body(response).get("bundleDigest"),bundle);}
    private record Fixture(State state,String student,String context,String device,String digest,Map<?,?> bundle) { }
    private void activate(Fixture f) throws Exception {assertEquals(200,f.state.send("POST","/learning-contexts/"+f.context+"/activate",activation(f),null,true).statusCode());f.state.csrf=(String)body(f.state.send("GET","/auth/csrf",null,null,false)).get("token");}
    private String activation(Fixture f){return json.writeValueAsString(Map.of("bundleDigest",f.digest));}
    private String prepareBody(String context,String student,String revision,int version,String device){return json.writeValueAsString(Map.of("contextId",context,"studentId",student,"planRevisionId",revision,"expectedProfileVersion",version,"deviceId",device));}
    private Map<String,Object> payload(Fixture f) throws Exception {try(var input=getClass().getClassLoader().getResourceAsStream("evidence-fixtures/golden-attempts.json")){var cases=(List<?>)json.readValue(input,Map.class).get("cases");var source=(Map<?,?>)((Map<?,?>)cases.get(1)).get("request");Map<String,Object> p=json.readValue(json.writeValueAsString(source),Map.class);p.put("attemptId",UUID.randomUUID().toString());p.put("contextId",f.context);p.put("deviceId",f.device);return p;}}
    private Map<String,Object> settings(int options,boolean sound,boolean celebration,String reward){return Map.of("optionCount",options,"soundEnabled",sound,"celebrationEnabled",celebration,"rewardKind",reward);}
    private String draft(String alias){return json.writeValueAsString(Map.of("alias",alias,"avatarKey","AVATAR_1","settings",settings(3,false,false,"STAR")));}
    private String plan(String activity){return json.writeValueAsString(Map.of("entries",List.of(Map.of("activityId",activity,"activityVersion",1))));}
    private String create(State a,String alias) throws Exception {var response=a.send("POST","/students",draft(alias),null,true);assertEquals(201,response.statusCode());return (String)body(response).get("id");}
    private Map<?,?> body(HttpResponse<String> response){return json.readValue(response.body(),Map.class);}
    private void code(int status,String code,HttpResponse<String> response){assertEquals(status,response.statusCode(),response.body());assertEquals(code,body(response).get("code"));assertEquals("no-store",response.headers().firstValue("Cache-Control").orElseThrow());}
    private long scalar(String query) throws Exception {try(var c=database.getConnection();var s=c.createStatement();var r=s.executeQuery(query)){assertTrue(r.next());return r.getLong(1);}}
    private String text(String query) throws Exception {try(var c=database.getConnection();var s=c.createStatement();var r=s.executeQuery(query)){assertTrue(r.next());return r.getString(1);}}
    private void execute(String query) throws Exception {try(var c=database.getConnection();var s=c.createStatement()){s.execute(query);}}
    private String contextRow(String id) throws Exception{return text("SELECT jsonb_build_object('row',to_jsonb(c),'xmin',c.xmin::text)::text FROM learning_context c WHERE id='"+id+"'::uuid");}
    private String sessionRow(String hash) throws Exception{return text("SELECT md5(to_jsonb(s)::text) FROM browser_session s WHERE credential_hash='"+hash+"'");}
    private State login(String username) throws Exception {var a=new State();a.csrf=(String)body(a.send("GET","/auth/csrf",null,null,false)).get("token");assertEquals(200,a.send("POST","/auth/login",json.writeValueAsString(Map.of("username",username,"password",password)),null,true).statusCode());a.csrf=(String)body(a.send("GET","/auth/csrf",null,null,false)).get("token");return a;}
    private class State {
        String cookie,csrf;
        HttpResponse<String> send(String method,String path,String body,String etag,boolean proof) throws Exception {
            var request=HttpRequest.newBuilder(URI.create(base+path)).timeout(Duration.ofSeconds(20));
            if(cookie!=null)request.header("Cookie",cookie);if(proof && csrf!=null)request.header("X-CSRF-TOKEN",csrf);if(etag!=null)request.header("If-Match",etag);
            if(body!=null)request.header("Content-Type","application/json");request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body));
            var response=client.send(request.build(),HttpResponse.BodyHandlers.ofString());response.headers().firstValue("Set-Cookie").ifPresent(value->cookie=value.split(";",2)[0]);return response;
        }
    }
}

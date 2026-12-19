package edu.usm.ppdk.test.integration;

import edu.usm.ppdk.api.dto.TeacherSeedRequestDTO;
import edu.usm.ppdk.cases.identity.IIdentitySeedCase;
import edu.usm.ppdk.cases.curriculum.ICurriculumSeedCase;
import edu.usm.ppdk.domain.curriculum.model.aggregate.ActivityVersionAggregate;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityKeyVO;
import edu.usm.ppdk.domain.curriculum.model.valobj.ContentResourceVO;
import edu.usm.ppdk.domain.identity.adapter.port.ICredentialPort;
import edu.usm.ppdk.infrastructure.adapter.port.ActivityDefinitionCodec;
import edu.usm.ppdk.types.exception.BusinessException;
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
import java.sql.SQLException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** 真实PG与网络连接；并发用独立会话及实际数据库等待屏障，无MockMvc。 */
@EnabledIfEnvironmentVariable(named="SERVICE_DB_IT",matches="true")
@ActiveProfiles({"test","db"})
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "server.ssl.enabled=${PPDK_HTTPS_IT:false}","server.ssl.key-store=${PPDK_TEST_KEYSTORE:}",
        "server.ssl.key-store-password=${PPDK_TEST_KEYSTORE_PASSWORD:}","server.ssl.key-store-type=PKCS12"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LearningContextHttpTest {
    @LocalServerPort int port;
    @Autowired IIdentitySeedCase identities;
    @Autowired ICurriculumSeedCase content;
    @Autowired ActivityDefinitionCodec codec;
    @Autowired DataSource database;
    @Autowired ICredentialPort credentials;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean edu.usm.ppdk.cases.identity.IIdentityCase identityCase;
    final JsonMapper json=JsonMapper.builder().build();
    final UUID teacherA=UUID.randomUUID(),teacherB=UUID.randomUUID();
    final String usernameA="context-"+teacherA,usernameB="context-"+teacherB,password="test-only-"+UUID.randomUUID();
    HttpClient client;String base;List<String> definitions;

    @BeforeAll void setup() throws Exception {
        identities.seedTeachers(List.of(new TeacherSeedRequestDTO(teacherA,usernameA,password),new TeacherSeedRequestDTO(teacherB,usernameB,password)));
        try(var input=getClass().getClassLoader().getResourceAsStream("seed/activities.json")){
            var source=json.readValue(input,Map.class);definitions=((List<?>)source.get("activities")).stream().map(json::writeValueAsString).toList();
        }
        assertEquals(6,content.seedContent(definitions,false));
        boolean tls="true".equals(System.getenv("PPDK_HTTPS_IT"));
        var builder=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5));
        if(tls){
            var trust=KeyStore.getInstance(KeyStore.getDefaultType());trust.load(null,null);
            try(var input=Files.newInputStream(Path.of(System.getenv("PPDK_TEST_CA")))){trust.setCertificateEntry("local-test-ca",CertificateFactory.getInstance("X.509").generateCertificate(input));}
            var factory=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());factory.init(trust);
            var ssl=SSLContext.getInstance("TLS");ssl.init(null,factory.getTrustManagers(),null);builder.sslContext(ssl);
        }
        client=builder.build();base=(tls?"https":"http")+"://127.0.0.1:"+port+"/api/v1";
    }
    @AfterAll void close(){if(client!=null)client.close();}


    @Test void prepareCanonicalReplayFreezesBundleAndAuthorOrder() throws Exception {
        var a=login(usernameA);var input=input(a);String id=(String)input.get("contextId");
        var first=a.send("POST","/learning-contexts",json.writeValueAsString(input),null,true);assertEquals(201,first.statusCode());var original=body(first);
        var upper=new LinkedHashMap<>(input);for(String key:List.of("contextId","studentId","planRevisionId","deviceId"))upper.put(key,((String)upper.get(key)).toUpperCase(Locale.ROOT));
        var replay=a.send("POST","/learning-contexts",json.writeValueAsString(upper),null,true);assertEquals(200,replay.statusCode());assertEquals(original,body(replay));
        var bundle=a.send("GET","/learning-contexts/"+id+"/bundle",null,null,false);assertEquals(200,bundle.statusCode());var frozen=body(bundle);
        assertEquals(Set.of("contextId","bundleVersion","bundleDigest","student","settings","planRevisionId","activities"),frozen.keySet());
        assertEquals(1,frozen.get("bundleVersion"));assertEquals(original.get("bundleDigest"),frozen.get("bundleDigest"));
        var digestBody=new TreeMap<String,Object>();frozen.forEach((k,v)->{if(!k.equals("bundleDigest"))digestBody.put(k.toString(),canonical(v));});
        assertEquals(frozen.get("bundleDigest"),ActivityDefinitionCodec.sha256(json.writeValueAsBytes(digestBody)));
        var activity=(Map<?,?>)((List<?>)frozen.get("activities")).getFirst();assertEquals("object-recognition",activity.get("id"));
        assertEquals(3,((List<?>)((Map<?,?>)((List<?>)activity.get("items")).getFirst()).get("choices")).size());
        execute("UPDATE student_profile SET alias='New alias',version=version+1,updated_at=CURRENT_TIMESTAMP(3) WHERE id='"+input.get("studentId")+"'::uuid");
        assertEquals(frozen,body(a.send("GET","/learning-contexts/"+id+"/bundle",null,null,false)));
        assertEquals(original,body(a.send("POST","/learning-contexts",json.writeValueAsString(input),null,true)));
        code(409,"CONTEXT_STALE",a.send("POST","/learning-contexts/"+id+"/activate",activate(original),null,true));
        assertEquals("TEACHER",body(a.send("GET","/auth/session",null,null,false)).get("mode"));
        assertEquals(1,scalar("SELECT count(*) FROM learning_context WHERE id='"+id+"'::uuid AND status='PREPARED' AND jsonb_typeof(bundle_json)='object'"));
    }
    @Test void originalOwnershipPrecedesChangedInputAndMissingStudent() throws Exception {
        var a=login(usernameA);var input=input(a);var prepared=prepare(a,input);String id=(String)input.get("contextId");
        var changed=new LinkedHashMap<>(input);changed.put("studentId",UUID.randomUUID().toString());
        code(409,"CONTEXT_ID_CONFLICT",a.send("POST","/learning-contexts",json.writeValueAsString(changed),null,true));
        var b=login(usernameB);code(404,"RESOURCE_NOT_FOUND",b.send("POST","/learning-contexts",json.writeValueAsString(changed),null,true));
        for(String suffix:List.of("","/bundle"))code(404,"RESOURCE_NOT_FOUND",b.send("GET","/learning-contexts/"+id+suffix,null,null,false));
        code(404,"RESOURCE_NOT_FOUND",b.send("POST","/learning-contexts/"+id+"/activate",activate(prepared),null,true));
        code(404,"RESOURCE_NOT_FOUND",b.send("POST","/learning-contexts/"+id+"/close",null,null,true));
    }
    @Test void activationLostAcknowledgementPreservesCookieAndRotatesCsrfOnce() throws Exception {
        var a=login(usernameA);var input=input(a);var prepared=prepare(a,input);String id=(String)input.get("contextId"),cookie=a.cookie,oldCsrf=a.csrf;
        var response=a.send("POST","/learning-contexts/"+id+"/activate",activate(prepared),null,true);
        assertEquals(200,response.statusCode());assertTrue(response.headers().allValues("Set-Cookie").isEmpty());assertTrue(cookie.equals(a.cookie),"Activation must preserve the cookie");assertEquals(false,body(response).get("replayed"));
        // 模拟只丢失ACK：不依赖响应中的模式信息，用原Cookie读当前状态。
        var current=body(a.send("GET","/auth/session",null,null,false));assertEquals("LEARNER",current.get("mode"));assertEquals(id,current.get("contextId"));assertNull(current.get("teacherId"));
        a.csrf=(String)body(a.send("GET","/auth/csrf",null,null,false)).get("token");assertFalse(oldCsrf.equals(a.csrf),"CSRF must rotate");
        String hash=credentials.hash(cookie.split("=",2)[1]);var before=sessionState(hash);
        var replay=a.send("POST","/learning-contexts/"+id+"/activate",activate(prepared),null,true);assertEquals(200,replay.statusCode());
        assertEquals(true,body(replay).get("replayed"));assertEquals(body(response).get("activatedAt"),body(replay).get("activatedAt"));assertTrue(before.equals(sessionState(hash)),"Session row must remain unchanged");
        String newCsrf=a.csrf;a.csrf=oldCsrf;code(403,"CSRF_INVALID",a.send("POST","/learning-contexts/"+id+"/activate",activate(prepared),null,true));a.csrf=newCsrf;
        code(403,"ROLE_FORBIDDEN",a.send("GET","/students/"+input.get("studentId"),null,null,false));
        assertEquals(200,a.send("GET","/learning-contexts/"+id+"/bundle",null,null,false).statusCode());
        code(404,"RESOURCE_NOT_FOUND",a.send("GET","/learning-contexts/"+UUID.randomUUID(),null,null,false));
        assertEquals(1,scalar("SELECT count(*) FROM browser_session WHERE credential_hash='"+hash+"' AND teacher_id IS NULL AND mode='LEARNER' AND abs(extract(epoch FROM expires_at-(SELECT activated_at FROM learning_context WHERE id='"+id+"'::uuid))-28800)<1"));
    }
    @Test void planChangeMakesFirstActivationStaleButDoesNotChangeReplay() throws Exception {
        var a=login(usernameA);var input=input(a);var prepared=prepare(a,input);String id=(String)input.get("contextId");
        assertEquals(200,a.send("PUT","/students/"+input.get("studentId")+"/plan",plan("quantity-one-five"),"\"1\"",true).statusCode());
        code(409,"CONTEXT_STALE",a.send("POST","/learning-contexts/"+id+"/activate",activate(prepared),null,true));
        assertEquals(prepared,body(a.send("POST","/learning-contexts",json.writeValueAsString(input),null,true)));
        var changed=new LinkedHashMap<>(input);changed.put("contextId",UUID.randomUUID().toString());code(409,"CONTEXT_STALE",a.send("POST","/learning-contexts",json.writeValueAsString(changed),null,true));
    }
    @Test void teacherResumeUsesOriginalBundleWhileArchiveBlocksOnlyTeacherRecovery() throws Exception {
        var a=login(usernameA);var input=input(a);var prepared=prepare(a,input);String id=(String)input.get("contextId");
        assertEquals(200,a.send("POST","/learning-contexts/"+id+"/activate",activate(prepared),null,true).statusCode());
        var frozen=body(a.send("GET","/learning-contexts/"+id+"/bundle",null,null,false));var teacher=login(usernameA);
        assertEquals(200,teacher.send("PUT","/students/"+input.get("studentId")+"/plan",plan("quantity-one-five"),"\"1\"",true).statusCode());
        execute("UPDATE student_profile SET alias='Edited after activation',version=version+1,updated_at=CURRENT_TIMESTAMP(3) WHERE id='"+input.get("studentId")+"'::uuid");
        String cookie=teacher.cookie;var resumed=teacher.send("POST","/learning-contexts/"+id+"/activate",activate(prepared),null,true);
        assertEquals(200,resumed.statusCode());assertEquals(true,body(resumed).get("replayed"));assertTrue(cookie.equals(teacher.cookie),"Resume must preserve the cookie");assertEquals(frozen,body(teacher.send("GET","/learning-contexts/"+id+"/bundle",null,null,false)));
        var owner=login(usernameA);execute("UPDATE student_profile SET archived_at=CURRENT_TIMESTAMP(3),version=version+1,updated_at=CURRENT_TIMESTAMP(3) WHERE id='"+input.get("studentId")+"'::uuid");
        code(409,"STUDENT_ARCHIVED",owner.send("POST","/learning-contexts/"+id+"/activate",activate(prepared),null,true));
        assertEquals("ACTIVE",body(owner.send("POST","/learning-contexts",json.writeValueAsString(input),null,true)).get("status"));
        var changed=new LinkedHashMap<>(input);changed.put("contextId",UUID.randomUUID().toString());code(409,"STUDENT_ARCHIVED",owner.send("POST","/learning-contexts",json.writeValueAsString(changed),null,true));
        assertEquals(frozen,body(teacher.send("GET","/learning-contexts/"+id+"/bundle",null,null,false)));
    }
    @Test void closeIsIdempotentRetainsHistoryAndDeniesBoundLearner() throws Exception {
        var a=login(usernameA);var input=input(a);var prepared=prepare(a,input);String id=(String)input.get("contextId");
        assertEquals(200,a.send("POST","/learning-contexts/"+id+"/activate",activate(prepared),null,true).statusCode());var owner=login(usernameA);
        code(422,"VALIDATION_FAILED",owner.send("POST","/learning-contexts/"+id+"/close","{}",null,true));
        var closed=owner.send("POST","/learning-contexts/"+id+"/close",null,null,true);assertEquals(200,closed.statusCode());assertEquals("CLOSED",body(closed).get("status"));
        assertEquals(body(closed),body(owner.send("POST","/learning-contexts/"+id+"/close",null,null,true)));
        assertEquals(body(closed),body(owner.send("GET","/learning-contexts/"+id,null,null,false)));
        assertEquals(body(closed),body(owner.send("POST","/learning-contexts",json.writeValueAsString(input),null,true)));
        assertEquals(200,owner.send("GET","/learning-contexts/"+id+"/bundle",null,null,false).statusCode());
        String revokedCookie=a.cookie;
        assertEquals("ANONYMOUS",body(a.send("GET","/auth/session",null,null,false)).get("mode"));
        for(String suffix:List.of("","/bundle")){a.cookie=revokedCookie;code(401,"AUTH_REQUIRED",a.send("GET","/learning-contexts/"+id+suffix,null,null,false));}
        code(409,"CONTEXT_CLOSED",owner.send("POST","/learning-contexts/"+id+"/activate",activate(prepared),null,true));
        assertEquals("TEACHER",body(owner.send("GET","/auth/session",null,null,false)).get("mode"));
        var input2=input(owner);prepare(owner,input2);var closedPrepared=body(owner.send("POST","/learning-contexts/"+input2.get("contextId")+"/close",null,null,true));assertNull(closedPrepared.get("activatedAt"));
    }
    @Test void digestShapeCsrfAndStrictInputsCannotMutateContext() throws Exception {
        var a=login(usernameA);var input=input(a);var prepared=prepare(a,input);String id=(String)input.get("contextId"),path="/learning-contexts/"+id+"/activate";
        for(String invalid:List.of("{}","{\"bundleDigest\":null}","{\"bundleDigest\":\"bad\"}","{\"bundleDigest\":\""+"A".repeat(64)+"\"}"))code(422,"VALIDATION_FAILED",a.send("POST",path,invalid,null,true));
        code(409,"BUNDLE_MISMATCH",a.send("POST",path,"{\"bundleDigest\":\""+"0".repeat(64)+"\"}",null,true));
        code(403,"CSRF_INVALID",a.send("POST",path,activate(prepared),null,false));
        code(400,"MALFORMED_REQUEST",a.send("GET","/learning-contexts/"+id+"?bad=1",null,null,false));
        code(400,"MALFORMED_REQUEST",a.send("POST",path,"{\"bundleDigest\":\"one\",\"bundleDigest\":\"two\"}",null,true));
        for(Object invalid:List.of(0,-1,1.0,true,"1")){var changed=new LinkedHashMap<>(input);changed.put("expectedProfileVersion",invalid);code(422,"VALIDATION_FAILED",a.send("POST","/learning-contexts",json.writeValueAsString(changed),null,true));}
        assertEquals("PREPARED",body(a.send("GET","/learning-contexts/"+id,null,null,false)).get("status"));
        assertEquals(0,scalar("SELECT count(*) FROM attempt WHERE context_id='"+id+"'::uuid"));
    }
    @Test void downgradeSqlFailureRollsBackActivationAndOldCsrf() throws Exception {
        var a=login(usernameA);var input=input(a);var prepared=prepare(a,input);String id=(String)input.get("contextId"),hash=credentials.hash(a.cookie.split("=",2)[1]);
        var before=sessionState(hash);String name="b6_fail_"+UUID.randomUUID().toString().replace("-","");
        execute("CREATE FUNCTION "+name+"() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.credential_hash='"+hash+"' AND NEW.mode='LEARNER' THEN RAISE EXCEPTION 'Injected learner downgrade failure'; END IF; RETURN NEW; END $$");
        try { execute("CREATE TRIGGER "+name+" BEFORE UPDATE ON browser_session FOR EACH ROW EXECUTE FUNCTION "+name+"()");
            try {code(500,"INTERNAL_ERROR",a.send("POST","/learning-contexts/"+id+"/activate",activate(prepared),null,true));}
            finally {execute("DROP TRIGGER "+name+" ON browser_session");}
        } finally {execute("DROP FUNCTION "+name+"()");}
        assertTrue(before.equals(sessionState(hash)),"Session row must remain unchanged");assertEquals("PREPARED",body(a.send("GET","/learning-contexts/"+id,null,null,false)).get("status"));
        assertEquals(200,a.send("POST","/learning-contexts/"+id+"/activate",activate(prepared),null,true).statusCode());
    }
    @Test void twoIndependentSessionsContendOnRealStudentLockAndOnlyOneActivates() throws Exception {
        var a=login(usernameA);var b=login(usernameA);var first=input(a);var second=new LinkedHashMap<>(first);second.put("contextId",UUID.randomUUID().toString());
        var p1=prepare(a,first);var p2=prepare(b,second);var executor=Executors.newFixedThreadPool(2);
        try(var blocker=database.getConnection()) {blocker.setAutoCommit(false);try(var statement=blocker.createStatement()){statement.execute("SELECT id FROM student_profile WHERE id='"+first.get("studentId")+"'::uuid FOR UPDATE");}
            Future<HttpResponse<String>> one=null,two=null;
            try {one=executor.submit(()->a.send("POST","/learning-contexts/"+first.get("contextId")+"/activate",activate(p1),null,true));two=executor.submit(()->b.send("POST","/learning-contexts/"+second.get("contextId")+"/activate",activate(p2),null,true));
                waitForLocks("query LIKE '%student_profile%'");
            } finally {blocker.commit();}
            var r1=one.get(15,TimeUnit.SECONDS);var r2=two.get(15,TimeUnit.SECONDS);
            assertEquals(List.of(200,409),java.util.stream.Stream.of(r1.statusCode(),r2.statusCode()).sorted().toList());
            code(409,"ACTIVE_CONTEXT_EXISTS",r1.statusCode()==409?r1:r2);
            assertEquals("TEACHER",body((r1.statusCode()==409?a:b).send("GET","/auth/session",null,null,false)).get("mode"));
            assertEquals(1,scalar("SELECT count(*) FROM learning_context WHERE student_id='"+first.get("studentId")+"'::uuid AND status='ACTIVE'"));
        } finally {executor.shutdownNow();}
    }
    @Test void crossStudentPrimaryKeyCollisionRollsBackBeforeOriginalOwnershipRecovery() throws Exception {
        var a=login(usernameA);var b=login(usernameB);var one=input(a);var two=input(b);two.put("contextId",one.get("contextId"));
        String id=(String)one.get("contextId"),name="b6_wait_"+UUID.randomUUID().toString().replace("-","");long key=Math.abs(UUID.randomUUID().getMostSignificantBits()/2);
        execute("CREATE FUNCTION "+name+"() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.id='"+id+"'::uuid THEN PERFORM pg_advisory_xact_lock("+key+"); END IF; RETURN NEW; END $$");
        var executor=Executors.newFixedThreadPool(2);
        try {execute("CREATE TRIGGER "+name+" BEFORE INSERT ON learning_context FOR EACH ROW EXECUTE FUNCTION "+name+"()");
            try(var blocker=database.getConnection()){blocker.setAutoCommit(false);try(var s=blocker.createStatement()){s.execute("SELECT pg_advisory_xact_lock("+key+")");}
                Future<HttpResponse<String>> f1=null,f2=null;
                try {f1=executor.submit(()->a.send("POST","/learning-contexts",json.writeValueAsString(one),null,true));f2=executor.submit(()->b.send("POST","/learning-contexts",json.writeValueAsString(two),null,true));waitForLocks("wait_event='advisory'");}
                finally {blocker.commit();}
                var r1=f1.get(15,TimeUnit.SECONDS);var r2=f2.get(15,TimeUnit.SECONDS);
                assertEquals(List.of(201,404),java.util.stream.Stream.of(r1.statusCode(),r2.statusCode()).sorted().toList());code(404,"RESOURCE_NOT_FOUND",r1.statusCode()==404?r1:r2);
                assertEquals(1,scalar("SELECT count(*) FROM learning_context WHERE id='"+id+"'::uuid"));
            } finally {execute("DROP TRIGGER "+name+" ON learning_context");}
        } finally {executor.shutdownNow();execute("DROP FUNCTION "+name+"()");}
    }
    @Test void staleTeacherFilterSnapshotCannotAuthorizeAfterActivationCommits() throws Exception {
        var a=login(usernameA);var input=input(a);var prepared=prepare(a,input);String opaque=a.cookie.split("=",2)[1];
        var observed=new CountDownLatch(1);var release=new CountDownLatch(1);var armed=new java.util.concurrent.atomic.AtomicBoolean(true);
        org.mockito.Mockito.doAnswer(call->{
            Object result=call.callRealMethod();
            if(opaque.equals(call.getArgument(0)) && armed.compareAndSet(true,false)){
                observed.countDown();if(!release.await(10,TimeUnit.SECONDS))throw new IllegalStateException("Test filter barrier timed out");
            }
            return result;
        }).when(identityCase).inspect(org.mockito.ArgumentMatchers.any());
        var executor=Executors.newSingleThreadExecutor();
        try {
            var delayed=executor.submit(()->a.send("GET","/students/"+input.get("studentId"),null,null,false));
            assertTrue(observed.await(5,TimeUnit.SECONDS),"Real filter must obtain its early teacher view");
            var activation=a.send("POST","/learning-contexts/"+input.get("contextId")+"/activate",activate(prepared),null,true);assertEquals(200,activation.statusCode());
            release.countDown();code(403,"ROLE_FORBIDDEN",delayed.get(10,TimeUnit.SECONDS));
        } finally {release.countDown();executor.shutdownNow();org.mockito.Mockito.reset(identityCase);}
    }
    @Test void missingActualResourceRollsBackPreparationWithoutChangingReleasedAssets() throws Exception {
        var a=login(usernameA);var input=input(a);String student=(String)input.get("studentId"),activity="bad-resource-"+UUID.randomUUID();
        var original=codec.read(definitions.getFirst());var resources=new ArrayList<>(original.resources());var r=resources.getFirst();resources.set(0,new ContentResourceVO(r.url(),"f".repeat(64),r.bytes(),r.mediaType()));
        var draft=new ActivityVersionAggregate(new ActivityKeyVO(activity,1),"Bad resource fixture",original.type(),1,"en",original.items(),resources,"0".repeat(64));
        var bad=new ActivityVersionAggregate(draft.key(),draft.title(),draft.type(),1,"en",draft.items(),draft.resources(),codec.digest(draft));
        try {
            try(var c=database.getConnection();var s=c.prepareStatement("INSERT INTO activity_version(activity_id,version,type,schema_version,locale,title,item_count,definition_json,digest,created_at) VALUES (?,1,?,1,'en',?,?,CAST(? AS jsonb),?,CURRENT_TIMESTAMP(3))")){
                s.setString(1,activity);s.setString(2,bad.type());s.setString(3,bad.title());s.setInt(4,bad.itemCount());s.setString(5,codec.write(bad));s.setString(6,bad.digest());assertEquals(1,s.executeUpdate());
            }
            var changed=body(a.send("PUT","/students/"+student+"/plan",plan(activity),"\"1\"",true));input.put("planRevisionId",changed.get("revisionId"));
            code(422,"VALIDATION_FAILED",a.send("POST","/learning-contexts",json.writeValueAsString(input),null,true));
            assertEquals(0,scalar("SELECT count(*) FROM learning_context WHERE id='"+input.get("contextId")+"'::uuid"));
            assertEquals("TEACHER",body(a.send("GET","/auth/session",null,null,false)).get("mode"));
        } finally {
            // 仅清理该测试新建安排/坏内容；不删除真实资源或其它测试记录。
            try(var c=database.getConnection()) {
                c.setAutoCommit(false);
                try(var s=c.createStatement()) {
                    s.execute("UPDATE learning_plan SET current_revision_id=NULL,version=0 WHERE student_id='"+student+"'::uuid");
                    s.execute("DELETE FROM plan_entry WHERE plan_revision_id IN(SELECT r.id FROM plan_revision r JOIN learning_plan p ON p.id=r.plan_id WHERE p.student_id='"+student+"'::uuid)");
                    s.execute("DELETE FROM plan_revision WHERE plan_id IN(SELECT id FROM learning_plan WHERE student_id='"+student+"'::uuid)");
                    s.execute("DELETE FROM learning_plan WHERE student_id='"+student+"'::uuid");
                    s.execute("DELETE FROM activity_version WHERE activity_id='"+activity+"' AND version=1");c.commit();
                } catch(Exception failure) {c.rollback();throw failure;}
            }
        }
    }
    @Test void actualV4RejectsSecondActiveBrokenForeignKeyAndNonObjectBundle() throws Exception {
        assertEquals(1,scalar("SELECT count(*) FROM flyway_schema_history WHERE version='4' AND success"));
        assertEquals(4,scalar("SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_name IN('learning_context','attempt','item_result','reward_grant')"));
        var a=login(usernameA);var one=input(a);var two=new LinkedHashMap<>(one);two.put("contextId",UUID.randomUUID().toString());prepare(a,one);prepare(a,two);
        try(var c=database.getConnection()){c.setAutoCommit(false);
            try(var s=c.createStatement()) {
                s.execute("UPDATE learning_context SET status='ACTIVE',activated_at=CURRENT_TIMESTAMP(3) WHERE id='"+one.get("contextId")+"'::uuid");
                var failure=assertThrows(SQLException.class,()->s.execute("UPDATE learning_context SET status='ACTIVE',activated_at=CURRENT_TIMESTAMP(3) WHERE id='"+two.get("contextId")+"'::uuid"));assertEquals("23505",failure.getSQLState());
            } finally {c.rollback();}
        }
        rejectedSql("UPDATE learning_context SET bundle_json='\"string\"'::jsonb WHERE id='"+one.get("contextId")+"'::uuid","23514");
        rejectedSql("UPDATE learning_context SET student_id='"+UUID.randomUUID()+"'::uuid WHERE id='"+one.get("contextId")+"'::uuid","23503");
        String hash=credentials.hash(a.cookie.split("=",2)[1]);
        rejectedSql("UPDATE browser_session SET mode='LEARNER',teacher_id=NULL,context_id='"+UUID.randomUUID()+"'::uuid WHERE credential_hash='"+hash+"'","23503");
    }
    private void rejectedSql(String sql,String expected) throws Exception {
        try(var c=database.getConnection()){c.setAutoCommit(false);try(var s=c.createStatement()){assertEquals(expected,assertThrows(SQLException.class,()->s.execute(sql)).getSQLState());}finally{c.rollback();}}
    }
    private Map<String,Object> input(State a) throws Exception {
        String student=create(a,"Context Demo");var plan=body(a.send("PUT","/students/"+student+"/plan",plan("object-recognition"),"\"0\"",true));
        var input=new LinkedHashMap<String,Object>();input.put("contextId",UUID.randomUUID().toString());input.put("studentId",student);input.put("planRevisionId",plan.get("revisionId"));input.put("expectedProfileVersion",1);input.put("deviceId",UUID.randomUUID().toString());return input;
    }
    private Map<?,?> prepare(State a,Map<String,Object> input) throws Exception {var response=a.send("POST","/learning-contexts",json.writeValueAsString(input),null,true);assertEquals(201,response.statusCode());return body(response);}
    private String activate(Map<?,?> prepared) {return json.writeValueAsString(Map.of("bundleDigest",prepared.get("bundleDigest")));}
    private Object canonical(Object value) {
        if(value instanceof Map<?,?> map){var result=new TreeMap<String,Object>();map.forEach((k,v)->result.put(k.toString(),canonical(v)));return result;}
        if(value instanceof List<?> list)return list.stream().map(this::canonical).toList();return value;
    }
    private void waitForLocks(String predicate) throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(8),waiting=0;
        while(System.nanoTime()<deadline){waiting=scalar("SELECT count(*) FROM pg_stat_activity WHERE datname=current_database() AND wait_event_type='Lock' AND "+predicate);if(waiting>=2)break;Thread.sleep(25);}
        assertTrue(waiting>=2,"Two independent real transactions must reach the lock barrier");
    }
    private List<Object> sessionState(String hash) throws Exception {
        try(var c=database.getConnection();var s=c.createStatement();var r=s.executeQuery("SELECT id,mode,teacher_id,context_id,csrf_secret,last_seen_at,expires_at FROM browser_session WHERE credential_hash='"+hash+"'")){
            assertTrue(r.next());var result=new ArrayList<Object>();for(int i=1;i<=7;i++)result.add(r.getObject(i));return result;
        }
    }
    private String draft(String alias){return json.writeValueAsString(Map.of("alias",alias,"avatarKey","AVATAR_1","settings",Map.of("optionCount",3,"soundEnabled",false,"celebrationEnabled",false,"rewardKind","STAR")));}
    private String plan(String activity){return json.writeValueAsString(Map.of("entries",List.of(Map.of("activityId",activity,"activityVersion",1))));}
    private String create(State state,String alias) throws Exception {var response=state.send("POST","/students",draft(alias),null,true);assertEquals(201,response.statusCode());return (String)body(response).get("id");}
    private Map<?,?> body(HttpResponse<String> response){return json.readValue(response.body(),Map.class);}
    private void code(int status,String code,HttpResponse<String> response){assertEquals(status,response.statusCode());assertEquals(code,body(response).get("code"));assertEquals("no-store",response.headers().firstValue("Cache-Control").orElseThrow());}
    private long count(String table) throws Exception {return scalar("SELECT count(*) FROM "+table);}
    private long scalar(String query) throws Exception {try(var c=database.getConnection();var s=c.createStatement();var r=s.executeQuery(query)){assertTrue(r.next());return r.getLong(1);}}
    private void execute(String query) throws Exception {try(var c=database.getConnection();var s=c.createStatement()){s.execute(query);}}
    private java.time.Instant lastSeen(String hash) throws Exception {
        try(var c=database.getConnection();var s=c.createStatement();var r=s.executeQuery("SELECT last_seen_at FROM browser_session WHERE credential_hash='"+hash+"'")){
            assertTrue(r.next());return r.getTimestamp(1).toInstant();
        }
    }
    private Map<String,String> fingerprints() throws Exception {
        var result=new TreeMap<String,String>();for(String table:List.of("student_profile","activity_version","learning_plan","plan_revision","plan_entry")){
            try(var c=database.getConnection();var s=c.createStatement();var r=s.executeQuery("SELECT md5(COALESCE(string_agg(to_jsonb(t)::text,'' ORDER BY to_jsonb(t)::text),'')) FROM "+table+" t")){assertTrue(r.next());result.put(table,r.getString(1));}}
        return result;
    }
    private State login(String username) throws Exception {var state=new State();state.csrf=(String)body(state.send("GET","/auth/csrf",null,null,false)).get("token");
        assertEquals(200,state.send("POST","/auth/login",json.writeValueAsString(Map.of("username",username,"password",password)),null,true).statusCode());
        state.csrf=(String)body(state.send("GET","/auth/csrf",null,null,false)).get("token");return state;}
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

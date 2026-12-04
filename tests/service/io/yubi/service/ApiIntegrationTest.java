package io.yubi.service;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.*;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import org.junit.jupiter.api.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;

class ApiIntegrationTest {
  static ServletWebServerApplicationContext application;static HttpClient client;static ObjectMapper mapper;static String base;
  @BeforeAll static void start() throws Exception {
    Path root=Path.of("").toAbsolutePath();while(root!=null&&!Files.isDirectory(root.resolve("docs/evidence/sample")))root=root.getParent();assertNotNull(root);
    application=(ServletWebServerApplicationContext)SpringApplication.run(Application.class,"--server.port=0","--server.address=127.0.0.1","--yubi.input="+root.resolve("docs/evidence/sample"),"--spring.main.banner-mode=off");
    base="http://127.0.0.1:"+application.getWebServer().getPort();client=HttpClient.newHttpClient();mapper=application.getBean(ObjectMapper.class);
  }
  @AfterAll static void stop(){if(application!=null)application.close();}
  static HttpResponse<String> post(String endpoint,String body) throws Exception {return client.send(HttpRequest.newBuilder(URI.create(base+endpoint)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());}
  static HttpResponse<String> get(String endpoint) throws Exception {return client.send(HttpRequest.newBuilder(URI.create(base+endpoint)).GET().build(),HttpResponse.BodyHandlers.ofString());}
  @Test void livePoliciesAndCertificatesAreCoherent() throws Exception {
    assertEquals("UP",mapper.readTree(get("/health").body()).get("status").asText());
    var bonds=mapper.readTree(get("/bonds").body());assertTrue(bonds.isArray()&&bonds.size()>0);
    var first=post("/valuations","{\"id\":\"B00002\",\"alpha\":0.1}");var second=post("/what-if","{\"id\":\"B00002\",\"alpha\":0.05}");assertEquals(200,first.statusCode());assertEquals(200,second.statusCode());
    var a=mapper.readTree(first.body());var b=mapper.readTree(second.body());assertEquals("VALUED",a.get("status").asText());assertEquals("VALUED",b.get("status").asText());
    assertTrue(b.get("lower").asDouble()<=a.get("lower").asDouble());assertTrue(b.get("upper").asDouble()>=a.get("upper").asDouble());
    assertTrue(b.get("yieldLower").asDouble()<=b.get("yield").asDouble());assertTrue(b.get("yieldUpper").asDouble()>=b.get("yield").asDouble());
    var stored=mapper.readTree(get("/valuations/B00002").body());var cert=mapper.readTree(get("/certificates/B00002").body());assertEquals(b.get("certificate"),stored.get("certificate"));assertEquals(b.get("certificate").asText(),cert.get("sha256").asText());assertEquals(.05,cert.get("policy").get("alpha").asDouble());assertEquals("B00002",cert.get("contract").get("id").asText());
    var certA=mapper.readTree(get("/certificates/hash/"+a.get("certificate").asText()).body());assertEquals(.1,certA.get("policy").get("alpha").asDouble());
    var certB=mapper.readTree(get("/certificates/hash/"+b.get("certificate").asText()).body());assertEquals(.05,certB.get("policy").get("alpha").asDouble());
  }
  @Test void unavailableEstimatesAndInvalidRequestsAreExplicit() throws Exception {
    var abstain=mapper.readTree(post("/valuations","{\"id\":\"B00000\"}").body());assertEquals("ABSTAIN",abstain.get("status").asText());assertTrue(abstain.get("point").isNull());assertTrue(abstain.get("yieldLower").isNull());
    assertEquals(400,post("/what-if","{}").statusCode());assertEquals(400,post("/what-if","{\"id\":\"B00002\",\"alpha\":1.5}").statusCode());assertEquals(404,get("/valuations/UNKNOWN").statusCode());
  }
  @Test void serviceCannotAccessSyntheticTruth(){noClasses().that().resideInAPackage("io.yubi.service..").should().dependOnClassesThat().resideInAnyPackage("io.yubi.eval..","io.yubi.simulation..").check(new ClassFileImporter().importPackages("io.yubi.service"));}
}

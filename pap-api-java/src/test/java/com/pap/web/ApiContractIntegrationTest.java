package com.pap.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Verifies the HTTP contract the React UI relies on (shared with the .NET implementation). */
@SpringBootTest
@AutoConfigureMockMvc
class ApiContractIntegrationTest {

    @TempDir
    static Path dataFolder;

    @DynamicPropertySource
    static void dataStore(DynamicPropertyRegistry registry) {
        registry.add("pap.data-store.folder", () -> dataFolder.toString());
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    private String token;

    @BeforeEach
    void signIn() throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.userType").value("local"))
                .andExpect(jsonPath("$.currentDomainId").value("00000000-0000-0000-0000-000000000001"))
                .andReturn().getResponse().getContentAsString();
        token = mapper.readTree(body).get("accessToken").asText();
    }

    @Test
    void rejectsMissingTokenWithBearerChallenge() throws Exception {
        mvc.perform(get("/api/domains"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(content().string(""));
        mvc.perform(get("/api/domains").header("Authorization", "Bearer not.a.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer error=\"invalid_token\""));
    }

    @Test
    void rejectsWrongPasswordAsForbiddenProblem() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://httpstatuses.com/403"))
                .andExpect(jsonPath("$.title").value("Invalid username or password."));
    }

    @Test
    void reportsMissingRequiredFieldsLikeModelValidation() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"admin\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("One or more validation errors occurred."))
                .andExpect(jsonPath("$.errors.Password[0]").value("The Password field is required."))
                .andExpect(jsonPath("$.traceId").exists());
    }

    @Test
    void createsDomainWithLocationAndValidatesInput() throws Exception {
        mvc.perform(post("/api/domains").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Contract Test\",\"description\":\"d\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("http://localhost/api/domains/")))
                .andExpect(jsonPath("$.status").value("active"));

        mvc.perform(post("/api/domains").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\",\"status\":\"weird\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors['Request.Name'][0]").value("'Request Name' must not be empty."))
                .andExpect(jsonPath("$.errors['Request.Status'][0]").value("The specified condition was not met for 'Request Status'."));
    }

    @Test
    void returnsNotFoundForNonGuidIds() throws Exception {
        mvc.perform(get("/api/domains/not-a-guid").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    private static final String RULE_ALG = "urn:oasis:names:tc:xacml:3.0:rule-combining-algorithm:deny-overrides";
    private static final String POLICY_ALG = "urn:oasis:names:tc:xacml:3.0:policy-combining-algorithm:deny-overrides";
    private static final String STRING = "http://www.w3.org/2001/XMLSchema#string";
    private static final String SUBJECT = "urn:oasis:names:tc:xacml:1.0:subject-category:access-subject";
    private static final String STRING_EQUAL = "urn:oasis:names:tc:xacml:1.0:function:string-equal";

    /** A policy permitting subjects whose "role" is {@code role}. */
    private static String policyBody(String name, String policyId, String version, String role) {
        return """
                {"name":"%s","description":"desc <&>","document":{"kind":"Policy","policy":{
                 "policyId":"%s","version":"%s","ruleCombiningAlgId":"%s",
                 "rules":[{"ruleId":"r1","effect":"Permit","target":{"anyOf":[{"allOf":[{"matches":[{"matchId":"%s",
                   "value":{"dataType":"%s","value":"%s"},
                   "designator":{"category":"%s","attributeId":"role","dataType":"%s"}}]}]}]}}]}}}
                """.formatted(name, policyId, version, RULE_ALG, STRING_EQUAL, STRING, role, SUBJECT, STRING);
    }

    @Test
    void storesXacmlPolicyExportsItAndRunsTestCase() throws Exception {
        JsonNode created = json(mvc.perform(post("/api/policies").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(policyBody("Admins", "urn:test:admins", "1.0", "admin")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.document.kind").value("Policy"))
                .andExpect(jsonPath("$.document.policy.policyId").value("urn:test:admins"))
                .andExpect(jsonPath("$.document.policy.rules[0].effect").value("Permit"))
                .andReturn().getResponse().getContentAsString());
        String policyId = created.get("id").asText();

        mvc.perform(get("/api/policies/" + policyId + "/export/json").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=Admins.json; filename*=UTF-8''Admins.json"))
                .andExpect(content().string(containsString("\"kind\" : \"policy\"")));
        mvc.perform(get("/api/policies/" + policyId + "/export/xml").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<Policy xmlns=\"urn:oasis:names:tc:xacml:3.0:core:schema:wd-17\"")))
                .andExpect(content().string(containsString("PolicyId=\"urn:test:admins\"")));
        mvc.perform(get("/api/policies/" + policyId + "/export/md").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().string(startsWith("# Admins")));

        JsonNode testCase = json(mvc.perform(post("/api/test-cases").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"T\",\"description\":\"\",\"policyId\":\"" + policyId + "\",\"inputData\":\"{}\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        String run = "/api/test-cases/" + testCase.get("id").asText() + "/run";

        mvc.perform(post(run).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inputData\":\"{\\\"subject\\\":{\\\"role\\\":\\\"admin\\\"}}\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decision").value("Permit"))
                .andExpect(jsonPath("$.matchedPolicies[0]").value("Admins"))
                .andExpect(jsonPath("$.statusCode").value("urn:oasis:names:tc:xacml:1.0:status:ok"))
                .andExpect(jsonPath("$.requestFormat").value("Simple JSON"))
                .andExpect(jsonPath("$.responseXml").value(containsString("<Decision>Permit</Decision>")));

        mvc.perform(post(run).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inputData\":\"not json\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decision").value("Indeterminate"))
                .andExpect(jsonPath("$.statusCode").value("urn:oasis:names:tc:xacml:1.0:status:syntax-error"));

        mvc.perform(get("/api/test-cases").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id=='" + testCase.get("id").asText() + "')].result.decision").value("Indeterminate"));
    }

    @Test
    void refusesInvalidXacmlAndDuplicateIdAndVersion() throws Exception {
        mvc.perform(post("/api/policies").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Broken\",\"document\":{\"kind\":\"Policy\",\"policy\":{\"policyId\":\"\",\"ruleCombiningAlgId\":\"x\"}}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("The policy is not valid XACML 3.0."))
                .andExpect(jsonPath("$.issues[0].isError").value(true))
                .andExpect(jsonPath("$.issues[0].message").exists());

        mvc.perform(post("/api/policies").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(policyBody("Dup A", "urn:test:dup", "1.0", "a")))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/policies").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(policyBody("Dup B", "urn:test:dup", "1.0", "b")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Another policy already has this id and version."));
        mvc.perform(post("/api/policies").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(policyBody("Dup B", "urn:test:dup", "1.1", "b")))
                .andExpect(status().isCreated());
    }

    @Test
    void importsXmlAndRefusesASecondCopyUnlessReplacing() throws Exception {
        String xml = """
                <?xml version="1.0" encoding="utf-8"?>
                <Policy xmlns="urn:oasis:names:tc:xacml:3.0:core:schema:wd-17" PolicyId="urn:test:imported" Version="2.0"
                        RuleCombiningAlgId="%s">
                  <Description>Imported from XML</Description>
                  <Target />
                  <Rule RuleId="deny-all" Effect="Deny" />
                </Policy>
                """.formatted(RULE_ALG);
        String body = mapper.writeValueAsString(java.util.Map.of("content", xml));
        mvc.perform(post("/api/policies/import").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replaced").value(false))
                .andExpect(jsonPath("$.policy.name").value("Imported from XML"))
                .andExpect(jsonPath("$.policy.document.policy.version").value("2.0"));
        mvc.perform(post("/api/policies/import").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("A document with the same id and version already exists. Choose to replace it, or change the version."));
        mvc.perform(post("/api/policies/import").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(java.util.Map.of("content", xml, "name", "Renamed", "replace", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replaced").value(true))
                .andExpect(jsonPath("$.policy.name").value("Renamed"));

        mvc.perform(post("/api/policies/import").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"<Policy\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.content[0]").exists());
    }

    @Test
    void keepsSharedLibraryUsageAndRefusesDeletingWhatIsUsed() throws Exception {
        JsonNode value = json(mvc.perform(post("/api/shared-components").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"Value\",\"name\":\"Manager\",\"value\":{\"dataType\":\"" + STRING + "\",\"value\":\"manager\"}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("Value"))
                .andReturn().getResponse().getContentAsString());
        String valueId = value.get("id").asText();

        mvc.perform(post("/api/shared-components").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"Match","name":"Is manager","match":{"matchId":"%s",
                                 "value":{"sharedComponentId":"%s"},
                                 "designator":{"category":"%s","attributeId":"role","dataType":"%s"}}}
                                """.formatted(STRING_EQUAL, valueId, SUBJECT, STRING)))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/shared-components?kind=Match").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kind").value("Match"));
        mvc.perform(delete("/api/shared-components/" + valueId).header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Another shared item uses this one. Change that item first."));

        JsonNode rule = json(mvc.perform(post("/api/shared-rules").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Deny all\",\"category\":\"General\",\"rule\":{\"effect\":\"Deny\"}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.effect").value("Deny"))
                .andReturn().getResponse().getContentAsString());
        String ruleId = rule.get("id").asText();
        mvc.perform(get("/api/shared-rules/" + ruleId).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.rule.ruleId").value(ruleId));

        String usingPolicy = """
                {"name":"Uses shared","document":{"kind":"Policy","policy":{"policyId":"urn:test:uses-shared",
                 "ruleCombiningAlgId":"%s","rules":[{"ruleId":"x","sharedRuleId":"%s"}]}}}
                """.formatted(RULE_ALG, ruleId);
        String policyId = json(mvc.perform(post("/api/policies").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(usingPolicy))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();
        mvc.perform(get("/api/shared-rules/" + ruleId).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.usedByPolicies[0]").value(policyId));

        String set = """
                {"name":"Set","document":{"kind":"PolicySet","policySet":{"policySetId":"urn:test:set",
                 "policyCombiningAlgId":"%s","children":[{"kind":"PolicyIdReference","reference":{"id":"urn:test:uses-shared"}}]}}}
                """.formatted(POLICY_ALG);
        mvc.perform(post("/api/policies").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(set))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.document.kind").value("PolicySet"));
        mvc.perform(delete("/api/policies/" + policyId).header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("A policy set refers to this policy. Remove the reference before deleting it."));
    }

    @Test
    void upgradesPoliciesStoredInThePreXacmlFormat() throws Exception {
        Path file = dataFolder.resolve("policies.json");
        com.fasterxml.jackson.databind.node.ArrayNode all = Files.exists(file)
                ? (com.fasterxml.jackson.databind.node.ArrayNode) mapper.readTree(file.toFile())
                : mapper.createArrayNode();
        String id = "6f1c0b2e-5d43-4a8e-9a57-0d7c1f0e9b11";
        all.add(mapper.readTree("""
                {"id":"%s","domainId":"00000000-0000-0000-0000-000000000001","name":"Legacy","description":"Old format",
                 "policyDefinition":{"ruleCombiningAlgorithm":"permitOverrides",
                  "rules":[{"ruleId":"r1","effect":"permit","target":{"subjects":[{"attributeId":"role","matchFunction":"equals","value":"admin"}]}}]}}
                """.formatted(id)));
        mapper.writeValue(file.toFile(), all);

        mvc.perform(get("/api/policies/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.document.kind").value("Policy"))
                .andExpect(jsonPath("$.document.policy.rules[0].ruleId").value("r1"))
                .andExpect(jsonPath("$.document.policy.rules[0].effect").value("Permit"))
                .andExpect(jsonPath("$.policyDefinition").doesNotExist());
    }

    @Test
    void storesRolePermissionsAndServesTheCatalog() throws Exception {
        mvc.perform(post("/api/roles").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Tester\",\"description\":\"\",\"permissions\":[\"test_policies\",\" \",\"test_policies\",\"manage_scenarios\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions.length()").value(2))
                .andExpect(jsonPath("$.permissions[1]").value("manage_scenarios"));

        mvc.perform(get("/api/xacml/catalog").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.functions[?(@.id=='" + STRING_EQUAL + "')].isPredicate").value(true))
                .andExpect(jsonPath("$.ruleCombiningAlgorithms[0].id").exists())
                .andExpect(jsonPath("$.dataTypes[0].id").value(STRING));
    }

    @Test
    void keepsSettingsPerUser() throws Exception {
        mvc.perform(get("/api/settings").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.theme").exists());
        mvc.perform(put("/api/settings").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"theme\":\"dark\",\"colorScheme\":\"green\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.theme").value("dark"));
    }

    private JsonNode json(String body) throws Exception {
        return mapper.readTree(body);
    }
}

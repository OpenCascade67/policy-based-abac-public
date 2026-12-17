package com.abac.xacml;

import com.abac.xacml.json.XacmlJson;
import com.abac.xacml.legacy.LegacyXacml;
import com.abac.xacml.model.SharedComponentKind;
import com.abac.xacml.model.XacmlAllOf;
import com.abac.xacml.model.XacmlAnyOf;
import com.abac.xacml.model.XacmlAttributeValue;
import com.abac.xacml.model.XacmlDesignator;
import com.abac.xacml.model.XacmlDocument;
import com.abac.xacml.model.XacmlDocumentKind;
import com.abac.xacml.model.XacmlExpression;
import com.abac.xacml.model.XacmlIdReference;
import com.abac.xacml.model.XacmlMatch;
import com.abac.xacml.model.XacmlPolicy;
import com.abac.xacml.model.XacmlPolicySet;
import com.abac.xacml.model.XacmlPolicySetChild;
import com.abac.xacml.model.XacmlResultAssignment;
import com.abac.xacml.model.XacmlResultNote;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The XACML 3.0 engine: XML reading and writing, validation, functions, combining and requests. */
class XacmlEngineTest {

    private static final String NS = "urn:oasis:names:tc:xacml:3.0:core:schema:wd-17";
    private static final String F1 = "urn:oasis:names:tc:xacml:1.0:function:";
    private static final String F2 = "urn:oasis:names:tc:xacml:2.0:function:";
    private static final String F3 = "urn:oasis:names:tc:xacml:3.0:function:";
    private static final String STR = "http://www.w3.org/2001/XMLSchema#string";
    private static final String INT = "http://www.w3.org/2001/XMLSchema#integer";
    private static final String SUBJECT = "urn:oasis:names:tc:xacml:1.0:subject-category:access-subject";
    private static final String ACTION = "urn:oasis:names:tc:xacml:3.0:attribute-category:action";
    private static final String RESOURCE = "urn:oasis:names:tc:xacml:3.0:attribute-category:resource";
    private static final String RULE_DENY_OVERRIDES = "urn:oasis:names:tc:xacml:3.0:rule-combining-algorithm:deny-overrides";
    private static final String RULE_PERMIT_OVERRIDES = "urn:oasis:names:tc:xacml:3.0:rule-combining-algorithm:permit-overrides";

    /** Fills the {NS}, {F1}, … placeholders. */
    private static String x(String text) {
        return text.replace("{NS}", NS).replace("{F1}", F1).replace("{F2}", F2).replace("{F3}", F3)
                .replace("{STR}", STR).replace("{INT}", INT).replace("{SUBJECT}", SUBJECT).replace("{ACTION}", ACTION)
                .replace("{RESOURCE}", RESOURCE).replace("{RDO}", RULE_DENY_OVERRIDES);
    }

    /** Every construct the model supports, so a round trip covers all of the writer and the reader. */
    private static final String FULL_POLICY_SET = x("""
            <?xml version="1.0" encoding="UTF-8"?>
            <PolicySet xmlns="{NS}" PolicySetId="urn:example:set" Version="2.1"
                       PolicyCombiningAlgId="urn:oasis:names:tc:xacml:1.0:policy-combining-algorithm:first-applicable">
              <Description>Example set</Description>
              <Target>
                <AnyOf>
                  <AllOf>
                    <Match MatchId="{F1}string-equal">
                      <AttributeValue DataType="{STR}">records</AttributeValue>
                      <AttributeDesignator Category="{RESOURCE}" AttributeId="type" DataType="{STR}" MustBePresent="false"/>
                    </Match>
                  </AllOf>
                </AnyOf>
              </Target>
              <Policy PolicyId="urn:example:inline" Version="1.0" RuleCombiningAlgId="{RDO}">
                <Target/>
                <VariableDefinition VariableId="isAdult">
                  <Apply FunctionId="{F1}integer-greater-than-or-equal">
                    <Apply FunctionId="{F1}integer-one-and-only">
                      <AttributeDesignator Category="{SUBJECT}" AttributeId="age" DataType="{INT}" Issuer="hr" MustBePresent="true"/>
                    </Apply>
                    <AttributeValue DataType="{INT}">18</AttributeValue>
                  </Apply>
                </VariableDefinition>
                <Rule RuleId="adults" Effect="Permit">
                  <Description>Adults may read</Description>
                  <Condition>
                    <Apply FunctionId="{F1}and">
                      <VariableReference VariableId="isAdult"/>
                      <Apply FunctionId="{F3}any-of">
                        <Function FunctionId="{F1}string-equal"/>
                        <AttributeValue DataType="{STR}">read</AttributeValue>
                        <AttributeDesignator Category="{ACTION}" AttributeId="action-id" DataType="{STR}" MustBePresent="false"/>
                      </Apply>
                    </Apply>
                  </Condition>
                  <ObligationExpressions>
                    <ObligationExpression ObligationId="log" FulfillOn="Permit">
                      <AttributeAssignmentExpression AttributeId="who" Category="{SUBJECT}" Issuer="pap">
                        <AttributeDesignator Category="{SUBJECT}" AttributeId="name" DataType="{STR}" MustBePresent="false"/>
                      </AttributeAssignmentExpression>
                    </ObligationExpression>
                  </ObligationExpressions>
                  <AdviceExpressions>
                    <AdviceExpression AdviceId="hint" AppliesTo="Permit"/>
                  </AdviceExpressions>
                </Rule>
              </Policy>
              <PolicyIdReference Version="1.*">urn:example:other</PolicyIdReference>
              <PolicySetIdReference EarliestVersion="1.0" LatestVersion="2.+">urn:example:nested</PolicySetIdReference>
              <ObligationExpressions>
                <ObligationExpression ObligationId="audit" FulfillOn="Deny"/>
              </ObligationExpressions>
            </PolicySet>
            """.replaceFirst("^<\\?xml[^>]*>\\n", ""));

    @Test
    void writesBackWhatItReads() {
        XacmlXml.ReadResult first = XacmlXml.read(FULL_POLICY_SET);
        String written = XacmlXml.write(first.document());
        XacmlXml.ReadResult second = XacmlXml.read(written);

        assertThat(first.warnings()).isEmpty();
        assertThat(json(second.document())).isEqualTo(json(first.document()));
        assertThat(written).startsWith("<?xml version=\"1.0\" encoding=\"utf-8\"?>");
        assertThat(written).contains("<PolicySetIdReference EarliestVersion=\"1.0\" LatestVersion=\"2.+\">urn:example:nested</PolicySetIdReference>");
        assertThat(written).contains("  <Description>Example set</Description>\n");
        assertThat(XacmlValidator.validate(second.document())).noneMatch(XacmlIssue::isError);
    }

    @Test
    void reportsUnreadableAndUnsupportedXmlWithLineNumbers() {
        assertThatThrownBy(() -> XacmlXml.read(x("""
                <Policy xmlns="{NS}" PolicyId="p" Version="1.0" RuleCombiningAlgId="{RDO}">
                  <Target/>
                  <Rule Effect="Maybe">
                    <Condition><AttributeSelector/></Condition>
                  </Rule>
                </Policy>
                """)))
                .isInstanceOfSatisfying(XacmlXml.XacmlFormatException.class, error -> {
                    assertThat(error.errors()).anyMatch(e -> e.startsWith("Line 3:") && e.contains("RuleId"));
                    assertThat(error.errors()).anyMatch(e -> e.contains("Permit or Deny"));
                    assertThat(error.errors()).anyMatch(e -> e.contains("AttributeSelector"));
                });
        assertThatThrownBy(() -> XacmlXml.read("<Policy xmlns=\"urn:oasis:names:tc:xacml:2.0:policy:schema:os\"/>"))
                .hasMessageContaining("XACML 2.0");
        assertThatThrownBy(() -> XacmlXml.read("<!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><Policy/>"))
                .isInstanceOf(XacmlXml.XacmlFormatException.class);
    }

    @Test
    void validatorReportsTypeAndReferenceErrors() {
        XacmlDocument document = XacmlXml.read(x("""
                <Policy xmlns="{NS}" PolicyId="p" Version="1.0" RuleCombiningAlgId="urn:example:unknown">
                  <Target>
                    <AnyOf><AllOf>
                      <Match MatchId="{F1}integer-equal">
                        <AttributeValue DataType="{STR}">x</AttributeValue>
                        <AttributeDesignator Category="{SUBJECT}" AttributeId="a" DataType="{INT}" MustBePresent="false"/>
                      </Match>
                    </AllOf></AnyOf>
                  </Target>
                  <Rule RuleId="r" Effect="Permit">
                    <Condition>
                      <Apply FunctionId="{F1}integer-add">
                        <AttributeValue DataType="{INT}">one</AttributeValue>
                        <VariableReference VariableId="missing"/>
                      </Apply>
                    </Condition>
                  </Rule>
                </Policy>
                """)).document();

        List<String> errors = XacmlValidator.validate(document).stream().filter(XacmlIssue::isError).map(XacmlIssue::message).toList();

        assertThat(errors).anyMatch(e -> e.contains("not a rule-combining algorithm"));
        assertThat(errors).anyMatch(e -> e.contains("integer-equal compares a integer value, but the value is a string"));
        assertThat(errors).anyMatch(e -> e.contains("'one' is not a valid integer"));
        assertThat(errors).anyMatch(e -> e.contains("Variable 'missing' is not defined"));
        assertThat(errors).anyMatch(e -> e.contains("must produce a single boolean, not a integer"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "<Apply FunctionId=\"{F1}integer-equal\"><Apply FunctionId=\"{F1}integer-add\"><AttributeValue DataType=\"{INT}\">2</AttributeValue><AttributeValue DataType=\"{INT}\">3</AttributeValue><AttributeValue DataType=\"{INT}\">4</AttributeValue></Apply><AttributeValue DataType=\"{INT}\">9</AttributeValue></Apply>",
            "<Apply FunctionId=\"{F1}string-equal\"><Apply FunctionId=\"{F2}string-concatenate\"><AttributeValue DataType=\"{STR}\">ab</AttributeValue><AttributeValue DataType=\"{STR}\">cd</AttributeValue></Apply><AttributeValue DataType=\"{STR}\">abcd</AttributeValue></Apply>",
            "<Apply FunctionId=\"{F1}dateTime-equal\"><Apply FunctionId=\"{F3}dateTime-add-yearMonthDuration\"><AttributeValue DataType=\"http://www.w3.org/2001/XMLSchema#dateTime\">2026-01-31T10:00:00Z</AttributeValue><AttributeValue DataType=\"http://www.w3.org/2001/XMLSchema#yearMonthDuration\">P1M</AttributeValue></Apply><AttributeValue DataType=\"http://www.w3.org/2001/XMLSchema#dateTime\">2026-02-28T10:00:00Z</AttributeValue></Apply>",
            "<Apply FunctionId=\"{F2}time-in-range\"><AttributeValue DataType=\"http://www.w3.org/2001/XMLSchema#time\">23:30:00Z</AttributeValue><AttributeValue DataType=\"http://www.w3.org/2001/XMLSchema#time\">22:00:00Z</AttributeValue><AttributeValue DataType=\"http://www.w3.org/2001/XMLSchema#time\">06:00:00Z</AttributeValue></Apply>",
            "<Apply FunctionId=\"{F1}n-of\"><AttributeValue DataType=\"{INT}\">2</AttributeValue><AttributeValue DataType=\"http://www.w3.org/2001/XMLSchema#boolean\">true</AttributeValue><AttributeValue DataType=\"http://www.w3.org/2001/XMLSchema#boolean\">false</AttributeValue><AttributeValue DataType=\"http://www.w3.org/2001/XMLSchema#boolean\">true</AttributeValue></Apply>",
            "<Apply FunctionId=\"{F1}x500Name-match\"><AttributeValue DataType=\"urn:oasis:names:tc:xacml:1.0:data-type:x500Name\">O=Medico Corp, C=US</AttributeValue><AttributeValue DataType=\"urn:oasis:names:tc:xacml:1.0:data-type:x500Name\">cn=John Smith,o=Medico Corp,c=US</AttributeValue></Apply>",
            "<Apply FunctionId=\"{F1}rfc822Name-match\"><AttributeValue DataType=\"{STR}\">.example.com</AttributeValue><AttributeValue DataType=\"urn:oasis:names:tc:xacml:1.0:data-type:rfc822Name\">Anne@Mail.Example.COM</AttributeValue></Apply>",
            "<Apply FunctionId=\"{F1}string-regexp-match\"><AttributeValue DataType=\"{STR}\">^ab+c$</AttributeValue><AttributeValue DataType=\"{STR}\">abbbc</AttributeValue></Apply>",
            "<Apply FunctionId=\"{F1}all-of-any\"><Function FunctionId=\"{F1}integer-less-than\"/><Apply FunctionId=\"{F1}integer-bag\"><AttributeValue DataType=\"{INT}\">1</AttributeValue><AttributeValue DataType=\"{INT}\">2</AttributeValue></Apply><Apply FunctionId=\"{F1}integer-bag\"><AttributeValue DataType=\"{INT}\">0</AttributeValue><AttributeValue DataType=\"{INT}\">3</AttributeValue></Apply></Apply>",
            "<Apply FunctionId=\"{F1}integer-set-equals\"><Apply FunctionId=\"{F3}map\"><Function FunctionId=\"{F1}integer-abs\"/><Apply FunctionId=\"{F1}integer-bag\"><AttributeValue DataType=\"{INT}\">-1</AttributeValue><AttributeValue DataType=\"{INT}\">2</AttributeValue></Apply></Apply><Apply FunctionId=\"{F1}integer-bag\"><AttributeValue DataType=\"{INT}\">2</AttributeValue><AttributeValue DataType=\"{INT}\">1</AttributeValue></Apply></Apply>",
            "<Apply FunctionId=\"{F3}string-starts-with\"><AttributeValue DataType=\"{STR}\">doc-</AttributeValue><Apply FunctionId=\"{F3}string-substring\"><AttributeValue DataType=\"{STR}\">xxdoc-42</AttributeValue><AttributeValue DataType=\"{INT}\">2</AttributeValue><AttributeValue DataType=\"{INT}\">-1</AttributeValue></Apply></Apply>",
            "<Apply FunctionId=\"{F1}double-equal\"><Apply FunctionId=\"{F1}round\"><AttributeValue DataType=\"http://www.w3.org/2001/XMLSchema#double\">2.5</AttributeValue></Apply><AttributeValue DataType=\"http://www.w3.org/2001/XMLSchema#double\">2</AttributeValue></Apply>",
            "<Apply FunctionId=\"{F1}dayTimeDuration-equal\"><AttributeValue DataType=\"http://www.w3.org/2001/XMLSchema#dayTimeDuration\">P1DT2H</AttributeValue><AttributeValue DataType=\"http://www.w3.org/2001/XMLSchema#dayTimeDuration\">PT26H</AttributeValue></Apply>",
            "<Apply FunctionId=\"{F2}ipAddress-regexp-match\"><AttributeValue DataType=\"{STR}\">^10\\.</AttributeValue><AttributeValue DataType=\"urn:oasis:names:tc:xacml:2.0:data-type:ipAddress\">10.1.2.3/8:80</AttributeValue></Apply>",
    })
    void functionsEvaluateAsTheSpecificationDefines(String condition) {
        String policy = x("""
                <Policy xmlns="{NS}" PolicyId="p" Version="1.0" RuleCombiningAlgId="{RDO}">
                  <Target/>
                  <Rule RuleId="r" Effect="Permit"><Condition>%s</Condition></Rule>
                </Policy>
                """).formatted(x(condition));
        XacmlDocument document = XacmlXml.read(policy).document();

        assertThat(XacmlValidator.validate(document)).noneMatch(XacmlIssue::isError);
        assertThat(evaluate(List.of(document), "{}").decision()).isEqualTo(XacmlDecision.PERMIT);
    }

    @Test
    void missingAttributeThatMustBePresentIsIndeterminateWithItsStatus() {
        XacmlDocument set = XacmlXml.read(FULL_POLICY_SET).document();
        XacmlDocument other = policy("urn:example:other", "1.4", RULE_PERMIT_OVERRIDES, "<Rule RuleId=\"r\" Effect=\"Deny\"/>");
        XacmlPolicySet nestedSet = new XacmlPolicySet();
        nestedSet.setPolicySetId("urn:example:nested");
        nestedSet.setVersion("2.0");
        nestedSet.setPolicyCombiningAlgId("urn:oasis:names:tc:xacml:3.0:policy-combining-algorithm:deny-overrides");

        XacmlDecisionResult result = evaluate(List.of(set), "{ \"resource\": { \"type\": \"records\" }, \"action\": { \"action-id\": \"read\" } }",
                other, XacmlDocument.of(nestedSet));

        assertThat(result.decision()).isEqualTo(XacmlDecision.INDETERMINATE);
        assertThat(result.statusCode()).isEqualTo("urn:oasis:names:tc:xacml:1.0:status:missing-attribute");
        assertThat(result.statusMessage()).contains("'age'");
    }

    @Test
    void evaluatesVariablesObligationsAdviceAndVersionMatchedReferences() {
        XacmlDocument set = XacmlXml.read(FULL_POLICY_SET).document();
        XacmlDocument other = policy("urn:example:other", "1.4", RULE_PERMIT_OVERRIDES, "<Rule RuleId=\"r\" Effect=\"Deny\"/>");
        String request = x("""
                <Request xmlns="{NS}" ReturnPolicyIdList="true" CombinedDecision="false">
                  <Attributes Category="{SUBJECT}">
                    <Attribute AttributeId="age" Issuer="hr" IncludeInResult="false"><AttributeValue DataType="{INT}">30</AttributeValue></Attribute>
                    <Attribute AttributeId="name" IncludeInResult="false"><AttributeValue DataType="{STR}">Ana</AttributeValue></Attribute>
                  </Attributes>
                  <Attributes Category="{ACTION}">
                    <Attribute AttributeId="action-id" IncludeInResult="false"><AttributeValue DataType="{STR}">read</AttributeValue></Attribute>
                  </Attributes>
                  <Attributes Category="{RESOURCE}">
                    <Attribute AttributeId="type" IncludeInResult="false"><AttributeValue DataType="{STR}">records</AttributeValue></Attribute>
                  </Attributes>
                </Request>
                """);

        XacmlDecisionResult permit = evaluate(List.of(set), request, other);
        assertThat(permit.decision()).isEqualTo(XacmlDecision.PERMIT);
        assertThat(permit.decidingPolicies()).extracting(XacmlPolicyIdentifier::id).containsExactly("urn:example:inline", "urn:example:set");
        assertThat(permit.obligations()).hasSize(1);
        XacmlResultNote log = permit.obligations().get(0);
        assertThat(log.getId()).isEqualTo("log");
        assertThat(log.getAssignments().get(0).getAttributeId()).isEqualTo("who");
        assertThat(log.getAssignments().get(0).getValue()).isEqualTo("Ana");
        assertThat(permit.advice()).extracting(XacmlResultNote::getId).containsExactly("hint");

        // A wrong issuer leaves the bag empty; the inline policy is then Indeterminate, so first-applicable stops there.
        XacmlDecisionResult denied = evaluate(List.of(set), request.replace("Issuer=\"hr\"", "Issuer=\"other\""), other);
        assertThat(denied.decision()).isEqualTo(XacmlDecision.INDETERMINATE);

        // The reference skips a policy whose version does not match 1.*.
        XacmlDocument tooNew = policy("urn:example:other", "2.0", RULE_PERMIT_OVERRIDES, "<Rule RuleId=\"r\" Effect=\"Deny\"/>");
        XacmlDecisionResult minor = evaluate(List.of(set), request.replace(">read<", ">write<"), other, tooNew);
        assertThat(minor.decision()).isEqualTo(XacmlDecision.DENY);
        assertThat(minor.obligations()).extracting(XacmlResultNote::getId).containsExactly("audit");
    }

    @Test
    void aCircularReferenceIsIndeterminate() {
        XacmlPolicySet loopSet = new XacmlPolicySet();
        loopSet.setPolicySetId("loop");
        loopSet.setPolicyCombiningAlgId("urn:oasis:names:tc:xacml:3.0:policy-combining-algorithm:deny-overrides");
        loopSet.getChildren().add(XacmlPolicySetChild.reference(new XacmlIdReference("loop"), true));
        XacmlDocument loop = XacmlDocument.of(loopSet);

        XacmlDecisionResult result = evaluate(List.of(loop), "{}", loop);

        assertThat(result.decision()).isEqualTo(XacmlDecision.INDETERMINATE);
        assertThat(result.statusMessage()).contains("Circular");
    }

    @ParameterizedTest
    @CsvSource({
            "urn:oasis:names:tc:xacml:3.0:policy-combining-algorithm:deny-overrides, DENY",
            "urn:oasis:names:tc:xacml:3.0:policy-combining-algorithm:permit-overrides, PERMIT",
            "urn:oasis:names:tc:xacml:1.0:policy-combining-algorithm:first-applicable, PERMIT",
            "urn:oasis:names:tc:xacml:1.0:policy-combining-algorithm:only-one-applicable, INDETERMINATE",
            "urn:oasis:names:tc:xacml:3.0:policy-combining-algorithm:deny-unless-permit, PERMIT",
            "urn:oasis:names:tc:xacml:3.0:policy-combining-algorithm:permit-unless-deny, DENY",
    })
    void combinesPoliciesWithEachAlgorithm(String algorithm, XacmlDecision expected) {
        XacmlDocument permit = policy("permit", "1.0", RULE_PERMIT_OVERRIDES, "<Rule RuleId=\"r\" Effect=\"Permit\"/>");
        XacmlDocument deny = policy("deny", "1.0", RULE_PERMIT_OVERRIDES, "<Rule RuleId=\"r\" Effect=\"Deny\"/>");
        XacmlPolicySet set = new XacmlPolicySet();
        set.setPolicySetId("set");
        set.setPolicyCombiningAlgId(algorithm);
        set.setChildren(List.of(XacmlPolicySetChild.of(permit.getPolicy()), XacmlPolicySetChild.of(deny.getPolicy())));

        assertThat(evaluate(List.of(XacmlDocument.of(set)), "{}").decision()).isEqualTo(expected);
    }

    @Test
    void permitOverridesIgnoresAnErrorThatCouldOnlyHaveDenied() {
        // The Deny rule's target fails (bad regex), which is Indeterminate{D}; a Permit still overrides it.
        String rules = x("""
                <Rule RuleId="broken" Effect="Deny">
                  <Target><AnyOf><AllOf>
                    <Match MatchId="{F1}string-regexp-match">
                      <AttributeValue DataType="{STR}">([</AttributeValue>
                      <AttributeDesignator Category="{SUBJECT}" AttributeId="role" DataType="{STR}" MustBePresent="false"/>
                    </Match>
                  </AllOf></AnyOf></Target>
                </Rule>
                <Rule RuleId="ok" Effect="Permit"/>
                """);
        XacmlDocument permitOverrides = policy("p", "1.0", RULE_PERMIT_OVERRIDES, rules);
        XacmlDocument denyOverrides = policy("p", "1.0", RULE_DENY_OVERRIDES, rules);

        assertThat(evaluate(List.of(permitOverrides), "{ \"subject\": { \"role\": \"x\" } }").decision()).isEqualTo(XacmlDecision.PERMIT);
        assertThat(evaluate(List.of(denyOverrides), "{ \"subject\": { \"role\": \"x\" } }").decision()).isEqualTo(XacmlDecision.INDETERMINATE);
    }

    @Test
    void readsTheXacmlJsonProfileWithInferredDataTypes() {
        XacmlDocument policy = policy("p", "1.0", RULE_DENY_OVERRIDES, x("""
                <Rule RuleId="r" Effect="Permit">
                  <Condition>
                    <Apply FunctionId="{F1}integer-is-in">
                      <AttributeValue DataType="{INT}">7</AttributeValue>
                      <AttributeDesignator Category="{SUBJECT}" AttributeId="level" DataType="{INT}" MustBePresent="true"/>
                    </Apply>
                  </Condition>
                </Rule>
                """));

        assertThat(evaluate(List.of(policy), "{ \"Request\": { \"AccessSubject\": { \"Attribute\": [ { \"AttributeId\": \"level\", \"Value\": [3, 7] } ] } } }").decision())
                .isEqualTo(XacmlDecision.PERMIT);
        assertThat(evaluate(List.of(policy), "{ \"Request\": { \"Category\": [ { \"CategoryId\": \"AccessSubject\", \"Attribute\": [ { \"AttributeId\": \"level\", \"Value\": 3, \"DataType\": \"integer\" } ] } ] } }").decision())
                .isEqualTo(XacmlDecision.NOT_APPLICABLE);
        // A string "7" is not an integer in the JSON profile, so the attribute is missing.
        assertThat(evaluate(List.of(policy), "{ \"Request\": { \"AccessSubject\": { \"Attribute\": [ { \"AttributeId\": \"level\", \"Value\": \"7\" } ] } } }").decision())
                .isEqualTo(XacmlDecision.INDETERMINATE);
    }

    @Test
    void simpleJsonMatchesUrnAttributeIdsByTheirLastSegment() {
        XacmlDocument policy = policy("p", "1.0", RULE_DENY_OVERRIDES, x("""
                <Rule RuleId="r" Effect="Permit">
                  <Target><AnyOf><AllOf>
                    <Match MatchId="{F1}string-equal">
                      <AttributeValue DataType="{STR}">read</AttributeValue>
                      <AttributeDesignator Category="{ACTION}" AttributeId="urn:oasis:names:tc:xacml:1.0:action:action-id" DataType="{STR}" MustBePresent="false"/>
                    </Match>
                  </AllOf></AnyOf></Target>
                </Rule>
                """));

        assertThat(evaluate(List.of(policy), "{ \"action\": { \"action-id\": \"read\" } }").decision()).isEqualTo(XacmlDecision.PERMIT);
    }

    @Test
    void suppliesTheCurrentTimeWhenTheRequestDoesNot() {
        XacmlDocument policy = policy("p", "1.0", RULE_DENY_OVERRIDES, x("""
                <Rule RuleId="r" Effect="Permit">
                  <Condition>
                    <Apply FunctionId="{F1}date-equal">
                      <Apply FunctionId="{F1}date-one-and-only">
                        <AttributeDesignator Category="urn:oasis:names:tc:xacml:3.0:attribute-category:environment"
                            AttributeId="urn:oasis:names:tc:xacml:1.0:environment:current-date"
                            DataType="http://www.w3.org/2001/XMLSchema#date" MustBePresent="true"/>
                      </Apply>
                      <AttributeValue DataType="http://www.w3.org/2001/XMLSchema#date">2026-12-17Z</AttributeValue>
                    </Apply>
                  </Condition>
                </Rule>
                """));
        Clock clock = Clock.fixed(OffsetDateTime.parse("2026-12-17T08:00:00Z").toInstant(), java.time.ZoneOffset.UTC);

        XacmlDecisionResult result = new XacmlEvaluator(new Library(List.of(), null), clock).evaluate(List.of(policy), XacmlRequest.parse("{}"));

        assertThat(result.decision()).isEqualTo(XacmlDecision.PERMIT);
    }

    @Test
    void writesAXacmlResponse() {
        XacmlResultNote log = new XacmlResultNote("log", List.of(new XacmlResultAssignment("level", null, null, STR, "high")));
        String xml = XacmlXml.writeResponse(new XacmlDecisionResult(XacmlDecision.PERMIT, null, null, List.of(log), List.of(),
                List.of(new XacmlPolicyIdentifier(false, "p", "1.0"))));

        assertThat(xml).contains("<Decision>Permit</Decision>");
        assertThat(xml).contains("<StatusCode Value=\"urn:oasis:names:tc:xacml:1.0:status:ok\" />");
        assertThat(xml).contains("<AttributeAssignment AttributeId=\"level\" DataType=\"" + STR + "\">high</AttributeAssignment>");
        assertThat(xml).contains("<PolicyIdReference Version=\"1.0\">p</PolicyIdReference>");
    }

    @Test
    void sharedComponentsBuildOnEachOtherAndRoundTripThroughXml() {
        // Attribute "Role" and value "Teacher" make the match "Is teacher", which makes the condition group "Teachers".
        // Attribute "Years" is used in a condition: years of service of at least 10.
        XacmlComponent role = component(SharedComponentKind.ATTRIBUTE, "Role", new XacmlDesignator(SUBJECT, "role", STR), null, null, null);
        XacmlComponent teacher = component(SharedComponentKind.VALUE, "Teacher", null, new XacmlAttributeValue(STR, "teacher"), null, null);
        XacmlMatch isTeacherMatch = new XacmlMatch();
        isTeacherMatch.setMatchId(F1 + "string-equal");
        isTeacherMatch.setValue(sharedValue(teacher.id()));
        isTeacherMatch.setDesignator(sharedAttribute(role.id()));
        XacmlComponent isTeacher = component(SharedComponentKind.MATCH, "Is teacher", null, null, isTeacherMatch, null);
        XacmlComponent teachers = component(SharedComponentKind.CONDITION_GROUP, "Teachers", null, null, null, anyOf(sharedMatch(isTeacher.id())));
        XacmlComponent years = component(SharedComponentKind.ATTRIBUTE, "Years", new XacmlDesignator(SUBJECT, "years", INT), null, null, null);
        XacmlExpression yearsRef = new XacmlExpression();
        yearsRef.setSharedComponentId(years.id());
        XacmlExpression senior = XacmlExpression.apply(F1 + "integer-greater-than-or-equal", List.of(
                XacmlExpression.apply(F1 + "integer-one-and-only", List.of(yearsRef)),
                XacmlExpression.value(new XacmlAttributeValue(INT, "10"))));
        List<XacmlComponent> all = List.of(role, teacher, isTeacher, teachers, years);
        XacmlSharedLibrary library = new XacmlSharedLibrary(List.of(), List.of(), all);
        for (XacmlComponent c : all) assertThat(XacmlValidator.validateComponent(c, library)).noneMatch(XacmlIssue::isError);

        XacmlDocument policy = policy("p", "1.0", RULE_DENY_OVERRIDES, "<Rule RuleId=\"r\" Effect=\"Permit\"/>");
        XacmlAnyOf group = new XacmlAnyOf();
        group.setSharedComponentId(teachers.id());
        policy.getPolicy().getTarget().getAnyOf().add(group);
        policy.getPolicy().getRules().get(0).setCondition(senior);

        assertThat(XacmlValidator.validate(policy, library)).noneMatch(XacmlIssue::isError);
        assertThat(evaluate(policy, "{ \"subject\": { \"role\": \"teacher\", \"years\": 12 } }", library).decision()).isEqualTo(XacmlDecision.PERMIT);
        assertThat(evaluate(policy, "{ \"subject\": { \"role\": \"teacher\", \"years\": 3 } }", library).decision()).isEqualTo(XacmlDecision.NOT_APPLICABLE);
        assertThat(evaluate(policy, "{ \"subject\": { \"role\": \"student\", \"years\": 12 } }", library).decision()).isEqualTo(XacmlDecision.NOT_APPLICABLE);

        // Written in full with markers, and read back as references.
        String xml = XacmlXml.write(policy, library);
        assertThat(xml).contains("<!--pap:shared:" + teachers.id() + "-->");
        assertThat(xml).contains("<!--pap:shared:" + years.id() + "-->");
        assertThat(xml).contains("AttributeId=\"role\"");
        XacmlPolicy read = XacmlXml.read(xml).document().getPolicy();
        assertThat(read.getTarget().getAnyOf().get(0).getSharedComponentId()).isEqualTo(teachers.id());
        assertThat(read.getRules().get(0).getCondition().getArguments().get(0).getArguments().get(0).getSharedComponentId()).isEqualTo(years.id());

        // Components only use the kinds below them.
        XacmlMatch badMatch = new XacmlMatch();
        badMatch.setMatchId(F1 + "string-equal");
        badMatch.setValue(sharedValue(isTeacher.id()));
        badMatch.setDesignator(sharedAttribute(role.id()));
        XacmlComponent bad = component(SharedComponentKind.MATCH, "Bad", null, null, badMatch, null);
        assertThat(XacmlValidator.validateComponent(bad, library)).anyMatch(i -> i.isError() && i.message().contains("cannot use"));

        // A deleted component is reported, and evaluates as Indeterminate.
        XacmlSharedLibrary withoutGroup = new XacmlSharedLibrary(List.of(), List.of(), List.of(role, teacher, isTeacher, years));
        assertThat(XacmlValidator.validate(policy, withoutGroup)).anyMatch(i -> i.isError() && i.message().contains("no longer exists"));
        assertThat(evaluate(policy, "{ \"subject\": { \"role\": \"teacher\", \"years\": 12 } }", withoutGroup).decision())
                .isEqualTo(XacmlDecision.INDETERMINATE);
    }

    @Test
    void valueListsMeanAnyOfInAMatchAndABagInACondition() {
        // Shared value "Staff roles" is a list; the condition uses an inline list of departments.
        XacmlAttributeValue staffValue = new XacmlAttributeValue(STR, "");
        staffValue.setValues(List.of("teacher", "admin"));
        XacmlComponent staff = component(SharedComponentKind.VALUE, "Staff roles", null, staffValue, null, null);
        XacmlSharedLibrary library = new XacmlSharedLibrary(List.of(), List.of(), List.of(staff));
        assertThat(XacmlValidator.validateComponent(staff, library)).noneMatch(XacmlIssue::isError);

        XacmlDocument policy = policy("p", "1.0", RULE_DENY_OVERRIDES, "<Rule RuleId=\"r\" Effect=\"Permit\"/>");
        XacmlMatch match = new XacmlMatch();
        match.setMatchId(F1 + "string-equal");
        match.setValue(sharedValue(staff.id()));
        match.setDesignator(new XacmlDesignator(SUBJECT, "role", STR));
        policy.getPolicy().getTarget().getAnyOf().add(anyOf(match));
        XacmlAttributeValue departments = new XacmlAttributeValue(STR, "");
        departments.setValues(List.of("finance", "audit"));
        policy.getPolicy().getRules().get(0).setCondition(XacmlExpression.apply(F1 + "string-at-least-one-member-of", List.of(
                XacmlExpression.designator(new XacmlDesignator(SUBJECT, "dept", STR)),
                XacmlExpression.value(departments))));

        assertThat(XacmlValidator.validate(policy, library)).noneMatch(XacmlIssue::isError);
        assertThat(evaluate(policy, "{ \"subject\": { \"role\": \"admin\", \"dept\": \"audit\" } }", library).decision()).isEqualTo(XacmlDecision.PERMIT);
        assertThat(evaluate(policy, "{ \"subject\": { \"role\": \"teacher\", \"dept\": \"finance\" } }", library).decision()).isEqualTo(XacmlDecision.PERMIT);
        assertThat(evaluate(policy, "{ \"subject\": { \"role\": \"student\", \"dept\": \"finance\" } }", library).decision()).isEqualTo(XacmlDecision.NOT_APPLICABLE);
        assertThat(evaluate(policy, "{ \"subject\": { \"role\": \"teacher\", \"dept\": \"sales\" } }", library).decision()).isEqualTo(XacmlDecision.NOT_APPLICABLE);

        // Plain XACML: one alternative per listed value, and string-bag for the condition's list. Reading it back
        // restores the single reference to the shared list.
        String xml = XacmlXml.write(policy, library);
        assertThat(Pattern.compile("<AllOf>").matcher(xml).results().count()).isEqualTo(2);
        assertThat(xml).contains("FunctionId=\"urn:oasis:names:tc:xacml:1.0:function:string-bag\"");
        XacmlPolicy read = XacmlXml.read(xml).document().getPolicy();
        assertThat(read.getTarget().getAnyOf().get(0).getAllOf()).hasSize(1);
        assertThat(read.getTarget().getAnyOf().get(0).getAllOf().get(0).getMatches().get(0).getValue().getSharedComponentId()).isEqualTo(staff.id());
        String summary = XacmlNarrative.toMarkdown("p", null, policy, OffsetDateTime.now(), new XacmlNarrative.Context(library, null, null));
        assertThat(summary).contains("one of **\"finance\"**, **\"audit\"**");
    }

    @Test
    void storesDocumentsAsCamelCaseJsonAndReadsAnyCase() throws Exception {
        XacmlDocument set = XacmlXml.read(FULL_POLICY_SET).document();
        String json = XacmlJson.write(set);
        assertThat(json).contains("\"kind\" : \"policySet\"").contains("\"kind\" : \"policyIdReference\"").contains("\"effect\" : \"permit\"");
        assertThat(json).doesNotContain("null");
        String pascal = json.replace("\"policySet\"", "\"PolicySet\"").replace("\"permit\"", "\"Permit\"");
        assertThat(json(XacmlJson.read(pascal, XacmlDocument.class))).isEqualTo(json);
    }

    @Test
    void upgradesLegacyPoliciesKeepingTheirMeaning() throws Exception {
        UUID sharedId = UUID.randomUUID();
        String legacy = """
                {
                  "policyId": "",
                  "ruleCombiningAlgorithm": "denyOverrides",
                  "ruleReferences": [
                    { "type": "inline", "inlineRule": {
                        "ruleId": "admins", "effect": "permit",
                        "target": { "subjects": [ { "attributeId": "role", "matchFunction": "equals", "value": "Admin" } ] },
                        "condition": { "operator": "AND", "conditions": [ { "attributeId": "subject.level", "matchFunction": "greaterThan", "value": 3 } ] } } },
                    { "type": "shared", "sharedRuleId": "%s" }
                  ],
                  "obligations": [ { "obligationId": "audit", "fulfillOn": "both", "attributeAssignments": [ { "attributeId": "msg", "value": "hi", "dataType": "string" } ] } ]
                }
                """.formatted(sharedId);
        UUID policyId = UUID.randomUUID();
        XacmlDocument document = LegacyXacml.convertPolicy(policyId, "Old", new ObjectMapper().readTree(legacy));

        XacmlPolicy p = document.getPolicy();
        assertThat(p.getPolicyId()).isEqualTo(policyId.toString());
        assertThat(p.getRuleCombiningAlgId()).isEqualTo(RULE_DENY_OVERRIDES);
        assertThat(p.getRules()).hasSize(2);
        assertThat(p.getRules().get(1).getSharedRuleId()).isEqualTo(sharedId);
        assertThat(p.getObligations()).hasSize(2);
        assertThat(XacmlValidator.validate(document)).noneMatch(XacmlIssue::isError);

        XacmlEvaluator evaluator = new XacmlEvaluator(new Library(List.of(), null));
        p.getRules().remove(1);
        // Equals on text ignores case, as the old engine did; greaterThan compares as integers.
        assertThat(evaluator.evaluate(document, XacmlRequest.parse("{ \"subject\": { \"role\": \"admin\", \"level\": 5 } }")).decision())
                .isEqualTo(XacmlDecision.PERMIT);
        assertThat(evaluator.evaluate(document, XacmlRequest.parse("{ \"subject\": { \"role\": \"admin\", \"level\": 2 } }")).decision())
                .isEqualTo(XacmlDecision.NOT_APPLICABLE);
    }

    @Test
    void formatsValuesCanonically() {
        assertThat(XacmlValues.parse(XacmlIds.DataTypes.DOUBLE, "1.0").toString()).isEqualTo("1");
        assertThat(XacmlValues.parse(XacmlIds.DataTypes.DOUBLE, "1e20").toString()).isEqualTo("1E+20");
        assertThat(XacmlValues.parse(XacmlIds.DataTypes.DOUBLE, "0.00001").toString()).isEqualTo("1E-05");
        assertThat(XacmlValues.parse(XacmlIds.DataTypes.DAY_TIME_DURATION, "PT36H").toString()).isEqualTo("P1DT12H");
        assertThat(XacmlValues.parse(XacmlIds.DataTypes.YEAR_MONTH_DURATION, "P14M").toString()).isEqualTo("P1Y2M");
        assertThat(XacmlValues.parse(XacmlIds.DataTypes.DATE_TIME, "2026-01-01T24:00:00Z").toString()).isEqualTo("2026-01-02T00:00:00Z");
        assertThat(XacmlValues.parse(XacmlIds.DataTypes.HEX_BINARY, "0aff").toString()).isEqualTo("0AFF");
        assertThat(XacmlValues.tryParse(XacmlIds.DataTypes.IP_ADDRESS, "[2001:db8::1]/64")).isNotNull();
        assertThat(XacmlValues.tryParse(XacmlIds.DataTypes.IP_ADDRESS, "300.1.1.1")).isNull();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────────────────────────

    private static XacmlComponent component(SharedComponentKind kind, String name, XacmlDesignator attribute, XacmlAttributeValue value,
                                            XacmlMatch match, XacmlAnyOf group) {
        return new XacmlComponent(UUID.randomUUID(), kind, name, attribute, value, match, group);
    }

    private static XacmlAttributeValue sharedValue(UUID id) {
        XacmlAttributeValue v = new XacmlAttributeValue();
        v.setSharedComponentId(id);
        return v;
    }

    private static XacmlDesignator sharedAttribute(UUID id) {
        XacmlDesignator d = new XacmlDesignator();
        d.setSharedComponentId(id);
        return d;
    }

    private static XacmlMatch sharedMatch(UUID id) {
        XacmlMatch m = new XacmlMatch();
        m.setSharedComponentId(id);
        return m;
    }

    private static XacmlAnyOf anyOf(XacmlMatch match) {
        XacmlAnyOf a = new XacmlAnyOf();
        a.setAllOf(new ArrayList<>(List.of(new XacmlAllOf(List.of(match)))));
        return a;
    }

    private static XacmlDocument policy(String id, String version, String algorithm, String rules) {
        return XacmlXml.read("<Policy xmlns=\"" + NS + "\" PolicyId=\"" + id + "\" Version=\"" + version + "\" RuleCombiningAlgId=\""
                + algorithm + "\"><Target/>" + rules + "</Policy>").document();
    }

    private static XacmlDecisionResult evaluate(XacmlDocument root, String request, XacmlSharedLibrary library) {
        return new XacmlEvaluator(new Library(List.of(), library)).evaluate(List.of(root), XacmlRequest.parse(request));
    }

    private static XacmlDecisionResult evaluate(List<XacmlDocument> roots, String request, XacmlDocument... library) {
        return new XacmlEvaluator(new Library(List.of(library), null)).evaluate(roots, XacmlRequest.parse(request));
    }

    private static String json(XacmlDocument document) {
        return XacmlJson.write(document);
    }

    private record Library(List<XacmlDocument> documents, XacmlSharedLibrary shared) implements XacmlResolver {
        @Override
        public Iterable<XacmlDocument> find(String id, boolean isPolicySet) {
            XacmlDocumentKind kind = isPolicySet ? XacmlDocumentKind.POLICY_SET : XacmlDocumentKind.POLICY;
            return documents.stream().filter(d -> d.id().equals(id) && d.getKind() == kind).toList();
        }

        @Override
        public XacmlSharedLibrary library() {
            return shared;
        }
    }
}

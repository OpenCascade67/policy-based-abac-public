package com.abac.xacml;

import java.util.List;

/** Identifiers defined by XACML 3.0 core (data types, categories, algorithms, status codes and common attributes). */
public final class XacmlIds {

    public static final String NAMESPACE = "urn:oasis:names:tc:xacml:3.0:core:schema:wd-17";

    private XacmlIds() {
    }

    public record DataTypeName(String id, String shortName) {
    }

    public record CategoryName(String id, String shortName, String label) {
    }

    public record AlgorithmName(String id, String label, String help) {
    }

    public static final class DataTypes {
        private static final String XS = "http://www.w3.org/2001/XMLSchema#";
        public static final String STRING = XS + "string";
        public static final String BOOLEAN = XS + "boolean";
        public static final String INTEGER = XS + "integer";
        public static final String DOUBLE = XS + "double";
        public static final String TIME = XS + "time";
        public static final String DATE = XS + "date";
        public static final String DATE_TIME = XS + "dateTime";
        public static final String ANY_URI = XS + "anyURI";
        public static final String HEX_BINARY = XS + "hexBinary";
        public static final String BASE64_BINARY = XS + "base64Binary";
        public static final String DAY_TIME_DURATION = XS + "dayTimeDuration";
        public static final String YEAR_MONTH_DURATION = XS + "yearMonthDuration";
        public static final String X500_NAME = "urn:oasis:names:tc:xacml:1.0:data-type:x500Name";
        public static final String RFC822_NAME = "urn:oasis:names:tc:xacml:1.0:data-type:rfc822Name";
        public static final String IP_ADDRESS = "urn:oasis:names:tc:xacml:2.0:data-type:ipAddress";
        public static final String DNS_NAME = "urn:oasis:names:tc:xacml:2.0:data-type:dnsName";

        /** Every supported data type, with the short name the JSON profile and the editor use. */
        public static final List<DataTypeName> ALL = List.of(
                new DataTypeName(STRING, "string"), new DataTypeName(BOOLEAN, "boolean"),
                new DataTypeName(INTEGER, "integer"), new DataTypeName(DOUBLE, "double"),
                new DataTypeName(TIME, "time"), new DataTypeName(DATE, "date"),
                new DataTypeName(DATE_TIME, "dateTime"), new DataTypeName(ANY_URI, "anyURI"),
                new DataTypeName(HEX_BINARY, "hexBinary"), new DataTypeName(BASE64_BINARY, "base64Binary"),
                new DataTypeName(DAY_TIME_DURATION, "dayTimeDuration"),
                new DataTypeName(YEAR_MONTH_DURATION, "yearMonthDuration"),
                new DataTypeName(X500_NAME, "x500Name"), new DataTypeName(RFC822_NAME, "rfc822Name"),
                new DataTypeName(IP_ADDRESS, "ipAddress"), new DataTypeName(DNS_NAME, "dnsName"));

        private DataTypes() {
        }

        /** The full identifier for a full or short name (the JSON profile allows short names), or null. */
        public static String resolve(String name) {
            if (name == null || name.isBlank()) return null;
            for (DataTypeName t : ALL)
                if (name.equals(t.id()) || name.equals(t.shortName())) return t.id();
            // XACML 1.0/2.0 identifiers for the durations, still seen in older policies.
            return switch (name) {
                case "http://www.w3.org/TR/2002/WD-xquery-operators-20020816#dayTimeDuration" -> DAY_TIME_DURATION;
                case "http://www.w3.org/TR/2002/WD-xquery-operators-20020816#yearMonthDuration" -> YEAR_MONTH_DURATION;
                default -> null;
            };
        }

        public static String shortName(String id) {
            for (DataTypeName t : ALL) if (t.id().equals(id)) return t.shortName();
            return id;
        }
    }

    public static final class Categories {
        public static final String ACCESS_SUBJECT = "urn:oasis:names:tc:xacml:1.0:subject-category:access-subject";
        public static final String RECIPIENT_SUBJECT = "urn:oasis:names:tc:xacml:1.0:subject-category:recipient-subject";
        public static final String INTERMEDIARY_SUBJECT = "urn:oasis:names:tc:xacml:1.0:subject-category:intermediary-subject";
        public static final String CODEBASE = "urn:oasis:names:tc:xacml:1.0:subject-category:codebase";
        public static final String REQUESTING_MACHINE = "urn:oasis:names:tc:xacml:1.0:subject-category:requesting-machine";
        public static final String RESOURCE = "urn:oasis:names:tc:xacml:3.0:attribute-category:resource";
        public static final String ACTION = "urn:oasis:names:tc:xacml:3.0:attribute-category:action";
        public static final String ENVIRONMENT = "urn:oasis:names:tc:xacml:3.0:attribute-category:environment";

        /** Standard categories with the JSON profile's shorthand names and the editor's labels. */
        public static final List<CategoryName> ALL = List.of(
                new CategoryName(ACCESS_SUBJECT, "AccessSubject", "Subject"),
                new CategoryName(RESOURCE, "Resource", "Resource"),
                new CategoryName(ACTION, "Action", "Action"),
                new CategoryName(ENVIRONMENT, "Environment", "Environment"),
                new CategoryName(RECIPIENT_SUBJECT, "RecipientSubject", "Recipient subject"),
                new CategoryName(INTERMEDIARY_SUBJECT, "IntermediarySubject", "Intermediary subject"),
                new CategoryName(CODEBASE, "Codebase", "Codebase"),
                new CategoryName(REQUESTING_MACHINE, "RequestingMachine", "Requesting machine"));

        private Categories() {
        }

        public static String label(String id) {
            for (CategoryName c : ALL) if (c.id().equals(id)) return c.label();
            return id;
        }
    }

    public static final class Attributes {
        public static final String SUBJECT_ID = "urn:oasis:names:tc:xacml:1.0:subject:subject-id";
        public static final String ROLE = "urn:oasis:names:tc:xacml:2.0:subject:role";
        public static final String RESOURCE_ID = "urn:oasis:names:tc:xacml:1.0:resource:resource-id";
        public static final String ACTION_ID = "urn:oasis:names:tc:xacml:1.0:action:action-id";
        public static final String CURRENT_TIME = "urn:oasis:names:tc:xacml:1.0:environment:current-time";
        public static final String CURRENT_DATE = "urn:oasis:names:tc:xacml:1.0:environment:current-date";
        public static final String CURRENT_DATE_TIME = "urn:oasis:names:tc:xacml:1.0:environment:current-dateTime";

        public static final List<String> COMMON = List.of(SUBJECT_ID, ROLE, RESOURCE_ID, ACTION_ID, CURRENT_TIME,
                CURRENT_DATE, CURRENT_DATE_TIME);

        private Attributes() {
        }
    }

    public static final class Algorithms {
        private static final String RULE1 = "urn:oasis:names:tc:xacml:1.0:rule-combining-algorithm:";
        private static final String RULE11 = "urn:oasis:names:tc:xacml:1.1:rule-combining-algorithm:";
        private static final String RULE3 = "urn:oasis:names:tc:xacml:3.0:rule-combining-algorithm:";
        private static final String POLICY1 = "urn:oasis:names:tc:xacml:1.0:policy-combining-algorithm:";
        private static final String POLICY11 = "urn:oasis:names:tc:xacml:1.1:policy-combining-algorithm:";
        private static final String POLICY3 = "urn:oasis:names:tc:xacml:3.0:policy-combining-algorithm:";

        public static final String RULE_DENY_OVERRIDES = RULE3 + "deny-overrides";
        public static final String RULE_PERMIT_OVERRIDES = RULE3 + "permit-overrides";
        public static final String RULE_FIRST_APPLICABLE = RULE1 + "first-applicable";
        public static final String POLICY_DENY_OVERRIDES = POLICY3 + "deny-overrides";
        public static final String POLICY_FIRST_APPLICABLE = POLICY1 + "first-applicable";

        /** The XACML 3.0 rule-combining algorithms, as offered in the editor. */
        public static final List<AlgorithmName> RULE = List.of(
                new AlgorithmName(RULE3 + "deny-overrides", "Deny overrides", "Any Deny wins; an error that could have been a Deny is Indeterminate."),
                new AlgorithmName(RULE3 + "permit-overrides", "Permit overrides", "Any Permit wins; an error that could have been a Permit is Indeterminate."),
                new AlgorithmName(RULE1 + "first-applicable", "First applicable", "The first rule (in order) that is not NotApplicable decides."),
                new AlgorithmName(RULE3 + "ordered-deny-overrides", "Ordered deny overrides", "Deny overrides, evaluating rules in order."),
                new AlgorithmName(RULE3 + "ordered-permit-overrides", "Ordered permit overrides", "Permit overrides, evaluating rules in order."),
                new AlgorithmName(RULE3 + "deny-unless-permit", "Deny unless permit", "Permit if any rule permits, otherwise Deny. Never NotApplicable or Indeterminate."),
                new AlgorithmName(RULE3 + "permit-unless-deny", "Permit unless deny", "Deny if any rule denies, otherwise Permit. Never NotApplicable or Indeterminate."));

        /** The XACML 3.0 policy-combining algorithms, as offered in the editor. */
        public static final List<AlgorithmName> POLICY = List.of(
                new AlgorithmName(POLICY3 + "deny-overrides", "Deny overrides", "Any Deny wins; an error that could have been a Deny is Indeterminate."),
                new AlgorithmName(POLICY3 + "permit-overrides", "Permit overrides", "Any Permit wins; an error that could have been a Permit is Indeterminate."),
                new AlgorithmName(POLICY1 + "first-applicable", "First applicable", "The first policy (in order) that is not NotApplicable decides."),
                new AlgorithmName(POLICY1 + "only-one-applicable", "Only one applicable", "Exactly one policy's target may match; more than one is Indeterminate."),
                new AlgorithmName(POLICY3 + "ordered-deny-overrides", "Ordered deny overrides", "Deny overrides, evaluating policies in order."),
                new AlgorithmName(POLICY3 + "ordered-permit-overrides", "Ordered permit overrides", "Permit overrides, evaluating policies in order."),
                new AlgorithmName(POLICY3 + "deny-unless-permit", "Deny unless permit", "Permit if any policy permits, otherwise Deny."),
                new AlgorithmName(POLICY3 + "permit-unless-deny", "Permit unless deny", "Deny if any policy denies, otherwise Permit."));

        public enum Kind { DENY_OVERRIDES, PERMIT_OVERRIDES, FIRST_APPLICABLE, ONLY_ONE_APPLICABLE, DENY_UNLESS_PERMIT, PERMIT_UNLESS_DENY }

        private Algorithms() {
        }

        /**
         * How an algorithm combines, or null when unknown. XACML 1.0/1.1 deny- and permit-overrides (deprecated in
         * 3.0) are accepted and combined as their 3.0 successors.
         */
        public static Kind resolve(String id, boolean forPolicies) {
            if (id == null) return null;
            String v1 = forPolicies ? POLICY1 : RULE1;
            String v11 = forPolicies ? POLICY11 : RULE11;
            String v3 = forPolicies ? POLICY3 : RULE3;
            boolean is3 = id.startsWith(v3);
            boolean is1 = id.startsWith(v1);
            String name = is3 ? id.substring(v3.length())
                    : id.startsWith(v11) ? id.substring(v11.length())
                    : is1 ? id.substring(v1.length())
                    : null;
            if (name == null) return null;
            return switch (name) {
                case "deny-overrides", "ordered-deny-overrides" -> Kind.DENY_OVERRIDES;
                case "permit-overrides", "ordered-permit-overrides" -> Kind.PERMIT_OVERRIDES;
                case "first-applicable" -> is3 ? null : Kind.FIRST_APPLICABLE;
                case "only-one-applicable" -> forPolicies && is1 ? Kind.ONLY_ONE_APPLICABLE : null;
                case "deny-unless-permit" -> is3 ? Kind.DENY_UNLESS_PERMIT : null;
                case "permit-unless-deny" -> is3 ? Kind.PERMIT_UNLESS_DENY : null;
                default -> null;
            };
        }

        public static String label(String id, boolean forPolicies) {
            for (AlgorithmName a : forPolicies ? POLICY : RULE) if (a.id().equals(id)) return a.label();
            return id;
        }
    }

    public static final class Status {
        public static final String OK = "urn:oasis:names:tc:xacml:1.0:status:ok";
        public static final String MISSING_ATTRIBUTE = "urn:oasis:names:tc:xacml:1.0:status:missing-attribute";
        public static final String SYNTAX_ERROR = "urn:oasis:names:tc:xacml:1.0:status:syntax-error";
        public static final String PROCESSING_ERROR = "urn:oasis:names:tc:xacml:1.0:status:processing-error";

        private Status() {
        }
    }
}

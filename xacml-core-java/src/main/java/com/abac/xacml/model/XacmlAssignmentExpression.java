package com.abac.xacml.model;

public class XacmlAssignmentExpression {

    private String attributeId = "";
    private String category;
    private String issuer;
    private XacmlExpression expression = XacmlExpression.value(new XacmlAttributeValue());

    public String getAttributeId() { return attributeId; }
    public void setAttributeId(String attributeId) { this.attributeId = attributeId == null ? "" : attributeId; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getIssuer() { return issuer; }
    public void setIssuer(String issuer) { this.issuer = issuer; }

    public XacmlExpression getExpression() { return expression; }
    public void setExpression(XacmlExpression expression) {
        this.expression = expression == null ? XacmlExpression.value(new XacmlAttributeValue()) : expression;
    }
}

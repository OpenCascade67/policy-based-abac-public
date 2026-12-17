package com.abac.xacml.model;

public class XacmlVariableDefinition {

    private String variableId = "";
    private XacmlExpression expression = new XacmlExpression();

    public XacmlVariableDefinition() {
    }

    public XacmlVariableDefinition(String variableId, XacmlExpression expression) {
        setVariableId(variableId);
        setExpression(expression);
    }

    public String getVariableId() { return variableId; }
    public void setVariableId(String variableId) { this.variableId = variableId == null ? "" : variableId; }

    public XacmlExpression getExpression() { return expression; }
    public void setExpression(XacmlExpression expression) { this.expression = expression == null ? new XacmlExpression() : expression; }
}

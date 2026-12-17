package com.abac.xacml.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * An expression: Apply (FunctionId over Arguments), AttributeValue, AttributeDesignator, Function (a function passed
 * to a higher-order function) or VariableReference. Only the members of its kind are used.
 */
public class XacmlExpression {

    private XacmlExpressionKind kind = XacmlExpressionKind.APPLY;
    private String functionId;
    private List<XacmlExpression> arguments = new ArrayList<>();
    private XacmlAttributeValue value;
    private XacmlDesignator designator;
    private String variableId;
    /** Apply's optional Description. */
    private String description;
    /**
     * PAP extension: this expression is the Shared Library attribute or value with this id, resolved when evaluated
     * or exported. The other members are then ignored.
     */
    private UUID sharedComponentId;

    public static XacmlExpression apply(String functionId, List<XacmlExpression> arguments) {
        XacmlExpression e = new XacmlExpression();
        e.kind = XacmlExpressionKind.APPLY;
        e.functionId = functionId;
        e.setArguments(arguments);
        return e;
    }

    public static XacmlExpression value(XacmlAttributeValue value) {
        XacmlExpression e = new XacmlExpression();
        e.kind = XacmlExpressionKind.VALUE;
        e.value = value;
        return e;
    }

    public static XacmlExpression designator(XacmlDesignator designator) {
        XacmlExpression e = new XacmlExpression();
        e.kind = XacmlExpressionKind.DESIGNATOR;
        e.designator = designator;
        return e;
    }

    public static XacmlExpression function(String functionId) {
        XacmlExpression e = new XacmlExpression();
        e.kind = XacmlExpressionKind.FUNCTION;
        e.functionId = functionId;
        return e;
    }

    public static XacmlExpression variable(String variableId) {
        XacmlExpression e = new XacmlExpression();
        e.kind = XacmlExpressionKind.VARIABLE_REFERENCE;
        e.variableId = variableId;
        return e;
    }

    public XacmlExpressionKind getKind() { return kind; }
    public void setKind(XacmlExpressionKind kind) { this.kind = kind == null ? XacmlExpressionKind.APPLY : kind; }

    public String getFunctionId() { return functionId; }
    public void setFunctionId(String functionId) { this.functionId = functionId; }

    public List<XacmlExpression> getArguments() { return arguments; }
    public void setArguments(List<XacmlExpression> arguments) { this.arguments = Lists.mutable(arguments); }

    public XacmlAttributeValue getValue() { return value; }
    public void setValue(XacmlAttributeValue value) { this.value = value; }

    public XacmlDesignator getDesignator() { return designator; }
    public void setDesignator(XacmlDesignator designator) { this.designator = designator; }

    public String getVariableId() { return variableId; }
    public void setVariableId(String variableId) { this.variableId = variableId; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public UUID getSharedComponentId() { return sharedComponentId; }
    public void setSharedComponentId(UUID sharedComponentId) { this.sharedComponentId = sharedComponentId; }
}

package com.abac.xacml.model;

import java.util.ArrayList;
import java.util.List;

/** An obligation or advice in a decision: its id and the evaluated attribute assignments. */
public class XacmlResultNote {

    private String id = "";
    private List<XacmlResultAssignment> assignments = new ArrayList<>();

    public XacmlResultNote() {
    }

    public XacmlResultNote(String id, List<XacmlResultAssignment> assignments) {
        setId(id);
        setAssignments(assignments);
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id == null ? "" : id; }

    public List<XacmlResultAssignment> getAssignments() { return assignments; }
    public void setAssignments(List<XacmlResultAssignment> assignments) { this.assignments = Lists.mutable(assignments); }
}

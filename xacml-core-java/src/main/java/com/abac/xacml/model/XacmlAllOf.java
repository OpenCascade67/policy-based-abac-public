package com.abac.xacml.model;

import java.util.ArrayList;
import java.util.List;

public class XacmlAllOf {

    private List<XacmlMatch> matches = new ArrayList<>();

    public XacmlAllOf() {
    }

    public XacmlAllOf(List<XacmlMatch> matches) {
        setMatches(matches);
    }

    public List<XacmlMatch> getMatches() { return matches; }
    public void setMatches(List<XacmlMatch> matches) { this.matches = Lists.mutable(matches); }
}

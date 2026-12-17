package com.abac.xacml;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * A function of the XACML 3.0 core library. Arguments arrive as thunks so that the logical functions can stop early,
 * as the specification requires; every other function evaluates them all first.
 */
public final class XacmlFunction {

    private final String id;
    private final String name;
    private final String group;
    private final String returnType;
    private final boolean returnsBag;
    private final List<XacmlParam> parameters;
    private final boolean variadic;
    private final int minArgs;
    private final boolean higherOrder;
    private final Function<List<Supplier<Object>>, Object> invoke;

    XacmlFunction(String id, String group, String returnType, boolean returnsBag, List<XacmlParam> parameters,
                  boolean variadic, int minArgs, Function<List<Supplier<Object>>, Object> invoke, boolean higherOrder) {
        this.id = id;
        this.group = group;
        this.returnType = returnType;
        this.returnsBag = returnsBag;
        this.parameters = List.copyOf(parameters);
        this.variadic = variadic;
        this.minArgs = minArgs;
        this.higherOrder = higherOrder;
        this.invoke = invoke;
        this.name = id.substring(id.lastIndexOf(':') + 1);
    }

    public String id() { return id; }

    /** The identifier's last segment, e.g. "string-equal". */
    public String name() { return name; }

    public String group() { return group; }

    /** The result's data type; null for map, whose result type is that of the function it applies. */
    public String returnType() { return returnType; }

    public boolean returnsBag() { return returnsBag; }

    public List<XacmlParam> parameters() { return parameters; }

    /** The last parameter may repeat. */
    public boolean variadic() { return variadic; }

    public int minArgs() { return minArgs; }

    /** The most arguments, or null for no limit. */
    public Integer maxArgs() { return variadic || higherOrder ? null : parameters.size(); }

    /** Takes a function as its first argument; its other arguments are checked against that function. */
    public boolean higherOrder() { return higherOrder; }

    /** True for a two-argument Boolean function of primitive values: what Match and the higher-order functions accept. */
    public boolean isPredicate() {
        return XacmlIds.DataTypes.BOOLEAN.equals(returnType) && !returnsBag && !higherOrder && parameters.size() == 2
                && !variadic && parameters.stream().allMatch(p -> !p.isBag() && !p.isFunction());
    }

    public XacmlParam parameterAt(int index) {
        return index < parameters.size() ? parameters.get(index) : variadic ? parameters.get(parameters.size() - 1) : null;
    }

    public String signature() {
        List<String> args = new ArrayList<>();
        for (int i = 0; i < parameters.size(); i++)
            args.add(parameters.get(i) + (variadic && i == parameters.size() - 1 ? "…" : ""));
        String result = returnType == null ? "bag" : XacmlIds.DataTypes.shortName(returnType) + (returnsBag ? " bag" : "");
        return higherOrder ? name + "(function, …) → " + result : name + "(" + String.join(", ", args) + ") → " + result;
    }

    public Object invoke(List<Supplier<Object>> args) {
        Integer max = maxArgs();
        if (args.size() < minArgs || (max != null && args.size() > max))
            throw XacmlIndeterminateException.processing(name + " expects "
                    + (max != null && max == minArgs ? String.valueOf(minArgs) : "at least " + minArgs)
                    + " argument(s) but got " + args.size() + ".");
        return invoke.apply(args);
    }

    public Object invokeWith(List<?> values) {
        List<Supplier<Object>> thunks = new ArrayList<>(values.size());
        for (Object v : values) thunks.add(() -> v);
        return invoke(thunks);
    }
}

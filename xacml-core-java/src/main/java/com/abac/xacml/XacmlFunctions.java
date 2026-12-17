package com.abac.xacml;

import com.abac.xacml.XacmlIds.DataTypes;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** The XACML 3.0 core function library (Appendix A.3) except the XPath functions. */
public final class XacmlFunctions {

    private static final String F1 = "urn:oasis:names:tc:xacml:1.0:function:";
    private static final String F2 = "urn:oasis:names:tc:xacml:2.0:function:";
    private static final String F3 = "urn:oasis:names:tc:xacml:3.0:function:";
    private static final long REGEX_TIMEOUT_NANOS = 500_000_000L;

    private static final String BOOL = DataTypes.BOOLEAN, STR = DataTypes.STRING, INT = DataTypes.INTEGER, DBL = DataTypes.DOUBLE;
    private static final List<String> TYPES1 = List.of(DataTypes.STRING, DataTypes.BOOLEAN, DataTypes.INTEGER, DataTypes.DOUBLE,
            DataTypes.TIME, DataTypes.DATE, DataTypes.DATE_TIME, DataTypes.ANY_URI, DataTypes.HEX_BINARY,
            DataTypes.BASE64_BINARY, DataTypes.X500_NAME, DataTypes.RFC822_NAME);
    private static final List<String> TYPES3 = List.of(DataTypes.DAY_TIME_DURATION, DataTypes.YEAR_MONTH_DURATION);
    private static final List<String> TYPES2 = List.of(DataTypes.IP_ADDRESS, DataTypes.DNS_NAME);

    private static final Map<String, XacmlFunction> BY_ID = new HashMap<>();
    private static final List<XacmlFunction> ALL;

    static {
        List<XacmlFunction> list = new ArrayList<>();
        build(list);
        ALL = Collections.unmodifiableList(list);
        for (XacmlFunction f : list) BY_ID.put(f.id(), f);
        // Identifiers that XACML 3.0 renamed; policies written for 1.0/2.0 still use them.
        for (String name : List.of("dateTime-add-dayTimeDuration", "dateTime-add-yearMonthDuration",
                "dateTime-subtract-dayTimeDuration", "dateTime-subtract-yearMonthDuration", "date-add-yearMonthDuration",
                "date-subtract-yearMonthDuration", "dayTimeDuration-equal", "yearMonthDuration-equal", "any-of", "all-of",
                "any-of-any", "map"))
            BY_ID.put(F1 + name, BY_ID.get(F3 + name));
    }

    private XacmlFunctions() {
    }

    public static List<XacmlFunction> all() {
        return ALL;
    }

    public static XacmlFunction find(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    // ── Building the library ──────────────────────────────────────────────────────────────────────

    private interface Impl extends Function<Object[], Object> {
    }

    private static void add(List<XacmlFunction> list, String id, String group, String returns, List<XacmlParam> ps, Impl impl) {
        add(list, id, group, returns, ps, impl, false, null, false);
    }

    private static void add(List<XacmlFunction> list, String id, String group, String returns, List<XacmlParam> ps, Impl impl,
                            boolean variadic, Integer min, boolean bagResult) {
        int minArgs = min != null ? min : variadic ? ps.size() - 1 : ps.size();
        list.add(new XacmlFunction(id, group, returns, bagResult, ps, variadic, minArgs, args -> {
            Object[] values = new Object[args.size()];
            for (int i = 0; i < values.length; i++) values[i] = args.get(i).get();
            return impl.apply(values);
        }, false));
    }

    private static XacmlParam p(String type) { return XacmlParam.of(type); }
    private static XacmlParam b(String type) { return XacmlParam.bag(type); }
    private static String s(String type) { return DataTypes.shortName(type); }

    private static void build(List<XacmlFunction> list) {
        // ── Equality ──────────────────────────────────────────────────────────────────────────────
        for (String t : concat(TYPES1, TYPES3)) {
            add(list, (TYPES3.contains(t) ? F3 : F1) + s(t) + "-equal", "Equality", BOOL, List.of(p(t), p(t)),
                    a -> XacmlValues.bool(XacmlValues.areEqual(v(a[0], t), v(a[1], t))));
        }
        add(list, F3 + "string-equal-ignore-case", "Equality", BOOL, List.of(p(STR), p(STR)),
                a -> XacmlValues.bool(str(a[0]).equalsIgnoreCase(str(a[1]))));

        // ── Arithmetic ────────────────────────────────────────────────────────────────────────────
        add(list, F1 + "integer-add", "Arithmetic", INT, List.of(p(INT), p(INT), p(INT)), a -> {
            BigInteger sum = integer(a[0]);
            for (int i = 1; i < a.length; i++) sum = sum.add(integer(a[i]));
            return XacmlValues.integer(sum);
        }, true, null, false);
        add(list, F1 + "double-add", "Arithmetic", DBL, List.of(p(DBL), p(DBL), p(DBL)), a -> {
            double sum = 0;
            for (Object o : a) sum += dbl(o);
            return XacmlValues.dbl(sum);
        }, true, null, false);
        add(list, F1 + "integer-subtract", "Arithmetic", INT, List.of(p(INT), p(INT)), a -> XacmlValues.integer(integer(a[0]).subtract(integer(a[1]))));
        add(list, F1 + "double-subtract", "Arithmetic", DBL, List.of(p(DBL), p(DBL)), a -> XacmlValues.dbl(dbl(a[0]) - dbl(a[1])));
        add(list, F1 + "integer-multiply", "Arithmetic", INT, List.of(p(INT), p(INT), p(INT)), a -> {
            BigInteger product = integer(a[0]);
            for (int i = 1; i < a.length; i++) product = product.multiply(integer(a[i]));
            return XacmlValues.integer(product);
        }, true, null, false);
        add(list, F1 + "double-multiply", "Arithmetic", DBL, List.of(p(DBL), p(DBL), p(DBL)), a -> {
            double product = dbl(a[0]);
            for (int i = 1; i < a.length; i++) product *= dbl(a[i]);
            return XacmlValues.dbl(product);
        }, true, null, false);
        add(list, F1 + "integer-divide", "Arithmetic", INT, List.of(p(INT), p(INT)), a -> {
            if (integer(a[1]).signum() == 0) throw XacmlIndeterminateException.processing("integer-divide: division by zero.");
            return XacmlValues.integer(integer(a[0]).divide(integer(a[1])));
        });
        add(list, F1 + "double-divide", "Arithmetic", DBL, List.of(p(DBL), p(DBL)), a -> {
            if (dbl(a[1]) == 0) throw XacmlIndeterminateException.processing("double-divide: division by zero.");
            return XacmlValues.dbl(dbl(a[0]) / dbl(a[1]));
        });
        add(list, F1 + "integer-mod", "Arithmetic", INT, List.of(p(INT), p(INT)), a -> {
            if (integer(a[1]).signum() == 0) throw XacmlIndeterminateException.processing("integer-mod: division by zero.");
            return XacmlValues.integer(integer(a[0]).remainder(integer(a[1])));
        });
        add(list, F1 + "integer-abs", "Arithmetic", INT, List.of(p(INT)), a -> XacmlValues.integer(integer(a[0]).abs()));
        add(list, F1 + "double-abs", "Arithmetic", DBL, List.of(p(DBL)), a -> XacmlValues.dbl(Math.abs(dbl(a[0]))));
        add(list, F1 + "round", "Arithmetic", DBL, List.of(p(DBL)), a -> XacmlValues.dbl(Math.rint(dbl(a[0]))));
        add(list, F1 + "floor", "Arithmetic", DBL, List.of(p(DBL)), a -> XacmlValues.dbl(Math.floor(dbl(a[0]))));

        // ── String and numeric conversion ─────────────────────────────────────────────────────────
        add(list, F1 + "string-normalize-space", "String conversion", STR, List.of(p(STR)), a -> XacmlValues.string(str(a[0]).strip()));
        add(list, F1 + "string-normalize-to-lower-case", "String conversion", STR, List.of(p(STR)),
                a -> XacmlValues.string(str(a[0]).toLowerCase(Locale.ROOT)));
        add(list, F1 + "double-to-integer", "Numeric conversion", INT, List.of(p(DBL)), a -> {
            double d = dbl(a[0]);
            if (!Double.isFinite(d)) throw XacmlIndeterminateException.processing("double-to-integer: the value is not finite.");
            return XacmlValues.integer(new BigDecimal(d).toBigInteger());
        });
        add(list, F1 + "integer-to-double", "Numeric conversion", DBL, List.of(p(INT)), a -> XacmlValues.dbl(integer(a[0]).doubleValue()));

        // ── Logical (arguments are evaluated left to right and evaluation stops once the result is known) ──
        list.add(new XacmlFunction(F1 + "or", "Logical", BOOL, false, List.of(p(BOOL)), true, 0, args -> {
            for (Supplier<Object> arg : args) if (bool(arg.get())) return XacmlValues.bool(true);
            return XacmlValues.bool(false);
        }, false));
        list.add(new XacmlFunction(F1 + "and", "Logical", BOOL, false, List.of(p(BOOL)), true, 0, args -> {
            for (Supplier<Object> arg : args) if (!bool(arg.get())) return XacmlValues.bool(false);
            return XacmlValues.bool(true);
        }, false));
        list.add(new XacmlFunction(F1 + "n-of", "Logical", BOOL, false, List.of(p(INT), p(BOOL)), true, 1, args -> {
            BigInteger needed = integer(args.get(0).get());
            if (needed.compareTo(BigInteger.valueOf(args.size() - 1)) > 0)
                throw XacmlIndeterminateException.processing("n-of: fewer arguments than the number required to be true.");
            BigInteger count = BigInteger.ZERO;
            for (int i = 1; i < args.size() && count.compareTo(needed) < 0; i++)
                if (bool(args.get(i).get())) count = count.add(BigInteger.ONE);
            return XacmlValues.bool(count.compareTo(needed) >= 0);
        }, false));
        add(list, F1 + "not", "Logical", BOOL, List.of(p(BOOL)), a -> XacmlValues.bool(!bool(a[0])));

        // ── Comparison ────────────────────────────────────────────────────────────────────────────
        for (String t : List.of(INT, DBL, STR, DataTypes.TIME, DataTypes.DATE, DataTypes.DATE_TIME)) {
            String group = t.equals(INT) || t.equals(DBL) ? "Numeric comparison" : "Non-numeric comparison";
            add(list, F1 + s(t) + "-greater-than", group, BOOL, List.of(p(t), p(t)), a -> XacmlValues.bool(XacmlValues.compare(v(a[0], t), v(a[1], t)) > 0));
            add(list, F1 + s(t) + "-greater-than-or-equal", group, BOOL, List.of(p(t), p(t)), a -> XacmlValues.bool(XacmlValues.compare(v(a[0], t), v(a[1], t)) >= 0));
            add(list, F1 + s(t) + "-less-than", group, BOOL, List.of(p(t), p(t)), a -> XacmlValues.bool(XacmlValues.compare(v(a[0], t), v(a[1], t)) < 0));
            add(list, F1 + s(t) + "-less-than-or-equal", group, BOOL, List.of(p(t), p(t)), a -> XacmlValues.bool(XacmlValues.compare(v(a[0], t), v(a[1], t)) <= 0));
        }
        add(list, F2 + "time-in-range", "Non-numeric comparison", BOOL, List.of(p(DataTypes.TIME), p(DataTypes.TIME), p(DataTypes.TIME)), a -> {
            long time = ((XTime) v(a[0], DataTypes.TIME).raw()).utc();
            long low = ((XTime) v(a[1], DataTypes.TIME).raw()).utc();
            long high = ((XTime) v(a[2], DataTypes.TIME).raw()).utc();
            // A range whose upper bound is earlier than its lower bound runs past midnight.
            return XacmlValues.bool(low <= high ? low <= time && time <= high : time >= low || time <= high);
        });

        // ── Date and time arithmetic ──────────────────────────────────────────────────────────────
        String arith = "Date and time arithmetic";
        add(list, F3 + "dateTime-add-dayTimeDuration", arith, DataTypes.DATE_TIME, List.of(p(DataTypes.DATE_TIME), p(DataTypes.DAY_TIME_DURATION)), a -> dateTimePlus(a, 1));
        add(list, F3 + "dateTime-subtract-dayTimeDuration", arith, DataTypes.DATE_TIME, List.of(p(DataTypes.DATE_TIME), p(DataTypes.DAY_TIME_DURATION)), a -> dateTimePlus(a, -1));
        add(list, F3 + "dateTime-add-yearMonthDuration", arith, DataTypes.DATE_TIME, List.of(p(DataTypes.DATE_TIME), p(DataTypes.YEAR_MONTH_DURATION)), a -> dateTimePlusMonths(a, 1));
        add(list, F3 + "dateTime-subtract-yearMonthDuration", arith, DataTypes.DATE_TIME, List.of(p(DataTypes.DATE_TIME), p(DataTypes.YEAR_MONTH_DURATION)), a -> dateTimePlusMonths(a, -1));
        add(list, F3 + "date-add-yearMonthDuration", arith, DataTypes.DATE, List.of(p(DataTypes.DATE), p(DataTypes.YEAR_MONTH_DURATION)), a -> datePlusMonths(a, 1));
        add(list, F3 + "date-subtract-yearMonthDuration", arith, DataTypes.DATE, List.of(p(DataTypes.DATE), p(DataTypes.YEAR_MONTH_DURATION)), a -> datePlusMonths(a, -1));

        // ── Bags and sets ─────────────────────────────────────────────────────────────────────────
        for (String t : concat(concat(TYPES1, TYPES3), TYPES2)) {
            String ns = TYPES3.contains(t) ? F3 : TYPES2.contains(t) ? F2 : F1;
            add(list, ns + s(t) + "-one-and-only", "Bag", t, List.of(b(t)), a -> {
                XBag bag = bag(a[0], t);
                if (bag.values().size() != 1)
                    throw XacmlIndeterminateException.processing(s(t) + "-one-and-only: the bag has " + bag.values().size() + " values, not one.");
                return bag.values().get(0);
            });
            add(list, ns + s(t) + "-bag-size", "Bag", INT, List.of(b(t)), a -> XacmlValues.integer(bag(a[0], t).values().size()));
            add(list, ns + s(t) + "-bag", "Bag", t, List.of(p(t)), a -> {
                List<XValue> values = new ArrayList<>();
                for (Object o : a) values.add(v(o, t));
                return new XBag(t, values);
            }, true, 0, true);
            if (TYPES2.contains(t)) continue; // ipAddress and dnsName have no equality, so no is-in or set functions
            add(list, ns + s(t) + "-is-in", "Bag", BOOL, List.of(p(t), b(t)), a -> XacmlValues.bool(contains(bag(a[1], t), v(a[0], t))));
            add(list, ns + s(t) + "-intersection", "Set", t, List.of(b(t), b(t)), a -> {
                XBag x = bag(a[0], t), y = bag(a[1], t);
                return new XBag(t, distinct(x.values().stream().filter(v -> contains(y, v)).toList()));
            }, false, null, true);
            add(list, ns + s(t) + "-at-least-one-member-of", "Set", BOOL, List.of(b(t), b(t)), a -> {
                XBag x = bag(a[0], t), y = bag(a[1], t);
                return XacmlValues.bool(x.values().stream().anyMatch(v -> contains(y, v)));
            });
            add(list, ns + s(t) + "-union", "Set", t, List.of(b(t), b(t), b(t)), a -> {
                List<XValue> all = new ArrayList<>();
                for (Object o : a) all.addAll(bag(o, t).values());
                return new XBag(t, distinct(all));
            }, true, null, true);
            add(list, ns + s(t) + "-subset", "Set", BOOL, List.of(b(t), b(t)), a -> {
                XBag x = bag(a[0], t), y = bag(a[1], t);
                return XacmlValues.bool(x.values().stream().allMatch(v -> contains(y, v)));
            });
            add(list, ns + s(t) + "-set-equals", "Set", BOOL, List.of(b(t), b(t)), a -> {
                XBag x = bag(a[0], t), y = bag(a[1], t);
                return XacmlValues.bool(x.values().stream().allMatch(v -> contains(y, v)) && y.values().stream().allMatch(v -> contains(x, v)));
            });
        }

        // ── Higher-order bag functions ────────────────────────────────────────────────────────────
        higherOrder(list, F3 + "any-of", BOOL, false, (f, a) -> {
            for (Object r : overOneBag(f, a)) if (bool(r)) return XacmlValues.bool(true);
            return XacmlValues.bool(false);
        });
        higherOrder(list, F3 + "all-of", BOOL, false, (f, a) -> {
            for (Object r : overOneBag(f, a)) if (!bool(r)) return XacmlValues.bool(false);
            return XacmlValues.bool(true);
        });
        higherOrder(list, F3 + "any-of-any", BOOL, false, (f, a) -> {
            List<List<Object>> sets = new ArrayList<>();
            for (Object o : a) sets.add(elements(o));
            return XacmlValues.bool(anyCombination(sets, 0, new ArrayList<>(), combo -> bool(f.invokeWith(combo))));
        });
        // all-of-any: every value of the first bag matches some value of the second; and so on.
        higherOrder(list, F1 + "all-of-any", BOOL, false, (f, a) -> twoBags(f, a,
                (x, y, pr) -> x.stream().allMatch(xv -> y.stream().anyMatch(yv -> pr.test(xv, yv)))));
        higherOrder(list, F1 + "any-of-all", BOOL, false, (f, a) -> twoBags(f, a,
                (x, y, pr) -> x.stream().anyMatch(xv -> y.stream().allMatch(yv -> pr.test(xv, yv)))));
        higherOrder(list, F1 + "all-of-all", BOOL, false, (f, a) -> twoBags(f, a,
                (x, y, pr) -> x.stream().allMatch(xv -> y.stream().allMatch(yv -> pr.test(xv, yv)))));
        higherOrder(list, F3 + "map", null, true, (f, a) -> {
            List<XValue> results = new ArrayList<>();
            for (Object r : overOneBag(f, a)) {
                if (!(r instanceof XValue xv)) throw XacmlIndeterminateException.processing("map: the function must return a primitive value.");
                results.add(xv);
            }
            String type = f.returnType() != null ? f.returnType() : results.isEmpty() ? DataTypes.STRING : results.get(0).dataType();
            return new XBag(type, results);
        });

        // ── Regular expressions and special matches ───────────────────────────────────────────────
        add(list, F1 + "string-regexp-match", "Regular expression", BOOL, List.of(p(STR), p(STR)), a -> regexMatch(a[0], v(a[1], STR)));
        for (String t : List.of(DataTypes.ANY_URI, DataTypes.IP_ADDRESS, DataTypes.DNS_NAME, DataTypes.RFC822_NAME, DataTypes.X500_NAME)) {
            add(list, F2 + s(t) + "-regexp-match", "Regular expression", BOOL, List.of(p(STR), p(t)), a -> regexMatch(a[0], v(a[1], t)));
        }
        add(list, F1 + "x500Name-match", "Special match", BOOL, List.of(p(DataTypes.X500_NAME), p(DataTypes.X500_NAME)), a -> {
            XX500Name x = (XX500Name) v(a[0], DataTypes.X500_NAME).raw();
            XX500Name y = (XX500Name) v(a[1], DataTypes.X500_NAME).raw();
            // True when the first name is a terminal sequence of the second (the second is within its subtree).
            int n = x.rdns().size(), m = y.rdns().size();
            return XacmlValues.bool(n <= m && y.rdns().subList(m - n, m).equals(x.rdns()));
        });
        add(list, F1 + "rfc822Name-match", "Special match", BOOL, List.of(p(STR), p(DataTypes.RFC822_NAME)), a -> {
            String pattern = str(a[0]);
            XRfc822Name name = (XRfc822Name) v(a[1], DataTypes.RFC822_NAME).raw();
            int at = pattern.lastIndexOf('@');
            boolean result = at >= 0
                    ? pattern.substring(0, at).equals(name.local()) && pattern.substring(at + 1).equalsIgnoreCase(name.domain())
                    : pattern.startsWith(".") ? name.domain().toLowerCase(Locale.ROOT).endsWith(pattern.toLowerCase(Locale.ROOT))
                    : pattern.equalsIgnoreCase(name.domain());
            return XacmlValues.bool(result);
        });

        // ── String functions ──────────────────────────────────────────────────────────────────────
        add(list, F2 + "string-concatenate", "String", STR, List.of(p(STR), p(STR), p(STR)), a -> {
            StringBuilder sb = new StringBuilder();
            for (Object o : a) sb.append(str(o));
            return XacmlValues.string(sb.toString());
        }, true, null, false);
        for (String t : List.of(BOOL, INT, DBL, DataTypes.TIME, DataTypes.DATE, DataTypes.DATE_TIME, DataTypes.ANY_URI,
                DataTypes.DAY_TIME_DURATION, DataTypes.YEAR_MONTH_DURATION, DataTypes.X500_NAME, DataTypes.RFC822_NAME,
                DataTypes.IP_ADDRESS, DataTypes.DNS_NAME)) {
            add(list, F3 + s(t) + "-from-string", "String", t, List.of(p(STR)), a -> XacmlValues.parse(t, str(a[0])));
            add(list, F3 + "string-from-" + s(t), "String", STR, List.of(p(t)), a -> XacmlValues.string(XacmlValues.format(v(a[0], t))));
        }
        Map<String, BiPredicate<String, String>> tests = new LinkedHashMap<>();
        tests.put("starts-with", (sub, x) -> x.startsWith(sub));
        tests.put("ends-with", (sub, x) -> x.endsWith(sub));
        tests.put("contains", (sub, x) -> x.contains(sub));
        for (Map.Entry<String, BiPredicate<String, String>> e : tests.entrySet()) {
            BiPredicate<String, String> test = e.getValue();
            // f(a, b) is true when b starts with / ends with / contains a.
            add(list, F3 + "string-" + e.getKey(), "String", BOOL, List.of(p(STR), p(STR)), a -> XacmlValues.bool(test.test(str(a[0]), str(a[1]))));
            add(list, F3 + "anyURI-" + e.getKey(), "String", BOOL, List.of(p(STR), p(DataTypes.ANY_URI)),
                    a -> XacmlValues.bool(test.test(str(a[0]), (String) v(a[1], DataTypes.ANY_URI).raw())));
        }
        add(list, F3 + "string-substring", "String", STR, List.of(p(STR), p(INT), p(INT)), a -> substring(str(a[0]), a[1], a[2]));
        add(list, F3 + "anyURI-substring", "String", STR, List.of(p(DataTypes.ANY_URI), p(INT), p(INT)),
                a -> substring((String) v(a[0], DataTypes.ANY_URI).raw(), a[1], a[2]));
    }

    private interface HigherOrderImpl {
        Object apply(XacmlFunction f, Object[] rest);
    }

    private static void higherOrder(List<XacmlFunction> list, String id, String returns, boolean bagResult, HigherOrderImpl impl) {
        String name = id.substring(id.lastIndexOf(':') + 1);
        list.add(new XacmlFunction(id, "Higher-order", returns, bagResult, List.of(XacmlParam.function()), false, 2, args -> {
            Object[] values = new Object[args.size()];
            for (int i = 0; i < values.length; i++) values[i] = args.get(i).get();
            if (!(values[0] instanceof XFunctionRef f))
                throw XacmlIndeterminateException.processing(name + ": the first argument must be a function.");
            return impl.apply(f.function(), Arrays.copyOfRange(values, 1, values.length));
        }, true));
    }

    // ── Argument helpers ──────────────────────────────────────────────────────────────────────────

    private static List<String> concat(List<String> a, List<String> b) {
        List<String> r = new ArrayList<>(a);
        r.addAll(b);
        return r;
    }

    private static XValue v(Object arg, String dataType) {
        if (arg instanceof XValue v && v.dataType().equals(dataType)) return v;
        throw XacmlIndeterminateException.processing("Expected a " + DataTypes.shortName(dataType) + " value but got " + describe(arg) + ".");
    }

    private static XBag bag(Object arg, String dataType) {
        if (arg instanceof XBag b && (b.dataType().equals(dataType) || b.values().isEmpty())) return b;
        throw XacmlIndeterminateException.processing("Expected a bag of " + DataTypes.shortName(dataType) + " but got " + describe(arg) + ".");
    }

    private static String describe(Object arg) {
        if (arg instanceof XValue v) return "a " + DataTypes.shortName(v.dataType()) + " value";
        if (arg instanceof XBag b) return "a bag of " + DataTypes.shortName(b.dataType());
        if (arg instanceof XFunctionRef) return "a function";
        return "an unknown value";
    }

    private static String str(Object arg) { return (String) v(arg, STR).raw(); }
    private static boolean bool(Object arg) { return (Boolean) v(arg, BOOL).raw(); }
    private static BigInteger integer(Object arg) { return (BigInteger) v(arg, INT).raw(); }
    private static double dbl(Object arg) { return (Double) v(arg, DBL).raw(); }

    private static boolean contains(XBag bag, XValue value) {
        for (XValue v : bag.values()) if (XacmlValues.areEqual(v, value)) return true;
        return false;
    }

    private static List<XValue> distinct(List<XValue> values) {
        List<XValue> result = new ArrayList<>();
        for (XValue v : values)
            if (result.stream().noneMatch(r -> XacmlValues.areEqual(r, v))) result.add(v);
        return result;
    }

    private static List<Object> elements(Object arg) {
        return arg instanceof XBag b ? new ArrayList<>(b.values()) : List.of(arg);
    }

    /** any-of, all-of and map: apply the function to the primitive arguments and each value of the one bag argument (lazily). */
    private static Iterable<Object> overOneBag(XacmlFunction f, Object[] args) {
        int index = -1, bags = 0;
        for (int i = 0; i < args.length; i++)
            if (args[i] instanceof XBag) {
                bags++;
                index = i;
            }
        if (bags != 1) throw XacmlIndeterminateException.processing("Exactly one argument after the function must be a bag.");
        int bagIndex = index;
        List<XValue> values = ((XBag) args[bagIndex]).values();
        return () -> new Iterator<>() {
            private int next;

            @Override
            public boolean hasNext() {
                return next < values.size();
            }

            @Override
            public Object next() {
                Object[] call = args.clone();
                call[bagIndex] = values.get(next++);
                return f.invokeWith(Arrays.asList(call));
            }
        };
    }

    private interface TwoBagCombine {
        boolean combine(List<XValue> x, List<XValue> y, BiPredicate<XValue, XValue> p);
    }

    private static XValue twoBags(XacmlFunction f, Object[] args, TwoBagCombine combine) {
        if (args.length == 2 && args[0] instanceof XBag x && args[1] instanceof XBag y)
            return XacmlValues.bool(combine.combine(x.values(), y.values(), (a, b) -> bool(f.invokeWith(List.of(a, b)))));
        throw XacmlIndeterminateException.processing("Expected a function and two bags (applying " + f.name() + ").");
    }

    private static boolean anyCombination(List<List<Object>> sets, int index, List<Object> current, Predicate<List<Object>> test) {
        if (index == sets.size()) return test.test(new ArrayList<>(current));
        for (Object v : sets.get(index)) {
            current.add(v);
            boolean found = anyCombination(sets, index + 1, current, test);
            current.remove(current.size() - 1);
            if (found) return true;
        }
        return false;
    }

    private static XValue regexMatch(Object pattern, XValue value) {
        Pattern regex;
        try {
            regex = Pattern.compile(str(pattern));
        } catch (PatternSyntaxException ex) {
            throw XacmlIndeterminateException.processing("Invalid regular expression: " + ex.getDescription());
        }
        try {
            CharSequence input = new DeadlineCharSequence(XacmlValues.text(value), System.nanoTime() + REGEX_TIMEOUT_NANOS);
            return XacmlValues.bool(regex.matcher(input).find());
        } catch (DeadlineCharSequence.TimeoutException ex) {
            throw XacmlIndeterminateException.processing("The regular expression took too long to evaluate.");
        } catch (StackOverflowError ex) {
            throw XacmlIndeterminateException.processing("The regular expression is too complex to evaluate.");
        }
    }

    private static XValue substring(String text, Object begin, Object end) {
        BigInteger b = integer(begin), e = integer(end);
        if (e.equals(BigInteger.valueOf(-1))) e = BigInteger.valueOf(text.length());
        BigInteger len = BigInteger.valueOf(text.length());
        if (b.signum() < 0 || b.compareTo(len) > 0 || e.compareTo(b) < 0 || e.compareTo(len) > 0)
            throw XacmlIndeterminateException.processing("substring: positions " + b + ".." + e + " are outside the string.");
        return XacmlValues.string(text.substring(b.intValue(), e.intValue()));
    }

    private static XValue dateTimePlus(Object[] a, int sign) {
        XDateTime dt = (XDateTime) v(a[0], DataTypes.DATE_TIME).raw();
        Duration span = (Duration) v(a[1], DataTypes.DAY_TIME_DURATION).raw();
        return new XValue(DataTypes.DATE_TIME, new XDateTime(sign > 0 ? dt.value().plus(span) : dt.value().minus(span), dt.hasOffset()));
    }

    private static XValue dateTimePlusMonths(Object[] a, int sign) {
        XDateTime dt = (XDateTime) v(a[0], DataTypes.DATE_TIME).raw();
        int months = (Integer) v(a[1], DataTypes.YEAR_MONTH_DURATION).raw();
        return new XValue(DataTypes.DATE_TIME, new XDateTime(dt.value().plusMonths((long) sign * months), dt.hasOffset()));
    }

    private static XValue datePlusMonths(Object[] a, int sign) {
        XDate d = (XDate) v(a[0], DataTypes.DATE).raw();
        int months = (Integer) v(a[1], DataTypes.YEAR_MONTH_DURATION).raw();
        return new XValue(DataTypes.DATE, new XDate(d.date().plusMonths((long) sign * months), d.offset()));
    }
}

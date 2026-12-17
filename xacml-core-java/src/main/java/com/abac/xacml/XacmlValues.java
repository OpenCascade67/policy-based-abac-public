package com.abac.xacml;

import com.abac.xacml.XacmlIds.DataTypes;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parsing, formatting, equality and ordering of primitive values. Parsed forms: string, anyURI, ipAddress and dnsName
 * are {@link String}; boolean {@link Boolean}; integer {@link BigInteger}; double {@link Double}; time {@link XTime};
 * date {@link XDate}; dateTime {@link XDateTime}; hexBinary and base64Binary {@code byte[]}; dayTimeDuration
 * {@link Duration}; yearMonthDuration {@link Integer} months; x500Name {@link XX500Name}; rfc822Name
 * {@link XRfc822Name}.
 */
public final class XacmlValues {

    private static final Pattern INTEGER = Pattern.compile("^[+-]?\\d+$");
    private static final Pattern DOUBLE = Pattern.compile("^[+-]?(\\d+(\\.\\d*)?|\\.\\d+)([eE][+-]?\\d+)?$");
    private static final Pattern HEX = Pattern.compile("^[0-9a-fA-F]*$");
    private static final Pattern TIME = Pattern.compile("^(?<time>\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?)(?<tz>Z|[+-]\\d{2}:\\d{2})?$");
    private static final Pattern DATE = Pattern.compile("^(?<date>\\d{4}-\\d{2}-\\d{2})(?<tz>Z|[+-]\\d{2}:\\d{2})?$");
    private static final Pattern DATE_TIME = Pattern.compile(
            "^(?<date>\\d{4}-\\d{2}-\\d{2})T(?<time>\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?)(?<tz>Z|[+-]\\d{2}:\\d{2})?$");
    private static final Pattern DAY_TIME_DURATION = Pattern.compile(
            "^-?P((?<d>\\d+)D)?(T((?<h>\\d+)H)?((?<m>\\d+)M)?((?<s>\\d+(\\.\\d+)?)S)?)?$");
    private static final Pattern YEAR_MONTH_DURATION = Pattern.compile("^-?P((?<y>\\d+)Y)?((?<mo>\\d+)M)?$");
    private static final Pattern DNS_NAME = Pattern.compile(
            "^(\\*\\.)?[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)*(:(\\d+)?(-(\\d+)?)?)?$");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern SPACES = Pattern.compile(" {2,}");
    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ofPattern("uuuu-MM-dd", Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT);
    private static final BigDecimal NANOS = BigDecimal.valueOf(1_000_000_000L);

    private XacmlValues() {
    }

    public static XValue string(String value) { return new XValue(DataTypes.STRING, value); }
    public static XValue bool(boolean value) { return new XValue(DataTypes.BOOLEAN, value); }
    public static XValue integer(BigInteger value) { return new XValue(DataTypes.INTEGER, value); }
    public static XValue integer(long value) { return new XValue(DataTypes.INTEGER, BigInteger.valueOf(value)); }
    public static XValue dbl(double value) { return new XValue(DataTypes.DOUBLE, value); }

    public static boolean isSupported(String dataType) {
        return DataTypes.ALL.stream().anyMatch(t -> t.id().equals(dataType));
    }

    /** The value, or null when the text is not valid for the data type. */
    public static XValue tryParse(String dataType, String text) {
        try {
            return parse(dataType, text);
        } catch (XacmlIndeterminateException ex) {
            return null;
        }
    }

    /** Why the text is not valid for the data type, or null when it is. */
    public static String parseError(String dataType, String text) {
        try {
            parse(dataType, text);
            return null;
        } catch (XacmlIndeterminateException ex) {
            return ex.getMessage();
        }
    }

    /** Parses the XML Schema / XACML lexical form; throws a syntax-error Indeterminate when invalid. */
    public static XValue parse(String dataType, String text) {
        if (text == null) text = "";
        String t = DataTypes.STRING.equals(dataType) ? text : text.strip();
        Object raw = switch (dataType == null ? "" : dataType) {
            case DataTypes.STRING -> text;
            case DataTypes.BOOLEAN -> switch (t) {
                case "true", "1" -> Boolean.TRUE;
                case "false", "0" -> Boolean.FALSE;
                default -> null;
            };
            case DataTypes.INTEGER -> INTEGER.matcher(t).matches() ? new BigInteger(t.startsWith("+") ? t.substring(1) : t) : null;
            case DataTypes.DOUBLE -> parseDouble(t);
            case DataTypes.TIME -> parseTime(t);
            case DataTypes.DATE -> parseDate(t);
            case DataTypes.DATE_TIME -> parseDateTime(t);
            case DataTypes.ANY_URI -> t;
            case DataTypes.HEX_BINARY -> t.length() % 2 == 0 && HEX.matcher(t).matches() ? HexFormat.of().parseHex(t) : null;
            case DataTypes.BASE64_BINARY -> parseBase64(t);
            case DataTypes.DAY_TIME_DURATION -> parseDayTimeDuration(t);
            case DataTypes.YEAR_MONTH_DURATION -> parseYearMonthDuration(t);
            case DataTypes.X500_NAME -> parseX500Name(t);
            case DataTypes.RFC822_NAME -> parseRfc822Name(t);
            case DataTypes.IP_ADDRESS -> isIpAddress(t) ? t : null;
            case DataTypes.DNS_NAME -> DNS_NAME.matcher(t).matches() ? t : null;
            default -> throw XacmlIndeterminateException.syntax("Unsupported data type '" + dataType + "'.");
        };
        if (raw == null)
            throw XacmlIndeterminateException.syntax("'" + text + "' is not a valid " + DataTypes.shortName(dataType) + ".");
        return new XValue(dataType, raw);
    }

    /** The canonical lexical form. */
    public static String format(XValue value) {
        Object raw = value.raw();
        if (raw instanceof String s) return s;
        if (raw instanceof Boolean b) return b ? "true" : "false";
        if (raw instanceof BigInteger i) return i.toString();
        if (raw instanceof Double d) return formatDouble(d);
        if (raw instanceof XTime t) return formatTimeOfDay(t.nanosOfDay()) + formatOffset(t.offset());
        if (raw instanceof XDate d) return ISO_DATE.format(d.date()) + formatOffset(d.offset());
        if (raw instanceof XDateTime dt)
            return ISO_DATE.format(dt.value().toLocalDate()) + "T" + formatTimeOfDay(dt.value().toLocalTime().toNanoOfDay())
                    + (dt.hasOffset() ? formatOffset(dt.value().getOffset()) : "");
        if (raw instanceof byte[] bytes)
            return DataTypes.HEX_BINARY.equals(value.dataType()) ? HexFormat.of().withUpperCase().formatHex(bytes)
                    : Base64.getEncoder().encodeToString(bytes);
        if (raw instanceof Duration span) return formatDayTimeDuration(span);
        if (raw instanceof Integer months) return formatYearMonthDuration(months);
        if (raw instanceof XX500Name name) return name.text();
        if (raw instanceof XRfc822Name mail) return mail.local() + "@" + mail.domain();
        return String.valueOf(raw);
    }

    /** Equality as the type's -equal function defines it. */
    public static boolean areEqual(XValue a, XValue b) {
        if (!a.dataType().equals(b.dataType())) return false;
        Object x = a.raw(), y = b.raw();
        if (x instanceof String sx && y instanceof String sy)
            return DataTypes.DNS_NAME.equals(a.dataType()) ? sx.equalsIgnoreCase(sy) : sx.equals(sy);
        if (x instanceof Double dx && y instanceof Double dy)
            return dx.doubleValue() == dy.doubleValue() || (dx.isNaN() && dy.isNaN());
        if (x instanceof XTime tx && y instanceof XTime ty) return tx.utc() == ty.utc();
        if (x instanceof XDate dx && y instanceof XDate dy) return dx.start().equals(dy.start());
        if (x instanceof XDateTime dx && y instanceof XDateTime dy) return dx.value().toInstant().equals(dy.value().toInstant());
        if (x instanceof byte[] bx && y instanceof byte[] by) return Arrays.equals(bx, by);
        if (x instanceof XX500Name nx && y instanceof XX500Name ny) return nx.rdns().equals(ny.rdns());
        if (x instanceof XRfc822Name mx && y instanceof XRfc822Name my)
            return mx.local().equals(my.local()) && mx.domain().equalsIgnoreCase(my.domain());
        return x.equals(y);
    }

    /** Ordering for the comparison functions (string, numeric and temporal types). */
    public static int compare(XValue a, XValue b) {
        Object x = a.raw(), y = b.raw();
        if (x instanceof String sx && y instanceof String sy) return Integer.signum(sx.compareTo(sy));
        if (x instanceof BigInteger ix && y instanceof BigInteger iy) return ix.compareTo(iy);
        if (x instanceof Double dx && y instanceof Double dy) {
            // .NET ordering: NaN first, and 0 equals -0.
            if (dx.isNaN() || dy.isNaN()) return dx.isNaN() ? (dy.isNaN() ? 0 : -1) : 1;
            return dx < dy ? -1 : dx > dy ? 1 : 0;
        }
        if (x instanceof XTime tx && y instanceof XTime ty) return Long.compare(tx.utc(), ty.utc());
        if (x instanceof XDate dx && y instanceof XDate dy) return dx.start().compareTo(dy.start());
        if (x instanceof XDateTime dx && y instanceof XDateTime dy) return dx.value().toInstant().compareTo(dy.value().toInstant());
        if (x instanceof Duration dx && y instanceof Duration dy) return dx.compareTo(dy);
        if (x instanceof Integer mx && y instanceof Integer my) return Integer.compare(mx, my);
        throw XacmlIndeterminateException.processing("Values of type " + DataTypes.shortName(a.dataType()) + " and "
                + DataTypes.shortName(b.dataType()) + " cannot be compared.");
    }

    /** The string a regexp-match function matches against (x500Name and rfc822Name use their text form). */
    public static String text(XValue value) {
        return format(value);
    }

    // ── Formatting helpers ──────────────────────────────────────────────────────────────────────────

    /** The shortest text that reads back as the same double, in the style .NET's "R" format uses. */
    public static String formatDouble(double d) {
        if (Double.isNaN(d)) return "NaN";
        if (Double.isInfinite(d)) return d > 0 ? "INF" : "-INF";
        if (d == 0) return (1 / d) < 0 ? "-0" : "0";
        BigDecimal bd = new BigDecimal(Double.toString(Math.abs(d))).stripTrailingZeros();
        String digits = bd.unscaledValue().toString();
        int exponent = digits.length() - 1 - bd.scale();
        String sign = d < 0 ? "-" : "";
        if (exponent >= 15 || exponent < -4) {
            String mantissa = digits.length() > 1 ? digits.charAt(0) + "." + digits.substring(1) : digits;
            int abs = Math.abs(exponent);
            return sign + mantissa + "E" + (exponent < 0 ? "-" : "+") + (abs < 10 ? "0" : "") + abs;
        }
        return sign + bd.toPlainString();
    }

    public static String formatOffset(ZoneOffset offset) {
        if (offset == null) return "";
        int total = offset.getTotalSeconds();
        if (total == 0) return "Z";
        int abs = Math.abs(total);
        return (total < 0 ? "-" : "+") + String.format(Locale.ROOT, "%02d:%02d", abs / 3600, (abs / 60) % 60);
    }

    private static String formatTimeOfDay(long nanos) {
        long hours = (nanos / 3_600_000_000_000L) % 24;
        long minutes = (nanos / 60_000_000_000L) % 60;
        long seconds = (nanos / 1_000_000_000L) % 60;
        long fraction = nanos % 1_000_000_000L;
        String text = String.format(Locale.ROOT, "%02d:%02d:%02d", hours, minutes, seconds);
        if (fraction == 0) return text;
        String f = String.format(Locale.ROOT, "%09d", fraction).replaceAll("0+$", "");
        return text + "." + f;
    }

    private static String formatDayTimeDuration(Duration span) {
        if (span.isZero()) return "PT0S";
        Duration d = span.abs();
        StringBuilder sb = new StringBuilder(span.isNegative() ? "-P" : "P");
        long days = d.toDays();
        if (days > 0) sb.append(days).append('D');
        int hours = d.toHoursPart(), minutes = d.toMinutesPart(), seconds = d.toSecondsPart(), nanos = d.toNanosPart();
        if (hours > 0 || minutes > 0 || seconds > 0 || nanos != 0) {
            sb.append('T');
            if (hours > 0) sb.append(hours).append('H');
            if (minutes > 0) sb.append(minutes).append('M');
            if (seconds > 0 || nanos > 0) {
                BigDecimal s = BigDecimal.valueOf(seconds).add(BigDecimal.valueOf(nanos).divide(NANOS)).stripTrailingZeros();
                sb.append(s.toPlainString()).append('S');
            }
        }
        return sb.toString();
    }

    private static String formatYearMonthDuration(int months) {
        if (months == 0) return "P0M";
        long abs = Math.abs((long) months);
        StringBuilder sb = new StringBuilder(months < 0 ? "-P" : "P");
        if (abs / 12 > 0) sb.append(abs / 12).append('Y');
        if (abs % 12 > 0) sb.append(abs % 12).append('M');
        return sb.toString();
    }

    // ── Parsing helpers ─────────────────────────────────────────────────────────────────────────────

    private static Object parseDouble(String t) {
        return switch (t) {
            case "INF", "+INF" -> Double.POSITIVE_INFINITY;
            case "-INF" -> Double.NEGATIVE_INFINITY;
            case "NaN" -> Double.NaN;
            default -> {
                if (!DOUBLE.matcher(t).matches()) yield null;
                try {
                    yield Double.parseDouble(t);
                } catch (NumberFormatException e) {
                    yield null;
                }
            }
        };
    }

    private static Object parseTime(String t) {
        Matcher m = TIME.matcher(t);
        if (!m.matches()) return null;
        Long time = timeOfDay(m.group("time"));
        ZoneOffset[] offset = new ZoneOffset[1];
        if (time == null || !offset(m.group("tz"), offset)) return null;
        return new XTime(time, offset[0]);
    }

    private static Object parseDate(String t) {
        Matcher m = DATE.matcher(t);
        if (!m.matches()) return null;
        LocalDate date = date(m.group("date"));
        ZoneOffset[] offset = new ZoneOffset[1];
        if (date == null || !offset(m.group("tz"), offset)) return null;
        return new XDate(date, offset[0]);
    }

    private static Object parseDateTime(String t) {
        Matcher m = DATE_TIME.matcher(t);
        if (!m.matches()) return null;
        LocalDate date = date(m.group("date"));
        Long time = timeOfDay(m.group("time"));
        ZoneOffset[] offset = new ZoneOffset[1];
        if (date == null || time == null || !offset(m.group("tz"), offset)) return null;
        // 24:00:00 is the first instant of the next day.
        OffsetDateTime value = date.atStartOfDay().atOffset(offset[0] == null ? ZoneOffset.UTC : offset[0]).plusNanos(time);
        return new XDateTime(value, offset[0] != null);
    }

    /** Nanoseconds since midnight for "hh:mm:ss[.fff]", or null when out of range. */
    private static Long timeOfDay(String text) {
        String[] parts = text.split(":");
        int h = Integer.parseInt(parts[0]);
        int min = Integer.parseInt(parts[1]);
        BigDecimal sec = new BigDecimal(parts[2]);
        if (h == 24 && min == 0 && sec.signum() == 0) return 24 * 3_600_000_000_000L;
        if (h > 23 || min > 59 || sec.compareTo(BigDecimal.valueOf(60)) >= 0) return null;
        return (h * 3600L + min * 60L) * 1_000_000_000L + sec.multiply(NANOS).longValue();
    }

    private static LocalDate date(String text) {
        try {
            return LocalDate.parse(text, ISO_DATE);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static boolean offset(String text, ZoneOffset[] result) {
        result[0] = null;
        if (text == null || text.isEmpty()) return true;
        if (text.equals("Z")) {
            result[0] = ZoneOffset.UTC;
            return true;
        }
        int sign = text.charAt(0) == '-' ? -1 : 1;
        String[] hm = text.substring(1).split(":");
        int h = Integer.parseInt(hm[0]);
        int m = Integer.parseInt(hm[1]);
        if (h > 14 || m > 59) return false;
        result[0] = ZoneOffset.ofTotalSeconds(sign * (h * 3600 + m * 60));
        return true;
    }

    private static Object parseBase64(String t) {
        try {
            return Base64.getDecoder().decode(WHITESPACE.matcher(t).replaceAll(""));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Object parseDayTimeDuration(String t) {
        Matcher m = DAY_TIME_DURATION.matcher(t);
        if (!m.matches() || t.endsWith("P") || t.endsWith("T")) return null;
        BigDecimal seconds = part(m, "d").multiply(BigDecimal.valueOf(86400))
                .add(part(m, "h").multiply(BigDecimal.valueOf(3600)))
                .add(part(m, "m").multiply(BigDecimal.valueOf(60)))
                .add(part(m, "s"));
        if (t.startsWith("-")) seconds = seconds.negate();
        try {
            BigDecimal whole = seconds.setScale(0, java.math.RoundingMode.FLOOR);
            long nanos = seconds.subtract(whole).multiply(NANOS).longValue();
            return Duration.ofSeconds(whole.longValueExact(), nanos);
        } catch (ArithmeticException e) {
            return null;
        }
    }

    private static BigDecimal part(Matcher m, String name) {
        String g = m.group(name);
        return g == null ? BigDecimal.ZERO : new BigDecimal(g);
    }

    private static Object parseYearMonthDuration(String t) {
        Matcher m = YEAR_MONTH_DURATION.matcher(t);
        if (!m.matches() || t.endsWith("P")) return null;
        BigInteger months = BigInteger.ZERO;
        if (m.group("y") != null) months = new BigInteger(m.group("y")).multiply(BigInteger.valueOf(12));
        if (m.group("mo") != null) months = months.add(new BigInteger(m.group("mo")));
        if (months.compareTo(BigInteger.valueOf(Integer.MAX_VALUE)) > 0) return null;
        return months.intValue() * (t.startsWith("-") ? -1 : 1);
    }

    /** Splits on unescaped commas (and semicolons, as RFC 1779 allows); trims; lower-cases attribute types and values. */
    private static Object parseX500Name(String t) {
        if (t.isEmpty()) return null;
        List<String> rdns = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '\\' && i + 1 < t.length()) {
                current.append(c).append(t.charAt(++i));
                continue;
            }
            if (c == ',' || c == ';') {
                rdns.add(current.toString());
                current.setLength(0);
                continue;
            }
            current.append(c);
        }
        rdns.add(current.toString());
        List<String> normalised = new ArrayList<>();
        for (String rdn : rdns) {
            int eq = rdn.indexOf('=');
            if (eq <= 0) return null;
            String type = rdn.substring(0, eq).strip().toLowerCase(Locale.ROOT);
            String val = SPACES.matcher(rdn.substring(eq + 1).strip()).replaceAll(" ").toLowerCase(Locale.ROOT);
            normalised.add(type + "=" + val);
        }
        return new XX500Name(t, List.copyOf(normalised));
    }

    private static Object parseRfc822Name(String t) {
        int at = t.lastIndexOf('@');
        return at <= 0 || at == t.length() - 1 || t.contains(" ") ? null
                : new XRfc822Name(t.substring(0, at), t.substring(at + 1));
    }

    /** IPv4 "address[/mask][:portrange]" or IPv6 "[address][/[mask]][:portrange]". */
    private static boolean isIpAddress(String t) {
        if (t.startsWith("[")) {
            int close = t.indexOf(']');
            return close > 1 && isIpv6(t.substring(1, close));
        }
        String address = t.split("[/:]", -1)[0];
        return isIpv4(address);
    }

    static boolean isIpv4(String address) {
        String[] parts = address.split("\\.", -1);
        if (parts.length != 4) return false;
        for (String p : parts) {
            if (p.isEmpty() || p.length() > 3 || !p.chars().allMatch(Character::isDigit)) return false;
            if (Integer.parseInt(p) > 255) return false;
        }
        return true;
    }

    /** Validates an IPv6 literal (optionally with an embedded IPv4 tail and a %zone) without any name lookup. */
    static boolean isIpv6(String address) {
        int zone = address.indexOf('%');
        if (zone >= 0) {
            if (zone == address.length() - 1) return false;
            address = address.substring(0, zone);
        }
        if (address.isEmpty()) return false;
        int doubleColon = address.indexOf("::");
        if (doubleColon >= 0 && address.indexOf("::", doubleColon + 1) >= 0) return false;
        int groups = 0;
        String[] halves = doubleColon >= 0
                ? new String[] {address.substring(0, doubleColon), address.substring(doubleColon + 2)}
                : new String[] {address};
        for (int h = 0; h < halves.length; h++) {
            String half = halves[h];
            if (half.isEmpty()) continue;
            String[] parts = half.split(":", -1);
            for (int i = 0; i < parts.length; i++) {
                String p = parts[i];
                boolean last = h == halves.length - 1 && i == parts.length - 1;
                if (last && p.contains(".")) {
                    if (!isIpv4(p)) return false;
                    groups += 2;
                    continue;
                }
                if (p.isEmpty() || p.length() > 4 || !p.chars().allMatch(c -> Character.digit(c, 16) >= 0)) return false;
                groups++;
            }
        }
        return doubleColon >= 0 ? groups < 8 : groups == 8;
    }
}

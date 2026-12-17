package com.abac.xacml.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.DeserializationConfig;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationConfig;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.deser.BeanDeserializerModifier;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.BeanSerializerModifier;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;

/**
 * PAP's JSON form of XACML documents (the "Export as JSON" file, which import also reads, and the stored form):
 * camelCase properties and enum names, nulls left out. Reading is lenient: property names ignore case, and enums
 * accept camelCase, PascalCase or UPPER_SNAKE_CASE names.
 */
public final class XacmlJson {

    private static final ObjectMapper MAPPER = configure(JsonMapper.builder()).build();

    private XacmlJson() {
    }

    public static ObjectMapper mapper() {
        return MAPPER;
    }

    /** Applies this form to a mapper builder (camelCase enums, lenient reading, nulls left out). */
    public static JsonMapper.Builder configure(JsonMapper.Builder builder) {
        return builder
                .addModule(enumModule(false))
                .configure(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES, true)
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                .configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false)
                .configure(SerializationFeature.INDENT_OUTPUT, true)
                .serializationInclusion(JsonInclude.Include.NON_NULL);
    }

    /** Writes a document (or any model object) in this form, indented. */
    public static String write(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static <T> T read(String json, Class<T> type) throws JsonProcessingException {
        return MAPPER.readValue(json, type);
    }

    /** A deep copy (documents are mutable and shared between the store, the editor and the evaluator). */
    public static <T> T copy(T value, Class<T> type) {
        if (value == null) return null;
        try {
            return MAPPER.readValue(MAPPER.writeValueAsBytes(value), type);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static <T> T copy(T value, TypeReference<T> type) {
        if (value == null) return null;
        try {
            return MAPPER.readValue(MAPPER.writeValueAsBytes(value), type);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ── Enum naming ───────────────────────────────────────────────────────────────────────────────

    /** Enum names written in camelCase (or PascalCase), read leniently. */
    public static SimpleModule enumModule(boolean pascal) {
        SimpleModule module = new SimpleModule("XacmlEnums-" + (pascal ? "pascal" : "camel"));
        module.setSerializerModifier(new BeanSerializerModifier() {
            @Override
            public JsonSerializer<?> modifyEnumSerializer(SerializationConfig config, JavaType valueType,
                                                          BeanDescription beanDesc, JsonSerializer<?> serializer) {
                return new NamedEnumSerializer(pascal);
            }
        });
        module.setDeserializerModifier(new BeanDeserializerModifier() {
            @Override
            public JsonDeserializer<?> modifyEnumDeserializer(DeserializationConfig config, JavaType type,
                                                              BeanDescription beanDesc, JsonDeserializer<?> deserializer) {
                return new LenientEnumDeserializer(type.getRawClass());
            }
        });
        return module;
    }

    public static String pascal(Enum<?> value) {
        StringBuilder sb = new StringBuilder();
        for (String part : value.name().split("_")) {
            if (part.isEmpty()) continue;
            sb.append(part.charAt(0)).append(part.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }

    public static String camel(Enum<?> value) {
        String p = pascal(value);
        return p.isEmpty() ? p : Character.toLowerCase(p.charAt(0)) + p.substring(1);
    }

    /** The constant whose PascalCase or UPPER_SNAKE name matches (ignoring case), or by ordinal; null when none does. */
    public static <E extends Enum<E>> E parseEnum(Class<E> type, String text) {
        if (text == null) return null;
        String t = text.trim();
        E[] constants = type.getEnumConstants();
        if (t.matches("-?\\d+")) {
            int ordinal = Integer.parseInt(t);
            return ordinal >= 0 && ordinal < constants.length ? constants[ordinal] : null;
        }
        for (E c : constants)
            if (pascal(c).equalsIgnoreCase(t) || c.name().equalsIgnoreCase(t)) return c;
        return null;
    }

    private static final class NamedEnumSerializer extends StdSerializer<Enum<?>> {
        private final boolean pascal;

        @SuppressWarnings({"unchecked", "rawtypes"})
        NamedEnumSerializer(boolean pascal) {
            super((Class) Enum.class);
            this.pascal = pascal;
        }

        @Override
        public void serialize(Enum<?> value, JsonGenerator gen, SerializerProvider provider) throws IOException {
            gen.writeString(pascal ? pascal(value) : camel(value));
        }
    }

    private static final class LenientEnumDeserializer extends StdDeserializer<Enum<?>> {
        LenientEnumDeserializer(Class<?> type) {
            super(type);
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public Enum<?> deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            Class type = handledType();
            JsonToken token = p.currentToken();
            if (token == JsonToken.VALUE_STRING || token == JsonToken.VALUE_NUMBER_INT) {
                Enum<?> value = parseEnum(type, p.getText());
                if (value != null) return value;
            }
            return (Enum<?>) ctxt.handleWeirdStringValue(type, p.getText(),
                    "The JSON value could not be converted to %s", type.getSimpleName());
        }
    }
}

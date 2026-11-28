package com.civicvote.election.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.assertj.core.api.SoftAssertions;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Loads a shared contract from {@code civicvote/contracts/} and checks JSON documents against it.
 * The same file is used by the provider test and by every consumer test.
 */
public final class Contract {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final String name;
    private final JsonNode root;

    private Contract(String name, JsonNode root) {
        this.name = name;
        this.root = root;
    }

    public static Contract load(String relativePath) {
        Path path = Path.of("..", "contracts", relativePath);   // Maven runs tests from the module directory
        try {
            return new Contract(relativePath, MAPPER.readTree(Files.readString(path)));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read contract " + path.toAbsolutePath(), e);
        }
    }

    public String method() { return root.at("/request/method").asText(); }

    /** Request path with {placeholders} filled in, e.g. path(Map.of("electionId", 5)). */
    public String path(Map<String, ?> params) {
        String p = root.at("/request/path").asText();
        for (Map.Entry<String, ?> e : params.entrySet()) {
            p = p.replace("{" + e.getKey() + "}", String.valueOf(e.getValue()));
        }
        return p;
    }

    public int responseStatus() { return root.at("/response/status").asInt(); }

    public String responseBodyJson() { return write(root.at("/response/body")); }

    public String requestBodyJson() { return write(root.at("/request/body")); }

    public List<String> requiredRequestHeaders() {
        List<String> headers = new ArrayList<>();
        root.path("requiredRequestHeaders").forEach(h -> headers.add(h.asText()));
        return headers;
    }

    /** Provider side: the real response must contain every required field with the right JSON type. */
    public void assertResponseMatches(String actualJson) {
        JsonNode actual = read(actualJson);
        SoftAssertions softly = new SoftAssertions();
        checkTypes(softly, actual, root.path("requiredFields"), "response");
        root.path("allowedValues").fields().forEachRemaining(e -> softly
                .assertThat(actual.at(e.getKey()).asText())
                .as("[%s] response %s must be one of %s", name, e.getKey(), e.getValue())
                .isIn(toList(e.getValue())));
        softly.assertAll();
    }

    /** Consumer side: the outgoing request must carry the required fields and none of the forbidden ones. */
    public void assertRequestMatches(String actualJson) {
        JsonNode actual = read(actualJson);
        SoftAssertions softly = new SoftAssertions();
        checkTypes(softly, actual, root.path("requiredRequestFields"), "request");
        root.path("forbiddenRequestFields").forEach(f -> softly
                .assertThat(actual.at(f.asText()).isMissingNode())
                .as("[%s] request must NOT contain %s", name, f.asText())
                .isTrue());
        softly.assertAll();
    }

    private void checkTypes(SoftAssertions softly, JsonNode actual, JsonNode spec, String side) {
        spec.fields().forEachRemaining(e -> {
            JsonNode node = actual.at(e.getKey());
            softly.assertThat(node.isMissingNode() || node.isNull())
                    .as("[%s] %s field %s is required", name, side, e.getKey()).isFalse();
            softly.assertThat(typeOf(node))
                    .as("[%s] %s field %s type", name, side, e.getKey()).isEqualTo(e.getValue().asText());
        });
    }

    private static String typeOf(JsonNode n) {
        if (n.isTextual()) return "string";
        if (n.isNumber()) return "number";
        if (n.isBoolean()) return "boolean";
        if (n.isArray()) return "array";
        if (n.isObject()) return "object";
        return "missing";
    }

    private static List<String> toList(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(v -> values.add(v.asText()));
        return values;
    }

    private static JsonNode read(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String write(JsonNode node) {
        try {
            return MAPPER.writeValueAsString(node);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

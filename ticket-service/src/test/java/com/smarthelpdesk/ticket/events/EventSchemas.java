package com.smarthelpdesk.ticket.events;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SchemaId;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaValidatorsConfig;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** Test helper: loads the contract in shared/events and validates JSON against it. */
public final class EventSchemas {

    public static final ObjectMapper JSON = new ObjectMapper();

    private static final JsonSchemaFactory FACTORY = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);
    // format "uuid" and "date-time" must be enforced, not merely annotated
    private static final SchemaValidatorsConfig CONFIG = SchemaValidatorsConfig.builder().formatAssertionsEnabled(true).build();

    private EventSchemas() {
    }

    /** shared/events, found whether the tests run from ticket-service/ (Maven) or from the repo root (an IDE). */
    public static Path directory() {
        for (String candidate : List.of("../shared/events", "shared/events")) {
            Path path = Path.of(candidate);
            if (Files.isDirectory(path)) {
                return path;
            }
        }
        throw new IllegalStateException("shared/events not found from " + Path.of("").toAbsolutePath());
    }

    public static JsonNode read(String fileName) {
        try {
            return JSON.readTree(Files.readString(directory().resolve(fileName)));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read schema " + fileName, e);
        }
    }

    public static JsonSchema schema(String fileName) {
        return FACTORY.getSchema(read(fileName), CONFIG);
    }

    public static Set<ValidationMessage> validate(String schemaFile, JsonNode document) {
        return schema(schemaFile).validate(document);
    }

    /** Checks that a schema file is itself a valid JSON Schema (draft 2020-12). */
    public static Set<ValidationMessage> validateSchemaDocument(JsonNode schemaDocument) {
        return FACTORY.getSchema(SchemaLocation.of(SchemaId.V202012)).validate(schemaDocument);
    }

    /** Every event schema file (all *.v*.json except the generic envelope). */
    public static List<Path> eventSchemaFiles() {
        try (Stream<Path> files = Files.list(directory())) {
            return files
                    .filter(p -> p.getFileName().toString().matches(".+\\.v\\d+\\.json"))
                    .filter(p -> !p.getFileName().toString().startsWith("envelope."))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static JsonNode parse(String json) {
        try {
            return JSON.readTree(json);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}

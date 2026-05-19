/*
 * Copyright (c) "Neo4j"
 * Neo4j Sweden AB [https://neo4j.com]
 *
 * This file is part of Neo4j.
 *
 * Neo4j is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.neo4j.shell.prettyprint;

import static org.neo4j.shell.prettyprint.OutputFormatter.Capabilities.RESULT;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.neo4j.driver.Record;
import org.neo4j.driver.Value;
import org.neo4j.driver.internal.types.TypeRepresentation;
import org.neo4j.driver.types.Node;
import org.neo4j.driver.types.Path;
import org.neo4j.driver.types.Point;
import org.neo4j.driver.types.Relationship;
import org.neo4j.shell.state.BoltResult;

public class JsonOutputFormatter implements OutputFormatter {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .disable(JsonGenerator.Feature.AUTO_CLOSE_TARGET);

    @Override
    public int formatAndCount(BoltResult result, LinePrinter output) {
        StringWriter sw = new StringWriter();
        int numberOfRows;
        try (JsonGenerator gen = MAPPER.createGenerator(sw).useDefaultPrettyPrinter()) {
            gen.writeStartObject();

            List<String> keys = result.getKeys();
            gen.writeArrayFieldStart("columns");
            for (String key : keys) {
                gen.writeString(key);
            }
            gen.writeEndArray();

            gen.writeArrayFieldStart("rows");
            Iterator<Record> records = result.iterate();
            numberOfRows = 0;
            while (records.hasNext()) {
                Record record = records.next();
                gen.writeStartObject();
                List<Value> values = record.values();
                for (int i = 0; i < keys.size(); i++) {
                    gen.writeFieldName(keys.get(i));
                    writeValue(gen, values.get(i));
                }
                gen.writeEndObject();
                numberOfRows++;
            }
            gen.writeEndArray();

            gen.writeBooleanField("truncated", false);
            gen.writeNumberField("arrays_truncated", 0);

            gen.writeEndObject();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        String json = sw.toString();
        if (!json.isEmpty()) {
            output.printOut(json);
        }
        return numberOfRows;
    }

    private static void writeValue(JsonGenerator gen, Value value) throws IOException {
        if (value == null || value.isNull()) {
            gen.writeNull();
            return;
        }
        TypeRepresentation type = (TypeRepresentation) value.type();
        switch (type.constructor()) {
            case NODE -> writeNode(gen, value.asNode());
            case RELATIONSHIP -> writeRelationship(gen, value.asRelationship());
            case PATH -> writePath(gen, value.asPath());
            case POINT -> writePoint(gen, value.asPoint());
            case LIST -> gen.writeObject(value.asList(JsonOutputFormatter::valueToObject));
            case MAP -> gen.writeObject(value.asMap(JsonOutputFormatter::valueToObject));
            case BOOLEAN -> gen.writeBoolean(value.asBoolean());
            case INTEGER, NUMBER -> gen.writeNumber(value.asLong());
            case FLOAT -> {
                double d = value.asDouble();
                if (Double.isNaN(d) || Double.isInfinite(d)) {
                    gen.writeNull();
                } else {
                    gen.writeNumber(d);
                }
            }
            case STRING -> gen.writeString(value.asString());
            case NULL -> gen.writeNull();
            case DURATION, DATE, TIME, DATE_TIME, LOCAL_TIME, LOCAL_DATE_TIME, BYTES -> gen.writeString(
                    value.toString());
            default -> gen.writeString(value.toString());
        }
    }

    private static void writeNode(JsonGenerator gen, Node node) throws IOException {
        gen.writeStartObject();
        gen.writeNumberField("Id", node.id());
        gen.writeStringField("ElementId", node.elementId());
        gen.writeArrayFieldStart("Labels");
        for (String label : node.labels()) {
            gen.writeString(label);
        }
        gen.writeEndArray();
        gen.writeObjectFieldStart("Props");
        Map<String, Object> props = node.asMap(JsonOutputFormatter::valueToObject);
        for (Map.Entry<String, Object> entry : props.entrySet()) {
            gen.writeFieldName(entry.getKey());
            gen.writeObject(entry.getValue());
        }
        gen.writeEndObject();
        gen.writeEndObject();
    }

    private static void writeRelationship(JsonGenerator gen, Relationship rel) throws IOException {
        gen.writeStartObject();
        gen.writeNumberField("Id", rel.id());
        gen.writeStringField("ElementId", rel.elementId());
        gen.writeNumberField("StartId", rel.startNodeId());
        gen.writeStringField("StartElementId", rel.startNodeElementId());
        gen.writeNumberField("EndId", rel.endNodeId());
        gen.writeStringField("EndElementId", rel.endNodeElementId());
        gen.writeStringField("Type", rel.type());
        gen.writeObjectFieldStart("Props");
        Map<String, Object> props = rel.asMap(JsonOutputFormatter::valueToObject);
        for (Map.Entry<String, Object> entry : props.entrySet()) {
            gen.writeFieldName(entry.getKey());
            gen.writeObject(entry.getValue());
        }
        gen.writeEndObject();
        gen.writeEndObject();
    }

    private static void writePath(JsonGenerator gen, Path path) throws IOException {
        gen.writeStartArray();
        Node lastTraversed = path.start();
        if (lastTraversed != null) {
            writeNode(gen, lastTraversed);
            for (Path.Segment segment : path) {
                Relationship rel = segment.relationship();
                boolean forward = rel.startNodeId() == lastTraversed.id();
                writeRelationshipInline(gen, rel, forward ? "->" : "<-");
                writeNode(gen, segment.end());
                lastTraversed = segment.end();
            }
        }
        gen.writeEndArray();
    }

    private static void writeRelationshipInline(JsonGenerator gen, Relationship rel, String direction)
            throws IOException {
        gen.writeStartObject();
        gen.writeNumberField("Id", rel.id());
        gen.writeStringField("ElementId", rel.elementId());
        gen.writeNumberField("StartId", rel.startNodeId());
        gen.writeStringField("StartElementId", rel.startNodeElementId());
        gen.writeNumberField("EndId", rel.endNodeId());
        gen.writeStringField("EndElementId", rel.endNodeElementId());
        gen.writeStringField("Type", rel.type());
        gen.writeStringField("direction", direction);
        gen.writeObjectFieldStart("Props");
        Map<String, Object> props = rel.asMap(JsonOutputFormatter::valueToObject);
        for (Map.Entry<String, Object> entry : props.entrySet()) {
            gen.writeFieldName(entry.getKey());
            gen.writeObject(entry.getValue());
        }
        gen.writeEndObject();
        gen.writeEndObject();
    }

    private static void writePoint(JsonGenerator gen, Point point) throws IOException {
        gen.writeStartObject();
        gen.writeStringField("crs", "wgs-84");
        gen.writeNumberField("srid", point.srid());
        gen.writeNumberField("x", point.x());
        gen.writeNumberField("y", point.y());
        double z = point.z();
        if (!Double.isNaN(z)) {
            gen.writeNumberField("z", z);
        }
        gen.writeEndObject();
    }

    private static Object valueToObject(Value value) {
        if (value == null || value.isNull()) {
            return null;
        }
        TypeRepresentation type = (TypeRepresentation) value.type();
        return switch (type.constructor()) {
            case NODE -> nodeToMap(value.asNode());
            case RELATIONSHIP -> relationshipToMap(value.asRelationship());
            case PATH -> pathToList(value.asPath());
            case POINT -> pointToMap(value.asPoint());
            case LIST -> value.asList(JsonOutputFormatter::valueToObject);
            case MAP -> value.asMap(JsonOutputFormatter::valueToObject);
            case BOOLEAN -> value.asBoolean();
            case INTEGER, NUMBER -> value.asLong();
            case FLOAT -> {
                double d = value.asDouble();
                yield Double.isNaN(d) || Double.isInfinite(d) ? null : d;
            }
            case STRING -> value.asString();
            case NULL -> null;
            case DURATION, DATE, TIME, DATE_TIME, LOCAL_TIME, LOCAL_DATE_TIME, BYTES -> value.toString();
            default -> value.toString();
        };
    }

    private static Map<String, Object> nodeToMap(Node node) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("Id", node.id());
        map.put("ElementId", node.elementId());
        List<String> labels = new ArrayList<>();
        node.labels().forEach(labels::add);
        map.put("Labels", labels);
        map.put("Props", node.asMap(JsonOutputFormatter::valueToObject));
        return map;
    }

    private static Map<String, Object> relationshipToMap(Relationship rel) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("Id", rel.id());
        map.put("ElementId", rel.elementId());
        map.put("StartId", rel.startNodeId());
        map.put("StartElementId", rel.startNodeElementId());
        map.put("EndId", rel.endNodeId());
        map.put("EndElementId", rel.endNodeElementId());
        map.put("Type", rel.type());
        map.put("Props", rel.asMap(JsonOutputFormatter::valueToObject));
        return map;
    }

    private static List<Object> pathToList(Path path) {
        List<Object> elements = new ArrayList<>();
        Node lastTraversed = path.start();
        if (lastTraversed != null) {
            elements.add(nodeToMap(lastTraversed));
            for (Path.Segment segment : path) {
                Relationship rel = segment.relationship();
                boolean forward = rel.startNodeId() == lastTraversed.id();
                Map<String, Object> relMap = relationshipToMap(rel);
                relMap.put("direction", forward ? "->" : "<-");
                elements.add(relMap);
                elements.add(nodeToMap(segment.end()));
                lastTraversed = segment.end();
            }
        }
        return elements;
    }

    private static Map<String, Object> pointToMap(Point point) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("crs", "wgs-84");
        map.put("srid", point.srid());
        map.put("x", point.x());
        map.put("y", point.y());
        double z = point.z();
        if (!Double.isNaN(z)) {
            map.put("z", z);
        }
        return map;
    }

    @Override
    public Set<Capabilities> capabilities() {
        return EnumSet.of(RESULT);
    }
}

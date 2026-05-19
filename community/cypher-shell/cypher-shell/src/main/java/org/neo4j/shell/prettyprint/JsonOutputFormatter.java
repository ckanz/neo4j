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

    @Override
    public int formatAndCount(BoltResult result, LinePrinter output) {
        Iterator<Record> records = result.iterate();
        int numberOfRows = 0;
        while (records.hasNext()) {
            output.printOut(formatRecord(records.next()));
            numberOfRows++;
        }
        return numberOfRows;
    }

    private String formatRecord(Record record) {
        List<String> keys = record.keys();
        List<Value> values = record.values();
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < keys.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append(jsonEscape(keys.get(i)));
            sb.append(":");
            sb.append(formatValue(values.get(i)));
        }
        sb.append("}");
        return sb.toString();
    }

    @Override
    public String formatValue(Value value) {
        if (value == null || value.isNull()) {
            return "null";
        }
        TypeRepresentation type = (TypeRepresentation) value.type();
        switch (type.constructor()) {
            case LIST:
                return formatList(value.asList(this::formatValue));
            case MAP:
                return formatMap(value.asMap(this::formatValue));
            case NODE:
                return formatNode(value.asNode());
            case RELATIONSHIP:
                return formatRelationship(value.asRelationship());
            case PATH:
                return formatPath(value.asPath());
            case POINT:
                return formatPoint(value.asPoint());
            case DURATION:
                return jsonEscape(value.toString());
            case BOOLEAN:
                return Boolean.toString(value.asBoolean());
            case INTEGER:
            case NUMBER:
                return Long.toString(value.asLong());
            case FLOAT:
                double d = value.asDouble();
                if (Double.isNaN(d) || Double.isInfinite(d)) {
                    return "null";
                }
                return Double.toString(d);
            case STRING:
                return jsonEscape(value.asString());
            case BYTES:
                return jsonEscape(value.toString());
            case NULL:
                return "null";
            case DATE:
            case TIME:
            case DATE_TIME:
            case LOCAL_TIME:
            case LOCAL_DATE_TIME:
                return jsonEscape(value.toString());
            case ANY:
            default:
                return jsonEscape(value.toString());
        }
    }

    private String formatList(List<String> items) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append(items.get(i));
        }
        sb.append("]");
        return sb.toString();
    }

    private static String formatMap(Map<String, String> entries) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            if (!first) {
                sb.append(",");
            }
            first = false;
            sb.append(jsonEscape(entry.getKey()));
            sb.append(":");
            sb.append(entry.getValue());
        }
        sb.append("}");
        return sb.toString();
    }

    private static String formatNode(Node node) {
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"elementId\":").append(jsonEscape(node.elementId()));
        sb.append(",\"labels\":").append(formatLabels(node.labels()));
        sb.append(",\"properties\":").append(formatProperties(node.asMap(JsonOutputFormatter::formatValueFromValue)));
        sb.append("}");
        return sb.toString();
    }

    private static String formatLabels(Iterable<String> labels) {
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (String label : labels) {
            if (!first) {
                sb.append(",");
            }
            first = false;
            sb.append(jsonEscape(label));
        }
        sb.append("]");
        return sb.toString();
    }

    private static String formatProperties(Map<String, Object> properties) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> entry : properties.entrySet()) {
            if (!first) {
                sb.append(",");
            }
            first = false;
            sb.append(jsonEscape(entry.getKey()));
            sb.append(":");
            Object val = entry.getValue();
            if (val instanceof String s) {
                sb.append(jsonEscape(s));
            } else if (val instanceof Boolean b) {
                sb.append(b.toString());
            } else if (val instanceof Long l) {
                sb.append(l.toString());
            } else if (val instanceof Integer i) {
                sb.append(i.toString());
            } else if (val instanceof Double d) {
                if (Double.isNaN(d) || Double.isInfinite(d)) {
                    sb.append("null");
                } else {
                    sb.append(d.toString());
                }
            } else if (val instanceof Float f) {
                if (Float.isNaN(f) || Float.isInfinite(f)) {
                    sb.append("null");
                } else {
                    sb.append(f.toString());
                }
            } else if (val == null) {
                sb.append("null");
            } else {
                sb.append(jsonEscape(val.toString()));
            }
        }
        sb.append("}");
        return sb.toString();
    }

    private static String formatValueFromValue(Value value) {
        return formatValueStatic(value);
    }

    private static String formatValueStatic(Value value) {
        if (value == null || value.isNull()) {
            return "null";
        }
        TypeRepresentation type = (TypeRepresentation) value.type();
        switch (type.constructor()) {
            case LIST:
                return formatListStatic(value.asList(JsonOutputFormatter::formatValueStatic));
            case MAP:
                return formatMapStatic(value.asMap(JsonOutputFormatter::formatValueStatic));
            case STRING:
                return jsonEscape(value.asString());
            case BOOLEAN:
                return Boolean.toString(value.asBoolean());
            case INTEGER:
            case NUMBER:
                return Long.toString(value.asLong());
            case FLOAT:
                double d = value.asDouble();
                if (Double.isNaN(d) || Double.isInfinite(d)) {
                    return "null";
                }
                return Double.toString(d);
            case NULL:
                return "null";
            default:
                return jsonEscape(value.toString());
        }
    }

    private static String formatListStatic(List<String> items) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append(items.get(i));
        }
        sb.append("]");
        return sb.toString();
    }

    private static String formatMapStatic(Map<String, String> entries) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            if (!first) {
                sb.append(",");
            }
            first = false;
            sb.append(jsonEscape(entry.getKey()));
            sb.append(":");
            sb.append(entry.getValue());
        }
        sb.append("}");
        return sb.toString();
    }

    private static String formatRelationship(Relationship relationship) {
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"elementId\":").append(jsonEscape(relationship.elementId()));
        sb.append(",\"type\":").append(jsonEscape(relationship.type()));
        sb.append(",\"startNodeId\":").append(relationship.startNodeId());
        sb.append(",\"endNodeId\":").append(relationship.endNodeId());
        sb.append(",\"properties\":").append(formatProperties(relationship.asMap(JsonOutputFormatter::formatValueFromValue)));
        sb.append("}");
        return sb.toString();
    }

    private static String formatPoint(Point point) {
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"crs\":\"wgs-84\"");
        sb.append(",\"srid\":").append(point.srid());
        sb.append(",\"x\":").append(point.x());
        sb.append(",\"y\":").append(point.y());
        double z = point.z();
        if (!Double.isNaN(z)) {
            sb.append(",\"z\":").append(z);
        }
        sb.append("}");
        return sb.toString();
    }

    private static String formatPath(Path path) {
        List<String> elements = new ArrayList<>();
        Node lastTraversed = path.start();
        if (lastTraversed != null) {
            elements.add(formatNode(lastTraversed));
            for (Path.Segment segment : path) {
                Relationship relationship = segment.relationship();
                boolean forward = relationship.startNodeId() == lastTraversed.id();
                String dir = forward ? "->" : "<-";
                Map<String, Object> relObj = new LinkedHashMap<>();
                relObj.put("elementId", relationship.elementId());
                relObj.put("type", relationship.type());
                relObj.put("startNodeId", relationship.startNodeId());
                relObj.put("endNodeId", relationship.endNodeId());
                relObj.put("direction", dir);
                Map<String, Object> relProps = relationship.asMap(v -> v.isNull() ? null : formatValueStatic(v));
                relObj.put("properties", relProps);
                elements.add(formatRelationshipInline(relationship, dir));
                elements.add(formatNode(segment.end()));
                lastTraversed = segment.end();
            }
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < elements.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append(elements.get(i));
        }
        sb.append("]");
        return sb.toString();
    }

    private static String formatRelationshipInline(Relationship relationship, String direction) {
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"elementId\":").append(jsonEscape(relationship.elementId()));
        sb.append(",\"type\":").append(jsonEscape(relationship.type()));
        sb.append(",\"startNodeId\":").append(relationship.startNodeId());
        sb.append(",\"endNodeId\":").append(relationship.endNodeId());
        sb.append(",\"direction\":").append(jsonEscape(direction));
        sb.append(",\"properties\":").append(formatProperties(relationship.asMap(JsonOutputFormatter::formatValueFromValue)));
        sb.append("}");
        return sb.toString();
    }

    static String jsonEscape(String s) {
        if (s == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(s.length() + 2);
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    @Override
    public Set<Capabilities> capabilities() {
        return EnumSet.of(RESULT);
    }
}

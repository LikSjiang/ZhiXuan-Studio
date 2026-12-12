package com.zhixuan.studio.core.workbench;

import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.BackupProject;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class JsonCanonicalizer {

    private JsonCanonicalizer() {
    }

    public static String digest(BackupProject project, JsonNode document) {
        String canonical = "{\"document\":" + canonicalize(document)
                + ",\"project\":{\"authorName\":\"" + escape(project == null ? "" : project.authorName())
                + "\",\"title\":\"" + escape(project == null ? "" : project.title()) + "\"}}";
        return sha256(canonical);
    }

    public static String canonicalize(JsonNode node) {
        StringBuilder result = new StringBuilder();
        append(node, result);
        return result.toString();
    }

    private static void append(JsonNode node, StringBuilder result) {
        if (node == null || node.isNull()) {
            result.append("null");
        } else if (node.isTextual()) {
            result.append('"').append(escape(node.asText(""))).append('"');
        } else if (node.isBoolean()) {
            result.append(node.asBoolean());
        } else if (node.isNumber()) {
            appendNumber(node, result);
        } else if (node.isArray()) {
            result.append('[');
            int index = 0;
            for (JsonNode child : node) {
                if (index++ > 0) result.append(',');
                append(child, result);
            }
            result.append(']');
        } else if (node.isObject()) {
            result.append('{');
            List<String> keys = new ArrayList<>();
            node.propertyNames().forEach(keys::add);
            Collections.sort(keys);
            int index = 0;
            for (String key : keys) {
                if (index++ > 0) result.append(',');
                result.append('"').append(escape(key)).append('"').append(':');
                append(node.path(key), result);
            }
            result.append('}');
        } else {
            result.append("null");
        }
    }

    private static void appendNumber(JsonNode node, StringBuilder result) {
        if (node.isIntegralNumber()) {
            result.append(node.bigIntegerValue().toString());
            return;
        }
        BigDecimal value = node.decimalValue().stripTrailingZeros();
        if (value.compareTo(BigDecimal.ZERO) == 0) result.append('0');
        else result.append(value.toPlainString());
    }

    private static String escape(String value) {
        StringBuilder result = new StringBuilder(value.length() + 8);
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '"' -> result.append("\\\"");
                case '\\' -> result.append("\\\\");
                case '\b' -> result.append("\\b");
                case '\f' -> result.append("\\f");
                case '\n' -> result.append("\\n");
                case '\r' -> result.append("\\r");
                case '\t' -> result.append("\\t");
                default -> {
                    if (character < 0x20) result.append(String.format("\\u%04x", (int) character));
                    else result.append(character);
                }
            }
        }
        return result.toString();
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte item : digest) result.append(String.format("%02x", item));
            return result.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}

package com.zhixuan.studio.core.workbench;

import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import com.zhixuan.studio.common.error.ErrorEnvelope;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class WorkbenchDocumentValidator {

    private static final int MAX_DOCUMENT_BYTES = 8 * 1024 * 1024;
    private static final int MAX_DEPTH = 32;
    private static final Set<String> MAP_UNITS = Set.of("li", "light_year", "ten_thousand_light_years");
    private static final Set<String> MAP_3D_MODES = Set.of("auto", "globe", "star_disk", "star_sea", "disabled");
    private static final List<String> COLLECTIONS = List.of(
            "world", "characters", "factions", "locations", "maps", "eras",
            "timeline", "foreshadowing", "glossary", "inbox"
    );

    private static final Set<String> TOP_LEVEL_FIELDS = Set.of(
            "meta", "master", "world", "powerSystem", "characters", "factions", "locations",
            "maps", "eras", "timeline", "outline", "foreshadowing", "glossary", "inbox", "settings"
    );
    private final JsonMapper objectMapper;

    public WorkbenchDocumentValidator(JsonMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public int validateAndMeasure(JsonNode document) {
        List<ErrorEnvelope.Detail> errors = new ArrayList<>();
        if (document == null || !document.isObject()) {
            throw invalid(List.of(new ErrorEnvelope.Detail("document", "must be an object")));
        }
        int bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(document).length;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to measure workbench document", ex);
        }
        if (bytes > MAX_DOCUMENT_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, ErrorCode.DOCUMENT_TOO_LARGE,
                    "Workbench document exceeds 8 MiB", Map.of("maxBytes", MAX_DOCUMENT_BYTES, "actualBytes", bytes));
        }
        if (depth(document) > MAX_DEPTH) {
            errors.add(new ErrorEnvelope.Detail("document", "must not exceed depth " + MAX_DEPTH));
        }
        for (String field : document.propertyNames()) {
            if (!TOP_LEVEL_FIELDS.contains(field)) {
                errors.add(new ErrorEnvelope.Detail(field, "unknown top-level field"));
            }
        }

        for (String field : List.of("meta", "master", "powerSystem", "outline", "settings")) {
            if (!document.path(field).isObject()) {
                errors.add(new ErrorEnvelope.Detail(field, "must be an object"));
            }
        }
        for (String field : COLLECTIONS) {
            if (!document.path(field).isArray()) {
                errors.add(new ErrorEnvelope.Detail(field, "must be an array"));
            }
        }
        JsonNode meta = document.path("meta");
        if (meta.isObject() && meta.path("schemaVersion").asInt(-1) != 1) {
            errors.add(new ErrorEnvelope.Detail("meta.schemaVersion", "must equal 1"));
        }

        validateIdCollection(document.path("world"), "world", errors);
        validateIdCollection(document.path("characters"), "characters", errors);
        validateIdCollection(document.path("factions"), "factions", errors);
        validateIdCollection(document.path("locations"), "locations", errors);
        validateMaps(document.path("maps"), errors);
        validateIdCollection(document.path("eras"), "eras", errors);
        validateIdCollection(document.path("timeline"), "timeline", errors);
        validateIdCollection(document.path("foreshadowing"), "foreshadowing", errors);
        validateIdCollection(document.path("glossary"), "glossary", errors);
        validateIdCollection(document.path("inbox"), "inbox", errors);

        JsonNode powerSystem = document.path("powerSystem");
        if (powerSystem.isObject()) {
            JsonNode mainLine = powerSystem.path("mainLine");
            if (!mainLine.isObject()) {
                errors.add(new ErrorEnvelope.Detail("powerSystem.mainLine", "must be an object"));
            } else {
                validateIdCollection(mainLine.path("levels"), "powerSystem.mainLine.levels", errors);
            }
            validateIdCollection(powerSystem.path("branches"), "powerSystem.branches", errors);
            validateIdCollection(powerSystem.path("resources"), "powerSystem.resources", errors);
        }

        JsonNode outline = document.path("outline");
        if (outline.isObject()) {
            validateOutline(outline.path("volumes"), errors);
        }
        validateSettings(document.path("settings"), errors);

        if (!errors.isEmpty()) {
            throw invalid(errors);
        }
        return bytes;
    }

    private void validateSettings(JsonNode settings, List<ErrorEnvelope.Detail> errors) {
        if (!settings.isObject()) {
            return;
        }
        if (!settings.path("automaticChecks").isBoolean()) {
            errors.add(new ErrorEnvelope.Detail("settings.automaticChecks", "must be a boolean"));
        }
        JsonNode rules = settings.path("rules");
        if (!rules.isObject()) {
            errors.add(new ErrorEnvelope.Detail("settings.rules", "must be an object"));
        } else {
            for (String rule : List.of(
                    "referenceIntegrity", "forbiddenVariant", "powerLevelOverLimit",
                    "powerLevelRegression", "timelineConflict", "foreshadowOverdue",
                    "geographyConflict", "characterAbsence", "factionIsolation")) {
                if (!rules.path(rule).isBoolean()) {
                    errors.add(new ErrorEnvelope.Detail("settings.rules." + rule, "must be a boolean"));
                }
            }
        }
        JsonNode thresholds = settings.path("thresholds");
        if (!thresholds.isObject()) {
            errors.add(new ErrorEnvelope.Detail("settings.thresholds", "must be an object"));
        } else {
            for (String threshold : List.of("foreshadowOverdueChapters", "characterAbsenceChapters")) {
                JsonNode value = thresholds.path(threshold);
                if (!value.isIntegralNumber() || value.asInt() < 1 || value.asInt() > 1000) {
                    errors.add(new ErrorEnvelope.Detail(
                            "settings.thresholds." + threshold, "must be an integer between 1 and 1000"));
                }
            }
        }
    }
    private void validateOutline(JsonNode volumes, List<ErrorEnvelope.Detail> errors) {
        if (!volumes.isArray()) {
            errors.add(new ErrorEnvelope.Detail("outline.volumes", "must be an array"));
            return;
        }
        ids(volumes, "outline.volumes", errors);
        Set<String> arcIds = new HashSet<>();
        Set<String> chapterIds = new HashSet<>();
        for (int i = 0; i < volumes.size(); i++) {
            JsonNode volume = volumes.get(i);
            JsonNode arcs = volume.path("arcs");
            if (!arcs.isArray()) {
                errors.add(new ErrorEnvelope.Detail("outline.volumes[" + i + "].arcs", "must be an array"));
                continue;
            }
            collectIds(arcs, "outline.volumes[" + i + "].arcs", arcIds, errors);
            for (int j = 0; j < arcs.size(); j++) {
                JsonNode chapters = arcs.get(j).path("chapters");
                if (!chapters.isArray()) {
                    errors.add(new ErrorEnvelope.Detail(
                            "outline.volumes[" + i + "].arcs[" + j + "].chapters", "must be an array"));
                    continue;
                }
                collectIds(chapters,
                        "outline.volumes[" + i + "].arcs[" + j + "].chapters", chapterIds, errors);
            }
        }
    }

    private void validateMaps(JsonNode maps, List<ErrorEnvelope.Detail> errors) {
        if (!maps.isArray()) {
            errors.add(new ErrorEnvelope.Detail("maps", "must be an array"));
            return;
        }
        Set<String> mapIds = ids(maps, "maps", errors);
        Map<String, String> parents = new HashMap<>();
        for (int i = 0; i < maps.size(); i++) {
            JsonNode map = maps.get(i);
            String path = "maps[" + i + "]";
            if (!map.isObject()) {
                continue;
            }
            String id = text(map.path("id"), path + ".id", errors);
            JsonNode parentId = map.path("parentId");
            if (!parentId.isNull() && !parentId.isTextual()) {
                errors.add(new ErrorEnvelope.Detail(path + ".parentId", "must be a string or null"));
            } else if (parentId.isTextual() && !parentId.asText().isBlank()) {
                parents.put(id, parentId.asText());
            }
            JsonNode scale = map.path("scale");
            if (!scale.isObject()) {
                errors.add(new ErrorEnvelope.Detail(path + ".scale", "must be an object"));
            } else {
                JsonNode width = scale.path("width");
                if (!width.isNumber() || width.asDouble() <= 0) {
                    errors.add(new ErrorEnvelope.Detail(path + ".scale.width", "must be greater than 0"));
                }
                String unit = text(scale.path("unit"), path + ".scale.unit", errors);
                if (!unit.isBlank() && !MAP_UNITS.contains(unit)) {
                    errors.add(new ErrorEnvelope.Detail(path + ".scale.unit", "unsupported map unit"));
                }
            }
            JsonNode presentation3d = map.path("presentation3d");
            if (!presentation3d.isMissingNode() && !presentation3d.isNull()) {
                if (!presentation3d.isObject()) {
                    errors.add(new ErrorEnvelope.Detail(path + ".presentation3d", "must be an object"));
                } else {
                    String mode = text(presentation3d.path("mode"), path + ".presentation3d.mode", errors);
                    if (!mode.isBlank() && !MAP_3D_MODES.contains(mode)) {
                        errors.add(new ErrorEnvelope.Detail(path + ".presentation3d.mode", "unsupported 3D mode"));
                    }
                }
            }
            validateIdCollection(map.path("layers"), path + ".layers", errors);
            validateIdCollection(map.path("polygons"), path + ".polygons", errors);
            validateIdCollection(map.path("paths"), path + ".paths", errors);
        }
        detectMapCycles(mapIds, parents, errors);
    }

    private void detectMapCycles(Set<String> mapIds, Map<String, String> parents,
                                 List<ErrorEnvelope.Detail> errors) {
        for (String origin : mapIds) {
            Set<String> visited = new HashSet<>();
            String current = origin;
            while (current != null && mapIds.contains(current)) {
                if (!visited.add(current)) {
                    errors.add(new ErrorEnvelope.Detail("maps.parentId",
                            "map tree contains a cycle involving " + origin));
                    break;
                }
                current = parents.get(current);
            }
        }
    }

    private Set<String> ids(JsonNode array, String path, List<ErrorEnvelope.Detail> errors) {
        Set<String> ids = new HashSet<>();
        collectIds(array, path, ids, errors);
        return ids;
    }

    private void collectIds(JsonNode array, String path, Set<String> ids,
                            List<ErrorEnvelope.Detail> errors) {
        if (!array.isArray()) {
            errors.add(new ErrorEnvelope.Detail(path, "must be an array"));
            return;
        }
        for (int i = 0; i < array.size(); i++) {
            JsonNode item = array.get(i);
            if (!item.isObject()) {
                errors.add(new ErrorEnvelope.Detail(path + "[" + i + "]", "must be an object"));
                continue;
            }
            String id = text(item.path("id"), path + "[" + i + "].id", errors);
            if (!id.isBlank() && !ids.add(id)) {
                errors.add(new ErrorEnvelope.Detail(path + "[" + i + "].id", "duplicate id: " + id));
            }
        }
    }

    private void validateIdCollection(JsonNode array, String path, List<ErrorEnvelope.Detail> errors) {
        if (!array.isArray()) {
            errors.add(new ErrorEnvelope.Detail(path, "must be an array"));
            return;
        }
        ids(array, path, errors);
    }

    private String text(JsonNode node, String path, List<ErrorEnvelope.Detail> errors) {
        if (!node.isTextual()) {
            errors.add(new ErrorEnvelope.Detail(path, "must be a string"));
            return "";
        }
        String value = node.asText().trim();
        if (value.isEmpty()) {
            errors.add(new ErrorEnvelope.Detail(path, "must not be blank"));
        }
        return value;
    }

    private int depth(JsonNode node) {
        if (node == null || node.isValueNode()) {
            return 0;
        }
        int max = 0;
        for (JsonNode child : node) {
            max = Math.max(max, depth(child));
        }
        return max + 1;
    }

    private ApiException invalid(List<ErrorEnvelope.Detail> errors) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.WORKBENCH_DOCUMENT_INVALID,
                "Workbench document is invalid", errors);
    }
}

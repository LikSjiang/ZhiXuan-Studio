package com.zhixuan.studio.core.workbench;

import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkbenchDocumentValidatorTest {

    private final JsonMapper objectMapper = JsonMapper.builder().build();
    private final WorkbenchDocumentValidator validator = new WorkbenchDocumentValidator(objectMapper);
    private final DefaultWorkbenchDocumentFactory factory = new DefaultWorkbenchDocumentFactory(objectMapper);

    @Test
    void acceptsDefaultTemplates() {
        JsonNode fantasy = factory.create("fantasy_default");
        JsonNode blank = factory.create("blank");

        assertThat(validator.validateAndMeasure(fantasy)).isPositive();
        assertThat(validator.validateAndMeasure(blank)).isPositive();
        assertThat(fantasy.path("maps")).hasSize(1);
        assertThat(blank.path("maps")).isEmpty();
    }

    @Test
    void rejectsUnknownTopLevelFields() {
        JsonNode document = parse(validDocument().replace("\"meta\"", "\"unexpected\": true, \"meta\""));

        assertInvalid(document);
    }

    @Test
    void rejectsWrongSchemaVersion() {
        JsonNode document = parse(validDocument().replace("\"schemaVersion\": 1", "\"schemaVersion\": 2"));

        assertInvalid(document);
    }

    @Test
    void rejectsDuplicateIds() {
        JsonNode document = parse(validDocument().replace(
                "\"characters\": []",
                "\"characters\": [{\"id\":\"ch_01\",\"name\":\"林砚\"},{\"id\":\"ch_01\",\"name\":\"沈鹤\"}]"
        ));

        assertInvalid(document);
    }

    @Test
    void rejectsMapTreeCycles() {
        JsonNode document = parse(validDocument().replace(
                "\"maps\": []",
                """
                "maps": [
                  {"id":"map_a","name":"A","parentId":"map_b","scale":{"width":1,"unit":"li"},
                   "background":{"mode":"blank","assetId":null},"layers":[],"markers":[],"polygons":[],"paths":[]},
                  {"id":"map_b","name":"B","parentId":"map_a","scale":{"width":2,"unit":"li"},
                   "background":{"mode":"blank","assetId":null},"layers":[],"markers":[],"polygons":[],"paths":[]}
                ]
                """
        ));

        assertInvalid(document);
    }

    @Test
    void rejectsUnknownMapUnit() {
        JsonNode document = parse(validDocument().replace(
                "\"maps\": []",
                """
                "maps": [
                  {"id":"map_a","name":"A","parentId":null,"scale":{"width":1,"unit":"parsec"},
                   "background":{"mode":"blank","assetId":null},"layers":[],"markers":[],"polygons":[],"paths":[]}
                ]
                """
        ));

        assertInvalid(document);
    }

    private void assertInvalid(JsonNode document) {
        assertThatThrownBy(() -> validator.validateAndMeasure(document))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.code()).isEqualTo(ErrorCode.WORKBENCH_DOCUMENT_INVALID);
                    assertThat(ex.status().value()).isEqualTo(422);
                });
    }

    private JsonNode parse(String json) {
        return objectMapper.readTree(json);
    }

    private String validDocument() {
        return """
                {
                  "meta": { "schemaVersion": 1 },
                  "master": {
                    "logline": "", "coreConflict": "", "theme": "", "ending": "", "powerCurve": ""
                  },
                  "world": [],
                  "powerSystem": {
                    "mainLine": { "name": "境界体系", "levels": [] },
                    "branches": [],
                    "resources": []
                  },
                  "characters": [],
                  "factions": [],
                  "locations": [],
                  "maps": [],
                  "eras": [],
                  "timeline": [],
                  "outline": { "volumes": [] },
                  "foreshadowing": [],
                  "glossary": [],
                  "inbox": [],
                  "settings": {
                    "automaticChecks": true,
                    "rules": {
                      "referenceIntegrity": true,
                      "forbiddenVariant": true,
                      "powerLevelOverLimit": true,
                      "powerLevelRegression": true,
                      "timelineConflict": true,
                      "foreshadowOverdue": true,
                      "geographyConflict": true,
                      "characterAbsence": true,
                      "factionIsolation": true
                    },
                    "thresholds": {
                      "foreshadowOverdueChapters": 30,
                      "characterAbsenceChapters": 40
                    }
                  }
                }
                """;
    }
}

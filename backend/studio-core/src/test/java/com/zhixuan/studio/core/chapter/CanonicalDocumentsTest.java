package com.zhixuan.studio.core.chapter;

import com.zhixuan.studio.api.chapter.model.ChapterModels.CanonicalBlock;
import com.zhixuan.studio.api.chapter.model.ChapterModels.CanonicalDocument;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CanonicalDocumentsTest {

    private final CanonicalDocuments documents = new CanonicalDocuments(JsonMapper.builder().build());

    @Test
    void normalizesPlainTextWordCountAndEmptyText() {
        CanonicalDocument normalized = documents.normalize(document(List.of(
                new CanonicalBlock("paragraph", null, "你好 世界", List.of("strong")),
                new CanonicalBlock("heading", 1, "标题", null),
                new CanonicalBlock("horizontal_rule", null, null, null)
        )));

        assertThat(normalized.format()).isEqualTo("zx-canonical");
        assertThat(normalized.formatVersion()).isEqualTo(1);
        assertThat(normalized.plainText()).isEqualTo("你好 世界\n标题\n");
        assertThat(normalized.blocks().getLast().text()).isEmpty();
        assertThat(normalized.blocks().getLast().marks()).isEmpty();
        assertThat(documents.wordCount(normalized)).isEqualTo(6);
    }

    @Test
    void countsUnicodeCodePointsInsteadOfUtf16Units() {
        CanonicalDocument normalized = documents.normalize(document(List.of(
                new CanonicalBlock("paragraph", null, "字🙂 与\t空白", List.of())
        )));

        assertThat(documents.wordCount(normalized)).isEqualTo(5);
    }

    @Test
    void rejectsUnsupportedFormatOrVersion() {
        assertValidation(() -> documents.normalize(new CanonicalDocument("legacy-html", 1, null, List.of())));
        assertValidation(() -> documents.normalize(new CanonicalDocument("zx-canonical", 2, null, List.of())));
        assertValidation(() -> documents.normalize(null));
    }

    @Test
    void rejectsUnsupportedBlockTypeAndMarks() {
        assertValidation(() -> documents.normalize(document(List.of(
                new CanonicalBlock("table", null, "x", List.of())
        ))));
        assertValidation(() -> documents.normalize(document(List.of(
                new CanonicalBlock("paragraph", null, "x", List.of("underline"))
        ))));
    }

    @Test
    void validatesHeadingLevels() {
        assertValidation(() -> documents.normalize(document(List.of(
                new CanonicalBlock("heading", null, "x", List.of())
        ))));
        assertValidation(() -> documents.normalize(document(List.of(
                new CanonicalBlock("heading", 7, "x", List.of())
        ))));
        assertValidation(() -> documents.normalize(document(List.of(
                new CanonicalBlock("paragraph", 1, "x", List.of())
        ))));
    }

    @Test
    void rejectsTooManyBlocksBeforeNormalizing() {
        CanonicalBlock block = new CanonicalBlock("paragraph", null, "x", List.of());
        assertValidation(() -> documents.normalize(document(Collections.nCopies(100_001, block))));
    }

    @Test
    void hashIsDeterministicAndChangesWithContent() {
        CanonicalDocument first = documents.normalize(document(List.of(
                new CanonicalBlock("paragraph", null, "正文", List.of())
        )));
        CanonicalDocument second = documents.normalize(document(List.of(
                new CanonicalBlock("paragraph", null, "正文", List.of())
        )));
        CanonicalDocument changed = documents.normalize(document(List.of(
                new CanonicalBlock("paragraph", null, "正文改", List.of())
        )));

        assertThat(documents.hash(first)).hasSize(64).isEqualTo(documents.hash(second));
        assertThat(documents.hash(changed)).isNotEqualTo(documents.hash(first));
    }

    private static CanonicalDocument document(List<CanonicalBlock> blocks) {
        return new CanonicalDocument("zx-canonical", 1, null, blocks);
    }

    private static void assertValidation(org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(ApiException.class, ex -> {
            assertThat(ex.status().value()).isEqualTo(400);
            assertThat(ex.code()).isEqualTo(ErrorCode.VALIDATION_ERROR);
        });
    }
}

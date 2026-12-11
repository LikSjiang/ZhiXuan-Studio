package com.zhixuan.studio.core.chapter;

import com.zhixuan.studio.api.chapter.model.ChapterModels.CanonicalBlock;
import com.zhixuan.studio.api.chapter.model.ChapterModels.CanonicalDocument;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class CanonicalDocuments {

    private static final Set<String> BLOCK_TYPES = Set.of(
            "paragraph", "heading", "quote", "code", "list_item", "horizontal_rule");
    private static final Set<String> MARKS = Set.of("strong", "em", "strike", "code");
    private static final int MAX_BLOCKS = 100_000;
    private static final int MAX_BYTES = 2 * 1024 * 1024;

    private final JsonMapper jsonMapper;

    public CanonicalDocuments(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public CanonicalDocument normalize(CanonicalDocument document) {
        if (document == null || !"zx-canonical".equals(document.format()) || document.formatVersion() != 1) {
            throw invalid("Unsupported canonical document format");
        }
        List<CanonicalBlock> blocks = document.blocks();
        if (blocks == null || blocks.size() > MAX_BLOCKS) {
            throw invalid("Canonical document blocks are invalid");
        }
        List<CanonicalBlock> normalized = blocks.stream().map(this::normalizeBlock).toList();
        String plainText = normalized.stream().map(CanonicalBlock::text).collect(Collectors.joining("\n"));
        CanonicalDocument result = new CanonicalDocument("zx-canonical", 1, plainText, normalized);
        if (json(result).getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, ErrorCode.PAYLOAD_TOO_LARGE,
                    "Canonical document exceeds the 2 MiB limit");
        }
        return result;
    }

    public String json(CanonicalDocument document) {
        return jsonMapper.writeValueAsString(document);
    }

    public CanonicalDocument parse(String json) {
        return jsonMapper.readValue(json, CanonicalDocument.class);
    }

    public String hash(CanonicalDocument document) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(json(document).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    public int wordCount(CanonicalDocument document) {
        return (int) document.plainText().codePoints().filter(cp -> !Character.isWhitespace(cp)).count();
    }

    private CanonicalBlock normalizeBlock(CanonicalBlock block) {
        if (block == null || block.type() == null || !BLOCK_TYPES.contains(block.type())) {
            throw invalid("Unsupported canonical block type");
        }
        if ("heading".equals(block.type())
                && (block.level() == null || block.level() < 1 || block.level() > 6)) {
            throw invalid("Heading blocks require a level between 1 and 6");
        }
        if (!"heading".equals(block.type()) && block.level() != null) {
            throw invalid("Only heading blocks may have a level");
        }
        List<String> marks = block.marks() == null ? List.of() : block.marks();
        if (marks.stream().anyMatch(mark -> !MARKS.contains(mark))) {
            throw invalid("Canonical block contains an unsupported mark");
        }
        return new CanonicalBlock(block.type(), block.level(), block.text() == null ? "" : block.text(), marks);
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, message);
    }
}

package com.zhixuan.studio.core.outline;

import com.zhixuan.studio.api.outline.dto.OutlineDtos.CreateOutlineNodeRequest;
import com.zhixuan.studio.api.outline.dto.OutlineDtos.UpdateOutlineNodeRequest;
import com.zhixuan.studio.api.outline.model.OutlineNode;
import com.zhixuan.studio.api.outline.repository.OutlineRepository;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import com.zhixuan.studio.core.jdbc.JdbcTime;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
public class JdbcOutlineRepository implements OutlineRepository {

    private static final Set<String> TYPES = Set.of("overview", "arc", "volume", "detail");
    private static final Set<String> STATUSES = Set.of("planned", "in_progress", "done", "dropped");

    private final JdbcClient jdbcClient;
    private final JsonMapper jsonMapper;

    public JdbcOutlineRepository(JdbcClient jdbcClient, JsonMapper jsonMapper) {
        this.jdbcClient = jdbcClient;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public List<OutlineNode> listFlat(UUID workspaceId, UUID bookId) {
        return jdbcClient.sql("""
                        select n.id, n.book_id, n.parent_id, n.type, n.title, n.content, n.status,
                               p.tags as pacing_tags, n.chapter_id, n.version
                        from outline_node n
                        join book b on b.id = n.book_id and b.workspace_id = :workspaceId
                        left join lateral (
                            select array(select jsonb_array_elements_text(n.pacing_tags)) as tags
                        ) p on true
                        where n.book_id = :bookId and n.deleted_at is null
                        order by n.position, n.created_at, n.id
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .query(this::map)
                .list();
    }

    @Override
    public Optional<OutlineNode> find(UUID workspaceId, UUID bookId, UUID nodeId) {
        return jdbcClient.sql("""
                        select n.id, n.book_id, n.parent_id, n.type, n.title, n.content, n.status,
                               p.tags as pacing_tags, n.chapter_id, n.version
                        from outline_node n
                        join book b on b.id = n.book_id and b.workspace_id = :workspaceId
                        left join lateral (
                            select array(select jsonb_array_elements_text(n.pacing_tags)) as tags
                        ) p on true
                        where n.book_id = :bookId and n.id = :nodeId and n.deleted_at is null
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("nodeId", nodeId)
                .query(this::map)
                .optional();
    }

    @Override
    public OutlineNode create(UUID workspaceId, UUID bookId, UUID id, CreateOutlineNodeRequest request) {
        validateType(request.type());
        validateTags(request.pacingTags());
        String status = request.status() == null ? "planned" : request.status();
        validateStatus(status);
        requireParent(workspaceId, bookId, request.parentId());
        requireBookVersion(workspaceId, bookId, request.baseVersion());
        int position = jdbcClient.sql("""
                        select coalesce(max(position), 0) + 1
                        from outline_node
                        where book_id = :bookId and deleted_at is null
                          and parent_id is not distinct from :parentId
                        """)
                .param("bookId", bookId)
                .param("parentId", request.parentId())
                .query(Integer.class)
                .single();
        jdbcClient.sql("""
                        insert into outline_node
                            (id, workspace_id, book_id, parent_id, type, title, status, pacing_tags, position)
                        values (:id, :workspaceId, :bookId, :parentId, :type, :title, :status, :tags::jsonb, :position)
                        """)
                .param("id", id)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("parentId", request.parentId())
                .param("type", request.type())
                .param("title", request.title().trim())
                .param("status", status)
                .param("tags", tagsJson(request.pacingTags()))
                .param("position", position)
                .update();
        bumpBookRevision(workspaceId, bookId);
        return find(workspaceId, bookId, id).orElseThrow(ApiException::notFound);
    }

    @Override
    public OutlineNode update(UUID workspaceId, UUID bookId, UUID nodeId, UpdateOutlineNodeRequest request) {
        OutlineNode current = find(workspaceId, bookId, nodeId).orElseThrow(ApiException::notFound);
        if (request.title() != null && request.title().isBlank()) {
            throw validation("Outline title must not be blank");
        }
        if (request.status() != null) {
            validateStatus(request.status());
        }
        validateTags(request.pacingTags());
        UUID parentId = request.parentId() == null ? current.parentId() : request.parentId();
        if (parentId != null) {
            if (parentId.equals(nodeId)) {
                throw unprocessable("An outline node cannot be its own parent");
            }
            requireParent(workspaceId, bookId, parentId);
            if (isDescendant(bookId, parentId, nodeId)) {
                throw unprocessable("Moving the node would create an outline cycle");
            }
        }
        if (request.chapterId() != null) {
            requireChapter(workspaceId, bookId, request.chapterId());
        }
        String title = request.title() == null ? current.title() : request.title().trim();
        String content = request.content() == null ? current.content() : request.content();
        String status = request.status() == null ? current.status() : request.status();
        String tags = request.pacingTags() == null ? tagsJson(current.pacingTags()) : tagsJson(request.pacingTags());
        UUID chapterId = request.chapterId() == null ? current.chapterId() : request.chapterId();
        int changed = jdbcClient.sql("""
                        update outline_node
                        set parent_id = :parentId, title = :title, content = :content, status = :status,
                            pacing_tags = :tags::jsonb, chapter_id = :chapterId,
                            version = version + 1, updated_at = now()
                        where workspace_id = :workspaceId and book_id = :bookId and id = :nodeId
                          and deleted_at is null and version = :baseVersion
                        """)
                .param("parentId", parentId)
                .param("title", title)
                .param("content", content)
                .param("status", status)
                .param("tags", tags)
                .param("chapterId", chapterId)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("nodeId", nodeId)
                .param("baseVersion", request.baseVersion())
                .update();
        if (changed == 0) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT,
                    "Outline node changed since the requested version");
        }
        bumpBookRevision(workspaceId, bookId);
        return find(workspaceId, bookId, nodeId).orElseThrow(ApiException::notFound);
    }

    @Override
    public void delete(UUID workspaceId, UUID bookId, UUID nodeId, long baseVersion) {
        OutlineNode current = find(workspaceId, bookId, nodeId).orElseThrow(ApiException::notFound);
        boolean hasChildren = jdbcClient.sql("""
                        select exists(select 1 from outline_node
                                      where workspace_id = :workspaceId and book_id = :bookId
                                        and parent_id = :nodeId and deleted_at is null)
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("nodeId", nodeId)
                .query(Boolean.class)
                .single();
        if (hasChildren) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT,
                    "Outline node still has child nodes");
        }
        int changed = jdbcClient.sql("""
                        update outline_node
                        set deleted_at = now(), version = version + 1, updated_at = now()
                        where workspace_id = :workspaceId and book_id = :bookId and id = :nodeId
                          and deleted_at is null and version = :baseVersion
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("nodeId", nodeId)
                .param("baseVersion", baseVersion)
                .update();
        if (changed == 0) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT,
                    "Outline node changed since the requested version");
        }
        jdbcClient.sql("""
                        insert into recycle_entry
                            (workspace_id, book_id, entity_type, entity_id, title, purge_at, snapshot)
                        values (:workspaceId, :bookId, 'outlineNode', :nodeId, :title,
                                :purgeAt, :snapshot::jsonb)
                        on conflict (book_id, entity_type, entity_id) do update
                        set deleted_at = now(), purge_at = excluded.purge_at, restorable = true,
                            restored_at = null, snapshot = excluded.snapshot
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("nodeId", nodeId)
                .param("title", current.title())
                .param("purgeAt", JdbcTime.utc(Instant.now().plus(30, ChronoUnit.DAYS)))
                .param("snapshot", "{}")
                .update();
        bumpBookRevision(workspaceId, bookId);
    }

    @Override
    public long bookVersion(UUID workspaceId, UUID bookId) {
        return jdbcClient.sql("select version from book where id = :bookId and workspace_id = :workspaceId")
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .query(Long.class)
                .optional()
                .orElseThrow(ApiException::notFound);
    }

    private void requireBookVersion(UUID workspaceId, UUID bookId, long baseVersion) {
        Long current = jdbcClient.sql("select version from book where id = :bookId and workspace_id = :workspaceId")
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .query(Long.class)
                .optional()
                .orElseThrow(ApiException::notFound);
        if (current != baseVersion) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT,
                    "Book changed since the requested version");
        }
    }

    private void requireParent(UUID workspaceId, UUID bookId, UUID parentId) {
        if (parentId == null) {
            return;
        }
        boolean exists = jdbcClient.sql("""
                        select exists(select 1 from outline_node
                                      where workspace_id = :workspaceId and book_id = :bookId
                                        and id = :parentId and deleted_at is null)
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("parentId", parentId)
                .query(Boolean.class)
                .single();
        if (!exists) {
            throw ApiException.notFound();
        }
    }

    private void requireChapter(UUID workspaceId, UUID bookId, UUID chapterId) {
        boolean exists = jdbcClient.sql("""
                        select exists(
                            select 1 from chapter c
                            join book b on b.id = c.book_id
                            where c.id = :chapterId and c.book_id = :bookId
                              and c.deleted_at is null and b.workspace_id = :workspaceId)
                        """)
                .param("chapterId", chapterId)
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .query(Boolean.class)
                .single();
        if (!exists) {
            throw ApiException.notFound();
        }
    }

    private boolean isDescendant(UUID bookId, UUID candidateParentId, UUID nodeId) {
        return jdbcClient.sql("""
                        with recursive ancestors as (
                            select id, parent_id from outline_node
                            where book_id = :bookId and id = :candidateParentId
                            union all
                            select n.id, n.parent_id from outline_node n
                            join ancestors a on n.id = a.parent_id
                            where n.book_id = :bookId
                        )
                        select exists(select 1 from ancestors where id = :nodeId)
                        """)
                .param("bookId", bookId)
                .param("candidateParentId", candidateParentId)
                .param("nodeId", nodeId)
                .query(Boolean.class)
                .single();
    }

    private void bumpBookRevision(UUID workspaceId, UUID bookId) {
        jdbcClient.sql("""
                        update book set version = version + 1, timeline_revision = timeline_revision + 1,
                                        updated_at = now()
                        where id = :bookId and workspace_id = :workspaceId
                        """)
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .update();
    }

    private String tagsJson(List<String> tags) {
        List<String> safe = tags == null ? List.of() : tags.stream().map(String::trim).filter(tag -> !tag.isEmpty()).toList();
        return jsonMapper.writeValueAsString(safe);
    }

    private OutlineNode map(ResultSet rs, int rowNum) throws SQLException {
        java.sql.Array tagsArray = rs.getArray("pacing_tags");
        List<String> tags = new ArrayList<>();
        if (tagsArray != null) {
            Collections.addAll(tags, (String[]) tagsArray.getArray());
        }
        return new OutlineNode(
                rs.getObject("id", UUID.class),
                rs.getObject("book_id", UUID.class),
                rs.getObject("parent_id", UUID.class),
                rs.getString("type"),
                rs.getString("title"),
                rs.getString("content"),
                rs.getString("status"),
                tags,
                rs.getObject("chapter_id", UUID.class),
                rs.getLong("version"),
                List.of());
    }

    private static void validateType(String type) {
        if (type == null || !TYPES.contains(type)) {
            throw validation("Unsupported outline node type");
        }
    }

    private static void validateStatus(String status) {
        if (!STATUSES.contains(status)) {
            throw validation("Unsupported outline status");
        }
    }

    private static void validateTags(List<String> tags) {
        if (tags == null) {
            return;
        }
        if (tags.size() > 20) {
            throw validation("At most 20 pacing tags are allowed");
        }
        if (tags.stream().anyMatch(tag -> tag != null && tag.length() > 32)) {
            throw validation("Pacing tags must be at most 32 characters");
        }
    }

    private static ApiException validation(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, message);
    }

    private static ApiException unprocessable(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.VALIDATION_ERROR, message);
    }
}

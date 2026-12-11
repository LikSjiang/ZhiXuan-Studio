package com.zhixuan.studio.as.outline;

import com.zhixuan.studio.api.outline.dto.OutlineDtos.CreateOutlineNodeRequest;
import com.zhixuan.studio.api.outline.dto.OutlineDtos.OutlineNodeResponse;
import com.zhixuan.studio.api.outline.dto.OutlineDtos.OutlineTree;
import com.zhixuan.studio.api.outline.dto.OutlineDtos.UpdateOutlineNodeRequest;
import com.zhixuan.studio.api.outline.model.OutlineNode;
import com.zhixuan.studio.api.outline.service.OutlineService;
import com.zhixuan.studio.as.auth.CurrentUsers;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/books/{bookId}/outline/nodes")
public class OutlineController {

    private final OutlineService outline;

    public OutlineController(OutlineService outline) {
        this.outline = outline;
    }

    @GetMapping
    public OutlineTree tree(@PathVariable UUID bookId, HttpServletRequest request) {
        return outline.tree(CurrentUsers.require(request).workspaceId(), bookId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OutlineNodeResponse create(@PathVariable UUID bookId, @Valid @RequestBody CreateOutlineNodeRequest body,
                                      HttpServletRequest request) {
        return response(outline.create(CurrentUsers.require(request).workspaceId(), bookId, body));
    }

    @PatchMapping("/{nodeId}")
    public OutlineNodeResponse update(@PathVariable UUID bookId, @PathVariable UUID nodeId,
                                      @Valid @RequestBody UpdateOutlineNodeRequest body,
                                      HttpServletRequest request) {
        return response(outline.update(CurrentUsers.require(request).workspaceId(), bookId, nodeId, body));
    }

    @DeleteMapping("/{nodeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID bookId, @PathVariable UUID nodeId,
                       @RequestParam long baseVersion, HttpServletRequest request) {
        outline.delete(CurrentUsers.require(request).workspaceId(), bookId, nodeId, baseVersion);
    }

    private static OutlineNodeResponse response(OutlineNode node) {
        return new OutlineNodeResponse(node.id(), node.bookId(), node.type(), node.title(), node.content(),
                node.status(), node.pacingTags(), node.chapterId(), node.version(), List.of());
    }
}

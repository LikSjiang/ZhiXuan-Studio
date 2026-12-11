package com.zhixuan.studio.as.sync;

import com.zhixuan.studio.api.sync.dto.SyncDtos.PushRequest;
import com.zhixuan.studio.api.sync.model.SyncModels.OfflineManifest;
import com.zhixuan.studio.api.sync.model.SyncModels.PullResponse;
import com.zhixuan.studio.api.sync.model.SyncModels.PushReceipt;
import com.zhixuan.studio.api.sync.service.SyncService;
import com.zhixuan.studio.as.auth.CurrentUsers;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/books/{bookId}")
public class SyncController {

    private final SyncService sync;

    public SyncController(SyncService sync) {
        this.sync = sync;
    }

    @GetMapping("/sync/pull")
    public PullResponse pull(@PathVariable UUID bookId, @RequestParam(required = false) String cursor,
                             @RequestParam(defaultValue = "200") int limit, HttpServletRequest request) {
        var user = CurrentUsers.require(request);
        return sync.pull(user.workspaceId(), user.deviceId(), bookId, cursor, Math.max(1, Math.min(limit, 1000)));
    }

    @PostMapping("/sync/push")
    public PushReceipt push(@PathVariable UUID bookId, @Valid @RequestBody PushRequest body,
                            HttpServletRequest request) {
        var user = CurrentUsers.require(request);
        return sync.push(user.workspaceId(), user.deviceId(), bookId, body);
    }

    @GetMapping("/offline-manifest")
    public OfflineManifest manifest(@PathVariable UUID bookId, HttpServletRequest request) {
        return sync.manifest(CurrentUsers.require(request).workspaceId(), bookId);
    }
}

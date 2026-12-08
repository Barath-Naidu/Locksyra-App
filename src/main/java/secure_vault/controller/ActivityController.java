package secure_vault.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import secure_vault.dto.ActivityDtos;
import secure_vault.entity.ActivityAction;
import secure_vault.security.SecurityUtil;
import secure_vault.service.ActivityLogService;

@RestController
@RequestMapping("/api/activity")
@RequiredArgsConstructor
public class ActivityController {

    private final ActivityLogService activityLogService;

    @GetMapping
    public ResponseEntity<ActivityDtos.ActivityPageResponse> getActivity(
            @RequestParam(required = false) ActivityAction action,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return ResponseEntity.ok(activityLogService.getActivityForUser(
                SecurityUtil.getCurrentUserId(), action, page, size));
    }
}

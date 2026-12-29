package com.lifehub.notification.controller;

import jakarta.validation.Valid;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.lifehub.notification.model.dto.PushConfigDTO;
import com.lifehub.notification.model.dto.PushSubscriptionRequest;
import com.lifehub.notification.service.PushService;
import com.lifehub.starter.membership.WorkspaceAccess;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/** Browser push for the signed-in user. Which notifications are pushed is set in the notification preferences. */
@RestController
@Tag(name = "Browser push", description = "Turning browser notifications on and off for the signed-in user.")
@RequestMapping("/api/v1/me/notifications/push")
@RequiredArgsConstructor
class PushController {

    private final PushService pushService;
    private final WorkspaceAccess access;

    /** GET /api/v1/me/notifications/push/config: whether push is available, and the key to subscribe with. */
    @Operation(summary = "Get the browser push settings",
            description = "Whether this server sends browser notifications and, if so, the VAPID public key to pass "
                    + "to PushManager.subscribe as applicationServerKey.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "The settings",
                    content = @Content(schema = @Schema(implementation = PushConfigDTO.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/config")
    PushConfigDTO getConfig() {
        return pushService.getConfig();
    }

    /** PUT /api/v1/me/notifications/push/subscriptions: saves this browser's subscription. Returns 204. */
    @Operation(summary = "Turn on browser notifications here",
            description = "Saves the browser's push subscription (the JSON of PushSubscription). Saving it again is "
                    + "harmless. Turn push on for notification types in the notification preferences.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Subscription saved", content = @Content),
            @ApiResponse(responseCode = "400", description = "Invalid keys, or a push service that is not supported",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "You have not signed in to LifeHub yet",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Browser push is not set up on this server",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PutMapping("/subscriptions")
    ResponseEntity<Void> subscribe(@Valid @RequestBody PushSubscriptionRequest request,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
        pushService.subscribe(access.currentUserId(), request, userAgent);
        return ResponseEntity.noContent().build();
    }

    /** DELETE /api/v1/me/notifications/push/subscriptions?endpoint=...: forgets this browser. Returns 204. */
    @Operation(summary = "Turn off browser notifications here",
            description = "Forgets the subscription with this endpoint. Does nothing if there is none.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Subscription removed", content = @Content),
            @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "404", description = "You have not signed in to LifeHub yet",
                    content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @DeleteMapping("/subscriptions")
    ResponseEntity<Void> unsubscribe(@RequestParam String endpoint) {
        pushService.unsubscribe(access.currentUserId(), endpoint);
        return ResponseEntity.noContent().build();
    }
}

package com.mousa.recleagueapp.controller;

import com.mousa.recleagueapp.dto.ScorecardParseResponse;
import com.mousa.recleagueapp.model.AuditEventType;
import com.mousa.recleagueapp.service.AuditService;
import com.mousa.recleagueapp.service.ScorecardOcrService;
import com.mousa.recleagueapp.service.ScorecardUnavailableException;
import com.mousa.recleagueapp.service.ScorecardUnreadableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/scorecards")
public class ScorecardController {

    private static final Logger log = LoggerFactory.getLogger(ScorecardController.class);

    private static final long MAX_BYTES = 15L * 1024 * 1024;
    private static final List<String> ACCEPTED =
            List.of("image/jpeg", "image/jpg", "image/png", "image/webp", "image/gif");

    private final ScorecardOcrService scorecardOcrService;
    private final AuditService audit;

    public ScorecardController(ScorecardOcrService scorecardOcrService, AuditService audit) {
        this.scorecardOcrService = scorecardOcrService;
        this.audit = audit;
    }

    /** Error body shaped so the frontend can show `message` directly. */
    public record ScanError(String message) {}

    /** Lets the UI hide the scan button when no OCR key is configured. */
    @GetMapping("/status")
    public Map<String, Boolean> status() {
        return Map.of("available", scorecardOcrService.isConfigured());
    }

    @PostMapping(value = "/parse", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> parse(@RequestPart("image") MultipartFile image) {
        if (image.isEmpty()) {
            return error(HttpStatus.BAD_REQUEST, "No image was uploaded.");
        }
        if (image.getSize() > MAX_BYTES) {
            return error(HttpStatus.PAYLOAD_TOO_LARGE,
                    "That image is larger than 15MB — try a photo straight from the camera roll.");
        }
        String contentType = image.getContentType();
        if (contentType == null || ACCEPTED.stream().noneMatch(contentType::equalsIgnoreCase)) {
            return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "Upload a JPEG, PNG, WebP or GIF photo of the scorecard.");
        }

        try {
            ScorecardParseResponse parsed = scorecardOcrService.parse(image.getBytes(), contentType);
            audit.recordStandalone(AuditEventType.SCORECARD_SCANNED, null, null, AuditService.currentActor(),
                    "rows=" + parsed.rows().size());
            return ResponseEntity.ok(parsed);

        } catch (IOException e) {
            return error(HttpStatus.BAD_REQUEST, "Could not read that upload.");

        } catch (ScorecardUnreadableException e) {
            // The photo is the problem, and the message says what to change about it.
            return error(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());

        } catch (ScorecardUnavailableException e) {
            log.warn("Scorecard scanning unavailable: {}", e.getMessage());
            return error(HttpStatus.SERVICE_UNAVAILABLE,
                    "Scorecard scanning is not available right now.");

        } catch (RuntimeException e) {
            log.error("Scorecard parse failed", e);
            return error(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong reading that scorecard.");
        }
    }

    private ResponseEntity<ScanError> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new ScanError(message));
    }
}

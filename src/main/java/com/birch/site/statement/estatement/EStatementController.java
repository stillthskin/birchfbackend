package com.birch.site.statement.estatement;

import com.birch.site.user.User;
import com.birch.site.utills.models.ApiResponseWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequiredArgsConstructor
@Tag(name = "E-statements", description = "Member contribution statements as PDF, with a QR code anyone can use to verify them")
public class EStatementController {

    private final EStatementService service;

    @Operation(summary = "Download my statement", description = "PDF of the caller's contributions. from/to are months (yyyy-MM); default this year so far.")
    @GetMapping("/statements/me")
    public ResponseEntity<byte[]> download(@RequestParam(required = false) String from, @RequestParam(required = false) String to,
                                           @AuthenticationPrincipal User me) {
        EStatementService.Issued s = service.issue(me, from, to, "DOWNLOAD");
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(s.fileName(me)).build().toString())
                .header("X-Statement-Code", s.record().getCode())
                .cacheControl(CacheControl.noStore())
                .body(s.pdf());
    }

    public record EmailRequest(String from, String to) {}

    @Operation(summary = "Email me my statement", description = "Body: { from?, to? }. Sent to the caller's registered email address only.")
    @PostMapping("/statements/me/email")
    public ResponseEntity<ApiResponseWrapper<String>> email(@RequestBody(required = false) EmailRequest req, @AuthenticationPrincipal User me) {
        String sentTo = service.email(me, req == null ? null : req.from(), req == null ? null : req.to());
        return ResponseEntity.ok(ApiResponseWrapper.success("Statement sent to " + sentTo, sentTo));
    }

    @Operation(summary = "Verify a statement (public)", description = "Looks up a statement number from the QR code. No token needed.")
    @GetMapping("/public/statements/verify/{code}")
    public ResponseEntity<ApiResponseWrapper<Map<String, Object>>> verify(@PathVariable String code) {
        return ResponseEntity.ok(ApiResponseWrapper.success(service.verify(code)));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ApiResponseWrapper<String>> notFound(NoSuchElementException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponseWrapper.error(ex.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiResponseWrapper<String>> unavailable(IllegalStateException ex) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(ApiResponseWrapper.error(ex.getMessage()));
    }
}

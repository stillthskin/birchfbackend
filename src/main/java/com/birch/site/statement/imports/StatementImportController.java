package com.birch.site.statement.imports;

import com.birch.site.user.User;
import com.birch.site.utills.models.ApiResponseWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/admin/statements")
@RequiredArgsConstructor
@Tag(name = "Statement import", description = "Import contributions from the Bank of Africa statement. ADMIN and SUPER_ADMIN only.")
public class StatementImportController {

    private final StatementImportService service;

    @Operation(summary = "Preview a statement", description = "Multipart field 'file' (CSV, XLSX or XLS). Reads the credit lines, matches each to a member and flags duplicates. Saves nothing.")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponseWrapper<Map<String, Object>>> preview(@RequestParam("file") MultipartFile file,
                                                                           @AuthenticationPrincipal User me) throws IOException {
        return ResponseEntity.ok(ApiResponseWrapper.success("Statement read", service.preview(file, me)));
    }

    @Operation(summary = "Import confirmed lines", description = "Body: { fileName, fileSha256, rows: [{ line, date, amount, ref, bankRef, narrative, userId, type, period }] }. Duplicates are skipped, not failed.")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/import")
    public ResponseEntity<ApiResponseWrapper<Map<String, Object>>> importRows(@RequestBody StatementImportService.ImportRequest req,
                                                                              @AuthenticationPrincipal User me) {
        Map<String, Object> res = service.importRows(req, me);
        return ResponseEntity.ok(ApiResponseWrapper.success(res.get("imported") + " payments imported", res));
    }
}

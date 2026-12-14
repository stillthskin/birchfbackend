package com.birch.site.loan;

import com.birch.site.loan.dtos.ApplyLoanRequest;
import com.birch.site.loan.dtos.DecisionRequest;
import com.birch.site.loan.dtos.GuaranteeRequest;
import com.birch.site.loan.dtos.LoanResponse;
import com.birch.site.user.User;
import com.birch.site.utills.models.ApiResponseWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/loans")
@RequiredArgsConstructor
@Tag(name = "Loans", description = "Loan applications. Approver 1: both guarantors. Approver 2: ADMIN or SUPER_ADMIN.")
public class LoanController {

    private final LoanService loanService;

    @Operation(summary = "List loans", description = "ADMIN and SUPER_ADMIN: all loans. Everyone else: loans they applied for or guarantee.")
    @GetMapping
    public ResponseEntity<ApiResponseWrapper<List<LoanResponse>>> list(@AuthenticationPrincipal User me) {
        return ResponseEntity.ok(ApiResponseWrapper.success(loanService.list(me)));
    }

    @Operation(summary = "Apply for a loan", description = "Body: { amount, months, purpose, guarantorIds: [id, id] }. Up to 3x your contributions; each guarantor must have free savings of half the amount.")
    @PostMapping
    public ResponseEntity<ApiResponseWrapper<LoanResponse>> apply(@RequestBody ApplyLoanRequest req, @AuthenticationPrincipal User me) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponseWrapper.success("Application sent to your guarantors", loanService.apply(req, me)));
    }

    @Operation(summary = "Approver 1: guarantor accepts or declines", description = "Body: { accept }. When both guarantors accept, the loan goes to the admins for review.")
    @PostMapping("/{id}/guarantee")
    public ResponseEntity<ApiResponseWrapper<LoanResponse>> guarantee(@PathVariable Long id, @RequestBody GuaranteeRequest req, @AuthenticationPrincipal User me) {
        if (req.getAccept() == null) throw new IllegalArgumentException("Say whether you accept.");
        return ResponseEntity.ok(ApiResponseWrapper.success(req.getAccept() ? "You accepted" : "You declined",
                loanService.respondGuarantee(id, req.getAccept(), me)));
    }

    @Operation(summary = "Approver 2: admin approves or rejects", description = "ADMIN and SUPER_ADMIN only. Body: { approve, note? }. The loan must be in review, and the admin must not be its applicant or a guarantor.")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/{id}/decision")
    public ResponseEntity<ApiResponseWrapper<LoanResponse>> decide(@PathVariable Long id, @RequestBody DecisionRequest req, @AuthenticationPrincipal User me) {
        if (req.getApprove() == null) throw new IllegalArgumentException("Say whether you approve.");
        return ResponseEntity.ok(ApiResponseWrapper.success(req.getApprove() ? "Loan approved" : "Loan rejected",
                loanService.decide(id, req.getApprove(), req.getNote(), me)));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ApiResponseWrapper<String>> notFound(NoSuchElementException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponseWrapper.error(ex.getMessage()));
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<ApiResponseWrapper<String>> denied(org.springframework.security.access.AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiResponseWrapper.error(ex.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiResponseWrapper<String>> conflict(IllegalStateException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponseWrapper.error(ex.getMessage()));
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ApiResponseWrapper<String>> raced(ObjectOptimisticLockingFailureException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponseWrapper.error("Someone else updated this loan just now. Refresh and try again."));
    }
}

package com.birch.site.post;

import com.birch.site.post.dtos.PostResponse;
import com.birch.site.post.dtos.UpdatePostRequest;
import com.birch.site.user.User;
import com.birch.site.utills.models.ApiResponseWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.NoSuchElementException;

@RestController
@RequiredArgsConstructor
@Tag(name = "Posts", description = "News, events and notices for the public page")
public class PostController {

    private final PostService postService;

    @Operation(summary = "List posts (public)", description = "All posts, newest first. No token needed.")
    @GetMapping("/public/posts")
    public ResponseEntity<ApiResponseWrapper<List<PostResponse>>> list(HttpServletRequest http) {
        String ctx = http.getContextPath();
        return ResponseEntity.ok(ApiResponseWrapper.success(
                postService.list().stream().map(p -> PostResponse.from(p, ctx)).toList()));
    }

    @Operation(summary = "Post image (public)", description = "The image bytes of a post. No token needed.")
    @GetMapping("/public/posts/{id}/image")
    public ResponseEntity<byte[]> image(@PathVariable Long id) {
        PostImage img = postService.image(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(img.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePublic())
                .body(img.getData());
    }

    @Operation(summary = "Create post", description = "ADMIN and SUPER_ADMIN only. Multipart: title, body, category (News|Event|Notice), eventDate (yyyy-MM-dd, required for Event), featured (needs an image), image (optional file).")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    @PostMapping(value = "/posts", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponseWrapper<PostResponse>> create(@RequestParam String title,
                                                                   @RequestParam String body,
                                                                   @RequestParam(required = false) String category,
                                                                   @RequestParam(required = false) String eventDate,
                                                                   @RequestParam(defaultValue = "false") boolean featured,
                                                                   @RequestParam(required = false) MultipartFile image,
                                                                   @AuthenticationPrincipal User author,
                                                                   HttpServletRequest http) throws IOException {
        Post post = postService.create(title, body, category, eventDate, featured, image, author);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponseWrapper.success("Post published", PostResponse.from(post, http.getContextPath())));
    }

    @Operation(summary = "Update post", description = "ADMIN and SUPER_ADMIN only. Only the fields sent are changed: title, body, category, eventDate, featured.")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    @PatchMapping("/posts/{id}")
    public ResponseEntity<ApiResponseWrapper<PostResponse>> update(@PathVariable Long id,
                                                                   @RequestBody UpdatePostRequest request,
                                                                   HttpServletRequest http) {
        Post post = postService.update(id, request);
        return ResponseEntity.ok(ApiResponseWrapper.success("Post updated", PostResponse.from(post, http.getContextPath())));
    }

    @Operation(summary = "Delete post", description = "ADMIN and SUPER_ADMIN only.")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    @DeleteMapping("/posts/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        postService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ApiResponseWrapper<String>> notFound(NoSuchElementException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponseWrapper.error(ex.getMessage()));
    }
}

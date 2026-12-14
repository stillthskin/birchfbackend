package com.birch.site.post;

import com.birch.site.post.dtos.UpdatePostRequest;
import com.birch.site.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PostService {

    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp", "image/gif");

    private final PostRepository postRepository;
    private final PostImageRepository postImageRepository;

    public List<Post> list() {
        return postRepository.findAllByOrderByCreatedAtDesc();
    }

    public Post get(Long id) {
        return postRepository.findById(id).orElseThrow(() -> new NoSuchElementException("Post not found."));
    }

    public PostImage image(Long postId) {
        return postImageRepository.findById(postId).orElseThrow(() -> new NoSuchElementException("This post has no image."));
    }

    @Transactional
    public Post create(String title, String body, String category, String eventDate, boolean featured,
                       MultipartFile image, User author) throws IOException {
        if (isBlank(title) || isBlank(body)) {
            throw new IllegalArgumentException("Add a title and some text.");
        }
        PostCategory cat = PostCategory.parse(category);
        LocalDate date = parseDate(eventDate);
        if (cat == PostCategory.Event && date == null) {
            throw new IllegalArgumentException("Add the date of the event.");
        }
        boolean hasImage = image != null && !image.isEmpty();
        if (hasImage && !IMAGE_TYPES.contains(image.getContentType())) {
            throw new IllegalArgumentException("The image must be a JPEG, PNG, WebP or GIF.");
        }
        if (featured && !hasImage) {
            throw new IllegalArgumentException("Add an image to show this in the carousel.");
        }

        Post post = postRepository.save(Post.builder()
                .title(title.trim())
                .body(body.trim())
                .category(cat)
                .eventDate(cat == PostCategory.Event ? date : null)
                .featured(featured)
                .hasImage(hasImage)
                .authorId(author.getUsrId())
                .authorName((author.getFirstname() + " " + author.getLastname()).trim())
                .createdAt(LocalDateTime.now())
                .build());
        if (hasImage) {
            postImageRepository.save(PostImage.builder()
                    .postId(post.getId())
                    .contentType(image.getContentType())
                    .data(image.getBytes())
                    .build());
        }
        return post;
    }

    @Transactional
    public Post update(Long id, UpdatePostRequest req) {
        Post post = get(id);
        if (req.getTitle() != null) {
            if (isBlank(req.getTitle())) throw new IllegalArgumentException("The title cannot be empty.");
            post.setTitle(req.getTitle().trim());
        }
        if (req.getBody() != null) {
            if (isBlank(req.getBody())) throw new IllegalArgumentException("The text cannot be empty.");
            post.setBody(req.getBody().trim());
        }
        if (req.getCategory() != null) post.setCategory(PostCategory.parse(req.getCategory()));
        if (req.getEventDate() != null) post.setEventDate(parseDate(req.getEventDate()));
        if (post.getCategory() == PostCategory.Event && post.getEventDate() == null) {
            throw new IllegalArgumentException("Add the date of the event.");
        }
        if (post.getCategory() != PostCategory.Event) post.setEventDate(null);
        if (req.getFeatured() != null) {
            if (req.getFeatured() && !post.isHasImage()) {
                throw new IllegalArgumentException("This post has no image, so it cannot be in the carousel.");
            }
            post.setFeatured(req.getFeatured());
        }
        return postRepository.save(post);
    }

    @Transactional
    public void delete(Long id) {
        Post post = get(id);
        postImageRepository.deleteById(post.getId());
        postRepository.delete(post);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static LocalDate parseDate(String s) {
        if (isBlank(s)) return null;
        try {
            return LocalDate.parse(s.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Dates must look like 2026-12-31.");
        }
    }
}

package com.birch.site.post.dtos;

import com.birch.site.post.Post;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The post shape the frontend uses: { id, title, body, category, eventDate, imageUrl, featured, createdAt, author }.
 * Dates are ISO strings; eventDate and imageUrl are "" when absent.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class PostResponse {
    private Long id;
    private String title;
    private String body;
    private String category;
    private String eventDate;
    private String imageUrl;
    private boolean featured;
    private String createdAt;
    private String author;

    /** @param contextPath the servlet context path (e.g. "/api"), so imageUrl works behind the dev proxy and nginx. */
    public static PostResponse from(Post p, String contextPath) {
        return PostResponse.builder()
                .id(p.getId())
                .title(p.getTitle())
                .body(p.getBody())
                .category(p.getCategory().name())
                .eventDate(p.getEventDate() == null ? "" : p.getEventDate().toString())
                .imageUrl(p.isHasImage() ? contextPath + "/public/posts/" + p.getId() + "/image" : "")
                .featured(p.isFeatured())
                .createdAt(p.getCreatedAt().toString())
                .author(p.getAuthorName())
                .build();
    }
}

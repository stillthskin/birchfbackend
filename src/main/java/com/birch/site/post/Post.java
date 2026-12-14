package com.birch.site.post;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** A news item, event or notice shown on the public page. The image lives in {@link PostImage}, so listing posts never loads image bytes. */
@Entity
@Table(name = "posts", schema = "admin")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Post {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PostCategory category;

    /** Only set for events. */
    private LocalDate eventDate;

    /** Shown in the public image carousel. Requires an image. */
    private boolean featured;

    private boolean hasImage;

    private Long authorId;

    @Column(nullable = false)
    private String authorName;

    @Column(nullable = false)
    private LocalDateTime createdAt;
}

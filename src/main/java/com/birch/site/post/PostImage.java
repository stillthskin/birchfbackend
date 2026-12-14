package com.birch.site.post;

import jakarta.persistence.*;
import lombok.*;

/** The image of one post, stored in the database so it survives container redeploys. */
@Entity
@Table(name = "post_images", schema = "admin")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PostImage {

    /** Same as the post's id. */
    @Id
    private Long postId;

    @Column(nullable = false, length = 50)
    private String contentType;

    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] data;
}

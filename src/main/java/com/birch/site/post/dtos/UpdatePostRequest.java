package com.birch.site.post.dtos;

import lombok.Data;

/** PATCH body. Only the fields sent are changed; the frontend currently sends just { featured }. */
@Data
public class UpdatePostRequest {
    private String title;
    private String body;
    private String category;
    private String eventDate;
    private Boolean featured;
}

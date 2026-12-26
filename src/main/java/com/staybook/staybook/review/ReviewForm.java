package com.staybook.staybook.review;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class ReviewForm {
    @NotNull(message = "{review.stars.required}")
    @Min(value = 1, message = "{review.stars.range}")
    @Max(value = 5, message = "{review.stars.range}")
    private Integer stars;

    @Size(max = 1000, message = "{review.comment.size}")
    private String comment;

    public Integer getStars() { return stars; }
    public void setStars(Integer stars) { this.stars = stars; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
}

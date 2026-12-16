package org.example.escapehubbackend.dto;

public class HintRequest {
    private Long userId;
    private String authorName;

    public HintRequest() {}

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) { this.authorName = authorName; }
}

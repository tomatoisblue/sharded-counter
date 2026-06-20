package com.demo.shardedcounter.dto;

public class LikeCountResponse {
    private long postId;
    private long count;
    private long truthCount;
    private boolean matched;

    public long getPostId() { return postId; }
    public void setPostId(long postId) { this.postId = postId; }
    public long getCount() { return count; }
    public void setCount(long count) { this.count = count; }
    public long getTruthCount() { return truthCount; }
    public void setTruthCount(long truthCount) { this.truthCount = truthCount; }
    public boolean isMatched() { return matched; }
    public void setMatched(boolean matched) { this.matched = matched; }
}

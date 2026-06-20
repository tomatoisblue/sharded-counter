package com.demo.shardedcounter.service;

public interface LikeService {
    boolean like(long postId, long userId, long holdMs);
    boolean unlike(long postId, long userId);
    long getCount(long postId);
    long getTruthCount(long postId);
    void reset(long postId);
}

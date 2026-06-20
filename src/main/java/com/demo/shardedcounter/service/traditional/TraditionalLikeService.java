package com.demo.shardedcounter.service.traditional;

import com.demo.shardedcounter.service.LikeService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TraditionalLikeService implements LikeService {

    private final JdbcTemplate jdbc;

    public TraditionalLikeService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public boolean like(long postId, long userId, long holdMs) {
        var inserted = jdbc.query(
                "INSERT INTO post_likes (post_id, user_id, shard_id) VALUES (?, ?, 0) ON CONFLICT (post_id, user_id) DO NOTHING RETURNING 1",
                (rs, rowNum) -> rs.getInt(1),
                postId, userId);

        if (inserted.isEmpty()) {
            return false;
        }

        jdbc.update("INSERT INTO post_like_counts (post_id, count) VALUES (?, 0) ON CONFLICT (post_id) DO NOTHING",
                postId);

        jdbc.update("UPDATE post_like_counts SET count = count + 1 WHERE post_id = ?", postId);

        if (holdMs > 0) {
            sleep(holdMs);
        }

        return true;
    }

    @Override
    @Transactional
    public boolean unlike(long postId, long userId) {
        var deleted = jdbc.query(
                "DELETE FROM post_likes WHERE post_id = ? AND user_id = ? RETURNING 1",
                (rs, rowNum) -> rs.getInt(1),
                postId, userId);

        if (deleted.isEmpty()) {
            return false;
        }

        jdbc.update("UPDATE post_like_counts SET count = count - 1 WHERE post_id = ?", postId);
        return true;
    }

    @Override
    public long getCount(long postId) {
        var counts = jdbc.query(
                "SELECT COALESCE(count, 0) FROM post_like_counts WHERE post_id = ?",
                (rs, rowNum) -> rs.getLong(1),
                postId);
        return counts.isEmpty() ? 0 : counts.get(0);
    }

    @Override
    public long getTruthCount(long postId) {
        var counts = jdbc.query(
                "SELECT COUNT(*) FROM post_likes WHERE post_id = ?",
                (rs, rowNum) -> rs.getLong(1),
                postId);
        return counts.isEmpty() ? 0 : counts.get(0);
    }

    @Override
    public void reset(long postId) {
        jdbc.update("DELETE FROM post_likes WHERE post_id = ?", postId);
        jdbc.update("DELETE FROM post_like_counts WHERE post_id = ?", postId);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

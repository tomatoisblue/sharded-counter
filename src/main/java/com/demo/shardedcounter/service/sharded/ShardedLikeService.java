package com.demo.shardedcounter.service.sharded;

import com.demo.shardedcounter.service.LikeService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.ThreadLocalRandom;

@Service
public class ShardedLikeService implements LikeService {

    private final JdbcTemplate jdbc;
    private final int shardCount;

    public ShardedLikeService(JdbcTemplate jdbc,
                              @Value("${counter.shard-count:64}") int shardCount) {
        this.jdbc = jdbc;
        this.shardCount = shardCount;
    }

    @Override
    @Transactional
    public boolean like(long postId, long userId, long holdMs) {
        int shardId = ThreadLocalRandom.current().nextInt(shardCount);

        var inserted = jdbc.query(
                "INSERT INTO post_likes (post_id, user_id, shard_id) VALUES (?, ?, ?) ON CONFLICT (post_id, user_id) DO NOTHING RETURNING 1",
                (rs, rowNum) -> rs.getInt(1),
                postId, userId, shardId);

        if (inserted.isEmpty()) {
            return false;
        }

        jdbc.update("INSERT INTO post_like_count_shards (post_id, shard_id, count) VALUES (?, ?, 0) ON CONFLICT (post_id, shard_id) DO NOTHING",
                postId, shardId);

        jdbc.update("UPDATE post_like_count_shards SET count = count + 1 WHERE post_id = ? AND shard_id = ?",
                postId, shardId);

        if (holdMs > 0) {
            sleep(holdMs);
        }

        return true;
    }

    @Override
    @Transactional
    public boolean unlike(long postId, long userId) {
        var shardIds = jdbc.query(
                "DELETE FROM post_likes WHERE post_id = ? AND user_id = ? RETURNING shard_id",
                (rs, rowNum) -> rs.getInt("shard_id"),
                postId, userId);

        if (shardIds.isEmpty()) {
            return false;
        }

        int shardId = shardIds.get(0);
        jdbc.update("UPDATE post_like_count_shards SET count = count - 1 WHERE post_id = ? AND shard_id = ?",
                postId, shardId);
        return true;
    }

    @Override
    public long getCount(long postId) {
        var counts = jdbc.query(
                "SELECT COALESCE(SUM(count), 0) FROM post_like_count_shards WHERE post_id = ?",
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
        jdbc.update("DELETE FROM post_like_count_shards WHERE post_id = ?", postId);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

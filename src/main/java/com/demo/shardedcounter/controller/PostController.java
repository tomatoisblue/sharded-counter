package com.demo.shardedcounter.controller;

import com.demo.shardedcounter.dto.PostRequest;
import com.demo.shardedcounter.dto.PostResponse;
import com.demo.shardedcounter.service.LikeService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.web.bind.annotation.*;

import java.sql.Statement;
import java.util.List;

@RestController
@RequestMapping("/api/posts")
public class PostController {

    private final JdbcTemplate jdbc;
    private final LikeService likeService;

    public PostController(JdbcTemplate jdbc, LikeService likeService) {
        this.jdbc = jdbc;
        this.likeService = likeService;
    }

    @PostMapping
    public PostResponse create(@RequestBody PostRequest request) {
        var keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            var ps = con.prepareStatement(
                    "INSERT INTO posts (content) VALUES (?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, request.getContent());
            return ps;
        }, keyHolder);

        long id = keyHolder.getKey().longValue();
        return buildResponse(id, request.getContent(), null);
    }

    @GetMapping
    public List<PostResponse> list() {
        return jdbc.query(
                "SELECT id, content, created_at FROM posts ORDER BY id DESC",
                (rs, rowNum) -> buildResponse(
                        rs.getLong("id"),
                        rs.getString("content"),
                        rs.getTimestamp("created_at").toLocalDateTime()));
    }

    @GetMapping("/{id}")
    public PostResponse get(@PathVariable long id) {
        var posts = jdbc.query(
                "SELECT id, content, created_at FROM posts WHERE id = ?",
                (rs, rowNum) -> buildResponse(
                        rs.getLong("id"),
                        rs.getString("content"),
                        rs.getTimestamp("created_at").toLocalDateTime()),
                id);
        return posts.isEmpty() ? null : posts.get(0);
    }

    private PostResponse buildResponse(long id, String content, java.time.LocalDateTime createdAt) {
        var res = new PostResponse();
        res.setId(id);
        res.setContent(content);
        res.setCreatedAt(createdAt);
        res.setLikeCount(likeService.getCount(id));
        return res;
    }
}

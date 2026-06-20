package com.demo.shardedcounter.controller;

import com.demo.shardedcounter.dto.LikeCountResponse;
import com.demo.shardedcounter.service.LikeService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/posts/{postId}")
public class LikeController {

    private final LikeService likeService;

    public LikeController(LikeService likeService) {
        this.likeService = likeService;
    }

    @PostMapping("/like")
    public Map<String, Object> like(
            @PathVariable long postId,
            @RequestParam long userId,
            @RequestParam(defaultValue = "0") long holdMs) {
        boolean liked = likeService.like(postId, userId, holdMs);
        return Map.of("postId", postId, "userId", userId, "liked", liked);
    }

    @DeleteMapping("/like")
    public Map<String, Object> unlike(
            @PathVariable long postId,
            @RequestParam long userId) {
        boolean unliked = likeService.unlike(postId, userId);
        return Map.of("postId", postId, "userId", userId, "unliked", unliked);
    }

    @GetMapping("/likes/count")
    public LikeCountResponse count(@PathVariable long postId) {
        long shardCount = likeService.getCount(postId);
        long truthCount = likeService.getTruthCount(postId);
        var resp = new LikeCountResponse();
        resp.setPostId(postId);
        resp.setCount(shardCount);
        resp.setTruthCount(truthCount);
        resp.setMatched(shardCount == truthCount);
        return resp;
    }

    @PostMapping("/likes/reset")
    public Map<String, Object> reset(@PathVariable long postId) {
        likeService.reset(postId);
        return Map.of("postId", postId, "reset", true);
    }
}

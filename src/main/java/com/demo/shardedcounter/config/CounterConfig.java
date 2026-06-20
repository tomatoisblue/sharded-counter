package com.demo.shardedcounter.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.demo.shardedcounter.service.LikeService;
import com.demo.shardedcounter.service.sharded.ShardedLikeService;
import com.demo.shardedcounter.service.traditional.TraditionalLikeService;

import java.util.concurrent.atomic.AtomicReference;

@Configuration
public class CounterConfig {

    public enum CounterMode {
        SHARDED, TRADITIONAL
    }

    @Bean
    public AtomicReference<CounterMode> counterMode(
            @Value("${counter.mode:sharded}") String mode) {
        return new AtomicReference<>(CounterMode.valueOf(mode.toUpperCase()));
    }

    @Bean
    public LikeService likeService(
            ShardedLikeService shardedLikeService,
            TraditionalLikeService traditionalLikeService,
            AtomicReference<CounterMode> counterMode) {
        return new LikeService() {
            @Override
            public boolean like(long postId, long userId, long holdMs) {
                return delegate().like(postId, userId, holdMs);
            }

            @Override
            public boolean unlike(long postId, long userId) {
                return delegate().unlike(postId, userId);
            }

            @Override
            public long getCount(long postId) {
                return delegate().getCount(postId);
            }

            @Override
            public long getTruthCount(long postId) {
                return delegate().getTruthCount(postId);
            }

            @Override
            public void reset(long postId) {
                delegate().reset(postId);
            }

            private LikeService delegate() {
                return counterMode.get() == CounterMode.SHARDED
                        ? shardedLikeService : traditionalLikeService;
            }
        };
    }
}

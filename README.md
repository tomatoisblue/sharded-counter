# Sharded Counter Demo

A Spring Boot demo comparing **traditional single-row counters** vs **sharded counters** under high-concurrency load — using a social media post-likes scenario.

## Concept

When thousands of users like the same post simultaneously, a traditional counter (`UPDATE posts SET likes = likes + 1 WHERE id = ?`) creates a **hotspot** — all writes serialize on a single row lock.

A **sharded counter** splits the counter into N shards, each stored as a separate row. Writes pick a random shard, eliminating contention. Reads sum all shards.

```
Traditional:                    Sharded (64 shards):
+------------------+             +-----------------------------+
| post_like_counts |             | post_like_count_shards      |
| pk: post_id      |             | pk: (post_id, shard_id)     |
| count = 1000     | <-- ALL     | shard 0: 15   shard 1: 18  |
|                  |     writes  | shard 2: 16   ...          |
|                  |     hit     | shard 63: 14                |
|                  |     this    | total = SUM = 1000          |
+------------------+     one row +-----------------------------+
```

## Architecture

```
                   k6 Load Test
  Triggered from UI -> runs via Docker socket
  200 VUs (Virtual Users = concurrent connections), configurable iterations/holdMs
                         |
         POST /api/posts/{id}/like
                         |
              Spring Boot (Java 21)
                         |
  POST /api/posts              - create post
  GET  /api/posts              - list posts
  POST /api/posts/{id}/like    - like (one/user)
  GET  /api/posts/{id}/likes/count - verify correctness
  POST /api/posts/{id}/stress-test - run k6
  PUT  /api/config/mode        - toggle sharded/traditional
                         |
  LikeService interface
   +- TraditionalLikeService (single-row UPDATE)
   +- ShardedLikeService     (64-shard UPDATE)
                         |
  post_likes (PK: post_id, user_id)
    -> source of truth, one-like-per-user
                         |
              PostgreSQL 16 (Docker)
  posts, post_likes, post_like_counts,
  post_like_count_shards
```

## Quick Start

```bash
git clone https://github.com/tomatoisblue/sharded-counter.git
cd sharded-counter
docker compose up -d
```

Open **http://localhost:8080** in your browser.

## How It Works

### Like Flow (both modes)

```
1. INSERT INTO post_likes (post_id, user_id, shard_id)
   ON CONFLICT DO NOTHING  -> enforces one-like-per-user

2. If inserted:
   a. Ensure counter row exists
   b. UPDATE counter (traditional: 1 row, sharded: random shard)
   c. Sleep holdMs (simulates lock contention)
```

### holdMs Parameter

Local PostgreSQL is too fast to show hotspot contention. The `holdMs` parameter sleeps inside the transaction while holding the row lock, making contention visible.

- `holdMs=0` — raw DB speed (may not show difference locally)
- `holdMs=20` — each write holds the lock for 20ms, hotspot becomes visible

### Runtime Mode Toggle

Switch between sharded and traditional at runtime — no restart needed:

```bash
curl -X PUT "http://localhost:8080/api/config/mode?mode=sharded"
curl -X PUT "http://localhost:8080/api/config/mode?mode=traditional"
```

The UI has a mode selector that does this automatically.

## Load Testing

### From the UI

Each post has a **k6 Test** button. Configure iterations and holdMs in the top card, then click the button. Results show checks pass rate, fail rate, throughput (req/s), average/p95 duration, and completed iterations.

### From the CLI

```bash
# Create a test post
curl -X POST http://localhost:8080/api/posts \
  -H "Content-Type: application/json" \
  -d '{"content":"Test post"}'

# Traditional mode test
curl -X PUT "http://localhost:8080/api/config/mode?mode=traditional"
curl -X POST http://localhost:8080/api/posts/1/likes/reset
curl -X POST "http://localhost:8080/api/posts/1/stress-test?iterations=10000&holdMs=20"

# Sharded mode test
curl -X PUT "http://localhost:8080/api/config/mode?mode=sharded"
curl -X POST http://localhost:8080/api/posts/1/likes/reset
curl -X POST "http://localhost:8080/api/posts/1/stress-test?iterations=10000&holdMs=20"

# Verify correctness
curl http://localhost:8080/api/posts/1/likes/count
# -> {"shardedCount":10000, "truthCount":10000, "matched":true}
```

### Using k6 directly

```bash
docker compose run --rm \
  -e BASE_URL=http://app:8080 \
  -e POST_ID=1 \
  -e HOLD_MS=20 \
  -e ITERATIONS=10000 \
  k6 run /scripts/load-test.js
```

## Demo Results (local, holdMs=20, 200 iterations)

| Metric | Traditional | Sharded (64) |
|--------|-------------|--------------|
| Fail rate | 38% | 0% |
| Throughput | 66 req/s | 653 req/s |
| Avg latency | 1.82s | 99.8ms |
| P95 latency | 2.94s | 161ms |

The traditional counter serializes all writes on a single row — throughput is bounded by `1000ms / holdMs`. The sharded counter distributes writes across 64 rows, achieving ~10x throughput with zero failures.

## API Reference

| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/api/posts` | Create post |
| `GET` | `/api/posts` | List all posts |
| `GET` | `/api/posts/{id}` | Get post with like count |
| `POST` | `/api/posts/{id}/like?userId=&holdMs=` | Like a post |
| `DELETE` | `/api/posts/{id}/like?userId=` | Unlike a post |
| `GET` | `/api/posts/{id}/likes/count` | Shard SUM + truth COUNT + matched flag |
| `POST` | `/api/posts/{id}/likes/reset` | Clear all likes for post |
| `POST` | `/api/posts/{id}/stress-test?iterations=&holdMs=` | Run k6 load test |
| `GET` | `/api/config/mode` | Current counter mode |
| `PUT` | `/api/config/mode?mode=sharded|traditional` | Switch mode at runtime |

## Project Structure

```
sharded-counter/
  docker-compose.yml          PostgreSQL + app + k6
  Dockerfile                  Multi-stage build (Maven + Docker CLI)
  pom.xml                     Spring Boot 3.3, JdbcTemplate, PostgreSQL
  k6/load-test.js             k6 script (configurable VUs/iterations)
  src/main/
    java/com/demo/shardedcounter/
      ShardedCounterApplication.java
      config/CounterConfig.java          Mode toggle + factory
      controller/
        PostController.java              Post CRUD
        LikeController.java              Like/unlike/count/reset
        ConfigController.java            Mode switch
        StressTestController.java        k6 trigger from backend
      service/
        LikeService.java                 Interface
        traditional/TraditionalLikeService.java
        sharded/ShardedLikeService.java
      model/Post.java
      dto/ (PostRequest, PostResponse, LikeCountResponse)
    resources/
      application.yml
      schema.sql
      static/index.html                  SPA UI (vanilla JS)
```

## Tech Stack

- **Java 21** + Spring Boot 3.3
- **JdbcTemplate** (raw SQL for full control over ON CONFLICT, RETURNING)
- **PostgreSQL 16** (Docker)
- **k6** (load testing via Docker-in-Docker)
- **Vanilla JS** SPA (no frontend framework)

## Design Decisions

- **JdbcTemplate over JPA** — full control over PostgreSQL-specific SQL (`ON CONFLICT DO NOTHING`, `RETURNING`)
- **64 shards** — balances contention reduction vs. read aggregation cost
- **Random shard selection** — since one-like-per-user is enforced separately, random distribution is sufficient
- **`@Transactional` on like/unlike** — ensures `post_likes` insert and counter update are atomic
- **Runtime mode toggle** — no restart between test runs, enables side-by-side comparison

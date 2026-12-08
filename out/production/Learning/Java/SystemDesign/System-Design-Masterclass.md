# System Design Masterclass

An interview-grade framework applied to ten classic systems. Each topic follows the same structure so you can reuse the approach under pressure.

## The Framework

| Step | What to produce | Typical time (45 min interview) |
|------|-----------------|---------------------------------|
| 1. Requirements | Functional scope, non-functional targets (latency, availability, consistency) | 5 min |
| 2. Estimation | QPS, storage, bandwidth, memory via back-of-envelope math | 5 min |
| 3. API | Endpoints or RPCs with request and response shapes | 5 min |
| 4. Data model | Entities, keys, storage choice, indexes | 5 min |
| 5. High-level architecture | Components and data flow (Mermaid) | 10 min |
| 6. Deep dive | The hardest 1-2 subsystems, with algorithms | 10 min |
| 7. Scaling | Sharding, caching, replication, multi-region | 5 min |
| 8. Failure modes | What breaks and how the system degrades | 3 min |
| 9. Trade-offs | Explicit alternatives and why you chose one | 2 min |

**Estimation cheat sheet**

- 1 day ≈ 86,400 s ≈ 10^5 s. A QPS of 1,000/day equals ~0.01 QPS.
- Average QPS = DAU × actions/day ÷ 86,400. Peak ≈ 2–3× average.
- 1 KB × 10^9 = 1 TB. Storage per year = daily writes × 365 × record size × replication factor.
- Latency reference: memory 100 ns, SSD random read 100 µs, same-DC round trip 0.5 ms, cross-region 100 ms.

---

## Table of Contents

1. [URL Shortener](#1-url-shortener)
2. [WhatsApp (Chat)](#2-whatsapp-chat)
3. [Uber (Ride Matching)](#3-uber-ride-matching)
4. [Netflix (Streaming)](#4-netflix-streaming)
5. [YouTube (Upload and Transcoding)](#5-youtube-upload-and-transcoding)
6. [Payment System](#6-payment-system)
7. [Inventory System](#7-inventory-system)
8. [Kafka Design](#8-kafka-design)
9. [Search Engine](#9-search-engine)
10. [Rate Limiter](#10-rate-limiter)
11. [Distributed Cache](#11-distributed-cache)

Code: `examples/ConsistentHashing.java`, `examples/TokenBucketRateLimiter.java`, `examples/LruCache.java`.

---

## 1. URL Shortener

### 1.1 Requirements

- **Functional:** create a short URL from a long URL; redirect a short URL; optional custom alias and expiry; click analytics.
- **Non-functional:** redirect latency p99 < 50 ms; 99.99% availability for redirects; short codes never collide; reads dominate (100:1).

### 1.2 Estimation

- 100M new URLs/month → ~40 writes/s average, ~100 writes/s peak.
- Reads: 10B redirects/month → ~4,000 reads/s average, ~12,000 peak.
- Record ≈ 500 bytes. 100M × 12 months × 5 years = 6B records → ~3 TB before replication.
- Short code of 7 Base62 characters gives 62^7 ≈ 3.5 × 10^12 codes, which is enough.

### 1.3 API

```http
POST /api/v1/urls        { "longUrl": "...", "alias": "optional", "expiresAt": "optional" }
  -> 201 { "shortUrl": "https://sho.rt/3xK9bQ" }

GET  /{code}
  -> 301 Location: <longUrl>        (or 302 if analytics per click are needed)
```

Use **302** when you want every click counted, and **301** when browsers may cache the redirect and reduce load.

### 1.4 Data Model

| Table | Key | Columns |
|-------|-----|---------|
| `url_mapping` | `code` (PK) | `long_url`, `user_id`, `created_at`, `expires_at` |
| `user_url_index` | (`user_id`, `created_at`) | `code` |
| `click_event` (stream) | `code`, `ts` | `ip_hash`, `user_agent`, `referrer` |

Store `url_mapping` in a key-value store (DynamoDB or Cassandra) sharded by `code`, since access is a single-key lookup.

### 1.5 Code Generation

Options:

| Approach | Pros | Cons |
|----------|------|------|
| Hash the long URL (MD5, take 43 bits, Base62) | Idempotent for same URL | Collisions need retry handling |
| Counter from a ticket server, Base62 encoded | No collisions, short codes | Counter is a bottleneck without batching |
| Pre-generated key service (KGS) | Fast, no collisions | Extra service and key reservation |

Recommended: a KGS that pre-generates random 7-character codes into two tables (`unused`, `used`). Each app server reserves a batch of 1,000 keys in memory, so the KGS is not on the hot path.

### 1.6 High-Level Architecture

```mermaid
flowchart LR
    C[Client] --> LB[Load Balancer]
    LB --> API[Shortener Service]
    API --> CACHE[(Redis cache)]
    API --> DB[(KV store: url_mapping)]
    API --> KGS[Key Generation Service]
    API -. async .-> K[[Kafka: click-events]]
    K --> AN[Analytics Consumer]
    AN --> OLAP[(ClickHouse / BigQuery)]
```

### 1.7 Sequence: Redirect

```mermaid
sequenceDiagram
    participant U as User
    participant S as Shortener
    participant R as Redis
    participant D as KV Store
    U->>S: GET /3xK9bQ
    S->>R: GET 3xK9bQ
    alt cache hit
        R-->>S: longUrl
    else miss
        S->>D: get(code)
        D-->>S: longUrl
        S->>R: SET code longUrl TTL
    end
    S-->>U: 302 Location longUrl
```

### 1.8 Deep Dive: Caching

Access follows a power law: about 20% of URLs get 80% of traffic. A Redis cluster with an LRU policy sized at 20% of daily URLs (~20 GB) can achieve a hit ratio above 90%.

### 1.9 Scaling

- Shard the KV store by hash of `code`. Each shard handles an even share of keys.
- Read replicas per shard absorb redirect spikes. Multi-region deployment serves redirects locally, with asynchronous replication of mappings.

### 1.10 Failure Modes

| Failure | Impact | Mitigation |
|---------|--------|------------|
| Cache down | Higher DB load | Cache-aside fallback, DB read replicas, rate limits |
| KGS down | No new codes | Each server holds a reserved batch; KGS is replicated |
| Replication lag | Newly created URL returns 404 briefly | Read-your-writes via primary for fresh codes, or retry |
| Malicious URLs | Phishing | Async safety scanning, blocklist check on create |

### 1.11 Trade-offs

- 301 vs 302: caching at the browser versus analytics accuracy.
- Random codes vs sequential: unguessable codes versus simpler generation.

### 1.12 Production Case Study Notes

- Bitly and TinyURL publish redirect-heavy workloads with aggressive caching at the edge.
- Keep the create path and redirect path on separate scaling axes.

### 1.13 Interview Questions

1. How do you guarantee unique short codes across many servers? *Answer:* KGS with reserved batches, or a range-based counter per server.
2. Why 7 characters? *Answer:* 62^7 ≈ 3.5 × 10^12 codes covers five years at 100M/month with room to spare.
3. 301 or 302 and why? *Answer:* 302 counts every click; 301 reduces load but loses analytics.
4. How do you handle custom aliases? *Answer:* Check uniqueness atomically with a conditional write (`PutItem` with `attribute_not_exists`).
5. How do you expire URLs? *Answer:* Store `expires_at` and use TTL on the KV store, plus a lazy check on read.
6. What if the cache is cold after a restart? *Answer:* Warm from the most recent hot keys, and rate-limit the DB fallback.
7. How do you prevent abuse? *Answer:* Rate limit creates per user and IP, check domains against a blocklist.
8. How would you add analytics without slowing redirects? *Answer:* Publish click events asynchronously to Kafka, consumed into an OLAP store.
9. How do you scale to 10× traffic? *Answer:* More cache capacity, sharding the KV store, and regional redirect edges.

---

## 2. WhatsApp (Chat)

### 2.1 Requirements

- **Functional:** one-to-one and group chat (up to 256 members); delivery receipts (sent, delivered, read); online presence; message history sync across devices; media attachments.
- **Non-functional:** p99 delivery < 300 ms when online; no message loss; end-to-end encryption (E2EE); 2B users, 100B messages/day.

### 2.2 Estimation

- 100B messages/day ÷ 10^5 s ≈ 1M messages/s average, 3M/s peak.
- Average message 100 bytes of text; plus metadata ~200 bytes → ~20 TB/day before media.
- Concurrent connections: 500M online × 1 WebSocket each. A server holds ~100K connections → ~5,000 chat servers.

### 2.3 API

Clients use a persistent connection (WebSocket or MQTT) for real-time traffic and REST for bulk sync.

```text
WS  send:    { "type":"msg", "clientMsgId":"uuid", "to":"chatId", "body":"<ciphertext>" }
WS  ack:     { "type":"ack", "clientMsgId":"uuid", "serverId":"..." }
WS  receipt: { "type":"receipt", "msgId":"...", "status":"DELIVERED|READ" }
REST GET /sync?cursor=<lastSeq>   -> messages after cursor
```

### 2.4 Data Model

| Store | Key | Purpose |
|-------|-----|---------|
| `messages` (Cassandra) | partition: `chatId`, clustering: `seq` desc | Chat history |
| `user_inbox` | partition: `userId`, clustering: `seq` | Per-device pending queue |
| `sessions` (Redis) | `userId -> serverId` | Routing presence |
| `chat_members` | `chatId` -> member list | Group fan-out |

`seq` is a per-chat monotonically increasing sequence number, assigned by the chat service. Ordering is per chat, not global.

### 2.5 High-Level Architecture

```mermaid
flowchart LR
    A[Sender] -- WS --> CS1[Chat Server A]
    CS1 --> MS[Message Service]
    MS --> DB[(Cassandra: messages)]
    MS --> INBOX[(Inbox queues)]
    MS --> RT[(Redis: presence to server map)]
    RT --> CS2[Chat Server B]
    CS2 -- WS --> B[Recipient]
    MS -. offline .-> PUSH[Push Notification Service]
```

### 2.6 Sequence: One-to-One Message

```mermaid
sequenceDiagram
    participant S as Sender
    participant CA as Server A
    participant MS as Message Service
    participant DB as Cassandra
    participant RT as Presence (Redis)
    participant CB as Server B
    participant R as Recipient
    S->>CA: msg (clientMsgId)
    CA->>MS: store(msg)
    MS->>DB: write (chatId, seq)
    DB-->>MS: ok
    MS-->>CA: serverId, seq
    CA-->>S: ack (SENT)
    MS->>RT: lookup(recipient)
    RT-->>MS: Server B
    MS->>CB: deliver(msg)
    CB->>R: push over WS
    R-->>CB: delivered receipt
    CB-->>S: DELIVERED
```

### 2.7 Deep Dive: Reliability and Ordering

- **Exactly-once effect:** the client generates `clientMsgId`. The server deduplicates on `(sender, clientMsgId)`. Retries are safe.
- **Ordering:** `seq` per chat, assigned on write. Clients display by `seq`, and gaps trigger a sync.
- **Offline delivery:** if the recipient has no session, the message stays in the inbox. On reconnect, the client pulls `/sync` from its cursor. A push notification is sent with no content, since payloads are E2EE.
- **Group fan-out:** write once to the chat log, then fan out to member inboxes asynchronously. Large groups use a pull model to avoid write amplification.

### 2.8 Deep Dive: End-to-End Encryption

The Signal protocol derives per-message keys with a ratchet. The server only relays ciphertext and never holds keys. Key directories store public identity and prekeys.

### 2.9 Scaling

- Chat servers are stateful (connections), so route by user with consistent hashing and keep the session map in Redis.
- Cassandra partitions by `chatId`, so hot groups need bucketing (for example, `chatId + day`).
- Media goes to object storage with pre-signed URLs and a CDN. Only metadata passes through chat.

### 2.10 Failure Modes

| Failure | Mitigation |
|---------|------------|
| Chat server crash | Clients reconnect to another server and sync from cursor |
| Stale presence | TTL on session entries; heartbeats |
| Duplicate send after timeout | `clientMsgId` dedupe |
| Regional outage | Multi-region storage with cross-region replication; clients fail over |

### 2.11 Trade-offs

- Push versus pull for delivery: push is low latency; pull is resilient and simpler at scale.
- Server-side history versus E2EE: E2EE limits server features like search.

### 2.12 Production Case Study Notes

- WhatsApp uses Erlang for connection handling and a custom message store, with aggressive per-device delivery queues.
- Multi-device support required per-device keys and fan-out of sender's messages to all devices.

### 2.13 Interview Questions

1. How do you ensure messages are not lost? *Answer:* Persist before acking; the client retries until it receives an ack; delivery queues survive restarts.
2. How do you order messages? *Answer:* Per-chat sequence numbers assigned at write time.
3. How do you find the recipient's server? *Answer:* A presence map in Redis updated on connect and disconnect with TTL.
4. How do you handle group messages to 256 members? *Answer:* Write once to the chat log and fan out asynchronously to inboxes.
5. What happens if the recipient is offline for a week? *Answer:* Messages stay in the inbox with a retention policy; push notifies on reconnect.
6. How do read receipts scale? *Answer:* Batch and coalesce receipts; send only the latest read seq per chat.
7. How does E2EE affect the server? *Answer:* It only stores and routes ciphertext; search and server-side features are limited.
8. How do you handle multi-device sync? *Answer:* Each device has its own cursor and inbox; the sender fans out to every device.
9. Why WebSocket over HTTP polling? *Answer:* Persistent, bidirectional, lower overhead per message.

---

## 3. Uber (Ride Matching)

### 3.1 Requirements

- **Functional:** riders request rides; the system matches a nearby available driver; drivers send location updates; trip lifecycle and fare calculation.
- **Non-functional:** match within 5 s; location updates every 4 s; 99.9% availability; eventual consistency acceptable for driver locations.

### 3.2 Estimation

- 5M drivers online, one location update every 4 s → ~1.25M updates/s.
- Ride requests: 20M rides/day → ~230 requests/s average, ~1,000 peak.
- Location record ~50 bytes → driver position store is small (5M × 50 B = 250 MB); the write rate is the challenge.

### 3.3 API

```text
POST /v1/drivers/{id}/location    { "lat":..., "lng":..., "ts":... }     (every 4 s)
POST /v1/rides                    { "pickup":{lat,lng}, "dropoff":{...} }
GET  /v1/rides/{id}               -> status, driver, eta
POST /v1/rides/{id}/accept        (driver)
```

### 3.4 Data Model

- **Driver location (in-memory, Redis or custom):** `driverId -> (lat, lng, status, ts)`.
- **Geo index:** cell id -> set of driverIds (see 3.6).
- **Trips (SQL or Cassandra):** `tripId`, `riderId`, `driverId`, `state`, `fare`, timestamps.

### 3.5 High-Level Architecture

```mermaid
flowchart LR
    D[Driver App] -->|location every 4s| LS[Location Service]
    LS --> GI[(Geo Index: geohash cells)]
    R[Rider App] --> RS[Ride Service]
    RS --> MM[Matching Service]
    MM --> GI
    MM --> DS[Driver State]
    MM --> TS[(Trip Store)]
    MM -->|offer| D
    RS --> PS[Pricing Service]
    TS --> K[[Kafka: trip-events]]
```

### 3.6 Deep Dive: Geo Index

**Geohash** encodes lat/lng into a string where shared prefixes mean proximity. Precision 6 cells are about 1.2 km × 0.6 km. To find drivers near a point, query the cell and its 8 neighbors.

**Quadtree** recursively splits space until each leaf holds at most N drivers. It adapts to density (dense Manhattan vs sparse rural). Updating a moving driver requires removing and reinserting, so it suits read-heavy indexes with rebuild cycles.

| Index | Pros | Cons |
|-------|------|------|
| Geohash + Redis sets | Simple, fast key lookups, easy sharding | Fixed grid; edge cases at cell boundaries |
| Quadtree / S2 / H3 | Adapts to density; hierarchical | More complex; rebalancing |

Uber uses H3 (hexagonal grid) for pricing and supply zones.

```text
Matching: cells = geohash(pickup, precision=6) + 8 neighbors
          candidates = union(SMEMBERS cell:*)  filtered by status=AVAILABLE
          rank by ETA (road distance), take top K, offer sequentially with timeout
```

### 3.7 Deep Dive: Matching Flow

```mermaid
sequenceDiagram
    participant R as Rider
    participant RS as Ride Service
    participant MM as Matching
    participant GI as Geo Index
    participant D1 as Driver 1
    participant D2 as Driver 2
    R->>RS: request ride
    RS->>MM: match(pickup)
    MM->>GI: nearby(pickup, 6 cells)
    GI-->>MM: candidates
    MM->>D1: offer (timeout 10s)
    D1-->>MM: decline / timeout
    MM->>D2: offer
    D2-->>MM: accept
    MM->>RS: matched(D2)
    RS-->>R: driver assigned, eta
```

Offers must be atomic. Use a conditional update so a driver is assigned to one ride only (`status: AVAILABLE -> OFFERED` with a version check).

### 3.8 Scaling

- Partition the geo index by region (city or H3 coarse cell). Each city is a shard.
- Location ingest is high throughput: batch updates, and let the latest location overwrite older ones (last-write-wins by timestamp).
- Trip writes are low volume and need strong consistency, so keep them in a relational or Cassandra store with per-trip partitioning.

### 3.9 Failure Modes

| Failure | Mitigation |
|---------|------------|
| Location service lag | Stale positions get lower ranking; drop updates older than N seconds |
| Driver app drops offline | Heartbeat TTL removes driver from index |
| Double assignment | Conditional state transition on the driver record |
| Matching stalls | Timeouts, expand search radius, and fall back to queue |

### 3.10 Trade-offs

- Greedy nearest versus global optimization: greedy is fast; batch matching every few seconds improves overall efficiency.
- Redis (fast, in-memory) versus durable store for locations: locations are ephemeral, so memory is acceptable.

### 3.11 Production Case Study Notes

- Uber's DISCO matching system and H3 index for supply and demand.
- Surge pricing uses the same geo cells, comparing demand and supply per cell.

### 3.12 Interview Questions

1. How do you find nearby drivers quickly? *Answer:* A geo index (geohash or quadtree or H3) with neighbor cell queries.
2. Geohash versus quadtree? *Answer:* Geohash is a fixed grid, simple to shard; quadtree adapts to density.
3. How do you handle drivers on a cell boundary? *Answer:* Query the neighboring cells as well.
4. How do you avoid assigning one driver to two riders? *Answer:* Atomic compare-and-set on driver state with a short offer lease.
5. What is the update rate and how do you handle it? *Answer:* About 1.25M/s; use memory-first stores, batching, and drop stale updates.
6. How do you rank candidates? *Answer:* Road ETA, driver rating, and acceptance likelihood, not just straight-line distance.
7. What if no driver accepts? *Answer:* Expand radius, widen time window, and inform the rider.
8. How do you store trips reliably? *Answer:* Strongly consistent store with state machine events published to Kafka.
9. How do you scale across cities? *Answer:* Partition by city or coarse H3 cell.

---

## 4. Netflix (Streaming)

### 4.1 Requirements

- **Functional:** browse catalog; play a title with adaptive bitrate; resume playback; profiles and recommendations.
- **Non-functional:** startup time < 2 s; rebuffer ratio < 0.5%; 99.99% playback availability; global scale.

### 4.2 Estimation

- 250M subscribers, 2 hours/day average → 500M hours/day.
- Average bitrate ~3 Mbps → 500M h × 3 Mbps × 3,600 s ≈ 5.4 × 10^15 bits/day ≈ 6.75 × 10^14 bytes ≈ 675 TB/day total delivery.
- Peak concurrent streams: ~25% of daily viewers during evening peak → tens of millions of concurrent streams.
- Content is encoded into many renditions (~1 GB per hour across bitrates, or more). Storage is in the exabyte range.

### 4.3 API

```text
GET  /catalog/titles?profile=...         -> titles and artwork
POST /playback/session  { titleId }      -> manifest URL (signed), license
GET  /manifest/{sessionId}.mpd           -> DASH/HLS manifest listing renditions
POST /progress { titleId, positionSec }  -> resume point
```

### 4.4 Data Model

- **Catalog:** titles, seasons, episodes, metadata. Store in Cassandra or a document DB, with heavy caching.
- **Playback progress:** `(profileId, titleId) -> positionSec, ts`. Key-value store with high write volume.
- **Asset map:** `titleId -> renditions, CDN paths`.

### 4.5 High-Level Architecture

```mermaid
flowchart LR
    subgraph Control Plane - AWS
      API[API Gateway] --> CAT[Catalog Service]
      API --> PB[Playback Service]
      PB --> LIC[License Service]
      PB --> PROG[(Progress Store)]
      CAT --> REC[Recommendation Service]
    end
    subgraph Data Plane
      OC[Open Connect Appliances at ISP edge]
      CDN[Regional CDN fallback]
    end
    PB -->|signed manifest| C[Client App]
    C -->|segments| OC
    OC -. miss .-> CDN
    S3[(S3 origin: encoded assets)] --> OC
```

### 4.6 Sequence: Start Playback

```mermaid
sequenceDiagram
    participant C as Client
    participant PB as Playback Service
    participant LIC as License Service
    participant OC as Open Connect Appliance
    C->>PB: start(titleId)
    PB->>PB: choose nearby OCA, validate entitlement
    PB-->>C: manifest URL (signed), license URL
    C->>LIC: request DRM license
    LIC-->>C: key
    C->>OC: GET manifest
    OC-->>C: manifest
    loop adaptive bitrate
        C->>OC: GET segment (rendition chosen by bandwidth)
        OC-->>C: video segment
    end
```

### 4.7 Deep Dive: Open Connect CDN

- Netflix places **Open Connect Appliances (OCAs)** inside ISP networks and internet exchanges, so popular content is served close to viewers.
- Content is pre-positioned during off-peak hours based on predicted popularity. The control plane decides what to fill each appliance with.
- Cache misses fall back to a regional tier, and then to S3 origin.
- ISPs benefit from less transit traffic, so the arrangement is cost-effective for both sides.

### 4.8 Deep Dive: Adaptive Bitrate Streaming

- Each title is encoded into multiple renditions (for example, 235 kbps to 15 Mbps, plus HDR variants) split into 2–10 second segments.
- The client measures throughput and buffer level, then selects the next segment's rendition. This avoids rebuffering while maximizing quality.
- Per-title encoding optimizes the bitrate ladder for each title's complexity, reducing bandwidth for simple content.

### 4.9 Scaling

- Playback control plane is stateless and autoscaled on AWS.
- Progress writes are batched on the client (every 30 seconds) to reduce load.
- Catalog is pre-rendered and cached at the edge.

### 4.10 Failure Modes

| Failure | Mitigation |
|---------|------------|
| OCA failure | Client switches to alternate OCA or regional CDN |
| Control plane outage | Clients keep playing with cached manifests where possible |
| Rebuffering under poor network | Lower renditions quickly; buffer tuning |
| Region failure | Multi-region control plane with traffic steering |

### 4.11 Trade-offs

- Pre-positioning versus on-demand caching: pre-positioning gives higher hit ratio for predictable popularity, but needs prediction.
- Per-title encoding costs more compute but saves bandwidth.

### 4.12 Production Case Study Notes

- Netflix's Open Connect design and their chaos engineering practice (Chaos Monkey) apply directly to control plane resilience.
- Netflix moved from its own data centers to AWS for control plane and kept Open Connect for delivery.

### 4.13 Interview Questions

1. How does adaptive bitrate work? *Answer:* The client selects segment renditions based on measured throughput and buffer level.
2. Why put caches inside ISPs? *Answer:* Shorter path, lower latency, less transit cost, and better rebuffer rates.
3. How do you decide what to pre-position? *Answer:* Predicted popularity per region, refreshed on a schedule.
4. What happens during a cache miss? *Answer:* Fall back to a regional tier, then the origin in S3.
5. How do you protect content? *Answer:* Signed URLs with short expiry, DRM licenses, and entitlement checks in the playback service.
6. How do you handle resume across devices? *Answer:* A progress store keyed by profile and title with last-write-wins.
7. How do you reduce bandwidth? *Answer:* Per-title encoding, codecs like AV1 or HEVC, and efficient segment sizes.
8. What is the startup time budget and how do you meet it? *Answer:* Small first segments, pre-fetched manifests, and a nearby OCA.
9. How do you keep the control plane available? *Answer:* Stateless services, multi-region deployment, and graceful degradation.

---

## 5. YouTube (Upload and Transcoding)

### 5.1 Requirements

- **Functional:** upload large videos (up to 256 GB); transcode into multiple resolutions and codecs; playback; search and recommendations (overview); view counts.
- **Non-functional:** uploads resumable; processing within minutes to hours; playback startup < 2 s; 99.9% availability for playback.

### 5.2 Estimation

- 500 hours of video uploaded per minute → 720,000 hours/day.
- Raw size at ~10 GB/hour (4K source) → 7.2 PB/day raw upload.
- Transcoded renditions roughly 5–8× raw bitrate in total across ladder, so storage grows fast; use cold tiers for rarely watched renditions.
- Views: 2B logged-in users/month → ~1B hours watched/day, requiring a large CDN.

### 5.3 API

```text
POST /v1/uploads           -> { uploadId, uploadUrl (resumable, signed) }
PUT  {uploadUrl}           (chunked, resumable with Content-Range)
POST /v1/videos            { uploadId, title, visibility }
GET  /v1/videos/{id}       -> status, manifestUrl when READY
GET  /v1/videos/{id}/manifest.m3u8
```

### 5.4 Data Model

| Store | Key | Notes |
|-------|-----|-------|
| `videos` (Bigtable / Spanner) | `videoId` | metadata, status, owner |
| `renditions` | (`videoId`, `resolution`, `codec`) | object path, size, bitrate |
| `jobs` | `jobId` | transcoding state, retries |
| Object storage | `raw/{videoId}`, `enc/{videoId}/{rendition}` | blobs |

### 5.5 High-Level Architecture

```mermaid
flowchart LR
    U[Uploader] -->|resumable chunks| UPS[Upload Service]
    UPS --> RAW[(Object Storage: raw)]
    UPS --> K[[Kafka: upload-complete]]
    K --> ORCH[Pipeline Orchestrator]
    ORCH --> Q[[Transcode Job Queue]]
    Q --> TW[Transcode Workers - GPU/CPU pool]
    TW --> ENC[(Object Storage: encoded)]
    TW --> K2[[Kafka: rendition-ready]]
    K2 --> META[Metadata Service]
    ENC --> CDN[CDN]
    V[Viewer] --> CDN
    V --> META
```

### 5.6 Sequence: Upload to Ready

```mermaid
sequenceDiagram
    participant U as Uploader
    participant UP as Upload Service
    participant S as Object Storage
    participant O as Orchestrator
    participant T as Transcode Workers
    participant M as Metadata
    U->>UP: create upload
    UP-->>U: resumable URL
    loop chunks
        U->>S: PUT chunk (Content-Range)
    end
    S-->>UP: upload complete event
    UP->>O: start pipeline(videoId)
    O->>T: jobs per rendition (parallel)
    T->>S: write rendition
    T->>M: rendition ready
    M->>M: when all required renditions exist, status READY
```

### 5.7 Deep Dive: Transcoding Pipeline

- Split the video into **chunks** (GOP-aligned segments, for example 10 seconds). Transcode chunks in parallel across workers, then stitch. This cuts wall-clock time dramatically for long videos.
- Use a **DAG**: analyze, split, encode each rendition, package (DASH/HLS), generate thumbnails, run moderation. Each stage is idempotent so retries are safe.
- Jobs are keyed by `(videoId, chunkId, rendition)`. Duplicate completions are deduplicated.
- Prioritize: publish a low-resolution rendition first so the video is playable early, then add higher resolutions.

### 5.8 Deep Dive: Resumable Uploads

Chunked uploads with `Content-Range` allow resume after failure. The server tracks received byte ranges per upload ID. The client queries the offset and continues. Integrity is checked with a per-chunk checksum.

### 5.9 Recommendations (Overview)

- **Candidate generation:** collaborative filtering and embeddings (two-tower models) retrieve a few hundred videos per user from billions.
- **Ranking:** a deep model scores candidates using watch history, context, and engagement predictions.
- **Feedback loop:** watch time, skips, and likes stream into Kafka and update features in near real time.
- **Serving:** precomputed candidate lists in a key-value store, refreshed on an interval, plus real-time re-ranking.

### 5.10 Scaling

- Transcoding fleet autoscaled on queue depth; GPU pool for high-resolution encodes.
- Metadata sharded by `videoId`. Hot videos are cached aggressively.
- CDN serves > 90% of bytes. Long-tail videos rely on origin tiers with cache fill.

### 5.11 Failure Modes

| Failure | Mitigation |
|---------|------------|
| Worker crash mid-chunk | Lease-based job ownership; job re-queued after timeout |
| Corrupt upload | Checksum per chunk; re-upload missing ranges |
| Poison video (codec error) | Dead-letter queue with alerting; partial publish with reduced renditions |
| CDN miss storm for new viral video | Request coalescing at edge and origin shield |

### 5.12 Trade-offs

- Transcode everything upfront versus on-demand for rare renditions: upfront is faster playback but costs storage and compute.
- Chunk-parallel encoding versus whole-file encoding: chunks are faster but risk visible seams without careful GOP alignment.

### 5.13 Interview Questions

1. How do you handle 256 GB uploads reliably? *Answer:* Resumable chunked uploads with per-chunk checksums and an offset query.
2. Why split videos into chunks for transcoding? *Answer:* Parallelism reduces wall-clock time, and retries are cheap per chunk.
3. How do you make the pipeline idempotent? *Answer:* Deterministic job keys and idempotent output writes to the same object path.
4. Why publish a low resolution first? *Answer:* Users can watch sooner while high-resolution renditions finish.
5. How do you control transcoding cost? *Answer:* Per-title ladders, codec choice, cold storage for rarely watched renditions.
6. What happens when a worker dies? *Answer:* Lease expires, another worker picks up the job; outputs are overwritten idempotently.
7. How does recommendation work at a high level? *Answer:* Candidate generation via embeddings, then a ranking model, then re-ranking with real-time signals.
8. How do you handle a viral new video? *Answer:* CDN request coalescing, origin shield, and pre-warming popular renditions.
9. How do you moderate content in the pipeline? *Answer:* An asynchronous moderation stage before publish, with a status gating visibility.

---

## 6. Payment System

### 6.1 Requirements

- **Functional:** charge a card or wallet; refunds; payouts to merchants; transaction history; ledger of balances.
- **Non-functional:** no double charges; strong consistency for money movement; auditability; 99.99% availability for authorization; PCI DSS scope minimization.

### 6.2 Estimation

- 1,000 payments/s peak across the platform, 100M payments/day average.
- Each payment creates 4–6 ledger entries → ~600M ledger rows/day, ~220B/year. Storage in the low terabytes per year when compacted.
- Peak per-merchant hotspot: a flash sale can produce thousands of TPS against one merchant account.

### 6.3 API

```text
POST /v1/payments
  Headers: Idempotency-Key: <uuid>
  Body:    { "amount": 1999, "currency": "USD", "source": "tok_abc", "merchantId": "m1" }
  -> 201 { "paymentId": "p_123", "status": "SUCCEEDED" }

POST /v1/payments/{id}/refunds   (Idempotency-Key required)
GET  /v1/payments/{id}
```

Amounts are integers in minor units (cents). Never use `float` for money.

### 6.4 Data Model: Double-Entry Ledger

Every movement is a transaction with at least two entries that sum to zero.

| Table | Columns |
|-------|---------|
| `ledger_transaction` | `txn_id`, `type`, `created_at`, `idempotency_key` (unique) |
| `ledger_entry` | `entry_id`, `txn_id`, `account_id`, `amount` (signed), `currency` |
| `account` | `account_id`, `type` (asset, liability, revenue), `balance` (derived) |

Example: customer pays merchant $20 with a 2% fee.

| Account | Amount |
|---------|--------|
| customer_cash | -2000 |
| merchant_payable | +1960 |
| platform_fee_revenue | +40 |

Invariant: `SUM(amount) = 0` per transaction. Enforce with a database constraint or in the write path, and check it in reconciliation.

### 6.5 High-Level Architecture

```mermaid
flowchart LR
    M[Merchant] --> GW[Payment API]
    GW --> IDEM[(Idempotency store)]
    GW --> PS[Payment Orchestrator]
    PS --> PSP[External PSP / Card Network]
    PS --> LED[(Ledger DB - serializable writes)]
    PS --> K[[Kafka: payment-events]]
    K --> NOTIF[Webhooks / Notifications]
    K --> REC[Reconciliation Job]
    REC --> PSP
    REC --> LED
```

### 6.6 Sequence: Charge with Idempotency

```mermaid
sequenceDiagram
    participant C as Client
    participant API as Payment API
    participant ID as Idempotency Store
    participant PSP as PSP
    participant L as Ledger
    C->>API: POST /payments (Key=K1)
    API->>ID: insert K1 status=IN_PROGRESS
    alt K1 already exists
        ID-->>API: stored response
        API-->>C: same response, no new charge
    else new
        API->>PSP: authorize (PSP idempotency key K1)
        PSP-->>API: approved (ref)
        API->>L: write txn (unique K1) + entries
        API->>ID: store response for K1
        API-->>C: 201 SUCCEEDED
    end
```

### 6.7 Deep Dive: Exactly-Once Semantics

True exactly-once delivery over a network is impossible. The practical goal is **exactly-once effect**:

1. **Client-side idempotency key** per logical operation. Retries reuse the same key.
2. **Server dedupe** with a unique constraint on the key, written in the same transaction as the ledger entry.
3. **PSP idempotency** forwarded so the external provider also deduplicates.
4. **Outbox** for events, so the ledger commit and the event publication are atomic (see the Design Patterns guide).

Handling an unknown outcome: if the PSP call times out, the status is `UNKNOWN`. Do not retry with a new key. Query the PSP by reference, or retry with the same key.

### 6.8 Deep Dive: Reconciliation

- Daily job compares internal ledger totals with PSP settlement files.
- Categories: matched, missing internally (PSP charged but ledger missing), missing at PSP (ledger has success but PSP declined), amount mismatches.
- Discrepancies create exception tasks. Fixes are posted as new compensating ledger transactions, never by editing history.

### 6.9 Deep Dive: Hot Accounts

A single merchant payable account can receive thousands of credits per second. Options:

- Split into **sub-accounts** (shards) that sum to the balance, and write to a random shard.
- Batch small entries into periodic net postings, while keeping per-payment entries for audit.

### 6.10 Scaling

- Partition ledger by `account_id` for independent writes. Multi-transaction operations use a single-partition transaction where possible.
- Read models (balances, statements) are projections fed from ledger events, separated from writes (CQRS).

### 6.11 Failure Modes

| Failure | Mitigation |
|---------|------------|
| Timeout to PSP | Status UNKNOWN, reconcile via reference, same idempotency key |
| Crash after PSP success, before ledger write | Recover from PSP events or reconcile; the outbox and retry state machine handle it |
| Duplicate request | Idempotency store returns the stored response |
| Ledger imbalance | Invariant check, alerting, and manual compensating entry |

### 6.12 Trade-offs

- Synchronous authorization versus async capture: sync gives a clear answer to the customer; async scales better for batch captures.
- Serializable isolation for ledger writes versus optimistic concurrency: serializable is simpler to reason about; contention is managed with sharding.

### 6.13 Production Case Study Notes

- Stripe uses idempotency keys on every mutating request and returns the original response on replay.
- Ledger-based systems (Square, Adyen) write immutable entries and derive balances.

### 6.14 Interview Questions

1. How do you prevent double charges? *Answer:* Client idempotency key, server unique constraint in the same transaction, and PSP idempotency.
2. What is double-entry accounting and why use it? *Answer:* Every movement has balancing entries; the sum is zero, which makes errors detectable.
3. Why store money as integers? *Answer:* Floating point rounding causes errors; minor units avoid it.
4. What do you do on a PSP timeout? *Answer:* Mark UNKNOWN, retry with the same key or query by reference; never create a new charge blindly.
5. How does reconciliation work? *Answer:* Daily comparison of ledger with PSP settlement files; discrepancies become tasks and compensating entries.
6. What is exactly-once semantics here? *Answer:* At-least-once delivery plus idempotent processing yields exactly-once effect.
7. How do you fix a wrong ledger entry? *Answer:* Post a compensating reversal transaction; never update history.
8. How do you handle hot merchant accounts? *Answer:* Sharded sub-accounts summed for the balance, plus batching.
9. How do you keep the card data safe? *Answer:* Tokenization at the edge, so the platform never stores raw PANs, reducing PCI scope.
10. How would you scale the payment API? *Answer:* Stateless API, partitioned ledger, and async event projections for reads.

---

## 7. Inventory System

### 7.1 Requirements

- **Functional:** show stock per SKU and warehouse; reserve stock at checkout; release on expiry or cancellation; commit on payment; restock.
- **Non-functional:** never oversell (for limited stock); reservation latency < 100 ms; flash sales with 50K requests/s for a single SKU.

### 7.2 Estimation

- 100M SKUs, 10M warehouse-SKU combos. Inventory record ~100 bytes → ~1 GB, so it fits in memory.
- Peak: 50K reserve requests/s for a hot SKU with only 1,000 units → contention is the core problem.

### 7.3 API

```text
GET  /v1/inventory/{sku}                 -> available per warehouse
POST /v1/reservations  { sku, qty, orderId, ttlSec }   -> reservationId or 409 SOLD_OUT
POST /v1/reservations/{id}/commit        -> consumes stock permanently
POST /v1/reservations/{id}/release       -> returns stock
```

### 7.4 Data Model

| Table | Columns |
|-------|---------|
| `stock` | `sku`, `warehouse`, `on_hand`, `reserved`, `version` |
| `reservation` | `id`, `sku`, `warehouse`, `qty`, `order_id`, `state` (HELD, COMMITTED, RELEASED, EXPIRED), `expires_at` |

Invariant: `on_hand >= reserved >= 0`, and `available = on_hand - reserved`.

### 7.5 Preventing Oversell: Approaches

| Approach | How | Pros | Cons |
|----------|-----|------|------|
| Pessimistic lock | `SELECT ... FOR UPDATE` on stock row | Simple, correct | Serializes hot SKUs |
| Optimistic concurrency | `UPDATE stock SET reserved = reserved + ? WHERE sku=? AND on_hand - reserved >= ? AND version = ?` with retry | Good for moderate contention | Retry storms on hot SKUs |
| Atomic counter in Redis | `DECRBY` with Lua check `if stock >= qty` | Very fast | Must sync with DB; durability |
| Queue per hot SKU | Serialize reservations through a single partition | No contention | Latency and throughput limited to partition |

Recommended: conditional atomic update in the database for normal SKUs. For flash sales, pre-split stock into buckets across Redis keys (for example, 100 slots of 10 units), and let each slot be decremented atomically. Reconcile with the database periodically.

### 7.6 High-Level Architecture

```mermaid
flowchart LR
    CK[Checkout] --> INV[Inventory Service]
    INV --> DB[(Inventory DB: stock + reservations)]
    INV --> R[(Redis: hot SKU slots)]
    INV --> K[[Kafka: inventory-events]]
    K --> SEARCH[Search index: availability]
    K --> ORD[Order Service]
    SCHED[Expiry Scheduler] --> INV
```

### 7.7 Sequence: Reserve, Commit, Expire

```mermaid
sequenceDiagram
    participant C as Checkout
    participant I as Inventory
    participant DB as Inventory DB
    participant S as Scheduler
    C->>I: reserve(sku, 2, orderId, ttl=10m)
    I->>DB: UPDATE stock SET reserved += 2 WHERE available >= 2
    alt rows updated = 1
        I->>DB: INSERT reservation(HELD, expires_at)
        I-->>C: reservationId
    else rows = 0
        I-->>C: 409 SOLD_OUT
    end
    alt payment succeeds
        C->>I: commit(reservationId)
        I->>DB: on_hand -= 2, reserved -= 2, state=COMMITTED
    else timeout
        S->>I: expire HELD reservations
        I->>DB: reserved -= 2, state=EXPIRED
    end
```

### 7.8 Deep Dive: Reservation Expiry

- Reservations have a TTL. A scheduler or a delayed queue finds expired HELD reservations and releases them.
- Release and commit must be idempotent and guarded by state: only `HELD` can transition. Use a conditional update on `state`.
- A race between commit and expiry is resolved by the state guard. Whichever transition happens first wins.

### 7.9 Scaling

- Shard stock by SKU. A single SKU's stock is on one shard, so per-SKU operations are atomic without distributed transactions.
- Warehouse selection happens in the reservation: pick the nearest warehouse with available stock.

### 7.10 Failure Modes

| Failure | Mitigation |
|---------|------------|
| Reservation succeeded, response lost | Client retries with the same orderId; reservation lookup by orderId returns the existing hold |
| Redis slot and DB drift | Periodic reconciliation; DB is the source of truth |
| Expiry scheduler down | Idempotent expiry job runs catch-up scans; alerting on stale HELD |
| Restock during reservations | Only `on_hand` changes; reserved is unaffected |

### 7.11 Trade-offs

- Reserve at add-to-cart versus checkout: earlier reservation blocks stock from abandoned carts; later reservation risks losing a race at payment.
- Strict accuracy versus availability display: show approximate availability on listing pages, exact check at reservation.

### 7.12 Production Case Study Notes

- Large retailers reserve on checkout with short holds (about 10 minutes) and release on abandonment.
- Flash sales use queuing and token admission to protect the inventory service.

### 7.13 Interview Questions

1. How do you prevent overselling? *Answer:* Atomic conditional updates guarded by available quantity, or pessimistic locks on the stock row.
2. Why not read then write? *Answer:* A race lets two requests both see stock and both succeed.
3. How do you handle a flash sale of 1,000 units with 50K requests/s? *Answer:* Admission control, slotted stock in Redis, and a waiting room.
4. What happens if the client times out during reservation? *Answer:* Idempotent reserve keyed by orderId; the client retries and gets the existing hold.
5. How do you handle expiry? *Answer:* TTL with a scheduler, guarded state transitions, idempotent release.
6. Commit versus expiry race? *Answer:* Conditional state transition; only one wins.
7. Why shard by SKU? *Answer:* All stock for one SKU is on one shard, so checks stay atomic without distributed transactions.
8. How do you keep search availability accurate? *Answer:* Publish inventory events and accept small lag; exact check at reservation.
9. How would you handle multiple warehouses? *Answer:* Reserve from the best warehouse with available stock, possibly splitting across warehouses.

---

## 8. Kafka Design

This section describes how Kafka works internally, which is a frequent interview deep dive. It is not a system to build from scratch.

### 8.1 Requirements (from the perspective of a platform team)

- Durable log for events with replay; throughput of 1M messages/s per cluster; ordering per key; consumer groups for horizontal scale; at-least-once by default with an option for exactly-once within Kafka and transactional sinks.

### 8.2 Estimation

- 1M msgs/s × 1 KB = 1 GB/s ingest. With replication factor 3, disk writes ≈ 3 GB/s, network ≈ 3 GB/s replicated.
- Retention 7 days: 1 GB/s × 86,400 × 7 ≈ 600 TB before compression; compression at 3–5× brings it down to 120–200 TB.
- Partitions: target ~10–50 MB/s per partition, so 1 GB/s needs ~50–100 partitions, with headroom for consumers.

### 8.3 Core Concepts

| Concept | Meaning |
|---------|---------|
| Topic | Named log, split into partitions |
| Partition | Ordered, append-only sequence; unit of parallelism and ordering |
| Offset | Position of a message in a partition |
| Replica | Copy of a partition; one is the leader, others followers |
| ISR | In-Sync Replicas: followers caught up within `replica.lag.time.max.ms` |
| Consumer group | Set of consumers sharing partitions; each partition goes to one consumer in the group |
| Controller | Elects leaders; KRaft replaces ZooKeeper in modern versions |

### 8.4 Architecture

```mermaid
flowchart LR
    P1[Producer] --> L1
    P2[Producer] --> L2
    subgraph Broker 1
      L1[(P0 leader)]
      F2[(P1 follower)]
    end
    subgraph Broker 2
      L2[(P1 leader)]
      F1[(P0 follower)]
    end
    subgraph Broker 3
      F3[(P0 follower)]
      F4[(P1 follower)]
    end
    L1 -. replicate .-> F1
    L1 -. replicate .-> F3
    L2 -. replicate .-> F2
    L2 -. replicate .-> F4
    L1 --> CG1[Consumer Group A]
    L2 --> CG1
```

### 8.5 Replication and ISR

- Producer `acks=all` waits until all ISR members have written the record. `min.insync.replicas=2` with RF=3 tolerates one broker failure without losing acknowledged writes.
- If a follower falls behind, it is removed from ISR. Only ISR members are eligible for leader election (unclean election disabled to avoid data loss).
- High-water mark: consumers only see records replicated to the ISR.

### 8.6 Consumer Groups and Offsets

- Each partition is consumed by one consumer per group. Adding consumers beyond partition count yields idle consumers.
- Offsets are stored in the internal `__consumer_offsets` topic.
- Commit strategies: auto commit (may reprocess or lose on crash), manual sync commit after processing (at-least-once), or transactional commit with output (exactly-once).
- Rebalance: when consumers join or leave, partitions are reassigned. Cooperative rebalancing avoids stop-the-world.

### 8.7 Sequence: Produce and Consume

```mermaid
sequenceDiagram
    participant P as Producer
    participant L as Leader P0
    participant F as Follower
    participant C as Consumer
    P->>L: produce(key, value) acks=all
    L->>L: append to log
    F->>L: fetch
    L-->>F: records
    F-->>L: ack (caught up)
    L-->>P: ack once ISR has it
    C->>L: fetch(offset)
    L-->>C: records up to high-water mark
    C->>C: process
    C->>L: commit offset
```

### 8.8 Exactly-Once Semantics

- **Idempotent producer** (`enable.idempotence=true`): broker dedupes retries using producer ID and sequence number per partition.
- **Transactions:** producer writes to multiple partitions and commits offsets atomically with `sendOffsetsToTransaction`. Consumers with `isolation.level=read_committed` only see committed data.
- Scope: exactly-once holds within Kafka (Kafka to Kafka). For external side effects, use idempotent sinks (dedupe keys) or the outbox.

```java
Properties p = new Properties();
p.put("bootstrap.servers", "kafka:9092");
p.put("enable.idempotence", "true");
p.put("acks", "all");
p.put("transactional.id", "orders-tx-1");
KafkaProducer<String, String> producer = new KafkaProducer<>(p);
producer.initTransactions();
producer.beginTransaction();
producer.send(new ProducerRecord<>("orders", "o-1", "PLACED"));
producer.commitTransaction();
```

### 8.9 Partitioning and Ordering

- Ordering is guaranteed only within a partition. Choose the key by aggregate ID (for example, orderId) so related events stay in order.
- Hot keys cause skew. Mitigate with key salting (lose ordering for that key) or by splitting the aggregate.

### 8.10 Scaling and Operations

- Add partitions to increase parallelism, but this changes key-to-partition mapping for new messages. Plan partition counts up front.
- Use rack awareness to spread replicas across failure domains.
- Monitor: under-replicated partitions, ISR shrinks, consumer lag, request latency.
- Tiered storage moves old segments to object storage, which decouples retention from broker disk.

### 8.11 Failure Modes

| Failure | Behavior / mitigation |
|---------|----------------------|
| Leader broker dies | Controller elects new leader from ISR; brief unavailability for that partition |
| Consumer crash | Group rebalances; uncommitted messages are reprocessed |
| Producer retries | Idempotence avoids duplicates |
| Poison message | Retry with backoff, then dead-letter topic |
| Disk full | Retention policies; alerts on under-replication |

### 8.12 Trade-offs

- `acks=1` vs `acks=all`: latency vs durability.
- Many partitions vs few: parallelism and failover time vs metadata overhead and per-partition latency.
- Compaction (keep latest per key) vs time retention: compaction suits state changelogs.

### 8.13 Production Case Study Notes

- LinkedIn (origin) runs very large clusters; Uber and Netflix use Kafka for event backbones with schema registries.
- Failover of a broker reportedly causes short leader-election pauses; tuning `replica.lag.time.max.ms` and controller settings matters.

### 8.14 Interview Questions

1. What is the ISR and why does it matter? *Answer:* In-sync replicas; only these are eligible to become leader, and `acks=all` waits for them, so acknowledged data survives a leader failure.
2. How do you guarantee ordering? *Answer:* Within a partition only; route related events to one partition by key.
3. What is `min.insync.replicas`? *Answer:* The minimum ISR size required to accept `acks=all` writes; with RF=3 and min 2, one broker can fail safely.
4. How do consumer groups scale? *Answer:* Each partition goes to one consumer per group; the max useful consumers equals partitions.
5. How is exactly-once achieved? *Answer:* Idempotent producers, transactions with offset commits, and `read_committed` consumers, scoped to Kafka-to-Kafka.
6. Why can't you get exactly-once to an external database by default? *Answer:* Kafka cannot atomically commit to an arbitrary external store; use idempotent writes or the outbox.
7. What is a rebalance and why does it hurt? *Answer:* Partition reassignment; stop-the-world rebalances pause consumption. Use cooperative rebalancing.
8. What is the high-water mark? *Answer:* The offset up to which all ISR replicas have the data; consumers read only up to it.
9. Why avoid unclean leader election? *Answer:* It may elect an out-of-sync replica and lose acknowledged messages.
10. How do you choose partition count? *Answer:* Based on target throughput per partition and consumer parallelism, with headroom because increasing later changes key mapping.

---

## 9. Search Engine

### 9.1 Requirements

- **Functional:** index documents (for example, product catalog or web pages); keyword search with filters and facets; ranking; autocomplete; near-real-time indexing.
- **Non-functional:** query p99 < 200 ms; index freshness < 10 s; 10B documents; 100K queries/s.

### 9.2 Estimation

- 10B documents × 2 KB average text → 20 TB raw. Inverted index is typically 30–50% of raw size, so ~8 TB, plus replicas.
- 100K QPS, each query touches a few posting lists across many shards.

### 9.3 API

```text
POST /index/{index}/_doc/{id}     { "title": "...", "body": "...", "price": 19.9 }
GET  /search?q=wireless+headphones&brand=sony&sort=relevance&page=1
GET  /suggest?prefix=wirel         -> autocomplete
```

### 9.4 Inverted Index

For each term, store a **posting list**: sorted document IDs with term frequency and positions.

```text
"java"   -> [3, 17, 42, 108]   (tf: 2, 1, 5, 3)
"design" -> [17, 42, 99]
Query "java AND design" -> intersect posting lists -> [17, 42]
```

Posting lists are compressed (delta encoding with variable-byte or FOR codecs). Skip lists speed up intersection.

### 9.5 Sharding and Replication

- **Document-partitioned (term-sharded alternative):** each shard holds a subset of documents with a full local index. A query fans out to all shards and merges top-K. This is what Elasticsearch does.
- **Term-partitioned:** each shard holds posting lists for a subset of terms. Queries touch fewer shards but multi-term queries need cross-shard joins, which is costly.
- Replicas per shard handle read load and failover.

```mermaid
flowchart LR
    Q[Query] --> COORD[Coordinating Node]
    COORD --> S1[Shard 1 + replica]
    COORD --> S2[Shard 2 + replica]
    COORD --> S3[Shard 3 + replica]
    S1 --> M[Merge top-K]
    S2 --> M
    S3 --> M
    M --> COORD
    COORD --> R[Response]
```

### 9.6 Indexing Pipeline

```mermaid
sequenceDiagram
    participant App as Source App
    participant K as Kafka
    participant IDX as Indexer
    participant SH as Shard (Lucene segment)
    participant SEARCH as Searchers
    App->>K: document change event
    K->>IDX: consume
    IDX->>IDX: analyze (tokenize, lowercase, stem)
    IDX->>SH: add to in-memory buffer
    SH->>SH: refresh every 1s - new searchable segment
    SH->>SH: merge segments in background
    SEARCH->>SH: query visible segments
```

Refresh interval controls near-real-time freshness. Smaller intervals increase segment count and cost.

### 9.7 Ranking: BM25

BM25 scores a document for a query term `t`:

```text
score(D, Q) = Σ IDF(t) × ( f(t,D) × (k1 + 1) ) / ( f(t,D) + k1 × (1 - b + b × |D| / avgdl) )

IDF(t) = ln( (N - n(t) + 0.5) / (n(t) + 0.5) + 1 )
k1 ≈ 1.2–2.0 controls term frequency saturation; b ≈ 0.75 controls length normalization
```

Interpretation: repeated terms help, but with diminishing returns; long documents are penalized relative to average length.

Ranking pipeline: retrieve candidates with BM25 (cheap), then re-rank the top few hundred with a learning-to-rank model using business signals (popularity, freshness, personalization).

### 9.8 Autocomplete

- Build a prefix index on query logs (top N queries per prefix), or use a trie (see `Java/Coding` Trie problems).
- Precompute suggestions and cache at the edge; update periodically.

### 9.9 Elasticsearch Notes

- Index → shards (primary + replicas) → Lucene segments. Writes go to primary, replicate to replicas.
- Use `keyword` for exact matches and filters, `text` with an analyzer for full-text. Avoid dynamic mapping in production.
- Avoid very large shards (aim for 10–50 GB) and too many small shards (cluster state overhead).
- Use `filter` context (cacheable, no scoring) for facets and range filters.

### 9.10 Failure Modes

| Failure | Mitigation |
|---------|------------|
| Node loss | Replica promotion; reroute queries |
| Slow shard | Timeouts and partial results with a flag |
| Indexing backlog | Kafka buffering; autoscale indexers |
| Mapping explosion | Limit fields, disable dynamic mapping |

### 9.11 Trade-offs

- Freshness vs indexing cost (refresh interval, segment merges).
- Document-partitioned fan-out cost vs term-partitioned join cost.
- BM25 simplicity vs learning-to-rank accuracy.

### 9.12 Production Case Study Notes

- Lucene underlies Elasticsearch and Solr; both use BM25 as the default similarity since Lucene 6.
- E-commerce search typically combines text relevance with business boosts (margin, stock).

### 9.13 Interview Questions

1. What is an inverted index? *Answer:* A map from term to posting list of documents, enabling fast keyword lookup.
2. Document-partitioned versus term-partitioned? *Answer:* Document-partitioned fans out to all shards with local indexes; term-partitioned touches fewer shards but makes multi-term queries expensive.
3. How does BM25 differ from TF-IDF? *Answer:* BM25 saturates term frequency and normalizes by document length.
4. What do k1 and b control? *Answer:* k1 controls term-frequency saturation; b controls length normalization.
5. How do you keep the index fresh? *Answer:* Stream changes through Kafka, refresh segments every second, and merge in background.
6. How do you run autocomplete? *Answer:* Precomputed prefix suggestions from query logs, cached, or a trie.
7. Why do facets use filter context? *Answer:* Filters skip scoring and are cacheable.
8. How big should shards be? *Answer:* Roughly 10–50 GB; too small wastes cluster state, too large slows recovery.
9. How do you rank beyond text relevance? *Answer:* Retrieve with BM25, then re-rank with learning-to-rank using popularity and personalization.
10. How do you handle deep pagination? *Answer:* Use search-after cursors instead of large offsets, which are expensive across shards.

---

## 10. Rate Limiter

### 10.1 Requirements

- Limit requests per client (user, API key, IP) and per endpoint. Return `429` with `Retry-After`.
- Distributed across many API servers. Accuracy within ~5% is acceptable. Overhead < 1 ms per check.

### 10.2 Algorithms

| Algorithm | Mechanics | Pros | Cons |
|-----------|-----------|------|------|
| Token bucket | Tokens refill at rate r up to capacity b; each request consumes one | Allows bursts up to b; smooth average | Two parameters to tune |
| Leaky bucket | Requests queue and drain at fixed rate | Smooth output rate | Bursts are delayed; queue memory |
| Fixed window counter | Count per time window | Very simple, cheap | Boundary burst: 2× limit at window edges |
| Sliding window log | Store timestamps of all requests in window | Exact | Memory heavy: O(requests) |
| Sliding window counter | Weighted mix of current and previous window counts | Near-exact, O(1) memory | Approximate |

Token bucket is the most common choice in production (for example, AWS API Gateway, Stripe).

### 10.3 Token Bucket in Java

Full implementation: `examples/TokenBucketRateLimiter.java`.

```java
// Core logic: refill based on elapsed time, then consume one token
synchronized boolean tryAcquire() {
    long now = clock.millis();
    tokens = Math.min(capacity, tokens + (now - lastRefill) * refillPerMs);
    lastRefill = now;
    if (tokens >= 1) { tokens -= 1; return true; }
    return false;
}
```

### 10.4 Distributed Implementation with Redis Lua

A Lua script runs atomically in Redis, avoiding race conditions across API servers.

```lua
-- KEYS[1] = bucket key, ARGV[1] = capacity, ARGV[2] = refill rate per ms, ARGV[3] = now ms, ARGV[4] = cost
local capacity = tonumber(ARGV[1])
local rate = tonumber(ARGV[2])
local now = tonumber(ARGV[3])
local cost = tonumber(ARGV[4])

local bucket = redis.call('HMGET', KEYS[1], 'tokens', 'ts')
local tokens = tonumber(bucket[1])
local ts = tonumber(bucket[2])
if tokens == nil then
  tokens = capacity
  ts = now
end

local elapsed = math.max(0, now - ts)
tokens = math.min(capacity, tokens + elapsed * rate)

local allowed = 0
if tokens >= cost then
  tokens = tokens - cost
  allowed = 1
end

redis.call('HMSET', KEYS[1], 'tokens', tokens, 'ts', now)
redis.call('PEXPIRE', KEYS[1], math.ceil(capacity / rate))
return { allowed, math.floor(tokens) }
```

Java caller (Lettuce or Jedis) passes `now` from the application clock. In a multi-region setup, clocks drift, so either use Redis `TIME` inside the script (Redis 5+ requires effects replication, which is default now) or accept small skew.

### 10.5 Architecture

```mermaid
flowchart LR
    C[Client] --> GW[API Gateway / Edge]
    GW -->|check| RL[Rate Limit Middleware]
    RL --> R[(Redis Cluster - Lua)]
    RL -->|allowed| SVC[Backend Service]
    RL -->|denied| E[429 + Retry-After]
```

### 10.6 Sequence

```mermaid
sequenceDiagram
    participant C as Client
    participant G as Gateway
    participant R as Redis
    participant S as Service
    C->>G: request (apiKey)
    G->>R: EVALSHA bucket(apiKey)
    R-->>G: allowed=1, remaining=7
    G->>S: forward
    S-->>C: 200
    C->>G: request (burst)
    G->>R: EVALSHA bucket(apiKey)
    R-->>G: allowed=0
    G-->>C: 429 Retry-After: 1
```

### 10.7 Deep Dive: Sliding Window Counter

Approximate the sliding window with two fixed windows:

```text
estimate = count(current window) + count(previous window) × (1 - elapsed fraction of current window)
```

Example: limit 100/min. At 15 s into the current minute, with 40 requests in the current window and 80 in the previous, estimate = 40 + 80 × (1 − 0.25) = 100, so the request is denied.

### 10.8 Scaling and Failure Modes

- Shard keys by client ID across the Redis cluster. Hot clients (large partners) may need dedicated instances.
- **Fail open** when Redis is unavailable (allow traffic, alert), or **fail closed** for security-sensitive endpoints such as login. Choose explicitly.
- Local in-memory limiters with periodic sync reduce Redis calls, trading accuracy.

### 10.9 Trade-offs

- Accuracy versus latency: centralized Redis is accurate but adds a network hop; local limits are fast but approximate.
- Token bucket bursts versus smooth leaky bucket.

### 10.10 Production Case Study Notes

- Stripe and GitHub publish rate limit headers (`X-RateLimit-Limit`, `X-RateLimit-Remaining`, `Retry-After`).
- Cloudflare uses sliding window counters at the edge to handle very large request volumes.

### 10.11 Interview Questions

1. Token bucket versus leaky bucket? *Answer:* Token bucket allows bursts up to capacity; leaky bucket smooths output by queuing.
2. What is the fixed-window boundary problem? *Answer:* Up to 2× the limit can pass around a window boundary.
3. How does the sliding window counter approximate? *Answer:* Weighted sum of current and previous window counts.
4. Why Lua in Redis? *Answer:* Atomic read-modify-write, avoiding races across servers.
5. How do you handle Redis failure? *Answer:* Explicit fail-open or fail-closed policy per endpoint, with alerts.
6. How do you return limit information? *Answer:* `429`, `Retry-After`, and `X-RateLimit-*` headers.
7. How do you rate limit by multiple dimensions? *Answer:* Check several buckets (user, IP, endpoint) and reject if any denies.
8. How do you handle clock skew across servers? *Answer:* Use Redis server time inside the script.
9. Where do you place the limiter? *Answer:* At the gateway for global limits; in services for resource-specific limits.
10. How do you reduce Redis load? *Answer:* Local token leasing (grab batches of tokens) with periodic reconciliation.

---

## 11. Distributed Cache

### 11.1 Requirements

- Sub-millisecond reads; millions of ops/s; horizontal scale; configurable TTL and eviction; resilience to node failures with minimal cache miss storms.

### 11.2 Estimation

- 1M reads/s, 10% writes. Values 1 KB, 100M hot keys → 100 GB working set.
- With 64 GB per node and 70% usable memory, ~3 nodes minimum; use 10+ for headroom and replication.

### 11.3 Consistent Hashing

Map both keys and nodes onto a hash ring. A key belongs to the first node clockwise from its hash. Adding or removing a node moves only about `1/N` of keys.

**Virtual nodes** place each physical node at many ring positions (for example, 100–200) to balance load.

```mermaid
flowchart LR
    K1[key A hash] --> R((Ring))
    R --> N1[Node 1 - vnodes]
    R --> N2[Node 2 - vnodes]
    R --> N3[Node 3 - vnodes]
    N1 -. removal .-> N2
```

Implementation: `examples/ConsistentHashing.java` (MD5 ring with virtual nodes, prints distribution, and shows roughly 25% movement when adding a fourth node).

### 11.4 Eviction Policies

| Policy | Behavior | Use case |
|--------|----------|----------|
| LRU | Evict least recently used | General purpose |
| LFU | Evict least frequently used | Stable popularity skew |
| TTL-based | Expire entries after a time | Data with freshness limits |
| Random | Pick any | Simple, surprisingly effective |

LRU in Java: `examples/LruCache.java` (HashMap plus a doubly linked list, O(1) get and put).

### 11.5 Caching Strategies

| Strategy | Read path | Write path | Consistency | Use case |
|----------|-----------|------------|-------------|----------|
| Cache-aside | App checks cache, loads DB on miss, fills cache | App writes DB, deletes cache key | Stale window possible | Most common |
| Read-through | Cache loads from DB on miss | Via DB | Similar | Library-managed |
| Write-through | Read from cache | Write cache and DB synchronously | Strong | Read-heavy, latency-sensitive writes |
| Write-behind | Read from cache | Write cache; async flush to DB | Risk of loss | High write throughput |

```mermaid
sequenceDiagram
    participant A as App
    participant C as Cache
    participant DB as Database
    A->>C: GET user:42
    alt miss
        C-->>A: null
        A->>DB: SELECT user 42
        DB-->>A: row
        A->>C: SET user:42 (TTL)
    else hit
        C-->>A: value
    end
    Note over A,DB: On write: update DB, then DELETE user:42 in cache
```

Prefer **delete** over **update** of the cache on write. Concurrent writes can otherwise leave the cache with an older value.

### 11.6 Cache Stampede Protection

A hot key expiring causes many concurrent DB fetches.

- **Single flight / request coalescing:** only one request per key recomputes; others wait on the same future.
- **Probabilistic early expiration:** recompute slightly before TTL with a probability that increases as expiry nears.
- **Stale-while-revalidate:** serve the stale value while one request refreshes.
- **Jitter TTLs:** `ttl = base + random(0, base × 0.1)` so keys do not expire together.

```java
ConcurrentHashMap<String, CompletableFuture<String>> inFlight = new ConcurrentHashMap<>();

CompletableFuture<String> load(String key) {
    return inFlight.computeIfAbsent(key, k ->
        CompletableFuture.supplyAsync(() -> database.fetch(k))
            .whenComplete((v, e) -> inFlight.remove(k)));
}
```

### 11.7 Architecture and Replication

```mermaid
flowchart LR
    APP[App servers] --> CL[Cache client - consistent hashing]
    CL --> N1[(Cache node 1)]
    CL --> N2[(Cache node 2)]
    CL --> N3[(Cache node 3)]
    N1 -. replica .-> R1[(replica 1)]
    N2 -. replica .-> R2[(replica 2)]
    APP --> DB[(Primary DB)]
```

- Redis Cluster uses 16,384 hash slots instead of a consistent hash ring, with replicas per primary.
- Memcached clients implement consistent hashing; there is no built-in replication.

### 11.8 Failure Modes

| Failure | Mitigation |
|---------|------------|
| Node crash | Consistent hashing moves only its keys; replicas promote; misses go to DB |
| Cold cache after restart | Warm from snapshots or pre-load hot keys |
| Stampede on hot key | Single flight, jitter, stale-while-revalidate |
| Stale data after write | Delete on write; short TTL for safety net |
| Network partition between app and cache | Timeouts; fall back to DB with circuit breaker |

### 11.9 Trade-offs

- Consistency vs latency: cache-aside is simple but allows stale windows; write-through is consistent but slower writes.
- Memory cost vs hit ratio: larger caches improve hit ratio with diminishing returns (use a miss-ratio curve to size).
- Replicas improve availability but cost memory.

### 11.10 Production Case Study Notes

- Facebook's Memcache paper describes leases to prevent stale sets and thundering herds, plus regional pools.
- Twitter and Netflix use cache-aside with explicit invalidation events from the write path.

### 11.11 Interview Questions

1. Why consistent hashing instead of `hash(key) % N`? *Answer:* Modulo remaps almost all keys when N changes; consistent hashing remaps about 1/N.
2. What are virtual nodes? *Answer:* Multiple ring positions per physical node for balance and smoother rebalancing.
3. Cache-aside versus write-through? *Answer:* Cache-aside is lazy and simple; write-through keeps cache fresh at the cost of write latency.
4. Why delete instead of update on write in cache-aside? *Answer:* Avoids racing writers leaving an old value in cache.
5. What is a cache stampede and how do you stop it? *Answer:* Many misses on one hot key; use single flight, jitter, and stale-while-revalidate.
6. Which eviction policy would you pick? *Answer:* LRU as default; LFU for stable popularity; TTL for freshness constraints.
7. How do you size the cache? *Answer:* From the working set and a target hit ratio, plus headroom for replicas and overhead.
8. What happens when a node dies? *Answer:* Its keys are served by other nodes or replicas and miss to the DB; the ring changes only locally.
9. Write-behind risks? *Answer:* Data loss if the cache node fails before flushing; use replication and bounded flush windows.
10. How do you warm a cold cache? *Answer:* Replay recent hot keys from logs, or snapshot and restore.

---

## Code Examples

| File | Topic |
|------|-------|
| `Java/SystemDesign/examples/ConsistentHashing.java` | Consistent hashing with virtual nodes (Distributed Cache) |
| `Java/SystemDesign/examples/TokenBucketRateLimiter.java` | Token bucket with injectable clock (Rate Limiter) |
| `Java/SystemDesign/examples/LruCache.java` | O(1) LRU cache (Distributed Cache eviction) |

Compile and run with Java 17:

```powershell
javac --release 17 -d out Java\SystemDesign\examples\*.java
java -cp out ConsistentHashing
java -cp out TokenBucketRateLimiter
java -cp out LruCache
```


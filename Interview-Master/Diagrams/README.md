# Diagrams

This folder holds architecture, sequence and screenshot material referenced from the topic documents.

## Conventions

- Diagrams are written as Mermaid code blocks inside the markdown files so they render on GitHub.
- Binary images (screenshots, exported diagrams) go in this folder with descriptive names, for example `jfr-allocation-profile.png`.
- Until real screenshots exist, use placeholders such as `![JFR screenshot placeholder](placeholder.png)`.

## Index

| Diagram | Where it is used |
|---|---|
| JVM memory layout | `Java/JVM/JVM-Deep-Dive.md` |
| G1 region layout and mixed collections | `Java/G1GC/G1GC.md` |
| ZGC load barrier and relocation | `Java/ZGC/ZGC.md` |
| Thread lifecycle state machine | `Java/Multithreading/Multithreading-Masterclass.md` |
| Virtual thread scheduling | `Java/VirtualThreads/VirtualThreads.md` |
| Circuit breaker state machine | `Java/DesignPatterns/DesignPatterns-Masterclass.md` |
| Saga orchestration sequence | `Java/DesignPatterns/DesignPatterns-Masterclass.md` |
| Rate limiter token bucket | `Java/SystemDesign/System-Design-Masterclass.md` |
| asyncio event loop | `Python/AsyncIO/AsyncIO.md` |

## Screenshot Placeholders

- `jfr-allocation-profile.png` (placeholder)
- `heap-dump-mat-dominator-tree.png` (placeholder)
- `gc-log-g1-pause-times.png` (placeholder)
- `grafana-latency-dashboard.png` (placeholder)

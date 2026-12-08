# Java Interview Questions (165)

Numbering is continuous across levels. Each level is grouped by topic.

- **Basic:** Q1–Q45
- **Intermediate:** Q46–Q95
- **Advanced:** Q96–Q135
- **Architect:** Q136–Q165

Topics: Core Java, Collections, Concurrency, JVM, Streams, Java 8–21 features, Spring Boot (senior roles), and Microservices.

---

## Basic

### Core Java

**Q1. What is the difference between JDK, JRE, and JVM?**
The JVM executes bytecode. The JRE is the JVM plus the standard libraries needed to run programs. The JDK is the JRE plus development tools such as `javac`.

**Q2. Is Java platform independent? Why?**
Source compiles to platform-neutral bytecode, which runs on any OS with a matching JVM. The code is portable, not the binary.

**Q3. What are the primitive types in Java?**
`byte` (8-bit), `short` (16), `int` (32), `long` (64), `float` (32), `double` (64), `char` (16-bit unsigned), and `boolean`.

**Q4. What is the difference between `==` and `equals()`?**
`==` compares references for objects and values for primitives. `equals()` compares logical equality, and its default implementation falls back to `==`.

**Q5. Why should you override `hashCode()` when you override `equals()`?**
Equal objects must produce equal hash codes. Otherwise hash-based collections like `HashMap` and `HashSet` fail to find them.

**Q6. Can a `static` method be overridden?**
No. Static methods are hidden, not overridden. The method called depends on the compile-time type.

**Q7. What is the difference between an abstract class and an interface?**
An abstract class can hold state, constructors, and protected members. A class extends only one. Interfaces define a contract, can have default and static methods since Java 8, and a class can implement many.

**Q8. What is `final` used for?**
A final variable can be assigned once. A final method cannot be overridden. A final class cannot be extended.

**Q9. What is the difference between `String`, `StringBuilder`, and `StringBuffer`?**
`String` is immutable. `StringBuilder` is mutable and not thread-safe. `StringBuffer` is mutable and synchronized.

**Q10. Why are `String` objects immutable?**
Immutability makes them safe to share, enables the string pool, makes them safe as hash keys, and provides thread safety.

**Q11. What is autoboxing?**
Automatic conversion between primitives and wrapper classes, such as `int` to `Integer`. It can cause `NullPointerException` when unboxing `null`.

**Q12. What is the difference between `Integer` caching for values -128 to 127 and `new Integer`?**
`Integer.valueOf` caches values in that range, so `==` can return true there. `new Integer` always creates a new object, and it is deprecated.

**Q13. What is pass-by-value in Java?**
Java always passes a copy of the value. For objects, the copy is of the reference, so the method can mutate the object but cannot reassign the caller's reference.

**Q14. What are access modifiers?**
`private` (class only), default/package-private (package), `protected` (package and subclasses), and `public` (everywhere).

**Q15. What is method overloading vs overriding?**
Overloading has the same name with different parameters, resolved at compile time. Overriding redefines a superclass method with the same signature, resolved at runtime through dynamic dispatch.

**Q16. What is a constructor?**
A special method that initializes an object. If you define none, the compiler supplies a default no-argument constructor.

**Q17. What does the `this` keyword do?**
It refers to the current object. It is used to disambiguate fields, pass the current object, and call other constructors with `this(...)`.

**Q18. What is the `super` keyword?**
It refers to the parent class. It calls the parent constructor or overridden methods.

**Q19. What is the difference between `throw` and `throws`?**
`throw` raises an exception instance. `throws` declares the checked exceptions a method may raise.

**Q20. What is the difference between checked and unchecked exceptions?**
Checked exceptions (extending `Exception`, not `RuntimeException`) must be caught or declared. Unchecked exceptions (extending `RuntimeException` or `Error`) do not have to be.

**Q21. What is the `finally` block used for?**
It runs whether or not an exception is thrown, for cleanup. It is skipped only if the JVM exits or the thread is killed. Prefer try-with-resources for closing resources.

**Q22. What is try-with-resources?**
A construct that closes any `AutoCloseable` resource automatically, in reverse declaration order, and attaches close exceptions as suppressed.

**Q23. What is the difference between `final`, `finally`, and `finalize`?**
`final` is a modifier. `finally` is a block for cleanup. `finalize` is a deprecated method the garbage collector may call before reclaiming an object.

**Q24. What is an immutable class and how do you create one?**
A class whose state cannot change after construction. Make the class final, make fields private and final, avoid setters, and make defensive copies of mutable inputs and outputs.

**Q25. What is the `static` keyword for fields and blocks?**
Static members belong to the class, not to instances. Static initializer blocks run once when the class loads.

**Q26. What is an inner class and what kinds exist?**
A class defined inside another. Kinds are member (non-static inner), static nested, local (inside a method), and anonymous. Non-static inner classes hold a reference to the outer instance.

**Q27. What is the `instanceof` operator?**
It tests whether an object is an instance of a type. Since Java 16, pattern matching lets you bind a variable in the same check.

**Q28. What is a `varargs` parameter?**
A parameter declared as `Type...` that accepts zero or more values. It is received as an array.

**Q29. What is the `switch` statement's support for strings and enums?**
Since Java 7, `switch` works on strings. Enums have always been supported. Switch expressions (Java 14+) return values.

**Q30. What is a `Enum` in Java?**
A special class representing a fixed set of constants. Enums can have fields, constructors, methods, and implement interfaces. They are singletons per constant and safe to compare with `==`.

### Collections

**Q31. What is the difference between `List`, `Set`, and `Map`?**
`List` is an ordered sequence that allows duplicates. `Set` holds unique elements. `Map` holds key-value pairs with unique keys. `Map` is not a subtype of `Collection`.

**Q32. What is the difference between `ArrayList` and `LinkedList`?**
`ArrayList` is backed by an array with O(1) index access and amortized O(1) append. `LinkedList` has O(1) insert and removal at known nodes, but O(n) index access. In practice `ArrayList` is usually faster.

**Q33. How does `HashMap` work internally?**
It is an array of buckets. The key's hash selects a bucket. Collisions use a linked list, converted to a red-black tree when a bucket grows beyond 8 entries and the table is large enough.

**Q34. What is the default capacity and load factor of `HashMap`?**
Default capacity is 16 and the load factor is 0.75. When the size exceeds capacity × load factor, the table doubles and rehashes.

**Q35. Can `HashMap` have a null key?**
Yes, one null key and any number of null values. `Hashtable` and `ConcurrentHashMap` do not allow nulls.

**Q36. What is the difference between `HashSet` and `TreeSet`?**
`HashSet` is unordered with O(1) average operations. `TreeSet` keeps elements sorted with O(log n) operations and needs `Comparable` or a `Comparator`.

**Q37. What is `Iterator` and what does fail-fast mean?**
An `Iterator` traverses a collection. Fail-fast iterators throw `ConcurrentModificationException` if the collection changes outside the iterator. Use `iterator.remove()` for safe removal.

**Q38. What is the difference between `Comparable` and `Comparator`?**
`Comparable` defines a single natural ordering inside the class (`compareTo`). `Comparator` is an external ordering passed in as an object.

**Q39. What is `Collections.unmodifiableList` vs `List.of`?**
`unmodifiableList` is a read-only view that reflects changes to the underlying list. `List.of` creates a truly immutable copy and rejects nulls.

**Q40. What is the difference between `Array` and `ArrayList`?**
Arrays have a fixed size and can hold primitives. `ArrayList` is resizable and holds objects only.

### Java 8–21 Basics

**Q41. What are lambda expressions?**
Anonymous functions that implement a functional interface, such as `x -> x * 2`. They capture effectively final local variables.

**Q42. What is a functional interface?**
An interface with exactly one abstract method. `@FunctionalInterface` documents the intent and makes the compiler check it.

**Q43. What is the difference between `map` and `flatMap` on a stream?**
`map` transforms each element one-to-one. `flatMap` transforms each element into a stream and flattens the results.

**Q44. What is `Optional`?**
A container that may or may not hold a value. It makes absence explicit and avoids many `null` checks. Avoid calling `get()` without checking.

**Q45. What are records (Java 16+)?**
Concise, immutable data carriers. The compiler generates the constructor, accessors, `equals`, `hashCode`, and `toString`.

---

## Intermediate

### Core Java

**Q46. How does garbage collection work at a high level?**
The GC finds unreachable objects starting from GC roots (stack references, static fields, and so on) and reclaims their memory. Most collectors are generational, based on the observation that most objects die young.

**Q47. What is a memory leak in Java?**
Objects remain reachable and are never collected, usually because of static collections, unclosed listeners, or caches without eviction.

**Q48. What is the difference between `Serializable` and `Externalizable`?**
`Serializable` is a marker interface with automatic serialization. `Externalizable` gives full control through `writeExternal` and `readExternal`. Declare `serialVersionUID`.

**Q49. Why is `transient` used?**
It excludes a field from default serialization, such as passwords or cached values.

**Q50. What is `volatile`?**
It guarantees visibility of writes across threads and prevents certain reorderings. It does not make compound operations atomic.

**Q51. What is the difference between shallow copy and deep copy?**
A shallow copy duplicates the top-level object but shares nested references. A deep copy duplicates the whole object graph. `clone()` is shallow by default.

**Q52. Why is `clone()` considered problematic?**
It requires `Cloneable`, skips constructors, and is hard to get right with final fields. Prefer copy constructors or factory methods.

**Q53. What is the `equals` contract?**
It must be reflexive, symmetric, transitive, consistent, and return false for `null`. Violating these breaks collections.

**Q54. What is the `hashCode` contract?**
Equal objects must return the same hash code during one execution. Unequal objects may share hash codes, but good distribution matters for performance.

**Q55. What is covariant return type?**
An overriding method may return a subtype of the overridden method's return type.

**Q56. What is generics type erasure?**
Generic type information is removed at compile time, so `List<String>` and `List<Integer>` share the same runtime class. This limits some operations, such as `new T[]` and `instanceof List<String>`.

**Q57. What are wildcards `? extends` and `? super`?**
`? extends T` is a producer, read-only use (PECS: producer extends). `? super T` is a consumer, write use (consumer super). Use PECS to decide.

**Q58. What is the difference between `Class.forName` and `.class`?**
`Class.forName` loads and initializes a class by name at runtime. `.class` gives a class literal at compile time without initialization.

**Q59. What is reflection and what is it used for?**
Inspecting and manipulating classes, fields, and methods at runtime. Frameworks like Spring and Hibernate use it. It is slower and bypasses compile-time checks.

**Q60. What is an annotation?**
Metadata attached to code. Retention determines whether it lives in source, class files, or at runtime. Custom annotations are declared with `@interface`.

**Q61. What is `Object.wait()`, `notify()`, and why must they be called in a synchronized block?**
They coordinate threads on a monitor. Calling them without owning the lock throws `IllegalMonitorStateException`. Waits should be in a loop that checks the condition, because of spurious wakeups.

**Q62. What is the difference between `Thread.sleep` and `Object.wait`?**
`sleep` pauses without releasing locks. `wait` releases the monitor and waits for notification.

**Q63. What is a daemon thread?**
A background thread that does not keep the JVM alive. The JVM exits when only daemon threads remain.

### Collections

**Q64. What is `ConcurrentModificationException` and how do you avoid it?**
Thrown by fail-fast iterators when the collection changes during iteration. Avoid it with `iterator.remove()`, `removeIf`, or a concurrent collection.

**Q65. Compare `HashMap`, `LinkedHashMap`, and `TreeMap`.**
`HashMap` is unordered. `LinkedHashMap` keeps insertion or access order. `TreeMap` keeps keys sorted with O(log n) operations.

**Q66. What is `LinkedHashMap` access order used for?**
Implementing an LRU cache by overriding `removeEldestEntry`.

**Q67. What is the difference between `Map.get` and `Map.getOrDefault`?**
`getOrDefault` returns a default if the key is absent. `get` returns `null`. Neither inserts.

**Q68. How does `TreeMap` order elements?**
By natural ordering or a `Comparator`. It is a red-black tree. Keys must be mutually comparable and the comparator must be consistent with `equals`.

**Q69. What is `PriorityQueue` and is it sorted when iterated?**
A min-heap by default. Its `iterator` does not return elements in sorted order. Only `poll` returns the smallest.

**Q70. What is `ArrayDeque` and why prefer it over `Stack`?**
A resizable circular array deque. `Stack` extends the synchronized `Vector`, and `ArrayDeque` is faster for stack and queue use.

**Q71. What does `Arrays.asList` return and what are its limits?**
A fixed-size list backed by the array. `add` and `remove` throw `UnsupportedOperationException`, but `set` writes through to the array.

**Q72. How do you sort a list of objects by multiple fields?**
Use `Comparator.comparing(Person::getAge).thenComparing(Person::getName)`.

**Q73. What is `EnumMap` and when is it used?**
A map keyed by enum constants, implemented as an array. It is faster and more compact than `HashMap`.

**Q74. What is `WeakHashMap`?**
A map whose keys are weak references. Entries are removed when the key is no longer strongly referenced elsewhere.

**Q75. What is `CopyOnWriteArrayList` and its trade-off?**
Writes copy the underlying array. Reads and iteration are lock-free and never throw `ConcurrentModificationException`. It suits read-heavy, rarely-written lists such as listener lists.

### Concurrency

**Q76. What is the difference between a process and a thread?**
A process has its own address space. Threads share memory within a process and are cheaper to create and switch.

**Q77. What are the ways to create a thread in Java?**
Extend `Thread`, implement `Runnable`, or use `Callable` with an executor. Executors are preferred over raw threads.

**Q78. What is `synchronized` and what does it lock?**
An instance method locks `this`. A static method locks the class object. A synchronized block locks the given object. It provides mutual exclusion and visibility.

**Q79. What is a race condition? Give an example.**
When the result depends on the timing of threads. Example: two threads increment a shared `int` with `count++`, which is read, modify, write, and can lose updates.

**Q80. What is the difference between `Runnable` and `Callable`?**
`Runnable.run` returns nothing and cannot throw checked exceptions. `Callable.call` returns a value and can throw.

**Q81. What is `ExecutorService` and why use it?**
A managed thread pool. It decouples task submission from thread management, reuses threads, and bounds concurrency.

**Q82. What is the difference between `submit` and `execute`?**
`execute` takes a `Runnable` and returns nothing. `submit` returns a `Future` and captures exceptions from the task.

**Q83. What is a `Future`?**
A handle to a pending result. `get()` blocks until completion. Use `CompletableFuture` for non-blocking composition.

**Q84. What is `CompletableFuture` used for?**
Composing asynchronous steps with `thenApply`, `thenCompose`, `allOf`, and `exceptionally`. It avoids blocking on `Future.get`.

**Q85. What is a deadlock and how do you avoid it?**
Two or more threads each hold a lock and wait for the other. Avoid it by acquiring locks in a consistent order, using timeouts with `tryLock`, and keeping critical sections small.

**Q86. What is `AtomicInteger` and why use it?**
A lock-free integer with atomic operations like `incrementAndGet` and `compareAndSet`. It uses hardware CAS.

**Q87. What is `ReentrantLock` and how does it differ from `synchronized`?**
An explicit lock with `tryLock`, timed and interruptible acquisition, fairness, and multiple conditions. It must be released in `finally`.

**Q88. What is `CountDownLatch`?**
A one-time gate. Threads wait until a count reaches zero. It is not reusable; use `CyclicBarrier` or `Phaser` for repeated phases.

### JVM and Memory

**Q89. What are the main JVM memory areas?**
Heap (objects), metaspace (class metadata, replacing PermGen in Java 8+), thread stacks (frames and local variables), program counter registers, and native method stacks.

**Q90. What causes `StackOverflowError` and `OutOfMemoryError`?**
Stack overflow comes from deep or infinite recursion. `OutOfMemoryError` comes from heap or metaspace exhaustion, including large allocations or leaks.

**Q91. What are common JVM flags for heap size?**
`-Xms` sets initial heap, `-Xmx` sets maximum heap, and `-XX:MaxMetaspaceSize` limits metaspace.

**Q92. What is class loading order?**
Bootstrap, then platform, then application class loaders, following parent delegation. Each loader asks its parent first.

**Q93. What is the difference between `Stack` and `Heap` memory?**
Stack holds method frames and primitive locals per thread. Heap holds objects shared across threads and managed by the GC.

### Streams

**Q94. What is the difference between intermediate and terminal operations?**
Intermediate operations (`map`, `filter`) are lazy and return a stream. Terminal operations (`collect`, `forEach`) trigger processing.

**Q95. What is the difference between `Stream.reduce` and `Collectors.reducing`?**
`reduce` combines elements into a single value directly on a stream. `Collectors.reducing` is a collector used inside `collect`, which is useful in grouping.

---

## Advanced

### Core Java and JVM

**Q96. How does the JIT compiler affect performance?**
Hot methods are compiled to native code by C1 and C2 after profiling. Warm-up matters for benchmarks, which should use JMH.

**Q97. What is escape analysis?**
The JIT determines whether an object escapes a method. If not, it can be allocated on the stack or scalar-replaced, which reduces GC pressure.

**Q98. Explain G1 GC at a high level.**
G1 divides the heap into regions and collects regions with the most garbage first, aiming for pause-time goals with `-XX:MaxGCPauseMillis`. It is the default collector since Java 9.

**Q99. What are ZGC and Shenandoah?**
Low-pause collectors that do most work concurrently. ZGC targets sub-millisecond pauses with large heaps. Both suit latency-sensitive services.

**Q100. What is a safepoint?**
A point where all threads pause so the JVM can perform operations such as some GC phases. Long time-to-safepoint can hurt latency.

**Q101. How do you diagnose a high CPU Java process?**
Get the PID, use `top -H` to find the thread, convert the thread ID to hex, and match it in a thread dump from `jstack` or `jcmd Thread.print`.

**Q102. What are the main tools for JVM diagnostics?**
`jcmd`, `jstack`, `jmap`, `jstat`, Java Flight Recorder (`JFR`), VisualVM, and heap dumps analyzed with Eclipse MAT.

**Q103. What is the Java Memory Model and happens-before?**
The JMM defines when writes by one thread are visible to reads in another. Happens-before relations come from `synchronized`, `volatile`, thread start and join, and final field semantics.

**Q104. What is false sharing?**
Two threads write to different variables on the same cache line, causing cache invalidation. Fix with padding or `@Contended` in internal code.

**Q105. What is the `ForkJoinPool` and work stealing?**
A pool where idle workers steal tasks from busy workers' deques. It powers `parallelStream` and `CompletableFuture` defaults.

**Q106. What are virtual threads (Java 21)?**
Lightweight threads managed by the JVM and mounted on carrier threads. They let you write blocking code at high concurrency. Avoid pinning, such as blocking inside `synchronized`.

**Q107. What is thread pinning with virtual threads?**
A virtual thread stays on its carrier when blocked inside `synchronized` or a native frame, which reduces scalability. Replace with `ReentrantLock` where needed.

**Q108. What is `StructuredTaskScope`?**
A preview API in Java 21 that treats subtasks as a unit: they start and finish together, and failures cancel siblings.

### Concurrency

**Q109. How does `ConcurrentHashMap` work in Java 8+?**
Uses CAS for empty bins and `synchronized` on the bin head for updates. Reads are lock-free. It does not allow nulls.

**Q110. What is the difference between `Semaphore` and `Lock`?**
A `Semaphore` allows up to N permits, so it limits concurrency. A lock allows one owner.

**Q111. What is a `BlockingQueue` and its use?**
A queue that blocks when full or empty. It implements producer-consumer. `ArrayBlockingQueue` is bounded, and `LinkedBlockingQueue` can be bounded or unbounded.

**Q112. How should you size a thread pool?**
CPU-bound work: about the number of cores. I/O-bound work: cores × (1 + wait/compute ratio), or measure. Always bound the queue to avoid memory exhaustion.

**Q113. What happens when a `ThreadPoolExecutor` is saturated?**
It creates threads up to `maximumPoolSize`, queues tasks, and then applies the rejection policy, such as `AbortPolicy` or `CallerRunsPolicy`.

**Q114. What is `ThreadLocal` and what are its pitfalls?**
Per-thread variables. In pools, values leak between tasks unless removed. Memory leaks happen in app servers if not cleaned up.

**Q115. What is the ABA problem?**
A CAS sees value A, then another thread changes it to B and back to A, so the CAS wrongly succeeds. Fix with `AtomicStampedReference`.

**Q116. What is the difference between `wait/notify` and `Condition`?**
`Condition` belongs to a `ReentrantLock` and supports multiple wait-sets per lock, which avoids spurious wakeups for unrelated waiters.

**Q117. What is `ScheduledExecutorService`?**
Runs tasks after a delay or periodically with `scheduleAtFixedRate` or `scheduleWithFixedDelay`. Exceptions in periodic tasks cancel future runs silently, so catch them.

### Streams and Functional

**Q118. Are streams reusable?**
No. A stream can be consumed once. Recreate it from the source if you need another pass.

**Q119. How does `parallelStream` work and when is it a bad idea?**
It splits work on the common `ForkJoinPool`. It is bad for small data, blocking I/O, shared mutable state, or ordered side effects.

**Q120. What is the difference between `Collectors.toMap` and `groupingBy`?**
`toMap` throws on duplicate keys unless a merge function is given. `groupingBy` builds lists or other collectors per key.

**Q121. What is short-circuiting in streams?**
Operations like `findFirst`, `anyMatch`, and `limit` stop early. Infinite streams are safe with them.

**Q122. How does `Stream.iterate` with a predicate work?**
`Stream.iterate(seed, hasNext, next)` (Java 9+) stops when `hasNext` returns false, so it is finite.

### Java 9–21 Features

**Q123. What are sealed classes?**
Classes and interfaces that restrict which classes may extend them using `permits`. Combined with pattern matching in `switch`, they enable exhaustive checks.

**Q124. What is pattern matching for `switch`?**
Java 21 allows type patterns, record patterns, and guards (`when`) in `switch`, and the compiler checks exhaustiveness for sealed types.

**Q125. What are text blocks?**
Multi-line string literals with `"""`. Indentation is stripped based on the closing delimiter.

**Q126. What is `var` and where can it be used?**
Local variable type inference (Java 10). It applies to locals, enhanced `for`, and `try` resources, but not fields or method signatures.

**Q127. What are the module system's main benefits?**
Strong encapsulation of packages and explicit dependencies through `module-info.java`. It shrinks runtime images with `jlink`.

**Q128. What is `Optional` best practice?**
Use it as a return type, not for fields or parameters. Prefer `orElseGet` over `orElse` when the default is expensive. Avoid `Optional.get` without a check.

**Q129. What is the difference between `List.copyOf` and `new ArrayList<>(list)`?**
`List.copyOf` returns an immutable copy and rejects nulls. The `ArrayList` constructor returns a mutable copy.

**Q130. What are `HttpClient` and its improvements?**
Java 11's standard HTTP/2 client with async support through `sendAsync`. It replaces `HttpURLConnection` for modern use.

**Q131. What are the Java 17 LTS highlights?**
Sealed classes, pattern matching for `instanceof`, records, text blocks, and strong encapsulation by default.

**Q132. What are the Java 21 LTS highlights?**
Virtual threads, record patterns, pattern matching for `switch`, sequenced collections (`getFirst`, `reversed`), and the generational ZGC.

**Q133. What is the sequenced collections API?**
Java 21 adds `SequencedCollection`, `SequencedSet`, and `SequencedMap` with `getFirst`, `getLast`, `reversed`, and `addFirst`, giving consistent access to ends.

**Q134. How do you benchmark Java code correctly?**
Use JMH, which handles warm-up, dead-code elimination, and forks. Hand-written timers measure JIT artifacts.

**Q135. What is the difference between `Stream.toList()` and `Collectors.toList()`?**
`Stream.toList()` (Java 16+) returns an unmodifiable list and allows nulls. `Collectors.toList()` returns a mutable `ArrayList`.

---

## Architect

### Spring Boot (Senior)

**Q136. How does Spring Boot auto-configuration work?**
Conditional `@Configuration` classes are registered through `META-INF/spring/...AutoConfiguration.imports`. `@ConditionalOnClass` and `@ConditionalOnMissingBean` back off when you provide your own beans.

**Q137. What does `@Transactional` do internally and what are its pitfalls?**
Spring wraps the bean in a proxy that begins and commits or rolls back transactions. Pitfalls: self-invocation bypasses the proxy, only `RuntimeException` rolls back by default, and it must be `public` on proxied beans.

**Q138. Compare JDK dynamic proxies and CGLIB proxies in Spring.**
JDK proxies need an interface. CGLIB subclasses the target class. Spring Boot defaults to CGLIB for consistency.

**Q139. How does Spring resolve circular dependencies?**
Constructor injection fails fast on cycles. Setter and field injection can resolve early references through singleton caches. Spring Boot 2.6+ disables circular references by default.

**Q140. What are bean scopes and what is the danger with singletons?**
Singleton (default), prototype, request, and session. Singletons with mutable state are not thread-safe. Prototype beans injected into singletons are created only once unless you use a provider.

**Q141. What is the difference between `@Component`, `@Service`, `@Repository`, and `@Controller`?**
They are all stereotypes for component scanning. `@Repository` adds exception translation to `DataAccessException`. `@Controller` and `@RestController` map web requests.

**Q142. How do you handle exceptions globally in Spring MVC?**
Use `@ControllerAdvice` with `@ExceptionHandler` and return `ProblemDetail` (RFC 7807) for consistent error responses.

**Q143. How does Spring Data JPA avoid N+1 queries?**
Use `JOIN FETCH`, `@EntityGraph`, or batch fetching (`hibernate.default_batch_fetch_size`). Monitor SQL logs and use projections for read models.

**Q144. What is the difference between `JpaRepository.save` and `saveAndFlush`?**
`save` may defer the SQL until flush or commit. `saveAndFlush` forces the SQL immediately, which surfaces constraint errors early.

**Q145. What are the pitfalls of open-session-in-view?**
It keeps the database session open through rendering, which hides N+1 queries and holds connections. Disable with `spring.jpa.open-in-view=false` in APIs.

**Q146. How do you secure a Spring Boot REST API?**
Use Spring Security with OAuth2 or JWT resource-server support, method security with `@PreAuthorize`, CSRF rules for browser clients, and secrets from a vault.

**Q147. What is Spring Boot Actuator and what should be exposed?**
Operational endpoints for health, metrics, and info. Expose only `health` and `prometheus` publicly. Protect or disable the rest in production.

**Q148. How do you configure connection pools?**
HikariCP is the default. Size the pool based on DB capacity: roughly `(core_count × 2) + effective_spindles`, then load-test. Set timeouts and max lifetime below DB-side limits.

**Q149. How does `@Async` work and what are its pitfalls?**
It runs methods on a `TaskExecutor` through a proxy. Pitfalls: self-invocation, losing the security or MDC context, and unbounded default executors. Configure a bounded pool.

**Q150. What is the role of `WebClient` versus `RestTemplate`?**
`RestTemplate` is in maintenance mode. `WebClient` is reactive and non-blocking, and it can also be used in blocking mode.

### Microservices

**Q151. What is the saga pattern and when do you choose orchestration over choreography?**
Sagas coordinate distributed transactions through compensating actions. Choreography suits simple flows with few services. Orchestration suits complex flows that need visibility, timeouts, and centralized error handling.

**Q152. How does the transactional outbox guarantee events are published?**
Write business data and an outbox row in one local transaction. A relay or CDC connector publishes outbox rows to the broker and marks them sent. Consumers must be idempotent because delivery is at-least-once.

**Q153. What is the difference between at-least-once, at-most-once, and exactly-once delivery?**
At-least-once may duplicate, at-most-once may drop, and exactly-once requires idempotent processing plus transactional coordination. True exactly-once across systems is usually achieved as effectively-once.

**Q154. How do you design idempotent consumers?**
Store processed message IDs in a dedupe table in the same transaction as the side effect. Use natural idempotency where possible, such as upserts with versions.

**Q155. What is the circuit breaker pattern and its states?**
Closed (calls pass), open (calls fail fast), and half-open (trial calls). It stops cascading failures. Resilience4j implements it with sliding windows and failure thresholds.

**Q156. How do bulkhead and rate limiter patterns differ from circuit breaker?**
Bulkhead isolates resources by limiting concurrent calls per dependency. Rate limiter caps throughput. Circuit breaker stops calls after failures. They are often combined.

**Q157. How do you do distributed tracing?**
Propagate trace context (W3C `traceparent`) across calls. Use OpenTelemetry to emit spans and export them to Jaeger, Tempo, or a vendor backend.

**Q158. What is API versioning and how do you evolve contracts safely?**
Choose URL, header, or media-type versioning. Make additive changes, use tolerant readers, avoid breaking field renames, and use consumer-driven contract tests.

**Q159. What is the strangler fig pattern?**
Incrementally replace a legacy system by routing functionality to new services behind a facade, until the legacy is retired.

**Q160. How do you handle data consistency across services?**
Keep one database per service, use sagas or events for cross-service workflows, and accept eventual consistency with explicit compensations. Avoid distributed transactions such as 2PC for most cases.

**Q161. What is CQRS and when is it worth the complexity?**
Separate command (write) and query (read) models. Worth it when reads and writes have very different scaling or shape needs, or when read models need denormalized views.

**Q162. How do you design for multi-region deployments?**
Pick active-passive or active-active based on RTO and RPO. Replicate data asynchronously, route with latency-based DNS, and handle conflicts explicitly.

**Q163. What are the main anti-patterns in microservices?**
A distributed monolith, shared databases, chatty synchronous call chains, too-fine-grained services, and missing observability.

**Q164. How do you approach capacity planning for a Java service?**
Measure per-instance throughput under load with realistic data, identify the bottleneck (CPU, GC, pool size, DB), and scale horizontally with autoscaling on the right metric. Leave headroom for failover.

**Q165. How do you explain a trade-off decision to stakeholders as an architect?**
State the options, the criteria (cost, latency, risk, team skill), the chosen option with reasons, what you rejected and why, and what would change the decision. Record it as an ADR.

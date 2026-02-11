# Reactive Programming & Pagination Guide

> A comprehensive knowledge base for understanding reactive concepts and pagination strategies in the Spring-Quora-Reactive-App.

---

## Table of Contents

1. [Reactive Programming Concepts](#reactive-programming-concepts)
2. [Core Reactive Types](#core-reactive-types)
3. [Reactive Operators](#reactive-operators)
4. [Pagination Strategies](#pagination-strategies)
   - [Offset-Based Pagination](#1-offset-based-pagination)
   - [Cursor-Based Pagination](#2-cursor-based-pagination)
5. [When to Use Which Strategy](#when-to-use-which-strategy)
6. [Code References](#code-references)

---

## Reactive Programming Concepts

This application uses **Spring WebFlux** with **Project Reactor** for reactive programming. Unlike traditional blocking I/O, reactive programming is:

- **Non-blocking**: Threads don't wait for operations to complete
- **Asynchronous**: Operations execute independently
- **Backpressure-aware**: Consumers control the rate of data flow
- **Declarative**: You describe what you want, not how to do it

### Reactive Flow

```
Client Request → Controller → Service → Repository → MongoDB
                     ↓            ↓           ↓
                  Mono/Flux   Mono/Flux   Mono/Flux
                     ↓            ↓           ↓
               Non-blocking reactive stream flows back to client
```

---

## Core Reactive Types

### Mono<T>

Emits **0 or 1** element. Used for single results.

```java
// Example: Creating a single question
public Mono<QuestionResponseDTO> createQuestion(QuestionRequestDTO questionRequestDTO) {
    return questionRepository.save(question)
        .map(QuestionAdapter::toQuestionResponseDTO);
}
```

**File Reference:** [`QuestionService.java:29`](../src/main/java/com/example/demo/services/QuestionService.java#L29)

### Flux<T>

Emits **0 to N** elements. Used for collections/streams.

```java
// Example: Finding multiple questions
Flux<Question> findByTitleOrContentContainingIgnoreCase(String searchTerm, Pageable pageable);
```

**File Reference:** [`QuestionRepository.java:21`](../src/main/java/com/example/demo/repositories/QuestionRepository.java#L21)

### Comparison Table

| Type | Cardinality | Use Case | Example |
|------|-------------|----------|---------|
| `Mono<T>` | 0 or 1 | Single entity operations | Create, Get by ID, Update |
| `Flux<T>` | 0 to N | Collection operations | List all, Search, Stream |

---

## Reactive Operators

### Key Operators Used in This Project

| Operator | Purpose | Example in Code |
|----------|---------|-----------------|
| `.map()` | Transform emitted item | [`.map(QuestionAdapter::toQuestionResponseDTO)`](../src/main/java/com/example/demo/services/QuestionService.java#L39) |
| `.zipWith()` | Combine two Monos in parallel | [`.zipWith()`](../src/main/java/com/example/demo/services/QuestionService.java#L47) |
| `.collectList()` | Convert Flux to Mono<List> | [`.collectList()`](../src/main/java/com/example/demo/services/QuestionService.java#L50) |
| `.take()` | Limit number of elements | [`.take(size)`](../src/main/java/com/example/demo/services/QuestionService.java#L83) |
| `.doOnSuccess()` | Side effect on success | [`.doOnSuccess(response -> ...)`](../src/main/java/com/example/demo/services/QuestionService.java#L40) |
| `.doOnError()` | Side effect on error | [`.doOnError(error -> ...)`](../src/main/java/com/example/demo/services/QuestionService.java#L41) |

### Operator Examples

#### map() - Transform Data
```java
questionRepository.save(question)
    .map(QuestionAdapter::toQuestionResponseDTO)  // Convert entity to DTO
```

#### zipWith() - Combine Results
```java
questionRepository.countByTitleOrContentContainingIgnoreCase(searchTerm)
    .zipWith(
        questionRepository.findByTitleOrContentContainingIgnoreCase(searchTerm, pageable)
            .collectList()
    )
    .map(tuple -> {
        Long count = tuple.getT1();      // First Mono result (count)
        List<Question> list = tuple.getT2(); // Second Mono result (list)
        // Combine into response
    })
```

#### collectList() - Flux to Mono<List>
```java
questionsFlux
    .collectList()  // Flux<Question> → Mono<List<Question>>
    .map(questions -> buildResponse(questions))
```

---

## Pagination Strategies

This application implements **TWO pagination strategies** for different use cases.

---

### 1. Offset-Based Pagination

Used for **search functionality** where users expect page numbers and total counts.

**Endpoint:** `GET /api/questions/search?query=term&page=0&size=10`

**Implementation:** [`QuestionService.searchQuestions()`](../src/main/java/com/example/demo/services/QuestionService.java#L45)

#### How It Works

```
Request: GET /api/questions/search?query=spring&page=1&size=10

1. Count total matching records
   └── countByTitleOrContentContainingIgnoreCase("spring")

2. Fetch paginated results
   └── findByTitleOrContentContainingIgnoreCase("spring", PageRequest.of(1, 10))

3. Combine using zipWith
   └── Returns both count and data together
```

#### Code Example

```java
@Override
public Mono<PaginatedQuestionResponseDTO> searchQuestions(String searchTerm, int page, int size) {
    return questionRepository.countByTitleOrContentContainingIgnoreCase(searchTerm)
        .zipWith(
            questionRepository.findByTitleOrContentContainingIgnoreCase(searchTerm, PageRequest.of(page, size))
                .map(QuestionAdapter::toQuestionResponseDTO)
                .collectList()
        )
        .map(tuple -> {
            long totalRecords = tuple.getT1();
            List<QuestionResponseDTO> questions = tuple.getT2();

            int totalPages = (int) Math.ceil((double) totalRecords / size);
            Integer nextPage = (page + 1) < totalPages ? page + 1 : null;
            Integer prevPage = page > 0 ? page - 1 : null;

            return PaginatedQuestionResponseDTO.builder()
                .data(questions)
                .offsetPagination(PaginatedQuestionResponseDTO.OffsetPaginationInfo.builder()
                    .totalRecords(totalRecords)
                    .currentPage(page)
                    .totalPages(totalPages)
                    .nextPage(nextPage)
                    .prevPage(prevPage)
                    .build())
                .build();
        });
}
```

#### Response Structure

```json
{
  "data": [
    { "id": "1", "title": "What is Spring WebFlux?", "content": "..." },
    { "id": "2", "title": "How to use Reactor?", "content": "..." }
  ],
  "offsetPagination": {
    "totalRecords": 150,
    "currentPage": 1,
    "totalPages": 15,
    "nextPage": 2,
    "prevPage": 0
  }
}
```

#### Pros & Cons

| ✅ Advantages | ❌ Disadvantages |
|--------------|------------------|
| Jump to any page | Performance degrades with high offset (e.g., page=10000) |
| Shows total pages | Can miss/duplicate data if records change during pagination |
| Familiar to users | Requires COUNT query (expensive on large collections) |
| Good for SEO URLs | Database must scan and skip offset rows |

---

### 2. Cursor-Based Pagination

Used for **feeds and infinite scroll** where consistent performance and real-time data matter.

**Endpoint:** `GET /api/questions?cursor=2024-01-01T10:00:00&size=10`

**Implementation:** [`QuestionService.getAllQuestions()`](../src/main/java/com/example/demo/services/QuestionService.java#L76)

#### How It Works

```
First Request: GET /api/questions?size=10
└── No cursor provided → Fetch first 10 records ordered by createdAt

Response includes: nextCursor = "2024-01-01T10:00:00"

Next Request: GET /api/questions?cursor=2024-01-01T10:00:00&size=10
└── Fetch records where createdAt > cursor timestamp
```

#### Code Example

```java
@Override
public Mono<PaginatedQuestionResponseDTO> getAllQuestions(String cursor, int size) {
    Pageable pageable = PageRequest.of(0, size);
    Flux<QuestionResponseDTO> questionsFlux;

    if(!CursorUtils.isValidCursor(cursor)) {
        // First page - no cursor
        questionsFlux = questionRepository.findTop10ByOrderByCreatedAtAsc()
            .take(size)
            .map(QuestionAdapter::toQuestionResponseDTO);
    } else {
        // Subsequent pages - use cursor
        LocalDateTime cursorTimeStamp = CursorUtils.parseCursor(cursor);
        questionsFlux = questionRepository.findByCreatedAtGreaterThanOrderByCreatedAtAsc(cursorTimeStamp, pageable)
            .map(QuestionAdapter::toQuestionResponseDTO);
    }

    return questionsFlux
        .collectList()
        .map(questions -> {
            LocalDateTime nextCursor = null;
            boolean hasMore = false;

            if (!questions.isEmpty()) {
                QuestionResponseDTO lastQuestion = questions.get(questions.size() - 1);
                nextCursor = lastQuestion.getCreatedAt();
                hasMore = questions.size() >= size;
            }

            return PaginatedQuestionResponseDTO.builder()
                .data(questions)
                .pagination(PaginatedQuestionResponseDTO.PaginationInfo.builder()
                    .nextCursor(nextCursor)
                    .hasMore(hasMore)
                    .build())
                .build();
        });
}
```

#### Cursor Utility

The [`CursorUtils`](../src/main/java/com/example/demo/utils/CursorUtils.java) class handles cursor validation and parsing:

```java
public class CursorUtils {

    public static boolean isValidCursor(String cursor) {
        if(cursor == null || cursor.isEmpty()) {
            return false;
        }
        try {
            LocalDateTime.parse(cursor);  // ISO-8601 format
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static LocalDateTime parseCursor(String cursor) {
        if(!isValidCursor(cursor)) {
            throw new IllegalArgumentException("Invalid cursor");
        }
        return LocalDateTime.parse(cursor);
    }
}
```

#### Response Structure

```json
{
  "data": [
    { "id": "1", "title": "Question 1", "createdAt": "2024-01-01T10:00:00" },
    { "id": "2", "title": "Question 2", "createdAt": "2024-01-01T11:00:00" }
  ],
  "pagination": {
    "nextCursor": "2024-01-01T11:00:00",
    "hasMore": true
  }
}
```

#### Pros & Cons

| ✅ Advantages | ❌ Disadvantages |
|--------------|------------------|
| Consistent O(1) performance | Cannot jump to arbitrary pages |
| No missing/duplicate data | No total count information |
| Works well with real-time data | Requires unique, ordered field (createdAt) |
| Efficient for infinite scroll | Client must track cursor state |
| No expensive COUNT query | Not SEO-friendly URLs |

---

## When to Use Which Strategy

| Scenario | Recommended Strategy | Reason |
|----------|---------------------|--------|
| **Search results** | Offset-based | Users expect page numbers and total results |
| **Infinite scroll feeds** | Cursor-based | Efficient, consistent, no duplicates |
| **Real-time data streams** | Cursor-based | New records don't affect pagination |
| **Admin panels** | Offset-based | Need total counts and page navigation |
| **Large datasets (millions)** | Cursor-based | Avoids OFFSET performance degradation |
| **SEO-friendly URLs** | Offset-based | Clean URLs like `/page/2` |
| **Mobile apps** | Cursor-based | Better for pull-to-refresh and infinite scroll |

---

## Code References

### Key Files

| File | Purpose |
|------|---------|
| [`QuestionController.java`](../src/main/java/com/example/demo/controllers/QuestionController.java) | REST endpoints |
| [`QuestionService.java`](../src/main/java/com/example/demo/services/QuestionService.java) | Business logic with reactive operators |
| [`QuestionRepository.java`](../src/main/java/com/example/demo/repositories/QuestionRepository.java) | Reactive MongoDB repository |
| [`PaginatedQuestionResponseDTO.java`](../src/main/java/com/example/demo/dto/PaginatedQuestionResponseDTO.java) | Response DTOs for both pagination types |
| [`CursorUtils.java`](../src/main/java/com/example/demo/utils/CursorUtils.java) | Cursor validation and parsing |
| [`QuestionAdapter.java`](../src/main/java/com/example/demo/adapter/QuestionAdapter.java) | Entity to DTO conversion |

### Repository Methods

```java
// Offset-based pagination
Flux<Question> findByTitleOrContentContainingIgnoreCase(String searchTerm, Pageable pageable);
Mono<Long> countByTitleOrContentContainingIgnoreCase(String searchTerm);

// Cursor-based pagination
Flux<Question> findTop10ByOrderByCreatedAtAsc();
Flux<Question> findByCreatedAtGreaterThanOrderByCreatedAtAsc(LocalDateTime cursor, Pageable pageable);
```

---

## Quick Reference Card

### Reactive Types
```
Mono<T>   → Single result (0 or 1)
Flux<T>   → Multiple results (0 to N)
```

### Pagination Endpoints
```
Offset:  GET /api/questions/search?query=term&page=0&size=10
Cursor:  GET /api/questions?cursor=2024-01-01T10:00:00&size=10
```

### Response Fields
```
Offset:  totalRecords, currentPage, totalPages, nextPage, prevPage
Cursor:  nextCursor, hasMore
```

---

*Last updated: February 2026*

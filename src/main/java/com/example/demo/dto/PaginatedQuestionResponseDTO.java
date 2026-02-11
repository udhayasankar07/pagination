package com.example.demo.dto;

import java.time.LocalDateTime;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaginatedQuestionResponseDTO {

    private List<QuestionResponseDTO> data;

    private PaginationInfo pagination;

    private OffsetPaginationInfo offsetPagination;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PaginationInfo {

        private LocalDateTime nextCursor;

        private Boolean hasMore;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OffsetPaginationInfo {

        private long totalRecords;
        private int currentPage;
        private int totalPages;
        private Integer nextPage;
        private Integer prevPage;
    }
}

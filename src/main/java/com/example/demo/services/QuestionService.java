package com.example.demo.services;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.example.demo.adapter.QuestionAdapter;
import com.example.demo.dto.PaginatedQuestionResponseDTO;
import com.example.demo.dto.QuestionRequestDTO;
import com.example.demo.dto.QuestionResponseDTO;
import com.example.demo.models.Question;
import com.example.demo.repositories.QuestionRepository;
import com.example.demo.utils.CursorUtils;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
@RequiredArgsConstructor
public class QuestionService implements IQuestionService {

    private final QuestionRepository questionRepository;
    
    @Override
    public Mono<QuestionResponseDTO> createQuestion(QuestionRequestDTO questionRequestDTO) {

        Question question = Question.builder()
            .title(questionRequestDTO.getTitle())
            .content(questionRequestDTO.getContent())
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();

        return questionRepository.save(question)
        .map(QuestionAdapter::toQuestionResponseDTO)
        .doOnSuccess(response -> System.out.println("Question created successfully: " + response))
        .doOnError(error -> System.out.println("Error creating question: " + error));
    }

    @Override
    public Flux<QuestionResponseDTO> createQuestions(List<QuestionRequestDTO> questionRequestDTOs) {
        LocalDateTime now = LocalDateTime.now();
        
        List<Question> questions = questionRequestDTOs.stream()
            .map(dto -> Question.builder()
                .title(dto.getTitle())
                .content(dto.getContent())
                .createdAt(now)
                .updatedAt(now)
                .build())
            .toList();

        return questionRepository.saveAll(questions)
            .map(QuestionAdapter::toQuestionResponseDTO)
            .doOnNext(response -> System.out.println("Question created successfully: " + response))
            .doOnError(error -> System.out.println("Error creating questions: " + error));
    }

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
            })
            .doOnError(error -> System.out.println("Error searching questions: " + error))
            .doOnSuccess((PaginatedQuestionResponseDTO response) -> System.out.println("Questions searched successfully"));
    }

    @Override
    public Mono<PaginatedQuestionResponseDTO> getAllQuestions(String cursor, int size) {
        Pageable pageable = PageRequest.of(0, size);

        Flux<QuestionResponseDTO> questionsFlux;

        if(!CursorUtils.isValidCursor(cursor)) {
            questionsFlux = questionRepository.findTop10ByOrderByCreatedAtAsc()
            .take(size)
            .map(QuestionAdapter::toQuestionResponseDTO);
        } else {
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
            })
            .doOnError(error -> System.out.println("Error fetching questions: " + error))
            .doOnSuccess(response -> System.out.println("Questions fetched successfully"));
    }
}

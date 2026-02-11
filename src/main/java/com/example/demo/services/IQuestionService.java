package com.example.demo.services;

import com.example.demo.dto.PaginatedQuestionResponseDTO;
import com.example.demo.dto.QuestionRequestDTO;
import com.example.demo.dto.QuestionResponseDTO;
import com.example.demo.models.Question;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;

public interface IQuestionService {
    
    public Mono<QuestionResponseDTO> createQuestion(QuestionRequestDTO questionRequestDTO);

    public Flux<QuestionResponseDTO> createQuestions(List<QuestionRequestDTO> questionRequestDTOs);

    public Mono<PaginatedQuestionResponseDTO> searchQuestions(String searchTerm, int page, int size);

    public Mono<PaginatedQuestionResponseDTO> getAllQuestions(String cursor, int size);
}

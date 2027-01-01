package com.quizly.quizservice.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;

@Configuration
public class FallbackAiConfig {

    private static final Logger log = LoggerFactory.getLogger(FallbackAiConfig.class);

    @Bean
    @Primary
    @ConditionalOnProperty(name = "ai.mock.chat", havingValue = "true", matchIfMissing = true)
    public ChatModel chatModel() {
        log.warn("Initializing Mock ChatModel (ai.mock.chat=true). Set AI_MOCK_CHAT=false and OPENAI_API_KEY for live LLM.");
        return new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                String promptText = prompt != null ? prompt.getContents() : "";
                String mockText = generateMockResponse(promptText);
                return new ChatResponse(List.of(new Generation(new AssistantMessage(mockText))));
            }
        };
    }

    @Bean
    @Primary
    @ConditionalOnProperty(name = "ai.mock.vectorstore", havingValue = "true", matchIfMissing = true)
    public VectorStore vectorStore() {
        log.warn("Initializing Mock VectorStore (ai.mock.vectorstore=true). Set AI_MOCK_VECTORSTORE=false for Qdrant.");
        return (VectorStore) Proxy.newProxyInstance(
                VectorStore.class.getClassLoader(),
                new Class<?>[]{VectorStore.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "similaritySearch" -> List.of(
                            new Document("Mock question context from local vector store fallback.", Map.of("source", "mock")));
                    case "getName" -> "MockVectorStore";
                    case "equals" -> proxy == (args != null && args.length > 0 ? args[0] : null);
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "MockVectorStore";
                    default -> null;
                }
        );
    }

    private static String generateMockResponse(String prompt) {
        String lower = prompt != null ? prompt.toLowerCase() : "";
        if (lower.contains("explain why the correct answer") || lower.contains("educational explanation")) {
            return "AI Explanation (Mock): The correct answer aligns with standard software engineering and Spring microservices patterns.";
        }
        if (lower.contains("json array") || lower.contains("exact keys")) {
            return """
                    [
                      {
                        "question": "What is Spring Cloud Config Server used for?",
                        "optionA": "Service Discovery",
                        "optionB": "Centralized configuration management",
                        "optionC": "Load balancing",
                        "optionD": "Distributed tracing",
                        "correctAnswer": "Centralized configuration management",
                        "topic": "Spring Cloud Config"
                      },
                      {
                        "question": "Which annotation enables service registration in Eureka?",
                        "optionA": "@EnableEurekaServer",
                        "optionB": "@EnableDiscoveryClient",
                        "optionC": "@EnableConfigServer",
                        "optionD": "@EnableCircuitBreaker",
                        "correctAnswer": "@EnableDiscoveryClient",
                        "topic": "Eureka Discovery"
                      },
                      {
                        "question": "What is the primary role of an API Gateway in microservices?",
                        "optionA": "Query execution caching",
                        "optionB": "Single entry point for request routing and validation",
                        "optionC": "Docker container orchestration",
                        "optionD": "Topic queuing in message brokers",
                        "correctAnswer": "Single entry point for request routing and validation",
                        "topic": "API Gateway"
                      }
                    ]
                    """;
        }
        return "AI Response (Mock): Live LLM mode is disabled. Set AI_MOCK_CHAT=false and provide OPENAI_API_KEY to enable live responses.";
    }
}

package com.commerceflow.payment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@SpringBootApplication
public class PaymentServiceApplication {
    static final String EXCHANGE = "commerceflow.events";

    public static void main(String[] args) {
        SpringApplication.run(PaymentServiceApplication.class, args);
    }

    @Bean
    TopicExchange commerceExchange() {
        return new TopicExchange(EXCHANGE);
    }

    @Bean
    org.springframework.amqp.support.converter.MessageConverter jsonMessageConverter() {
        return new org.springframework.amqp.support.converter.Jackson2JsonMessageConverter();
    }
}

@RestController
@RequestMapping("/api/payments")
class PaymentController {
    private final PaymentService payments;

    PaymentController(PaymentService payments) {
        this.payments = payments;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    PaymentResponse process(@Valid @RequestBody PaymentRequest request) {
        return payments.process(request);
    }
}

@Service
class PaymentService {
    private final RabbitTemplate rabbit;

    PaymentService(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    PaymentResponse process(PaymentRequest request) {
        boolean success = request.forceSuccess() != null ? request.forceSuccess() : ThreadLocalRandom.current().nextBoolean();
        String message = success ? "Mock payment approved" : "Mock payment declined";
        Map<String, Object> event = Map.of("orderId", request.orderId(), "success", success, "message", message);
        rabbit.convertAndSend(PaymentServiceApplication.EXCHANGE, success ? "payment.success" : "payment.failed", event);
        return new PaymentResponse(request.orderId(), success ? PaymentStatus.SUCCESS : PaymentStatus.FAILED, message);
    }
}

enum PaymentStatus { SUCCESS, FAILED }
record PaymentRequest(@NotNull Long orderId, @NotNull BigDecimal amount, Boolean forceSuccess) {}
record PaymentResponse(Long orderId, PaymentStatus status, String message) {}

package com.commerceflow.notification;

import jakarta.persistence.*;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@SpringBootApplication
public class NotificationServiceApplication {
    static final String EXCHANGE = "commerceflow.events";

    public static void main(String[] args) {
        SpringApplication.run(NotificationServiceApplication.class, args);
    }

    @Bean
    TopicExchange commerceExchange() {
        return new TopicExchange(EXCHANGE);
    }

    @Bean
    Queue notificationQueue() {
        return QueueBuilder.durable("notification.events").build();
    }

    @Bean
    Binding notificationBindings(Queue notificationQueue, TopicExchange commerceExchange) {
        return BindingBuilder.bind(notificationQueue).to(commerceExchange).with("#");
    }

    @Bean
    org.springframework.amqp.support.converter.MessageConverter jsonMessageConverter() {
        return new org.springframework.amqp.support.converter.Jackson2JsonMessageConverter();
    }
}

@RestController
@RequestMapping("/api/notifications")
class NotificationController {
    private final NotificationRepository notifications;

    NotificationController(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    List<NotificationLog> all() {
        return notifications.findAll();
    }
}

@Service
class NotificationListener {
    private final NotificationRepository notifications;

    NotificationListener(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    @RabbitListener(queues = "notification.events")
    void onEvent(Object payload) {
        String type = payload instanceof java.util.Map<?, ?> map && map.containsKey("success") ? "PAYMENT_UPDATE" : "ORDER_CONFIRMATION";
        String message = "Fake email sent for " + type + ": " + payload;
        NotificationLog log = new NotificationLog();
        log.type = type;
        log.recipient = "customer@example.com";
        log.message = message;
        notifications.save(log);
        System.out.println(message);
    }
}

@Entity
class NotificationLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    String type;
    String recipient;
    @Column(length = 2000)
    String message;
    Instant sentAt = Instant.now();
}

@Repository
interface NotificationRepository extends JpaRepository<NotificationLog, Long> {}

package com.spark.backend_purchase_delivery.common.config;

import com.spark.backend_purchase_delivery.trade.entity.FailedPaymentEvent;
import com.spark.backend_purchase_delivery.trade.repository.FailedPaymentEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.kafka.autoconfigure.ConcurrentKafkaListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Slf4j
@Configuration
@EnableKafka
@RequiredArgsConstructor
public class KafkaConfig {

    private final FailedPaymentEventRepository failedPaymentEventRepository;

    @Value("${app.kafka.consumer-retry-interval-ms:1000}")
    private long retryIntervalMs;

    @Value("${app.kafka.consumer-retry-max-attempts:3}")
    private long retryMaxAttempts;

    // Boot yaml(ack-mode, auto-startup 등)을 configurer로 적용한 뒤 ErrorHandler만 추가한다.
    @Bean
    public ConcurrentKafkaListenerContainerFactory<?, ?> kafkaListenerContainerFactory(
            ConcurrentKafkaListenerContainerFactoryConfigurer configurer,
            ConsumerFactory<Object, Object> kafkaConsumerFactory,
            CommonErrorHandler paymentEventErrorHandler
    ) {
        ConcurrentKafkaListenerContainerFactory<Object, Object> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        configurer.configure(factory, kafkaConsumerFactory);
        factory.setCommonErrorHandler(paymentEventErrorHandler);
        return factory;
    }

    @Bean
    public CommonErrorHandler paymentEventErrorHandler(KafkaTemplate<Object, Object> kafkaTemplate) {
        DeadLetterPublishingRecoverer dltRecoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, exception) -> new TopicPartition(record.topic() + ".DLT", record.partition())
        );
        return new DefaultErrorHandler((record, exception) -> {
            persistFailedRecord(record, exception);
            dltRecoverer.accept(record, exception);
        }, new FixedBackOff(retryIntervalMs, retryMaxAttempts));
    }

    private void persistFailedRecord(ConsumerRecord<?, ?> record, Exception exception) {
        try {
            String payload = record.value() == null ? "" : String.valueOf(record.value());
            String message = exception == null ? null : exception.getMessage();
            failedPaymentEventRepository.save(FailedPaymentEvent.of(
                    record.topic(),
                    record.partition(),
                    record.offset(),
                    payload,
                    message,
                    LocalDateTime.now(ZoneOffset.UTC)
            ));
            log.error(
                    "결제 이벤트 재시도 소진. topic={}, partition={}, offset={}",
                    record.topic(),
                    record.partition(),
                    record.offset(),
                    exception
            );
        } catch (RuntimeException persistException) {
            log.error("실패 결제 이벤트 저장 실패. topic={}, offset={}",
                    record.topic(), record.offset(), persistException);
        }
    }
}

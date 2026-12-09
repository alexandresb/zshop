package com.zshop.orderplacement.config;

import io.eventuate.tram.sagas.spring.participant.SagaParticipantConfiguration;
import io.eventuate.tram.spring.commands.consumer.TramCommandConsumerConfiguration;
import io.eventuate.tram.spring.consumer.kafka.EventuateTramKafkaMessageConsumerConfiguration;
import io.eventuate.tram.spring.messaging.producer.jdbc.TramMessageProducerJdbcConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/*
SagaParticipantConfiguration configure le service comme participant Saga = fournit l'infra participant Saga
TramCommandConsumerConfiguration : active l'infra de consommation de commandes Tram - fournit la fabrique pour dispatcher les commandes
EventuateTramKafkaMessageConsumerConfiguration connecte Kafka aux consommateurs tram
TramMessageProducerJdbcConfiguration permet d’émettre la réponse via l’outbox JDBC
 */
@Configuration
@EnableAutoConfiguration
@Import({
        SagaParticipantConfiguration.class,
        EventuateTramKafkaMessageConsumerConfiguration.class,
        TramCommandConsumerConfiguration.class,
        TramMessageProducerJdbcConfiguration.class
})
public class EventuateParticipantConfiguration {
}

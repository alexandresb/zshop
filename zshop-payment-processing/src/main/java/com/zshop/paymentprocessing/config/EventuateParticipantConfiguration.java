package com.zshop.paymentprocessing.config;

import io.eventuate.tram.sagas.spring.participant.SagaParticipantConfiguration;
import io.eventuate.tram.spring.commands.consumer.TramCommandConsumerConfiguration;
import io.eventuate.tram.spring.consumer.kafka.EventuateTramKafkaMessageConsumerConfiguration;
import io.eventuate.tram.spring.messaging.producer.jdbc.TramMessageProducerJdbcConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;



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

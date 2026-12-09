package com.zshop.catalogmanagement.config;

import io.eventuate.tram.sagas.spring.participant.SagaParticipantConfiguration;
import io.eventuate.tram.spring.commands.consumer.TramCommandConsumerConfiguration;
import io.eventuate.tram.spring.consumer.kafka.EventuateTramKafkaMessageConsumerConfiguration;
import io.eventuate.tram.spring.messaging.producer.jdbc.TramMessageProducerJdbcConfiguration;
import io.eventuate.tram.spring.optimisticlocking.OptimisticLockingDecoratorConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/*
La configuration OptimisticLockingDecoratorConfiguration fournit un bean OptimisticLockingDecorator
qui rejoue la traitement transactionnel de la commande ETS si une OptimisticLockingFailureException
invalidant la transaction en cours a été levée dans le handler.
 */

@Configuration
@EnableAutoConfiguration
@Import({
        SagaParticipantConfiguration.class,
        EventuateTramKafkaMessageConsumerConfiguration.class,
        TramCommandConsumerConfiguration.class,
        TramMessageProducerJdbcConfiguration.class,
        OptimisticLockingDecoratorConfiguration.class
})
public class EventuateParticipantConfiguration {
}

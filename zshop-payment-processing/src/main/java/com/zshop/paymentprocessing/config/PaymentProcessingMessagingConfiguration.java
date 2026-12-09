package com.zshop.paymentprocessing.config;

import com.zshop.paymentprocessing.messaging.PaymentProcessingCommandHandlers;
import io.eventuate.tram.commands.consumer.CommandDispatcher;
import io.eventuate.tram.commands.consumer.CommandDispatcherFactory;
import io.eventuate.tram.commands.consumer.CommandHandlers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PaymentProcessingMessagingConfiguration {
    @Bean
    public CommandHandlers paymentCommandHandlers(PaymentProcessingCommandHandlers paymentProcessingCommandHandlers) {
        return paymentProcessingCommandHandlers.commandHandlers();
    }

    @Bean
    public CommandDispatcher paymentCommandsDispatcher(CommandDispatcherFactory commandDispatcherFactory, CommandHandlers commandHandlers) {
        return commandDispatcherFactory.make("paymentCommandsDispatcher", commandHandlers);
    }
}

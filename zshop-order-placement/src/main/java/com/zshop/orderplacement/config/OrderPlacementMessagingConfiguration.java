package com.zshop.orderplacement.config;


import com.zshop.orderplacement.messaging.OrderPlacementCommandHandlers;

import io.eventuate.tram.commands.consumer.CommandDispatcher;
import io.eventuate.tram.commands.consumer.CommandDispatcherFactory;
import io.eventuate.tram.commands.consumer.CommandHandlers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OrderPlacementMessagingConfiguration {


    // Enregistrement du bean CommandHandlers (annuaire des handlers)
    //représente l'annuaire des handlers disponibles pour la réception des commandes ETS liées au passage d'un order
    @Bean
    public CommandHandlers orderCommandHandlers(OrderPlacementCommandHandlers orderPlacementCommandHandlers) {
        return orderPlacementCommandHandlers.commandHandlers();
    }


    //CommandDispatcher permet de router / distribuer les commandes vers le bon handler. il a besoin d'un CommandHandlers
    //Ce dispatcher prend en charge les commandes fournies par le consommateur de messages Kafka après conversion
    @Bean
    public CommandDispatcher orderCommandsDispatcher(CommandDispatcherFactory commandDispatcherFactory,  CommandHandlers commandHandlers) {
        return commandDispatcherFactory.make("orderCommandsDispatcher", commandHandlers);
    }


}

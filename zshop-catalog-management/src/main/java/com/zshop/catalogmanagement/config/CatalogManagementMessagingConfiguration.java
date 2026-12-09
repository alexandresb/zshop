package com.zshop.catalogmanagement.config;

import com.zshop.catalogmanagement.messaging.CatalogManagementCommandHandlers;
import io.eventuate.tram.commands.consumer.CommandDispatcher;
import io.eventuate.tram.commands.consumer.CommandDispatcherFactory;
import io.eventuate.tram.commands.consumer.CommandHandlers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CatalogManagementMessagingConfiguration {

    // Enregistrement du bean CommandHandlers (annuaire des handlers)
    //représente l'annuaire des handlers disponibles pour la réception des commandes ETS liées à la réservation de stock
    @Bean
    public CommandHandlers catalogCommandHandlers(CatalogManagementCommandHandlers catalogManagementCommandHandlers) {
        return catalogManagementCommandHandlers.commandHandlers();
    }


    //CommandDispatcher permet de router / distribuer les commandes vers le bon handler. il a besoin d'un CommandHandlers
    //Ce dispatcher prend en charge les commandes fournies par le consommateur de messages Kafka après conversion
    @Bean
    public CommandDispatcher catalogCommandsDispatcher(CommandDispatcherFactory commandDispatcherFactory, CommandHandlers commandHandlers) {
        return commandDispatcherFactory.make("catalogCommandsDispatcher", commandHandlers);
    }
}

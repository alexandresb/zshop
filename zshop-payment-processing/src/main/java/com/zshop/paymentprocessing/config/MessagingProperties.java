package com.zshop.paymentprocessing.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "zshop.messaging")
public class MessagingProperties {

    private String listeningDestination;

    public String getListeningDestination() {
        return listeningDestination;
    }

    public void setListeningDestination(String listeningDestination) {
        this.listeningDestination = listeningDestination;
    }
}

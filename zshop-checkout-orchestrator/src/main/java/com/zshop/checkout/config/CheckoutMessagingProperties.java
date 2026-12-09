package com.zshop.checkout.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "zshop.messaging")
public class CheckoutMessagingProperties {

    private String paymentDestination;
    private String orderDestination;
    private String catalogDestination;

    public String getPaymentDestination() {
        return paymentDestination;
    }

    public void setPaymentDestination(String paymentDestination) {
        this.paymentDestination = paymentDestination;
    }

    public String getOrderDestination() {
        return orderDestination;
    }

    public void setOrderDestination(String orderDestination) {
        this.orderDestination = orderDestination;
    }

    public String getCatalogDestination() {
        return catalogDestination;
    }

    public void setCatalogDestination(String catalogDestination) {
        this.catalogDestination = catalogDestination;
    }
}

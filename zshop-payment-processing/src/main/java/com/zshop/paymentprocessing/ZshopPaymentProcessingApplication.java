package com.zshop.paymentprocessing;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ZshopPaymentProcessingApplication {

	public static void main(String[] args) {
		SpringApplication.run(ZshopPaymentProcessingApplication.class, args);
	}

}

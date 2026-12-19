package com.wallet.mockgateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MockGatewayApplication {

	public static void main(String[] args) {
		SpringApplication.run(MockGatewayApplication.class, args);
	}

}

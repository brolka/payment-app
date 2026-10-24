package io.github.brolka.paymentapp;

import org.springframework.boot.SpringApplication;

public class TestPaymentAppApplication {

	public static void main(String[] args) {
		SpringApplication.from(PaymentAppApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}

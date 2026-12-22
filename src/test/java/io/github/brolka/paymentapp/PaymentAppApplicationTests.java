package io.github.brolka.paymentapp;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "app.jwt.secret=tIvTQ+TKmNxDEKOvMbxv9eNLkkbnMjXxfffbPTZuRUI=")
class PaymentAppApplicationTests {

	@Test
	void contextLoads() {
	}

}

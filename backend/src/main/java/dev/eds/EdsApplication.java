package dev.eds;

import java.time.Clock;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
@ConfigurationPropertiesScan
public class EdsApplication {

	public static void main(String[] args) {
		SpringApplication.run(EdsApplication.class, args);
	}

	/** One clock for "now", so tests can fix it. */
	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}
}

package pl.printo3d.onedcutter.cutter1d;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class Cutter1dApplication {

	public static void main(String[] args) {
		SpringApplication.run(Cutter1dApplication.class, args);
	}
}

package fr.ynov.billetterie;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Point d'entree de l'API de billetterie.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class BilletterieApplication {

    public static void main(String[] args) {
        SpringApplication.run(BilletterieApplication.class, args);
    }
}

package fr.ynov.billetterie.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.config.EnableMongoAuditing;

/**
 * Active le remplissage automatique de @CreatedDate et @LastModifiedDate.
 * Sans cette annotation, ces champs resteraient nuls.
 */
@Configuration
@EnableMongoAuditing
public class ConfigurationMongo {
}

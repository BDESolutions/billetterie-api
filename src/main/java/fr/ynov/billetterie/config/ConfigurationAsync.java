package fr.ynov.billetterie.config;

import java.util.concurrent.Executor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Pool dedie aux traitements qui ne doivent pas ralentir la reponse HTTP
 * (ecriture du journal d'audit, envoi des emails).
 */
@Configuration
@EnableAsync
public class ConfigurationAsync {

    @Bean(name = "executeurTachesAnnexes")
    public Executor executeurTachesAnnexes() {
        ThreadPoolTaskExecutor executeur = new ThreadPoolTaskExecutor();
        executeur.setCorePoolSize(2);
        executeur.setMaxPoolSize(8);
        executeur.setQueueCapacity(200);
        executeur.setThreadNamePrefix("annexe-");
        // Si la file est pleine, la tache s'execute dans le thread appelant
        // plutot que d'etre perdue : un audit retarde vaut mieux qu'un audit absent.
        executeur.setRejectedExecutionHandler(
                new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
        executeur.initialize();
        return executeur;
    }
}
